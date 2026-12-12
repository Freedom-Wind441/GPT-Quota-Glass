package com.shwan.quotaglass;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.PersistableBundle;

import com.shwan.quotaglass.core.GeminiQuota;
import com.shwan.quotaglass.core.GeminiReading;

/** Main-process scheduling. The browser process receives only an observation-bound ticket. */
final class GeminiRefresh {

    static final String CHANGED = "gemini.reading.changed",
            COMPLETED = "gemini.background.completed";
    static final String ATTEMPT = "gemini_attempt_at",
            AUTH = "gemini_auth_at",
            TICK = "gemini.quota.clock",
            TICKET = "observation",
            ACCOUNT = "account",
            DUE = "due";
    private static final int JOB = 4891;

    static boolean selected(Context c) {
        return "gemini".equals(Store.p(c).getString(PreferenceKeys.ACTIVE_PLATFORM, "codex"));
    }

    static boolean enabled(Context c) {
        SharedPreferences p = Store.p(c);
        return selected(c) && p.getBoolean("setup", false) && p.getBoolean("poll", false);
    }

    static void plan(Context c) {
        JobScheduler scheduler = c.getSystemService(JobScheduler.class);
        GeminiReading reading = selected(c) ? GeminiStore.published(c) : null;
        long now = System.currentTimeMillis();
        planClock(c, reading, now);
        String route = reading == null ? "" : GeminiStore.route(c, reading);
        SharedPreferences p = Store.p(c);
        if (!enabled(c)
                || reading == null
                || route.isEmpty()
                || p.getLong(AUTH, 0) == reading.observedAt) {
            scheduler.cancel(JOB);
            return;
        }
        int interval = ScheduleReceiver.interval(c);
        boolean depleted = false, allKnownDepleted = true;
        long nearestReset = Long.MAX_VALUE;
        long retry = p.getLong(ATTEMPT, 0);
        for (GeminiQuota window : GeminiQuota.values()) {
            Double used = window.used(reading);
            if (used == null || used < 100) allKnownDepleted = false;
            if (used != null && used == 100) {
                depleted = true;
                long reset = window.reset(reading);
                if (reset > reading.observedAt && retry < reset)
                    nearestReset = Math.min(nearestReset, reset);
            }
        }
        if (!depleted
                && p.getBoolean(MonitorRuntime.ENABLED, false)
                && hasRecentConsumption(c, reading))
            interval = Math.min(interval, MonitorRuntime.activeInterval(c));
        long next = Math.max(reading.observedAt, retry) + interval * 60_000L;
        if (nearestReset != Long.MAX_VALUE)
            next = allKnownDepleted ? nearestReset : Math.min(next, nearestReset);
        if (p.getBoolean(MonitorRuntime.PERIODIC, false)
                && !allKnownDepleted
                && Surfaces.canPost(c, ConsumptionAlerts.PERIODIC_CHANNEL)) {
            long base = p.getLong(GeminiSurfaces.LAST_REPORT, 0);
            if (base <= 0) base = reading.observedAt;
            long periodic = Math.max(base, retry) + MonitorRuntime.periodicMinutes(c) * 60_000L;
            next = Math.min(next, Math.max(reading.observedAt + 60_000L, periodic));
        }
        String account = reading.accountKey();
        JobInfo pending = scheduler.getPendingJob(JOB);
        if (pending != null
                && pending.getExtras().getLong(TICKET) == reading.observedAt
                && account.equals(pending.getExtras().getString(ACCOUNT))
                && pending.getExtras().getLong(DUE) == next) return;
        PersistableBundle ticket = new PersistableBundle();
        ticket.putLong(TICKET, reading.observedAt);
        ticket.putString(ACCOUNT, account);
        ticket.putLong(DUE, next);
        scheduler.schedule(
                new JobInfo.Builder(JOB, new ComponentName(c, GeminiRefreshJob.class))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setMinimumLatency(Math.max(1, next - now))
                        .setPersisted(true)
                        .setExtras(ticket)
                        .build());
    }

    private static void planClock(Context c, GeminiReading reading, long now) {
        AlarmManager alarms = c.getSystemService(AlarmManager.class);
        PendingIntent tick =
                PendingIntent.getBroadcast(
                        c,
                        JOB,
                        new Intent(c, Actions.class).setAction(TICK),
                        PendingIntent.FLAG_IMMUTABLE);
        long next = Long.MAX_VALUE;
        if (reading != null) {
            for (GeminiQuota window : GeminiQuota.values()) {
                long reset = window.reset(reading);
                if (reset > now) next = Math.min(next, reset);
            }
            long stale = reading.observedAt + 3_600_001;
            if (stale > now) next = Math.min(next, stale);
        }
        if (next == Long.MAX_VALUE) alarms.cancel(tick);
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, tick);
    }

    private static boolean hasRecentConsumption(Context c, GeminiReading reading) {
        GeminiReading previous = GeminiStore.previous(c, reading);
        for (GeminiQuota window : GeminiQuota.values())
            if (window.consumed(previous, reading).orElse(0) > 0) return true;
        return false;
    }

    static String status(Context c) {
        if (!enabled(c)) return "";
        GeminiReading current = GeminiStore.published(c);
        if (current == null || GeminiStore.route(c, current).isEmpty()) return "手动刷新一次以启用自动查询";
        if (Store.p(c).getLong(AUTH, 0) == current.observedAt) return "Gemini 自动查询暂停，请重新登录";
        return "自动查询";
    }

    static void completion(Context c, Intent i) {
        GeminiReading current = GeminiStore.published(c);
        if (current != null
                && current.observedAt == i.getLongExtra(TICKET, 0)
                && current.accountKey().equals(i.getStringExtra(ACCOUNT))) {
            SharedPreferences.Editor update =
                    Store.p(c).edit().putLong(ATTEMPT, System.currentTimeMillis());
            if (i.getBooleanExtra("auth", false)) update.putLong(AUTH, current.observedAt);
            update.apply();
        }
    }

    static void signal(Context c, String action, boolean manual) {
        c.sendBroadcast(new Intent(c, Actions.class).setAction(action).putExtra("manual", manual));
    }

    private GeminiRefresh() {}
}
