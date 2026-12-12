package com.shwan.quotaglass;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Base64;
import android.webkit.CookieManager;

import com.shwan.quotaglass.core.ClaudeHistoryKey;
import com.shwan.quotaglass.core.ClaudeReading;
import com.shwan.quotaglass.core.ClaudeRecoveryPolicy;
import com.shwan.quotaglass.data.ClaudeWebParser;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/** Claude process only. Serializes user queries, background commits and session invalidation. */
final class ClaudeMonitor {

    static final Object LOCK = new Object();

    private static final AtomicLong EPOCH = new AtomicLong();

    static long beginForeground() {
        synchronized (LOCK) {
            return EPOCH.incrementAndGet();
        }
    }

    static long beginForeground(BooleanSupplier allowed) {
        synchronized (LOCK) {
            return allowed.getAsBoolean() ? EPOCH.incrementAndGet() : 0;
        }
    }

    static long epoch() {
        return EPOCH.get();
    }

    static boolean current(long token) {
        return EPOCH.get() == token;
    }

    static final int JOB = 621;

    private static final String PREF = "claude_monitor_v1", CHANNEL = "claude_quota_alerts";

    private static SharedPreferences pref(Context c) {
        return c.getSharedPreferences(PREF, 0);
    }

    // SharedPreferences already synchronizes its in-memory reads. UI/job-stop readers must
    // not wait for our transaction lock, which also protects SQLite and Keystore work.
    static boolean enabled(Context c) {
        return pref(c).getBoolean("enabled", false);
    }

    static boolean scheduleError(Context c) {
        return pref(c).getBoolean("schedule_error", false);
    }

    static int threshold(Context c) {
        return Math.max(0, Math.min(100, pref(c).getInt("threshold", 20)));
    }

    private static final ExecutorService COMMANDS =
            Executors.newSingleThreadExecutor(
                    r -> {
                        Thread t = new Thread(r, "claude-state");
                        t.setDaemon(true);
                        return t;
                    });

    static void execute(Runnable work) {
        COMMANDS.execute(work);
    }

    static void setEnabled(Context c, boolean value) {
        synchronized (LOCK) {
            pref(c).edit().putBoolean("enabled", value).apply();
            if (!value) {
                cancel(c);
                clearNotices(c);
                pref(c).edit().putBoolean("schedule_error", false).apply();
            } else {
                scheduleCurrent(c);
                countdown(c, pref(c), pref(c).getString("scope", ""), System.currentTimeMillis());
            }
        }
    }

    static void setThreshold(Context c, int value) {
        synchronized (LOCK) {
            pref(c).edit().putInt("threshold", Math.max(0, Math.min(100, value))).apply();
        }
    }

    static String cookie() {
        return ClaudeWebParser.sessionCookie(
                CookieManager.getInstance().getCookie("https://claude.ai/"));
    }

    private static byte[] salt(SharedPreferences p) throws Exception {
        String saved = p.getString("salt", "");
        byte[] value = saved.isEmpty() ? null : Base64.decode(saved, Base64.NO_WRAP);
        if (value == null || value.length != 32) {
            value = new byte[32];
            new SecureRandom().nextBytes(value);
            if (!p.edit().putString("salt", Base64.encodeToString(value, Base64.NO_WRAP)).commit())
                throw new IOException("salt storage");
        }
        return value;
    }

    static void invalidate(Context c) {
        synchronized (LOCK) {
            EPOCH.incrementAndGet();
            pref(c).edit()
                    .remove("scope")
                    .remove("org")
                    .remove("deadline")
                    .remove("schedule_error")
                    .apply();
            cancel(c);
            clearNotices(c);
        }
    }

    static final class Receipt {

        final List<ClaudeHistoryStore.Sample> samples;

        final long deadline;

        Receipt(List<ClaudeHistoryStore.Sample> samples, long deadline) {
            this.samples = samples;
            this.deadline = deadline;
        }
    }

    static final class HistoryTarget {

        final String scope;

        final long epoch;

