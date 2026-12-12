package com.shwan.quotaglass;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import com.shwan.quotaglass.core.QuotaSnapshot;

import java.util.HashSet;
import java.util.Set;

public final class Surfaces {

    static final int ID = 81, RESULT = 82, LIVE = 83;

    static PendingIntent action(Context c, String a, int id) {
        return PendingIntent.getBroadcast(
                c,
                id,
                new Intent(c, Actions.class).setAction(a),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static boolean permission(Context c) {
        try {
            NotificationManager manager = c.getSystemService(NotificationManager.class);
            return manager != null
                    && (Build.VERSION.SDK_INT < 33
                            || c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == 0)
                    && manager.areNotificationsEnabled();
        } catch (RuntimeException unavailable) {
            Log.w("QuotaGlass", "Notification access unavailable", unavailable);
            return false;
        }
    }

    /** Channel eligibility is independent of runtime permission and promotion eligibility. */
    static boolean canPost(Context c, String channel) {
        if (!permission(c)) return false;
        try {
            NotificationChannel value =
                    c.getSystemService(NotificationManager.class).getNotificationChannel(channel);
            return value == null || value.getImportance() != NotificationManager.IMPORTANCE_NONE;
        } catch (RuntimeException unavailable) {
            Log.w("QuotaGlass", "Notification channel unavailable", unavailable);
            return false;
        }
    }

    /** A failed optional surface must not alter a committed query or block other recipients. */
    static boolean attempt(String surface, Runnable publication) {
        try {
            publication.run();
            return true;
        } catch (RuntimeException failure) {
            Log.w("QuotaGlass", "Publication failed: " + surface, failure);
            return false;
        }
    }

    static Notification.Builder builder(Context c, String channel) {
        return new Notification.Builder(c, channel)
                .setSmallIcon(R.drawable.ic_status)
                .setLargeIcon(Icon.createWithResource(c, R.mipmap.ic_launcher_art))
                .setColor(new ThemeColors(c).accent)
                .setShowWhen(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(
                        PendingIntent.getActivity(
                                c,
                                0,
                                new Intent(c, MainActivity.class),
                                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
    }

    static Notification.Builder quotaContent(
            Context c, Notification.Builder b, String surface, String status, boolean success) {
        int[] s = Store.selection(c, surface);
        boolean anyKnown = false;
        for (int selected : s) if (QuotaText.known(Store.period(c, selected))) anyKnown = true;
        String first = NotificationContent.line(c, s[0]);
        String second =
                s.length == 2 ? NotificationContent.line(c, s[1]) : Store.freshness(c, s[0]);
        b.setShowWhen(false)
                .setContentTitle(UiStrings.t(c, success ? first : status))
                .setContentText(
                        UiStrings.t(
                                c,
                                success
                                        ? second
                                        : first
                                                + (s.length == 2
                                                        ? " · "
                                                                + Store.shortTitle(c, s[1])
                                                                + " "
                                                                + Store.value(c, s[1])
                                                        : "")));
        b.setStyle(
                new Notification.BigTextStyle()
                        .setBigContentTitle(
                                UiStrings.t(
                                        c,
                                        success
                                                ? "剩余额度"
                                                : status + (anyKnown ? " · 上次记录" : " · 暂无额度")))
                        .bigText(UiStrings.t(c, NotificationContent.expanded(c, surface))));
        return b;
    }

    private static long publishedGeneration = -1;

    private static final Set<Integer> pendingCleanup = new HashSet<>();

    static void published(Context c, int id) {
        synchronized (Vault.class) {
            if (QueryState.generation(c) == publishedGeneration) pendingCleanup.remove(id);
        }
    }

    static void prepareAccount(Context c) {
        synchronized (Vault.class) {
            attempt("account notification cleanup", () -> clearPreviousAccount(c));
        }
    }

    static boolean awaitingCleanup(Context c, int id) {
        synchronized (Vault.class) {
            return pendingCleanup.contains(id);
        }
    }

    public static void refresh(Context c) {
        Store.frame(
                c,
                () -> {
                    prepareAccount(c);
                    attempt(
                            "live refresh",
                            () -> {
                                if (GeminiRefresh.selected(c))
                                    c.getSystemService(NotificationManager.class).cancel(LIVE);
                                else SystemSurfaces.refresh(c);
                            });
                    attempt("Gemini panel", () -> GeminiSurfaces.refresh(c));
                    attempt("Gemini schedule", () -> GeminiRefresh.plan(c));
                    attempt("xiaomi widget snapshot", () -> MiQuotaWidget.publish(c));
                    attempt(
                            "widget refresh",
                            () -> {
                                AppWidgetManager m = AppWidgetManager.getInstance(c);
                                new QuotaWidget()
                                        .onUpdate(
                                                c,
                                                m,
                                                m.getAppWidgetIds(
                                                        new ComponentName(c, QuotaWidget.class)));
                            });
                    attempt("quota notification", () -> refreshFrame(c));
                });
    }

    private static void clearPreviousAccount(Context c) {
        long epoch = QueryState.generation(c);
        if (epoch != publishedGeneration) {
            pendingCleanup.clear();
            for (int id : new int[] {RESULT, LIVE, 84, 85, 86, 91, 92}) pendingCleanup.add(id);
            publishedGeneration = epoch;
        }
        if (pendingCleanup.isEmpty()) return;
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        for (int id : new HashSet<>(pendingCleanup))
            if (attempt("account notification " + id, () -> manager.cancel(id)))
                pendingCleanup.remove(id);
    }

    private static void refreshFrame(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (GeminiRefresh.selected(c) || !Store.p(c).getBoolean("notify", false)) {
            nm.cancel(ID);
            return;
        }
        if (!permission(c)) return;
        nm.createNotificationChannel(
                new NotificationChannel(
                        "quota", UiStrings.t(c, "额度面板"), NotificationManager.IMPORTANCE_LOW));
        if (!canPost(c, "quota")) return;
        Notification.Builder b =
                quotaContent(c, builder(c, "quota"), "notification", null, true)
                        .setOngoing(true)
                        .setOnlyAlertOnce(true)
                        .addAction(
                                new Notification.Action.Builder(
                                                null, UiStrings.t(c, "关闭卡片"), action(c, "stop", 2))
                                        .build());
        try {
            nm.notify(ID, b.build());
            published(c, ID);
        } catch (SecurityException ignored) {
            Diagnostics.failure("Surfaces-fallback", ignored);
        }
    }

    public static void result(Context c, String status) {
        Store.frame(c, () -> publishResult(c, status, false));
    }

    public static void queryResult(Context c, QuotaSnapshot.Error error) {
        Store.frame(
                c,
                () ->
                        publishResult(
                                c,
                                FailureAdvice.message(error),
                                error == QuotaSnapshot.Error.NONE));
    }

    private static void publishResult(Context c, String status, boolean success) {
        if (GeminiRefresh.selected(c)) return;
        prepareAccount(c);
        attempt("query result notification", () -> resultFrame(c, status, success));
        attempt(
                "query result live alert",
                () -> {
                    if (Store.p(c).getBoolean("flash", false)
                            && SystemSurfaces.available()
                            && !SystemSurfaces.usesResultNotification())
                        SystemSurfaces.show(c, success ? null : status);
                    else c.getSystemService(NotificationManager.class).cancel(LIVE);
                });
    }

    private static void resultFrame(Context c, String status, boolean success) {
        if (!permission(c)) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(
                new NotificationChannel(
                        "query_results",
                        UiStrings.t(c, "查询结果"),
                        NotificationManager.IMPORTANCE_DEFAULT));
        if (!canPost(c, "query_results")) return;
        Notification.Builder result =
                quotaContent(
                                c,
                                builder(c, "query_results"),
                                Store.p(c).getBoolean("flash", false)
                                                && SystemSurfaces.usesResultNotification()
                                        ? "live"
                                        : "notification",
                                status,
                                success)
                        .setAutoCancel(true);
        if (Store.p(c).getBoolean("flash", false)) SystemSurfaces.decorateResult(c, result);
        try {
            Notification notification = result.build();
            try {
                if (HyperOsShizuku.submit(c, RESULT, notification, QuotaRevision.capture(c)))
                    return;
                nm.notify(RESULT, notification);
                published(c, RESULT);
                HyperOsAdapter.publication(c, notification, "SUBMITTED");
            } catch (RuntimeException failure) {
                HyperOsAdapter.publication(
                        c, notification, "FAILED / " + failure.getClass().getSimpleName());
                throw failure;
            }
        } catch (SecurityException ignored) {
            Diagnostics.failure("Surfaces-fallback", ignored);
        }
    }

    public static String liveStatus(Context c) {
        try {
            return SystemSurfaces.status(c);
        } catch (RuntimeException unavailable) {
            Log.w("QuotaGlass", "Live notification diagnostic unavailable", unavailable);
            return UiStrings.english(c)
                    ? "Notification status is temporarily unavailable. Try again later."
                    : "暂时无法读取通知状态，请稍后重试。";
        }
    }

    static String colorOsStatus(Context c) {
        if (Build.VERSION.SDK_INT < 36) return "Android API < 36：普通结果通知";
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        boolean active = false, characteristics = false;
        for (StatusBarNotification n : nm.getActiveNotifications())
            if (n.getId() == (GeminiRefresh.selected(c) ? GeminiSurfaces.LIVE : LIVE)) {
                active = (n.getNotification().flags & Notification.FLAG_PROMOTED_ONGOING) != 0;
                characteristics = n.getNotification().hasPromotableCharacteristics();
            }
        return "提升通知权限："
                + (nm.canPostPromotedNotifications() ? "允许" : "未允许")
                + "\n当前通知格式："
                + (characteristics ? "符合提升条件" : "未发布 / 不符合")
                + "\n系统提升标记："
                + (active ? "已提升，实际效果请看手机" : "未提升")
                + "\n"
                + "流体云使用 API36 标准通知映射（FluidCapsule 路径），不是 OPPO"
                + " 泛在卡片模板。圆环与双独立进度条不可用；图标位置、材质和最终提升由系统决定。";
    }
}
