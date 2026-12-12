package com.shwan.quotaglass;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.HashMap;
import java.util.Map;

/** Xiaomi output only. Standard result fields remain the fallback in the same notification. */
final class HyperOsAdapter implements SystemSurfaceAdapter {

    static final String CHANNEL = "hyperos_quota_v1", OWNER = "quota.hyperos.owner";
    static final String VERSION = "quota.hyperos.version", UNTIL = "quota.hyperos.until";

    private static final Map<Integer, Runnable> expiry = new HashMap<>();

    private static final Handler handler = new Handler(Looper.getMainLooper());

    private static boolean standard(Context c) {
        if (Build.VERSION.SDK_INT < 36) return false;
        try {
            return c.getSystemService(NotificationManager.class).canPostPromotedNotifications();
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    public String id() {
        return "hyperos.super_island";
    }

    public String title() {
        return "超级岛";
    }

    public boolean supports(DeviceProfile d) {
        return d.system == DeviceProfile.SystemFamily.HYPER_OS;
    }

    public String explanation() {
        return "优先请求标准实时通知，兼容小米焦点通知；实际呈现由系统决定。";
    }

    public void settings(FeatureUi ui) {
        ui.displaySettings(7);
    }

    public void onboarding(FeatureUi ui) {
        SystemSurfaceAdapter.super.onboarding(ui);
        ui.note(
                ui.localized(
                        "小米兼容方式需要先启动 Shizuku，开启超级岛时按提示授权。",
                        "Start Shizuku first, then authorize when enabling Super Island."));
    }

    public boolean usesResultNotification() {
        return true;
    }

    public void decorateResult(Context c, QuotaRevision r, Notification.Builder builder) {
        r.runIfCurrent(() -> decorate(c, r, builder, Surfaces.RESULT, null));
    }

    private void decorate(
            Context c, QuotaRevision r, Notification.Builder builder, int id, String notice) {
        Context app = c.getApplicationContext();
        boolean persistent =
                id == Surfaces.RESULT
                        && (HyperOsCapabilities.current(app).focus()
                                || HyperOsShizuku.authorized());
        long duration = persistent ? 43200000L : 8000L;
        long until = SystemClock.elapsedRealtime() + duration;
        Bundle marker = new Bundle();
        marker.putLong(OWNER, r.generation);
        marker.putLong(VERSION, r.version);
        marker.putLong(UNTIL, until);
        builder.addExtras(marker);
        apply(app, r, builder, notice, persistent);
        // Keep only the latest pending request per notification slot; never capture an Activity.
        HyperOsCapabilities.whenReady(app, id, () -> r.runIfCurrent(() -> refresh(app, r)));
        Runnable previous = expiry.remove(id);
        if (previous != null) handler.removeCallbacks(previous);
        Runnable finish =
                () ->
                        r.runIfCurrent(
                                () -> {
                                    expiry.remove(id);
                                    NotificationManager nm =
                                            app.getSystemService(NotificationManager.class);
                                    for (StatusBarNotification n : nm.getActiveNotifications()) {
                                        Notification old = n.getNotification();
                                        if (n.getId() != id
                                                || !owned(old, r)
                                                || old.extras.getLong(UNTIL, 0) != until) continue;
                                        if (id == Surfaces.LIVE) nm.cancel(id);
                                        else {
                                            nm.notify(id, plain(app, old));
                                            Surfaces.published(app, id);
                                        }
                                        ended(app, "DISPLAY_ENDED");
                                    }
                                });
        expiry.put(id, finish);
        // A timeout is the process-death safety net. Demote a little earlier to retain the result.
        handler.postDelayed(finish, duration - 100);
    }

    private static boolean owned(Notification n, QuotaRevision r) {
        return n.extras.containsKey(OWNER)
                && n.extras.getLong(OWNER, -1) == r.generation
                && n.extras.getLong(VERSION, -1) == r.version;
    }

    static Notification plain(Context c, Notification old) {
        Notification n =
                Notification.Builder.recoverBuilder(c, old)
                        .setOngoing(false)
                        .setOnlyAlertOnce(true)
                        .setAutoCancel(true)
                        .setTimeoutAfter(0)
                        .build();
        n.extras.remove("miui.focus.param");
        n.extras.remove("miui.focus.pics");
        n.extras.remove("android.requestPromotedOngoing");
        n.extras.remove(OWNER);
        n.extras.remove(VERSION);
        n.extras.remove(UNTIL);
        return n;
    }

    private void apply(
            Context c,
            QuotaRevision r,
            Notification.Builder builder,
            String notice,
            boolean persistent) {
        LiveContent data = new LiveContent(c, false);
        HyperOsCapabilities.State capability = HyperOsCapabilities.current(c);
        boolean privileged =
                HyperOsShizuku.authorized()
                        && (capability.protocol == 3 || capability.protocol == 2);
        if (!capability.focus() && !privileged && standard(c)) {
            Bundle request = new Bundle();
            request.putBoolean("android.requestPromotedOngoing", true);
            builder.addExtras(request)
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setShowWhen(false)
                    .setShortCriticalText(data.chip())
                    .setTimeoutAfter(8000)
                    .setOnlyAlertOnce(true);
            if (data.scopes.length == 1 && data.known(data.scopes[0])) {
                int remaining = data.percent(data.scopes[0]);
                builder.setStyle(
                        new Notification.ProgressStyle()
                                .setStyledByProgress(true)
                                .setProgress(remaining)
                                .addProgressSegment(
                                        new Notification.ProgressStyle.Segment(100)
                                                .setColor(data.seed)));
            }
            return;
        }
        if (!capability.focus() && !privileged) return;
        String content = notice == null ? data.status() : UiStrings.t(c, notice);
        int first = data.scopes[0];
        String second =
                data.scopes.length > 1
                        ? data.row(data.scopes[1]) + " · " + data.reset(data.scopes[1])
                        : "";
        String json =
                HyperOsPayload.build(
                        capability.protocol,
                        capability.protocol == 3 && !Boolean.FALSE.equals(capability.island),
                        data.row(first),
                        content,
                        data.chip(),
                        data.known(first) ? data.percent(first) : -1,
                        data.reset(first),
                        second,
                        !persistent,
                        data.seed);
        if (json == null) return;
        Bundle extras = new Bundle(), pictures = new Bundle();
        pictures.putParcelable(
                HyperOsPayload.PICTURE, Icon.createWithResource(c, R.drawable.ic_live_quota));
        extras.putBundle("miui.focus.pics", pictures);
        extras.putString("miui.focus.param", json);
        builder.addExtras(extras)
                .setOngoing(persistent)
                .setAutoCancel(!persistent)
                .setTimeoutAfter(persistent ? 43200000L : 8000L)
                .setOnlyAlertOnce(true);
    }

    public void show(Context c, QuotaRevision r, String notice) {
        r.runIfCurrent(
                () -> {
                    if (!Store.p(c).getBoolean("flash", false)) {
                        ended(c, "APP_SWITCH_OFF");
                        end(c, r);
                        return;
                    }
                    Surfaces.prepareAccount(c);
                    NotificationManager nm = c.getSystemService(NotificationManager.class);
                    NotificationChannel channel =
                            new NotificationChannel(
                                    CHANNEL,
                                    UiStrings.english(c) ? "Super Island preview" : "超级岛预览",
                                    NotificationManager.IMPORTANCE_DEFAULT);
                    channel.setSound(null, null);
                    channel.enableVibration(false);
                    nm.createNotificationChannel(channel);
                    if (!Surfaces.canPost(c, CHANNEL)) {
                        ended(c, "NOTIFICATION_BLOCKED");
                        end(c, r);
                        return;
                    }
                    Notification.Builder builder =
                            Surfaces.quotaContent(
                                            c,
                                            Surfaces.builder(c, CHANNEL),
                                            "live",
                                            notice,
                                            notice == null)
                                    .setOnlyAlertOnce(true)
                                    .setAutoCancel(true)
                                    .setTimeoutAfter(8000);
                    decorate(c, r, builder, Surfaces.LIVE, notice);
                    post(c, Surfaces.LIVE, builder.build());
                });
    }

    public void refresh(Context c, QuotaRevision r) {
        HyperOsShizuku.init(c);
        r.runIfCurrent(
                () -> {
                    if (!Store.p(c).getBoolean("flash", false) || !Surfaces.permission(c)) {
                        end(c, r);
                        return;
                    }
                    NotificationManager nm = c.getSystemService(NotificationManager.class);
                    for (StatusBarNotification n : nm.getActiveNotifications()) {
                        int id = n.getId();
                        Notification old = n.getNotification();
                        if ((id != Surfaces.RESULT && id != Surfaces.LIVE) || !owned(old, r))
                            continue;
                        long left = old.extras.getLong(UNTIL, 0) - SystemClock.elapsedRealtime();
                        if (left <= 0) continue;
                        // Remove a previous path before independently re-evaluating current
                        // permission.
                        old = plain(c, old);
                        Notification.Builder builder = Notification.Builder.recoverBuilder(c, old);
                        Bundle marker = new Bundle();
                        marker.putLong(OWNER, r.generation);
                        marker.putLong(VERSION, r.version);
                        marker.putLong(UNTIL, SystemClock.elapsedRealtime() + left);
                        builder.addExtras(marker);
                        apply(c, r, builder, null, id == Surfaces.RESULT && left > 8000);
                        Notification next = builder.build();
                        if (next.extras.containsKey("miui.focus.param")
                                || next.extras.getBoolean("android.requestPromotedOngoing", false))
                            next =
                                    Notification.Builder.recoverBuilder(c, next)
                                            .setTimeoutAfter(left)
                                            .build();
                        post(c, id, next);
                    }
                });
    }

    // Query results use RESULT. Do not create a second live card or a separate query loop.
    public void querying(Context c, QuotaRevision r) {
        refresh(c, r);
    }

    public void completed(Context c, QuotaRevision r) {
        refresh(c, r);
    }

    public void end(Context c, QuotaRevision r) {
        r.runIfCurrent(
                () -> {
                    NotificationManager nm = c.getSystemService(NotificationManager.class);
                    nm.cancel(Surfaces.LIVE);
                    for (StatusBarNotification n : nm.getActiveNotifications())
                        if (n.getId() == Surfaces.RESULT
                                && n.getNotification().extras.containsKey(OWNER)) {
                            nm.notify(Surfaces.RESULT, plain(c, n.getNotification()));
                            Surfaces.published(c, Surfaces.RESULT);
                        }
                });
    }

    // Private bounded metadata only: no quota values, account IDs, tokens or exception messages.
    static void publication(Context c, Notification n, String outcome) {
        if (DeviceCapabilities.current().system != DeviceProfile.SystemFamily.HYPER_OS) return;
        String route =
                n.extras.containsKey("miui.focus.param")
                        ? "XIAOMI_FOCUS"
                        : n.extras.getBoolean("android.requestPromotedOngoing", false)
                                ? "STANDARD_LIVE"
                                : "ORDINARY";
        try {
            c.getSharedPreferences("hyperos_publication", 0)
                    .edit()
                    .putLong("generation", QueryState.generation(c))
                    .putLong("at", System.currentTimeMillis())
                    .putString("last", outcome + " / " + route)
                    .putString("end", "")
                    .apply();
        } catch (RuntimeException unavailable) {
            Log.w("QuotaGlass", "Publication evidence unavailable", unavailable);
        }
    }

    private static void ended(Context c, String reason) {
        try {
            c.getSharedPreferences("hyperos_publication", 0)
                    .edit()
                    .putString("end", reason)
                    .apply();
        } catch (RuntimeException unavailable) {
            Log.w("QuotaGlass", "Publication end evidence unavailable", unavailable);
        }
    }

    private static void post(Context c, int id, Notification n) {
        if (HyperOsShizuku.submit(c, id, n, QuotaRevision.capture(c))) return;
        try {
            c.getSystemService(NotificationManager.class).notify(id, n);
            Surfaces.published(c, id);
            publication(c, n, "SUBMITTED");
        } catch (RuntimeException failure) {
            publication(c, n, "FAILED / " + failure.getClass().getSimpleName());
            throw failure;
        }
    }

    public String status(Context c) {
        HyperOsCapabilities.State s = HyperOsCapabilities.current(c);
        boolean en = UiStrings.english(c);
        String permission =
                s.permission == null
                        ? "—"
                        : s.permission ? (en ? "Allowed" : "允许") : (en ? "Not allowed" : "未允许");
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        boolean active = false, submitted = false, promoted = false;
        for (StatusBarNotification n : nm.getActiveNotifications()) {
            if (n.getId() != Surfaces.RESULT && n.getId() != Surfaces.LIVE) continue;
            active = true;
            submitted |=
                    n.getNotification().extras.getBoolean("android.requestPromotedOngoing", false);
            if (Build.VERSION.SDK_INT >= 36)
                promoted |= (n.getNotification().flags & Notification.FLAG_PROMOTED_ONGOING) != 0;
        }
        SharedPreferences evidence = c.getSharedPreferences("hyperos_publication", 0);
        boolean same = evidence.getLong("generation", -1) == QueryState.generation(c);
        String last = same ? evidence.getString("last", "") : "";
        long at = same ? evidence.getLong("at", 0) : 0;
        String ended = same ? evidence.getString("end", "") : "";
        if (!en) {
            last =
                    last.replace("SUBMITTED_SHIZUKU", "已通过 Shizuku 提交")
                            .replace("SHIZUKU_FALLBACK", "Shizuku 失败，普通通知回退")
                            .replace("SUBMITTED", "已交给系统")
                            .replace("FAILED", "发布失败")
                            .replace("XIAOMI_FOCUS", "小米焦点通知")
                            .replace("STANDARD_LIVE", "标准实时通知")
                            .replace("ORDINARY", "普通通知");
            ended =
                    ended.replace("DISPLAY_ENDED", "短时展示已结束")
                            .replace("APP_SWITCH_OFF", "应用内开关关闭")
                            .replace("NOTIFICATION_BLOCKED", "通知权限或渠道不可用");
        }
        boolean privileged = HyperOsShizuku.authorized() && (s.protocol == 2 || s.protocol == 3);
        return HyperOsShizuku.status(c)
                + "\n"
                + (en ? "App Super Island switch: " : "应用内超级岛开关：")
                + (Store.p(c).getBoolean("flash", false) ? (en ? "On" : "开启") : (en ? "Off" : "关闭"))
                + (en ? "\nHyperOS protocol: " : "\nHyperOS 通知协议：")
                + s.protocol
                + (en ? "\nFocus permission: " : "\n焦点通知权限：")
                + permission
                + (en ? "\nEligible path: " : "\n可用路径：")
                + (privileged
                        ? (en ? "Xiaomi via Shizuku" : "小米通知（Shizuku）")
                        : s.focus()
                                ? (s.island()
                                        ? (en ? "Xiaomi island" : "小米超级岛")
                                        : (en ? "Xiaomi Focus" : "小米焦点通知"))
                                : standard(c)
                                        ? (en ? "Standard Live Update" : "标准实时通知")
                                        : (en ? "Ordinary notification" : "普通通知"))
                + (en ? "\nLast publication: " : "\n最近发布：")
                + (last.isEmpty() ? (en ? "No record" : "暂无记录") : last)
                + (at == 0 ? "" : " · " + Store.time(at))
                + (ended.isEmpty() ? "" : (en ? "\nEnd reason: " : "\n结束原因：") + ended)
                + (en ? "\nActive notification: " : "\n当前活动通知：")
                + (active ? (en ? "Yes" : "有") : (en ? "None" : "无"))
                + (!active
                        ? ""
                        : (en ? "\nLive request / system promoted: " : "\n实时请求／系统提升：")
                                + submitted
                                + " / "
                                + promoted)
                + (en ? "\nSubmission is not proof of island display." : "\n提交成功不等于实际上岛。");
    }
}