        HistoryTarget(String scope, long epoch) {
            this.scope = scope;
            this.epoch = epoch;
        }
    }

    static HistoryTarget historyTarget(Context c, String key, String org) throws Exception {
        synchronized (LOCK) {
            if (key == null || org == null || !key.equals(cookie())) return null;
            String scope = ClaudeHistoryKey.of(salt(pref(c)), key, org);
            return scope.equals(pref(c).getString("scope", ""))
                    ? new HistoryTarget(scope, EPOCH.get())
                    : null;
        }
    }

    static boolean clearHistoryIf(Context c, String scope, long epoch) throws Exception {
        return clearHistoryIf(c, scope, epoch, () -> true);
    }

    static boolean clearHistoryIf(Context c, String scope, long epoch, BooleanSupplier allowed)
            throws Exception {
        synchronized (LOCK) {
            if (scope == null
                    || scope.isEmpty()
                    || epoch != EPOCH.get()
                    || !scope.equals(pref(c).getString("scope", ""))
                    || !allowed.getAsBoolean()) return false;
            String org = activeOrg(c), key = cookie();
            if (key == null || !scope.equals(ClaudeHistoryKey.of(salt(pref(c)), key, org)))
                return false;
            if (!ClaudeHistoryStore.clearScopeIf(
                    c, scope, () -> allowed.getAsBoolean() && key.equals(cookie()))) return false;
            EPOCH.incrementAndGet();
            return true;
        }
    }

    static Receipt observe(
            Context c,
            String key,
            String org,
            ClaudeReading reading,
            long epoch,
            BooleanSupplier allowed,
            boolean background)
            throws Exception {
        synchronized (LOCK) {
            BooleanSupplier current =
                    () ->
                            epoch == EPOCH.get()
                                    && allowed.getAsBoolean()
                                    && key != null
                                    && key.equals(cookie());
            if (!current.getAsBoolean()) return null;
            SharedPreferences p = pref(c);
            String scope = ClaudeHistoryKey.of(salt(p), key, org);
            String previous = p.getString("scope", "");
            if (background && !scope.equals(previous)) return null;
            String encrypted = scope.equals(previous) ? p.getString("org", "") : "";
            if (encrypted.isEmpty()) encrypted = ClaudeOrgVault.encrypt(org);
            if (!current.getAsBoolean()) return null;
            if (!ClaudeHistoryStore.recordIf(
                    c,
                    scope,
                    reading.observedAt,
                    reading.fiveUsed,
                    reading.fiveReset,
                    reading.weekUsed,
                    reading.weekReset,
                    current)) return null;
            if (!current.getAsBoolean()) return null;
            if (!scope.equals(previous)) clearNotices(c);
            if (!p.edit().putString("scope", scope).putString("org", encrypted).commit())
                throw new IOException("monitor state");
            long a =
                    process(
                            c,
                            p,
                            scope,
                            1,
                            reading.fiveUsed,
                            reading.fiveReset,
                            reading.observedAt);
            long b =
                    process(
                            c,
                            p,
                            scope,
                            2,
                            reading.weekUsed,
                            reading.weekReset,
                            reading.observedAt);
            long next = a == 0 ? b : b == 0 ? a : Math.min(a, b);
            if (!p.edit().putLong("deadline", next).remove("failure_notice").commit())
                throw new IOException("deadline state");
            if (current.getAsBoolean()) countdown(c, p, scope, reading.observedAt);
            if (!background) scheduleAt(c, next);
            return new Receipt(ClaudeHistoryStore.load(c, scope, 200), next);
        }
    }

