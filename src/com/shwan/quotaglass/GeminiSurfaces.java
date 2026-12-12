package com.shwan.quotaglass;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import com.shwan.quotaglass.core.GeminiQuota;
import com.shwan.quotaglass.core.GeminiReading;

import java.util.List;

/** Gemini-only publication state. Shared system switches never share account or period state. */
final class GeminiSurfaces {

    static final String HOME = "com.shwan.quotaglass.GEMINI_HOME",
            RECORDS = "com.shwan.quotaglass.GEMINI_RECORDS",
            LAST_REPORT = "gemini_last_report";
    static final int LIVE = 113;
    private static final int PANEL = 111, RESULT = 112, WAIT = 114, REPORT = 115;
    private static final String LAST_SEEN = "gemini_last_seen", ACCOUNT = "gemini_surface_account";

    static PendingIntent target(Context c, boolean records) {
        Intent i =
                new Intent(c, MainActivity.class)
                        .setAction(records ? RECORDS : HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(
                c,
                records ? 112 : 111,
                InternalNavigation.authorize(c, i),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void refresh(Context c) {
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        SharedPreferences p = Store.p(c);
        if (!GeminiRefresh.selected(c)) {
            cancel(manager);
            return;
        }
        GeminiReading reading = GeminiStore.published(c);
        String account = reading == null ? "" : reading.accountKey();
        if (!account.equals(p.getString(ACCOUNT, ""))) {
            cancel(manager);
            SharedPreferences.Editor edit =
                    p.edit().putString(ACCOUNT, account).remove(LAST_SEEN).remove(LAST_REPORT);
            for (GeminiQuota window : GeminiQuota.values()) {
                edit.remove(key("low", window)).remove(key("consumption", window));
            }
            edit.apply();
        }
        if (reading == null) {
            cancel(manager);
            return;
        }
        if (!p.getBoolean("flash", false)) manager.cancel(LIVE);
        long now = System.currentTimeMillis();
        if (p.getBoolean("notify", false)
                && channel(c, manager, "quota", "额度面板", NotificationManager.IMPORTANCE_LOW)) {
            Notification.Builder b =
                    builder(c, "quota", reading, now, "剩余额度", false)
                            .setOngoing(true)
                            .setOnlyAlertOnce(true)
                            .addAction(
                                    new Notification.Action.Builder(
                                                    null,
                                                    UiStrings.t(c, "关闭卡片"),
                                                    Surfaces.action(c, "stop", 2))
                                            .build());
            manager.notify(PANEL, b.build());
        } else manager.cancel(PANEL);
        countdown(c, manager, reading, now);
    }

    private static void cancel(NotificationManager manager) {
        for (int id : new int[] {PANEL, RESULT, LIVE, WAIT, REPORT, 116, 117, 118, 119, 120})
            manager.cancel(id);
    }

    static void committed(Context c, boolean manual) {
        if (!GeminiRefresh.selected(c)) return;
        GeminiReading reading = GeminiStore.published(c);
        if (reading == null) return;
        SharedPreferences p = Store.p(c);
        if (p.getLong(LAST_SEEN, 0) >= reading.observedAt) return;
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        long now = System.currentTimeMillis();
        List<GeminiReading> rows = GeminiStore.observations(c, reading);
        GeminiReading previous = rows.size() > 1 ? rows.get(rows.size() - 2) : null;
        if (manual
                && channel(
                        c,
                        manager,
                        "query_results",
                        "查询结果",
                        NotificationManager.IMPORTANCE_DEFAULT))
            manager.notify(
                    RESULT,
                    builder(c, "query_results", reading, now, "查询成功", false)
                            .setAutoCancel(true)
                            .build());
        if (manual) live(c, reading);
        periodic(c, manager, reading, now);
        StringBuilder spent = new StringBuilder();
        SharedPreferences.Editor edit = p.edit().putLong(LAST_SEEN, reading.observedAt);
        for (GeminiQuota window : GeminiQuota.values()) {
            int id = window.ordinal();
            String low = key("low", window);
            long reset = window.reset(reading);
            double remaining = window.display(reading, now).remaining.orElse(Double.NaN);
            long latch = reset == 0 ? -1 : reset;
            if (p.getBoolean("low_enabled", false)
                    && AlertPolicy.shouldAlert(
                            remaining * 100,
                            p.getInt("low_threshold", 20),
                            p.getLong(low, 0) == latch)
                    && channel(
                            c,
                            manager,
                            "low_quota",
                            "低额度提醒",
                            NotificationManager.IMPORTANCE_DEFAULT)) {
                manager.notify(
                        116 + id,
                        builder(c, "low_quota", reading, now, "低额度提醒", true)
                                .setContentText(
                                        GeminiPresentation.remaining(c, window, reading, now))
                                .setAutoCancel(true)
                                .build());
                edit.putLong(low, latch);
            } else if (Double.isFinite(remaining)
                    && remaining * 100 > p.getInt("low_threshold", 20)) {
                edit.remove(low);
            }
            if (window.recovered(priorKnown(window, rows), reading)
                    && channel(
                            c,
                            manager,
                            "quota_recovery",
                            "额度恢复",
                            NotificationManager.IMPORTANCE_DEFAULT))
                manager.notify(
                        118 + id,
                        builder(c, "quota_recovery", reading, now, "额度已恢复", true)
                                .setContentText(
                                        GeminiPresentation.remaining(c, window, reading, now))
                                .setAutoCancel(true)
                                .build());
            if (p.getBoolean(MonitorRuntime.ALERTS, false)
                    && window.consumed(previous, reading).orElse(0) > 0) {
                long last =
                        Math.max(
                                p.getLong(key("consumption", window), 0),
                                reading.observedAt - window.seconds * 1000);
                double points = contiguousConsumption(window, rows, last);
                int mode = p.getInt(MonitorRuntime.MODE, 0);
                long elapsed = reading.observedAt - Math.max(last, firstInCycle(window, rows));
                if (points > 0
                        && (mode != 1 && points >= p.getInt(MonitorRuntime.THRESHOLD, 5)
                                || mode != 0
                                        && elapsed >= p.getInt(MonitorRuntime.TIME, 5) * 60_000L)
                        && channel(
                                c,
                                manager,
                                ConsumptionAlerts.CHANNEL,
                                "消耗播报",
                                NotificationManager.IMPORTANCE_DEFAULT)) {
                    if (spent.length() > 0) spent.append(" · ");
                    spent.append(GeminiPresentation.title(c, window))
                            .append(' ')
                            .append(GeminiPresentation.points(c, points));
                    edit.putLong(key("consumption", window), reading.observedAt);
                }
            }
        }
        if (spent.length() > 0)
            manager.notify(
                    120,
                    builder(c, ConsumptionAlerts.CHANNEL, reading, now, "消耗播报", true)
                            .setContentText(spent)
                            .setStyle(new Notification.BigTextStyle().bigText(spent))
                            .setAutoCancel(true)
                            .build());
        edit.apply();
    }

    private static long firstInCycle(GeminiQuota window, List<GeminiReading> rows) {
        int index = rows.size() - 1;
        while (index > 0 && window.consumed(rows.get(index - 1), rows.get(index)).isPresent())
            index--;
        return rows.get(index).observedAt;
    }

    private static double contiguousConsumption(
            GeminiQuota window, List<GeminiReading> rows, long after) {
        double result = 0;
        for (int i = rows.size() - 1; i > 0 && rows.get(i - 1).observedAt >= after; i--) {
            double points = window.consumed(rows.get(i - 1), rows.get(i)).orElse(Double.NaN);
            if (Double.isNaN(points)) break;
            result += points;
        }
        return result;
    }

    private static String key(String prefix, GeminiQuota window) {
        return "gemini_" + prefix + "_" + window.ordinal();
    }

    private static void periodic(
            Context c, NotificationManager manager, GeminiReading reading, long now) {
        SharedPreferences p = Store.p(c);
        if (!GeminiRefresh.enabled(c) || !p.getBoolean(MonitorRuntime.PERIODIC, false)) return;
        long last = p.getLong(LAST_REPORT, 0);
        if (last == 0) {
            p.edit().putLong(LAST_REPORT, now).apply();
            return;
        }
        if (now - last < MonitorRuntime.periodicMinutes(c) * 60_000L
                || !channel(
                        c,
                        manager,
                        ConsumptionAlerts.PERIODIC_CHANNEL,
                        "定期额度播报",
                        NotificationManager.IMPORTANCE_DEFAULT)) return;
        manager.notify(
                REPORT,
                builder(c, ConsumptionAlerts.PERIODIC_CHANNEL, reading, now, "定期额度播报", true)
                        .setAutoCancel(true)
                        .build());
        p.edit().putLong(LAST_REPORT, now).apply();
    }

    private static void countdown(
            Context c, NotificationManager manager, GeminiReading reading, long now) {
        GeminiQuota waiting = null;
        long reset = Long.MAX_VALUE;
        if (GeminiRefresh.enabled(c) || Store.p(c).getBoolean("low_enabled", false)) {
            for (GeminiQuota window : GeminiQuota.values()) {
                Double used = window.used(reading);
                long time = window.reset(reading);
                if (used != null && used == 100 && time > now && time < reset) {
                    waiting = window;
                    reset = time;
                }
            }
        }
        if (waiting == null
                || !channel(
                        c,
                        manager,
                        QuotaRecovery.CHANNEL,
                        "额度重置倒计时",
                        NotificationManager.IMPORTANCE_LOW)) {
            manager.cancel(WAIT);
            return;
        }
        manager.notify(
                WAIT,
                builder(c, QuotaRecovery.CHANNEL, reading, now, "额度重置倒计时", false)
                        .setContentText(GeminiPresentation.title(c, waiting))
                        .setStyle(
                                new Notification.BigTextStyle()
                                        .bigText(
                                                GeminiPresentation.reset(c, waiting, reading, now)))
                        .setWhen(reset)
                        .setShowWhen(true)
                        .setUsesChronometer(true)
                        .setChronometerCountDown(true)
                        .setTimeoutAfter(reset - now)
                        .setOnlyAlertOnce(true)
                        .build());
    }

    private static GeminiReading priorKnown(GeminiQuota window, List<GeminiReading> rows) {
        for (int i = rows.size() - 2; i >= 0; i--)
            if (window.used(rows.get(i)) != null) return rows.get(i);
        return null;
    }

    static void live(Context c, GeminiReading reading) {
        if (!GeminiRefresh.selected(c)
                || reading == null
                || !Store.p(c).getBoolean("flash", false)
                || !Surfaces.permission(c)) return;
        DeviceProfile device = DeviceCapabilities.current();
        if (device.system == DeviceProfile.SystemFamily.HYPER_OS) {
            hyperOs(c, reading);
            return;
        }
        if (Build.VERSION.SDK_INT < 36 || !device.fluidCloudSupported()) return;
        LiveCapsule.channel(c);
        if (!Surfaces.canPost(c, LiveCapsule.CHANNEL)) return;
        long now = System.currentTimeMillis();
        Notification.Builder b =
                builder(c, LiveCapsule.CHANNEL, reading, now, "剩余额度", false)
                        .setSmallIcon(R.drawable.ic_live_quota)
                        .setLargeIcon((android.graphics.drawable.Icon) null)
                        .setCategory(Notification.CATEGORY_STATUS)
                        .setOngoing(true)
                        .setOnlyAlertOnce(true)
                        .setTimeoutAfter(8000)
                        .setShortCriticalText("Gemini");
        android.os.Bundle extras = new android.os.Bundle();
        extras.putBoolean("android.requestPromotedOngoing", true);
        b.addExtras(extras);
        GeminiQuota[] slots = windows(c, "live");
        if (slots.length == 1) {
            com.shwan.quotaglass.core.QuotaSnapshot.Period shown = slots[0].display(reading, now);
            if (QuotaText.known(shown)) {
                int remaining = (int) Math.round(QuotaText.percent(shown));
                b.setShortCriticalText(QuotaText.value(shown))
                        .setProgress(100, remaining, false)
                        .setStyle(
                                new Notification.ProgressStyle()
                                        .setStyledByProgress(true)
                                        .setProgress(remaining)
                                        .addProgressSegment(
                                                new Notification.ProgressStyle.Segment(100)
                                                        .setColor(new ThemeColors(c).accent)));
            }
        }
        c.getSystemService(NotificationManager.class).notify(LIVE, b.build());
    }

    private static void hyperOs(Context c, GeminiReading reading) {
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        HyperOsCapabilities.State capability = HyperOsCapabilities.current(c);
        boolean standard = Build.VERSION.SDK_INT >= 36 && manager.canPostPromotedNotifications();
        if ((!capability.focus() && !standard)
                || !channel(
                        c,
                        manager,
                        HyperOsAdapter.CHANNEL,
                        "超级岛",
                        NotificationManager.IMPORTANCE_HIGH)) return;
        long now = System.currentTimeMillis();
        Notification.Builder b =
                builder(c, HyperOsAdapter.CHANNEL, reading, now, "剩余额度", false)
                        .setSmallIcon(R.drawable.ic_live_quota)
                        .setTimeoutAfter(8000)
                        .setOnlyAlertOnce(true);
        android.os.Bundle extras = new android.os.Bundle();
        if (capability.focus()) {
            GeminiQuota[] slots = windows(c, "live");
            GeminiQuota first = slots[0];
            com.shwan.quotaglass.core.QuotaSnapshot.Period current = first.display(reading, now);
            String payload =
                    HyperOsPayload.build(
                            capability.protocol,
                            capability.protocol == 3 && !Boolean.FALSE.equals(capability.island),
                            "Gemini · " + GeminiPresentation.remaining(c, first, reading, now),
                            UiStrings.t(c, "剩余额度"),
                            "Gemini",
                            QuotaText.known(current)
                                    ? (int) Math.round(QuotaText.percent(current))
                                    : -1,
                            GeminiPresentation.reset(c, first, reading, now),
                            slots.length == 2
                                    ? GeminiPresentation.remaining(c, slots[1], reading, now)
                                    : "",
                            true,
                            new ThemeColors(c).accent);
            if (payload == null) return;
            android.os.Bundle pictures = new android.os.Bundle();
            pictures.putParcelable(
                    HyperOsPayload.PICTURE,
                    android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_live_quota));
            extras.putBundle("miui.focus.pics", pictures);
            extras.putString("miui.focus.param", payload);
        } else {
            extras.putBoolean("android.requestPromotedOngoing", true);
            b.setOngoing(true).setShortCriticalText("Gemini");
        }
        b.addExtras(extras);
        Notification notification = b.build();
        manager.notify(LIVE, notification);
        HyperOsAdapter.publication(c, notification, "SUBMITTED");
    }

    private static boolean channel(
            Context c, NotificationManager manager, String id, String label, int importance) {
        if (!Surfaces.permission(c)) return false;
        if (manager.getNotificationChannel(id) == null)
            manager.createNotificationChannel(
                    new NotificationChannel(id, UiStrings.t(c, label), importance));
        return Surfaces.canPost(c, id);
    }

    static GeminiQuota[] windows(Context c, String surface) {
        int mode = Store.p(c).getInt("gemini_" + surface + "_mode", 2);
        if (mode == 0) return new GeminiQuota[] {GeminiQuota.FIVE};
        if (mode == 1) return new GeminiQuota[] {GeminiQuota.WEEK};
        return GeminiQuota.values();
    }

    static String preview(Context c, String surface) {
        return body(c, GeminiStore.published(c), System.currentTimeMillis(), surface);
    }

    private static String body(Context c, GeminiReading reading, long now, String surface) {
        StringBuilder body = new StringBuilder();
        for (GeminiQuota window : windows(c, surface)) {
            if (body.length() > 0) body.append(" · ");
            body.append(GeminiPresentation.remaining(c, window, reading, now));
        }
        return body.toString();
    }

    private static Notification.Builder builder(
            Context c,
            String channel,
            GeminiReading reading,
            long now,
            String label,
            boolean records) {
        String body =
                body(
                        c,
                        reading,
                        now,
                        (LiveCapsule.CHANNEL.equals(channel)
                                        || HyperOsAdapter.CHANNEL.equals(channel))
                                ? "live"
                                : "notification");
        return Surfaces.builder(c, channel)
                .setContentIntent(target(c, records))
                .setContentTitle("Gemini · " + UiStrings.t(c, label))
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setShowWhen(false);
    }

    private GeminiSurfaces() {}
}
