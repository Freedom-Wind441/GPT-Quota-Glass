package com.shwan.quotaglass;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;

/** One display target; selection and preview update in place while this page is attached. */
final class SettingsSurfacePage extends LinearLayout
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    private final MainActivity activity;

    private final String key;

    private final RadioGroup choices;

    private final TextView preview;

    private final View permission;

    private final Runnable refresh = () -> bind();

    SettingsSurfacePage(MainActivity activity, int target) {
        super(activity);
        this.activity = activity;
        key = target == 5 ? "widget" : target == 6 ? "notification" : "live";
        setOrientation(VERTICAL);
        if (target < 5 || target > 7 || !AppFeatures.allowed(target)) {
            choices = null;
            preview = null;
            permission = null;
            setVisibility(GONE);
            return;
        }
        if (target != 5) {
            String flag = target == 6 ? "notify" : "flash";
            activity.toggle(
                    this,
                    target == 6 ? "通知栏" : SystemSurfaces.title(),
                    activity.prefs().getBoolean(flag, false),
                    (v, on) -> {
                        if (!active()) return;
                        activity.prefs().edit().putBoolean(flag, on).apply();
                        activity.publish();
                        if (on && !activity.notificationAllowed()) activity.permission();
                        if (on
                                && target == 7
                                && DeviceCapabilities.current().system
                                        == DeviceProfile.SystemFamily.HYPER_OS)
                            HyperOsShizuku.request(activity);
                    });
            activity.row(this, "通知权限", "需要授权", () -> activity.openSection(Routes.PERMISSIONS), "");
            permission = getChildAt(getChildCount() - 1);
        } else permission = null;
        heading("显示内容");
        activity.chooseInline(
                this,
                GeminiRefresh.selected(activity)
                        ? new String[] {"5H", UiStrings.t(activity, "本周"), "两项同时"}
                        : new String[] {
                            Store.shortTitle(activity, Store.scope(activity)),
                            Store.shortTitle(activity, Store.second(activity)),
                            "两项同时"
                        },
                selectedMode(),
                n -> {
                    if (!active() || n == selectedMode()) return;
                    String preference =
                            (GeminiRefresh.selected(activity) ? "gemini_" : "") + key + "_mode";
                    activity.prefs().edit().putInt(preference, n).apply();
                    activity.publish();
                    bind();
                });
        choices = (RadioGroup) getChildAt(getChildCount() - 1);
        if (target == 5) {
            preview = null;
        } else if (target == 6) {
            heading("内容预览");
            preview = activity.text("", 17, activity.fg);
            addView(preview);
        } else if (DeviceCapabilities.current().system == DeviceProfile.SystemFamily.HYPER_OS) {
            preview = null;
            HyperOsShizuku.init(activity);
            activity.button(
                    this,
                    UiStrings.english(activity) ? "Authorize Shizuku" : "授权 Shizuku",
                    () -> {
                        if (active()) HyperOsShizuku.request(activity);
                    });
            activity.button(
                    this,
                    UiStrings.english(activity) ? "Shizuku setup guide" : "Shizuku 安装与启动说明",
                    () -> {
                        if (active())
                            activity.startActivity(
                                    new Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://shizuku.rikka.app/guide/setup/")));
                    });
            addView(
                    activity.text(
                            UiStrings.english(activity)
                                    ? "Publishing briefly restricts Xiaomi Service Framework"
                                            + " networking."
                                    : "发布时短暂限制小米服务框架联网。",
                            14,
                            activity.muted));
            activity.primary(
                    this,
                    UiStrings.english(activity) ? "Test Super Island" : "测试超级岛",
                    () -> {
                        if (!active()) return;
                        if (!activity.prefs().getBoolean("flash", false)) {
                            activity.toast(
                                    UiStrings.english(activity)
                                            ? "Enable Super Island first"
                                            : "请先开启超级岛");
                            return;
                        }
                        if (!activity.notificationAllowed()) {
                            activity.permission();
                            return;
                        }
                        showLive();
                        activity.toast(
                                UiStrings.english(activity) ? "Notification requested" : "已请求展示");
                    });
            activity.button(
                    this,
                    UiStrings.english(activity) ? "Super Island status" : "超级岛状态",
                    () -> activity.info(SystemSurfaces.title(), SystemSurfaces.status(activity)));
        } else {
            preview = null;
            heading("显示样式");
            // Show actual capability without overwriting the historical style preference.
            GlassSegmentedControl style =
                    new GlassSegmentedControl(activity, new String[] {"长条", "环形"}, 0, n -> false);
            style.setEnabled(false);
            for (int i = 0; i < style.getChildCount(); i++) {
                style.getChildAt(i).setEnabled(false);
                style.getChildAt(i).setFocusable(false);
            }
            style.palette(activity.colors);
            addView(style, new LayoutParams(-1, -2));
            addView(activity.text("当前接入支持长条", 14, activity.muted));
            if (GeminiRefresh.selected(activity))
                addView(activity.text(GeminiSurfaces.preview(activity, key), 17, activity.fg));
            else addView(new LivePreview(activity), new LayoutParams(-1, -2));
            activity.primary(
                    this,
                    "测试" + SystemSurfaces.title(),
                    () -> {
                        if (!active()) return;
                        if (!activity.prefs().getBoolean("flash", false)) {
                            activity.toast("请先开启" + SystemSurfaces.title());
                            return;
                        }
                        if (!activity.notificationAllowed()) {
                            activity.permission();
                            return;
                        }
                        showLive();
                        activity.toast("已请求展示");
                    });
        }
        bind();
    }

    private void showLive() {
        if (GeminiRefresh.selected(activity))
            GeminiSurfaces.live(activity, GeminiStore.published(activity));
        else SystemSurfaces.show(activity);
    }

    private boolean active() {
        return AppFeatures.allowed("live".equals(key) ? 7 : "notification".equals(key) ? 6 : 5)
                && activity.inCurrent(this)
                && !activity.paging
                && activity.previewScroll == null;
    }

    private void heading(String name) {
        TextView t = activity.text(name, 17, activity.fg);
        t.setTypeface(UiStyle.typeface(activity, true));
        t.setPadding(0, activity.dp(20), 0, activity.dp(8));
        t.setAccessibilityHeading(true);
        addView(t);
    }

    private int selectedMode() {
        return GeminiRefresh.selected(activity)
                ? Math.max(0, Math.min(2, activity.prefs().getInt("gemini_" + key + "_mode", 2)))
                : Store.mode(activity, key);
    }

    void bind() {
        if (choices == null) return;
        int mode = selectedMode();
        choices.check(choices.getChildAt(mode).getId());
        if (permission != null)
            permission.setVisibility(activity.notificationAllowed() ? GONE : VISIBLE);
        if (preview != null)
            preview.setText(
                    GeminiRefresh.selected(activity)
                            ? GeminiSurfaces.preview(activity, key)
                            : UiStrings.t(activity, NotificationContent.expanded(activity, key)));
    }

    public void onSharedPreferenceChanged(SharedPreferences p, String changed) {
        removeCallbacks(refresh);
        post(refresh);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        activity.prefs().registerOnSharedPreferenceChangeListener(this);
        bind();
    }

    @Override
    protected void onDetachedFromWindow() {
        activity.prefs().unregisterOnSharedPreferenceChangeListener(this);
        removeCallbacks(refresh);
        super.onDetachedFromWindow();
    }
}