    private static long process(
            Context c,
            SharedPreferences p,
            String scope,
            int window,
            double used,
            long reset,
            long now) {
        String k = "s_" + scope + "_" + window + "_";
        ClaudeRecoveryPolicy.State old =
                new ClaudeRecoveryPolicy.State(
                        p.getBoolean(k + "low", false),
                        p.getBoolean(k + "waiting", false),
                        p.getLong(k + "reset", 0));
        ClaudeRecoveryPolicy.Result decision =
                ClaudeRecoveryPolicy.observe(old, used, reset, now, threshold(c));
        ClaudeRecoveryPolicy.State next = decision.next;
        if (p.getBoolean("enabled", false) && decision.recovered)
            post(c, window, "Claude · 额度已恢复", windowName(window) + " · 剩余 " + percent(100 - used));
        if (p.getBoolean("enabled", false)
                && decision.low
                && post(
                        c,
                        window,
                        "Claude · 剩余额度较低",
                        windowName(window) + " · 剩余 " + percent(100 - used)))
            next = decision.acceptLow();
        p.edit()
                .putBoolean(k + "low", next.lowNotified)
                .putBoolean(k + "waiting", next.waiting)
                .putLong(k + "reset", next.reset)
                .apply();
        return decision.deadline;
    }

    private static String windowName(int window) {
        return window == 1 ? "5H" : "本周";
    }

    private static String percent(double v) {
        return ActivityUsageFormat.percent(v) + "%";
    }

