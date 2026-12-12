package com.shwan.quotaglass;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.os.SystemClock;

import com.shwan.quotaglass.core.RefreshPolicy;

/** Android scheduling only; all requests still use QueryClient and its Repository. */
public final class ScheduleReceiver extends BroadcastReceiver {

    public static final int[] MINUTES = RefreshPolicy.allowedMinutes();

    public static final String[] LABELS = {
        "每 5 分钟", "每 10 分钟", "每 15 分钟", "每 30 分钟", "每 1 小时", "每 3 小时", "每 5 小时"
    };

    static final int JOB = 21;

    static final String EXPECTED_ATTEMPT = "expected_query_at";

    static final String POLL = "com.shwan.quotaglass.POLL";

    private static final Handler foreground = new Handler(Looper.getMainLooper());

    private static Context visibleContext;

    private static final Runnable due =
            () -> {
                synchronized (ScheduleReceiver.class) {
                    if (visibleContext != null) ensure(visibleContext, false);
                }
            };

    static PendingIntent pending(Context c) {
        return PendingIntent.getBroadcast(
                c,
                20,
                new Intent(c, ScheduleReceiver.class).setAction(POLL),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static int interval(Context c) {
        return RefreshPolicy.intervalMinutes(Store.p(c).getInt("interval", 15));
    }

    /** Completion-driven effective deadline; never mutates the user's regular interval. */
    static synchronized void completed(Context c) {
        if (!enabled(c)) return;
        long blocked = MonitorRuntime.blockedUntil(c);
        if (blocked == Long.MAX_VALUE) {
            c.getSystemService(AlarmManager.class).cancel(pending(c));
            foreground.removeCallbacks(due);
            Store.p(c).edit().remove("next").remove("regular_next").apply();
            return;
        }
        long regular = System.currentTimeMillis() + MonitorRuntime.effectiveInterval(c) * 60000L;
        long at = MonitorRuntime.nextDeadline(c, regular);
        Store.p(c).edit().putLong("regular_next", regular).putLong("next", at).apply();
        arm(c, at);
    }

    static boolean enabled(Context c) {
        return !GeminiRefresh.selected(c)
                && Store.p(c).getBoolean("setup", false)
                && Store.p(c).getBoolean("poll", false)
                && Vault.connected(c);
    }

    /** Explicit setting changes start a new interval; lifecycle recovery preserves it. */
    public static synchronized void plan(Context c) {
        clear(c);
        if (enabled(c)) {
            long regular =
                    System.currentTimeMillis() + MonitorRuntime.effectiveInterval(c) * 60000L;
            long at = MonitorRuntime.nextDeadline(c, regular);
            if (at == Long.MAX_VALUE) return;
            Store.p(c).edit().putLong("regular_next", regular).putLong("next", at).apply();
            arm(c, at);
        }
    }

    private static void clear(Context c) {
        QuotaRecovery.sync(c);
        c.getSystemService(AlarmManager.class).cancel(pending(c));
        foreground.removeCallbacks(due);
        if (!enabled(c)) {
            Store.p(c).edit().remove("next").remove("regular_next").apply();
            c.getSystemService(JobScheduler.class).cancel(JOB);
        }
    }

    private static void arm(Context c, long at) {
        long delay = Math.max(1L, at - System.currentTimeMillis());
        c.getSystemService(AlarmManager.class)
                .setAndAllowWhileIdle(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        SystemClock.elapsedRealtime() + delay,
                        pending(c));
        foreground.removeCallbacks(due);
        if (visibleContext != null) foreground.postDelayed(due, delay);
    }

    /** Recreate lost alarms, coalesce overdue intervals, and catch stale data on reopen. */
    static synchronized void ensure(Context c, boolean catchUp) {
        QuotaRecovery.sync(c);
        if (!enabled(c)) {
            clear(c);
            return;
        }
        long now = System.currentTimeMillis();
        long at = Store.p(c).getLong("regular_next", Store.p(c).getLong("next", 0));
        long attempted = Store.p(c).getLong("query_at", 0);
        long blocked = MonitorRuntime.blockedUntil(c);
        if (blocked == Long.MAX_VALUE) {
            c.getSystemService(AlarmManager.class).cancel(pending(c));
            foreground.removeCallbacks(due);
            c.getSystemService(JobScheduler.class).cancel(JOB);
            Store.p(c).edit().remove("next").remove("regular_next").apply();
            return;
        }
        long span = MonitorRuntime.effectiveInterval(c) * 60000L;
        boolean stale = catchUp && (attempted == 0 || now - attempted >= span);
        if (now < blocked) {
            at = Math.max(at, blocked);
        } else if (stale || (at > 0 && at <= now) || MonitorRuntime.reportQueryDue(c)) {
            request(c, attempted);
            MonitorRuntime.reportQueryScheduled(c);
            at = now + span;
        } else if (at == 0 || at > now + span) {
            at = now + span;
        }
        long planned = MonitorRuntime.nextDeadline(c, at);
        Store.p(c).edit().putLong("regular_next", at).putLong("next", planned).apply();
        arm(c, planned);
    }

    static synchronized void resume(Context c) {
        resume(c, true);
    }

    static synchronized void resume(Context c, boolean catchUp) {
        visibleContext = c.getApplicationContext();
        ensure(visibleContext, catchUp);
    }

    static synchronized void pause() {
        visibleContext = null;
        foreground.removeCallbacks(due);
    }

    private static void request(Context c, long expectedAttempt) {
        JobScheduler scheduler = c.getSystemService(JobScheduler.class);
        JobInfo existing = scheduler.getPendingJob(JOB);
        // Keep running/expedited jobs. Retry promotion of ordinary work when quota recovers.
        // A rejected promotion retains its queued fallback rather than resetting its wait.
        if (QueryJob.running() || (existing != null && existing.isExpedited())) return;
        PersistableBundle ticket = new PersistableBundle();
        ticket.putLong(EXPECTED_ATTEMPT, expectedAttempt);
        JobInfo urgent =
                new JobInfo.Builder(JOB, new ComponentName(c, QueryJob.class))
                        .setExtras(ticket)
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true)
                        .setExpedited(true)
                        .build();
        int result = scheduler.schedule(urgent);
        if (result == JobScheduler.RESULT_FAILURE && scheduler.getPendingJob(JOB) == null) {
            // Expedited quota can run out. Preserve a normal network-constrained fallback.
            JobInfo normal =
                    new JobInfo.Builder(JOB, new ComponentName(c, QueryJob.class))
                            .setExtras(ticket)
                            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                            .setPersisted(true)
                            .build();
            result = scheduler.schedule(normal);
        }
        if (result == JobScheduler.RESULT_FAILURE && scheduler.getPendingJob(JOB) == null) {
            Store.p(c).edit().putString("query_status", "系统未接受后台任务，请打开应用重试").apply();
            Surfaces.result(c, "系统未接受后台查询任务");
        }
    }

    public static void stop(Context c) {
        Store.p(c).edit().putBoolean("poll", false).apply();
        plan(c);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        String action = i.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)) {
            if (Intent.ACTION_TIME_CHANGED.equals(action)) MonitorRuntime.clockChanged(c);
            ensure(c, true);
            Surfaces.refresh(c);
            if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
                AppWidgetManager widgets = AppWidgetManager.getInstance(c);
                new QuotaWidget()
                        .onUpdate(
                                c,
                                widgets,
                                widgets.getAppWidgetIds(new ComponentName(c, QuotaWidget.class)));
            }
        } else if (POLL.equals(action)) {
            // Foreground and system alarm share one saved deadline and one job identity.
            ensure(c, false);
        }
    }
}
