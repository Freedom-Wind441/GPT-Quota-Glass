package com.shwan.quotaglass;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;

/**
 * Standard API36 notification mapping, based on FluidCapsule's MIT recipe. Upstream @
 * 528ac3c185a15512743af893ab0b76c028a6251f; see THIRD_PARTY_NOTICES. No OPPO Seedling template SDK,
 * custom RemoteViews, overlays or new service.
 */
public final class LiveCapsule {

    static final String CHANNEL = "live_quota_v1",
            UNTIL = "quota.live.until_elapsed",
            QUERYING = "quota.live.querying",
            NOTICE = "quota.live.notice",
            CONTENT_KEY = "quota.live.content_key";

    public static void channel(Context c) {
        NotificationChannel ch =
                new NotificationChannel(
                        CHANNEL,
                        UiStrings.t(c, "流体云额度监看（静音）"),
                        NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription(UiStrings.t(c, "单次查询结果，8 秒后撤下；系统决定是否进入流体云"));
        ch.setSound(null, null);
        ch.enableVibration(false);
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    static PendingIntent target(Context c, LiveContent data) {
        Intent i =
                data.loginNeeded()
                        ? new Intent(c, LoginActivity.class)
                        : new Intent(c, MainActivity.class)
                                .setAction("com.shwan.quotaglass.LIVE_QUOTA")
                                .putExtra("live_scope", data.scopes[0]);
        return PendingIntent.getActivity(
                c,
                data.loginNeeded() ? 84 : 83,
                InternalNavigation.authorize(c, i),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static Notification build(Context c, long until, boolean querying) {
        return build(c, until, querying, null);
    }

    static Notification build(Context c, long until, boolean querying, String notice) {
        LiveContent data = new LiveContent(c, querying);
        Notification.Builder b =
                new Notification.Builder(c, CHANNEL)
                        .setSmallIcon(R.drawable.ic_live_quota)
                        .setLargeIcon((Icon) null)
                        .setColor(data.seed)
                        .setShowWhen(false)
                        .setVisibility(Notification.VISIBILITY_PRIVATE)
                        .setCategory(Notification.CATEGORY_STATUS)
                        .setContentIntent(target(c, data))
                        .setOngoing(true)
                        .setOnlyAlertOnce(true)
                        .setContentTitle(data.compact())
                        .setContentText(data.status())
                        .setShortCriticalText(data.chip())
                        .setStyle(
                                new Notification.BigTextStyle()
                                        .setBigContentTitle(data.compact())
                                        .bigText(data.expanded()));
        Bundle extras = new Bundle();
        extras.putBoolean("android.requestPromotedOngoing", true);
        extras.putLong(UNTIL, until);
        extras.putBoolean(QUERYING, querying);
        extras.putString(NOTICE, notice);
        extras.putString(
                CONTENT_KEY,
                data.compact()
                        + "\n"
                        + data.expanded()
                        + "\n"
                        + data.chip()
                        + "\n"
                        + data.style
                        + ":"
                        + data.seed
                        + ":"
                        + notice);
        b.addExtras(extras);
        if (data.scopes.length == 1 && data.known(data.scopes[0])) {
            int scope = data.scopes[0], remaining = data.percent(scope);
            b.setContentText(data.status() + " · " + data.detail(scope));
            // false previously painted every segment as filled, regardless of remaining quota.
            b.setProgress(100, remaining, false)
                    .setStyle(
                            new Notification.ProgressStyle()
                                    .setStyledByProgress(true)
                                    .setProgress(remaining)
                                    .addProgressSegment(
                                            new Notification.ProgressStyle.Segment(100)
                                                    .setColor(data.seed)));
        }
        if (!querying && notice != null && !notice.isEmpty()) {
            b.setShortCriticalText(UiStrings.english(c) ? "Failed" : "未更新")
                    .setContentText(UiStrings.t(c, notice) + " · " + data.detail(data.scopes[0]));
            if (data.scopes.length == 2 || !data.known(data.scopes[0]))
                b.setStyle(
                        new Notification.BigTextStyle()
                                .setBigContentTitle(data.compact())
                                .bigText(UiStrings.t(c, notice) + "\n" + data.expanded()));
        }
        b.setTimeoutAfter(Math.max(1, until - SystemClock.elapsedRealtime()));
        return b.build();
    }

    static boolean available(Context c) {
        return DeviceCapabilities.current().fluidCloudSupported() && Surfaces.permission(c);
    }

    public static void show(Context c) {
        show(c, null);
    }

    public static void show(Context c, String notice) {
        Store.frame(c, () -> showFrame(c, notice));
    }

    private static void showFrame(Context c, String notice) {
        if (!available(c) || !Store.p(c).getBoolean("flash", false)) return;
        Surfaces.prepareAccount(c);
        try {
            channel(c);
            if (!Surfaces.canPost(c, CHANNEL)) return;
            c.getSystemService(NotificationManager.class)
                    .notify(
                            Surfaces.LIVE,
                            build(c, SystemClock.elapsedRealtime() + 8000, false, notice));
            Surfaces.published(c, Surfaces.LIVE);
        } catch (RuntimeException ignored) {
            Diagnostics.failure("LiveCapsule-fallback", ignored);
        }
    }

    public static void refresh(Context c) {
        update(c, false, false);
    }

    public static void querying(Context c) {
        update(c, true, true);
    }

    private static void update(Context c, boolean querying, boolean replaceState) {
        if (!DeviceCapabilities.current().fluidCloudSupported()) {
            c.getSystemService(NotificationManager.class).cancel(Surfaces.LIVE);
            return;
        }
        Surfaces.prepareAccount(c);
        if (Surfaces.awaitingCleanup(c, Surfaces.LIVE)) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (!Store.p(c).getBoolean("flash", false)) {
            nm.cancel(Surfaces.LIVE);
            return;
        }
        if (!Surfaces.canPost(c, CHANNEL)) return;
        try {
            for (StatusBarNotification active : nm.getActiveNotifications())
                if (active.getId() == Surfaces.LIVE) {
                    Notification old = active.getNotification();
                    long until = old.extras.getLong(UNTIL, 0);
                    if (until <= SystemClock.elapsedRealtime()) {
                        nm.cancel(Surfaces.LIVE);
                        return;
                    }
                    Notification next =
                            build(
                                    c,
                                    until,
                                    replaceState
                                            ? querying
                                            : old.extras.getBoolean(QUERYING, false),
                                    replaceState ? null : old.extras.getString(NOTICE));
                    if (!next.extras
                            .getString(CONTENT_KEY)
                            .equals(old.extras.getString(CONTENT_KEY))) {
                        nm.notify(Surfaces.LIVE, next);
                        Surfaces.published(c, Surfaces.LIVE);
                    }
                    return;
                }
        } catch (RuntimeException ignored) {
            Diagnostics.failure("LiveCapsule-fallback", ignored);
        }
    }

    /** Completion updates an existing instance even when the caller requested no new alert. */
    static void completed(Context c) {
        update(c, false, true);
    }
}