    private static void countdown(Context c, SharedPreferences p, String scope, long now) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (!p.getBoolean("enabled", false)) {
                nm.cancel(664);
                return;
            }
            long first = Long.MAX_VALUE;
            StringBuilder lines = new StringBuilder();
            for (int window = 1; window <= 2; window++) {
                String k = "s_" + scope + "_" + window + "_";
                long reset = p.getLong(k + "reset", 0);
                if (p.getBoolean(k + "waiting", false) && reset > now) {
                    first = Math.min(first, reset);
                    if (lines.length() > 0) lines.append(" · ");
                    lines.append(windowName(window));
                }
            }
            if (first == Long.MAX_VALUE) {
                nm.cancel(664);
                return;
            }
            String channel = "claude_reset_wait";
            nm.createNotificationChannel(
                    new NotificationChannel(
                            channel,
                            UiStrings.t(c, "Claude 额度重置"),
                            NotificationManager.IMPORTANCE_LOW));
            if (!Surfaces.canPost(c, channel)) return;
            Intent open =
                    new Intent(c, MainActivity.class)
                            .setAction("com.shwan.quotaglass.CLAUDE_RECORDS");
            PendingIntent pi =
                    PendingIntent.getActivity(
                            c,
                            664,
                            InternalNavigation.authorize(c, open),
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification note =
                    new Notification.Builder(c, channel)
                            .setSmallIcon(R.drawable.ic_status)
                            .setContentTitle(UiStrings.t(c, "Claude · 额度已用尽"))
                            .setContentText(UiStrings.t(c, lines.toString()))
                            .setWhen(first)
                            .setShowWhen(true)
                            .setUsesChronometer(true)
                            .setChronometerCountDown(true)
                            .setTimeoutAfter(Math.max(1, first - now))
                            .setOnlyAlertOnce(true)
                            .setOngoing(true)
                            .setContentIntent(pi)
                            .setVisibility(Notification.VISIBILITY_PRIVATE)
                            .build();
            nm.notify(664, note);
        } catch (RuntimeException ignored) {
            Diagnostics.failure("ClaudeMonitor-fallback", ignored);
        }
    }

    private static boolean post(Context c, int window, String title, String message) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (!Surfaces.permission(c)) return false;
            nm.createNotificationChannel(
                    new NotificationChannel(
                            CHANNEL,
                            UiStrings.t(c, "Claude 额度提醒"),
                            NotificationManager.IMPORTANCE_DEFAULT));
            if (!Surfaces.canPost(c, CHANNEL)) return false;
            Intent open =
                    new Intent(c, MainActivity.class)
                            .setAction("com.shwan.quotaglass.CLAUDE_RECORDS");
            PendingIntent pi =
                    PendingIntent.getActivity(
                            c,
                            660 + window,
                            InternalNavigation.authorize(c, open),
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification note =
                    new Notification.Builder(c, CHANNEL)
                            .setSmallIcon(R.drawable.ic_status)
                            .setContentTitle(UiStrings.t(c, title))
                            .setContentText(UiStrings.t(c, message))
                            .setContentIntent(pi)
                            .setAutoCancel(true)
                            .setVisibility(Notification.VISIBILITY_PRIVATE)
                            .build();
            nm.notify(660 + window, note);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void failed(Context c, String scope, boolean auth) {
        synchronized (LOCK) {
            SharedPreferences p = pref(c);
            if (!scope.equals(p.getString("scope", "")) || !p.getBoolean("enabled", false)) return;
            if (!p.getBoolean("failure_notice", false)
                    && post(c, 3, "Claude · 查询失败", auth ? "请检查登录状态" : "重置后查询失败"))
                p.edit().putBoolean("failure_notice", true).apply();
        }
    }

    static void clearNotices(Context c) {
        try {
            NotificationManager n = c.getSystemService(NotificationManager.class);
            for (int i = 1; i <= 4; i++) n.cancel(660 + i);
        } catch (RuntimeException ignored) {
            Diagnostics.failure("ClaudeMonitor-fallback", ignored);
        }
    }

    private static void cancel(Context c) {
        try {
            c.getSystemService(JobScheduler.class).cancel(JOB);
        } catch (RuntimeException ignored) {
            Diagnostics.failure("ClaudeMonitor-fallback", ignored);
        }
    }

    private static void scheduleCurrent(Context c) {
        scheduleAt(c, pref(c).getLong("deadline", 0));
    }

    static void scheduleAt(Context c, long at) {
        synchronized (LOCK) {
            SharedPreferences p = pref(c);
            if (!p.getBoolean("enabled", false) || at <= 0) {
                cancel(c);
                p.edit().putBoolean("schedule_error", false).apply();
                return;
            }
            boolean ok = false;
            try {
                long delay = Math.max(1000L, at - System.currentTimeMillis());
                JobInfo job =
                        new JobInfo.Builder(JOB, new ComponentName(c, ClaudeResetJob.class))
                                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                                .setMinimumLatency(delay)
                                .setBackoffCriteria(15 * 60000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                                .setPersisted(true)
                                .build();
                ok =
                        c.getSystemService(JobScheduler.class).schedule(job)
                                == JobScheduler.RESULT_SUCCESS;
            } catch (RuntimeException ignored) {
                Diagnostics.failure("ClaudeMonitor-fallback", ignored);
            }
            p.edit().putBoolean("schedule_error", !ok).apply();
            if (!ok) post(c, 3, "Claude · 后台重查安排失败", "请稍后手动刷新");
        }
    }

    static void scheduleFor(Context c, String scope, long at) {
        synchronized (LOCK) {
            if (scope.equals(pref(c).getString("scope", ""))
                    && at == pref(c).getLong("deadline", 0)) scheduleAt(c, at);
        }
    }

    static long activeDeadline(Context c) {
        return pref(c).getLong("deadline", 0);
    }

    static void rescheduleSuperseded(Context c, String scope, long expected) {
        synchronized (LOCK) {
            SharedPreferences p = pref(c);
            if (expected > 0
                    && p.getBoolean("enabled", false)
                    && scope.equals(p.getString("scope", ""))
                    && expected == p.getLong("deadline", 0))
                scheduleAt(
                        c,
                        Math.max(
                                expected, System.currentTimeMillis() + ClaudeRecoveryPolicy.RETRY));
        }
    }

    static String activeScope(Context c) {
        return pref(c).getString("scope", "");
    }

    static String activeOrg(Context c) throws Exception {
        synchronized (LOCK) {
            return ClaudeOrgVault.decrypt(pref(c).getString("org", ""));
        }
    }

    static boolean activeMatches(Context c, String scope, String key, String org) {
        synchronized (LOCK) {
            try {
                return enabled(c)
                        && scope.equals(activeScope(c))
                        && key != null
                        && key.equals(cookie())
                        && scope.equals(ClaudeHistoryKey.of(salt(pref(c)), key, org));
            } catch (Exception e) {
                return false;
            }
        }
    }

    private ClaudeMonitor() {}
}
