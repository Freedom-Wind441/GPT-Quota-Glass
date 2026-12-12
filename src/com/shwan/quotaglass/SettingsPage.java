package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Page construction and local presentation. Navigation and lifecycle remain in the host. */
final class SettingsPage {

    static void chooseFont(MainActivity activityHost) {
        int[] order = {1, 0, 3, 2, 4};
        int mode = UiStyle.fontMode(activityHost), selected = 0;
        String[] labels = new String[order.length];
        for (int i = 0; i < order.length; i++) {
            labels[i] = UiStyle.FONT_NAMES[order[i]];
            if (order[i] == mode) selected = i;
        }
        SettingsSelector.show(
                activityHost,
                "字体",
                labels,
                selected,
                index -> UiStyle.typeface(activityHost, order[index], false),
                index -> {
                    activityHost
                            .prefs()
                            .edit()
                            .putInt(PreferenceKeys.FONT_MODE, order[index])
                            .apply();
                    activityHost.refreshSettingsFonts(activityHost.currentScroll);
                    activityHost.refreshSettingsStates(activityHost.currentScroll);
                    if (activityHost.navigationDock != null)
                        activityHost.navigationDock.palette(activityHost.colors);
                    activityHost.renderedAppearanceKey = activityHost.settingsAppearance();
                    activityHost.settingsAppearanceKey = activityHost.renderedAppearanceKey;
                    activityHost.renderedStructureKey = activityHost.settingsStructure();
                    activityHost.publish();
                });
    }

    static void chooseLanguage(MainActivity activityHost) {
        SettingsSelector.show(
                activityHost,
                "语言",
                new String[] {"简体中文", "English"},
                UiStrings.english(activityHost) ? 1 : 0,
                index -> UiStrings.language(activityHost, index));
    }

    static String settingsStructure(MainActivity activityHost) {
        return UiStyle.fontMode(activityHost)
                + ":"
                + UiStrings.english(activityHost)
                + ":"
                + activityHost.getResources().getConfiguration().fontScale
                + ":"
                + activityHost.getResources().getDisplayMetrics().density
                + ":"
                + activityHost.getResources().getConfiguration().screenWidthDp
                + ":"
                + AppFeatures.structure();
    }

    static String settingsAppearance(MainActivity activityHost) {
        return UiStyle.mode(activityHost)
                + ":"
                + UiStyle.fontMode(activityHost)
                + ":"
                + UiStrings.english(activityHost)
                + ":"
                + ThemeColors.isDark(activityHost)
                + ":"
                + ThemeColors.fingerprint(activityHost)
                + ":"
                + ColorPreferences.source(activityHost.prefs())
                + ":"
                + UiStyle.transparency(activityHost)
                + ":"
                + activityHost.getResources().getConfiguration().fontScale
                + ":"
                + activityHost.getResources().getDisplayMetrics().density
                + ":"
                + AppearancePreferences.choice(activityHost.prefs())
                + ":"
                + Math.max(
                        0, Math.min(2, activityHost.prefs().getInt(PreferenceKeys.THEME_MODE, 0)))
                + ":"
                + InteractionMotion.mode();
    }

    static String appVersion(MainActivity activityHost) {
        try {
            return "V"
                    + activityHost
                            .getPackageManager()
                            .getPackageInfo(activityHost.getPackageName(), 0)
                            .versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "—";
        }
    }

    static String settingState(MainActivity activityHost, String key) {
        if (key.startsWith("platformUsage:")) return "应用内读取";
        switch (key) {
            case "theme":
                return ColorPreferences.source(activityHost.prefs()) == ColorPreferences.DYNAMIC
                        ? "动态颜色"
                        : UiStyle.NAMES[UiStyle.mode(activityHost)];
            case "font":
                return UiStyle.FONT_NAMES[UiStyle.fontMode(activityHost)];
            case PreferenceKeys.LANGUAGE:
                return UiStrings.english(activityHost) ? "English" : "简体中文";
            case "platform":
                return activityHost.activePlatformName();
            case "account":
                if (activityHost.isGemini()) return "Gemini";
                return activityHost.isClaude()
                        ? "Claude"
                        : QuotaText.connectionStatus(
                                Store.snapshot(activityHost, System.currentTimeMillis())
                                        .account
                                        .authentication);
            case "permission":
                return activityHost.notificationAllowed() ? "通知已允许" : "通知未允许";
            case "motion":
                return InteractionMotion.NAMES[InteractionMotion.mode()];
            case "poll":
                return activityHost.enabledSummary("poll");
            case "display":
                return "首页、组件与通知栏";
            case "notification":
                return activityHost.enabledSummary("low_enabled");
            case "version":
                return activityHost.appVersion();
            default:
                return "";
        }
    }

    static void refreshSettingsFonts(MainActivity activityHost, View v) {
        if (v instanceof TextView) {
            TextView text = (TextView) v;
            boolean bold = text.getTypeface() != null && text.getTypeface().isBold();
            text.setTypeface(UiStyle.typeface(activityHost, bold));
            SystemTextMetrics.bind(text);
        }
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++)
                activityHost.refreshSettingsFonts(group.getChildAt(i));
        }
    }

    static void refreshSettingsStates(MainActivity activityHost, View v) {
        if (v instanceof AdaptiveSettingsRow) {
            AdaptiveSettingsRow row = (AdaptiveSettingsRow) v;
            row.status(activityHost.settingState(row.stateKey));
        }
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++)
                activityHost.refreshSettingsStates(group.getChildAt(i));
        }
    }

    static void settingsGroup(MainActivity activityHost, String name, boolean first) {
        TextView title = activityHost.text(name, 14, activityHost.muted);
        title.setTypeface(UiStyle.typeface(activityHost, true));
        title.setPadding(0, activityHost.dp(first ? 20 : 26), 0, activityHost.dp(6));
        activityHost.page.addView(title);
    }

    static void settingsSeparator(MainActivity activityHost) {
        View line = new View(activityHost);
        line.setTag("theme:settings-separator");
        line.setBackgroundColor(
                ThemeColors.blend(activityHost.colors.background, activityHost.colors.muted, .14f));
        line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, activityHost.dp(1));
        params.topMargin = activityHost.dp(14);
        activityHost.page.addView(line, params);
    }

    static void settingsPage(MainActivity activityHost) {
        activityHost.settingsAppearanceKey = activityHost.settingsAppearance();
        SettingsPages.home(activityHost);
    }

    static void chooseInterval(MainActivity activityHost, LinearLayout b) {
        activityHost.chooseInterval(b, () -> activityHost.render());
    }

    static void chooseInterval(MainActivity activityHost, LinearLayout b, Runnable refresh) {
        activityHost.row(
                b,
                "查询间隔",
                ScheduleReceiver.interval(activityHost.uiContext()) + " 分钟",
                () ->
                        SettingsSelector.show(
                                activityHost,
                                "查询间隔",
                                ScheduleReceiver.LABELS,
                                activityHost.intervalIndex(),
                                index -> {
                                    if (!activityHost.wizard
                                            && (!activityHost.inCurrent(b)
                                                    || !activityHost
                                                            .prefs()
                                                            .getBoolean("poll", false))) return;
                                    activityHost
                                            .prefs()
                                            .edit()
                                            .putInt("interval", ScheduleReceiver.MINUTES[index])
                                            .apply();
                                    if (!activityHost.wizard) activityHost.planSaved();
                                    refresh.run();
                                }));
    }

    static int intervalIndex(MainActivity activityHost) {
        for (int i = 0; i < ScheduleReceiver.MINUTES.length; i++)
            if (ScheduleReceiver.MINUTES[i] == ScheduleReceiver.interval(activityHost.uiContext()))
                return i;
        return 2;
    }

    static void polling(MainActivity activityHost) {
        MonitorSettings.updates(activityHost);
    }

    static void chooseScope(MainActivity activityHost, boolean second) {
        int current =
                second
                        ? Store.second(activityHost.uiContext())
                        : Store.scope(activityHost.uiContext());
        UiStyle.show(
                activityHost
                        .dialogBuilder()
                        .setTitle(second ? "第二项额度" : "第一项额度")
                        .setSingleChoiceItems(
                                Store.SCOPES,
                                current,
                                (d, n) -> {
                                    if (second && n == Store.scope(activityHost.uiContext())) {
                                        activityHost.toast("请选择不同额度");
                                        return;
                                    }
                                    SharedPreferences.Editor edit = activityHost.prefs().edit();
                                    if (!second && n == Store.second(activityHost.uiContext()))
                                        edit.putInt(
                                                "scope_second",
                                                Store.scope(activityHost.uiContext()));
                                    edit.putInt(second ? "scope_second" : "scope", n).apply();
                                    activityHost.publish();
                                    d.dismiss();
                                    activityHost.render();
                                })
                        .setNegativeButton("取消", null));
    }

    static void display(MainActivity activityHost) {
        SettingsPages.display(activityHost);
    }

    static void previews(MainActivity activityHost) {
        LinearLayout b = activityHost.block();
        LinearLayout.LayoutParams bp = (LinearLayout.LayoutParams) b.getLayoutParams();
        bp.topMargin = activityHost.dp(16);
        bp.bottomMargin = activityHost.dp(20);
        b.addView(activityHost.text("桌面组件预览 · 尺寸模拟", 13, activityHost.muted));
        b.addView(activityHost.text("桌面尺寸由启动器调整", 14, activityHost.muted));
        FrameLayout stage = new FrameLayout(activityHost);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, activityHost.dp(220));
        sp.topMargin = activityHost.dp(12);
        sp.bottomMargin = activityHost.dp(12);
        b.addView(stage, sp);
        WidgetPreview widget = new WidgetPreview(activityHost.uiContext());
        stage.addView(widget, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER_HORIZONTAL));
        TextView dimensions = activityHost.text("", 13, activityHost.muted);
        b.addView(dimensions);
        int[] size = {100, 220};
        Runnable resize =
                () -> {
                    int available =
                            Math.round(
                                    stage.getWidth()
                                            / activityHost
                                                    .getResources()
                                                    .getDisplayMetrics()
                                                    .density);
                    if (available < 120) return;
                    int width = 120 + (available - 120) * size[0] / 100, height = size[1];
                    widget.setLayoutParams(
                            new FrameLayout.LayoutParams(
                                    activityHost.dp(width),
                                    activityHost.dp(height),
                                    Gravity.CENTER_HORIZONTAL));
                    stage.getLayoutParams().height = activityHost.dp(height);
                    stage.requestLayout();
                    dimensions.setText(width + " × " + height + " dp");
                };
        String[] labels = {"预览宽度", "预览高度"};
        for (int i = 0; i < 2; i++) {
            final int axis = i;
            b.addView(activityHost.text(labels[i], 13, activityHost.muted));
            SeekBar slider = new LiquidSlider(activityHost);
            slider.setMax(i == 0 ? 100 : 480);
            slider.setProgress(i == 0 ? 100 : 140);
            slider.setContentDescription(UiStrings.t(activityHost, labels[i]));
            b.addView(slider);
            slider.setOnSeekBarChangeListener(
                    new SeekBar.OnSeekBarChangeListener() {

                        public void onStartTrackingTouch(SeekBar v) {}

                        public void onStopTrackingTouch(SeekBar v) {}

                        public void onProgressChanged(SeekBar v, int n, boolean user) {
                            size[axis] = axis == 0 ? n : n + 80;
                            resize.run();
                        }
                    });
        }
        stage.addOnLayoutChangeListener(
                (v, l, t, r, bt, ol, ot, or, ob) -> {
                    if (r - l != or - ol) resize.run();
                });
        stage.post(resize);
    }

    static void alerts(MainActivity activityHost) {
        LinearLayout b = activityHost.block();
        SettingsReveal details = new SettingsReveal(activityHost);
        activityHost.toggle(
                b,
                "低额度提醒",
                activityHost.prefs().getBoolean("low_enabled", false),
                (v, on) -> {
                    if (!activityHost.inCurrent(b)
                            || activityHost.paging
                            || activityHost.previewScroll != null) return;
                    activityHost.prefs().edit().putBoolean("low_enabled", on).apply();
                    details.expanded(on, true);
                });
        b.addView(details);
        TextView label =
                activityHost.text(
                        "提醒阈值  " + activityHost.prefs().getInt("low_threshold", 20) + "%",
                        17,
                        activityHost.fg);
        details.addView(label);
        SeekBar slider = new LiquidSlider(activityHost);
        slider.setContentDescription(UiStrings.t(activityHost, "提醒阈值，百分比"));
        slider.setMax(100);
        slider.setProgress(activityHost.prefs().getInt("low_threshold", 20));
        details.addView(slider);
        slider.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {

                    public void onStartTrackingTouch(SeekBar v) {}

                    public void onStopTrackingTouch(SeekBar v) {
                        if (activityHost.inCurrent(b)
                                && activityHost.prefs().getBoolean("low_enabled", false))
                            activityHost
                                    .prefs()
                                    .edit()
                                    .putInt("low_threshold", v.getProgress())
                                    .apply();
                    }

                    public void onProgressChanged(SeekBar v, int n, boolean user) {
                        label.setText(UiStrings.t(activityHost, "提醒阈值  " + n + "%"));
                        v.setStateDescription(n + "%");
                        // Keyboard/accessibility changes have no touch-stop callback.
                        if (user
                                && !((LiquidSlider) v).tracking
                                && activityHost.inCurrent(b)
                                && activityHost.prefs().getBoolean("low_enabled", false))
                            activityHost.prefs().edit().putInt("low_threshold", n).apply();
                    }
                });
        details.expanded(activityHost.prefs().getBoolean("low_enabled", false), false);
    }

    static void theme(MainActivity activityHost) {
        activityHost.page.addView(new PersonalizationPage(activityHost, activityHost.settings));
    }

    static void privacyPolicy(MainActivity activityHost) {
        activityHost.page.addView(
                activityHost.text(
                        "更新日期：" + PrivacyPolicy.DATE + " · " + activityHost.appVersion(),
                        13,
                        activityHost.muted));
        activityHost.page.addView(
                activityHost.text("ChatGPT 登录凭据在本机加密保存；网页 Cookie 由系统管理。", 16, activityHost.fg));
        for (String[] item : PrivacyPolicy.SECTIONS) {
            activityHost.group(item[0], "");
            TextView body = activityHost.text(item[1], 16, activityHost.fg);
            body.setTextIsSelectable(true);
            activityHost.page.addView(body, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    static void colorDialog(MainActivity activityHost) {
        if (activityHost.colorPanel != null && activityHost.colorPanel.isShowing()) return;
        if (activityHost.themeAnimator != null) activityHost.themeAnimator.cancel();
        ColorEditSession session =
                new ColorEditSession(Store.p(activityHost), ThemeColors.seed(activityHost));
        activityHost.colorSession = session;
        LinearLayout content = new LinearLayout(activityHost);
        content.setOrientation(1);
        content.setPadding(
                activityHost.dp(22), activityHost.dp(8), activityHost.dp(22), activityHost.dp(8));
        ChromeScrollView scroller = new ChromeScrollView(activityHost);
        scroller.attachContent(content);
        ColorWheel wheel = new ColorWheel(activityHost, session.selected);
        content.addView(wheel, new LinearLayout.LayoutParams(-1, activityHost.dp(200)));
        TextView hex =
                activityHost.text(
                        String.format("#%06X", session.selected & 0xffffff),
                        13,
                        activityHost.muted);
        hex.setGravity(Gravity.CENTER);
        content.addView(hex);
        content.addView(activityHost.text("亮度", 14, activityHost.fg));
        LiquidSlider brightness = new LiquidSlider(activityHost);
        brightness.brightnessRail = true;
        brightness.setContentDescription(UiStrings.t(activityHost, "亮度"));
        brightness.setMax(100);
        float[] hsv = new float[3];
        Color.colorToHSV(session.selected, hsv);
        brightness.setProgress(Math.round(hsv[2] * 100));
        content.addView(brightness);
        Runnable update =
                () -> {
                    session.selected = wheel.color();
                    hex.setText(String.format("#%06X", session.selected & 0xffffff));
                    brightness.setStateDescription(brightness.getProgress() + "%");
                    brightness.brightnessColor(
                            Color.HSVToColor(new float[] {wheel.hue, wheel.saturation, 1f}));
                    ThemeColors p = new ThemeColors(session.selected, activityHost.dark);
                    activityHost.applyThemePalette(p);
                    activityHost.updatePalette(content, p, null);
                    if (activityHost.colorPanel != null) {
                        activityHost.colorPanel.getButton(-1).setTextColor(p.accent);
                        activityHost.colorPanel.getButton(-2).setTextColor(p.accent);
                        UiStyle.dialogSurface(activityHost.colorPanel.getWindow(), p);
                    }
                };
        wheel.changed = update;
        brightness.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {

                    public void onStartTrackingTouch(SeekBar v) {}

                    public void onStopTrackingTouch(SeekBar v) {}

                    public void onProgressChanged(SeekBar v, int n, boolean user) {
                        if (user || brightness.tracking) {
                            wheel.value = n / 100f;
                            wheel.invalidate();
                            update.run();
                        }
                    }
                });
        activityHost.colorPanel =
                UiStyle.show(
                        activityHost
                                .dialogBuilder()
                                .setTitle("选择主题颜色")
                                .setView(scroller)
                                .setNegativeButton("取消", null)
                                .setPositiveButton("完成", null));
        final AlertDialog panel = activityHost.colorPanel;
        UiHaptics.bind(
                panel.getButton(-1),
                v -> {
                    if (!session.save()) {
                        UiHaptics.reject(v);
                        activityHost.toast("颜色未保存，请重试");
                        return;
                    }
                    activityHost.publish();
                    panel.dismiss();
                });
        panel.setOnDismissListener(
                d -> {
                    if (activityHost.colorPanel == panel) {
                        activityHost.colorPanel = null;
                        activityHost.colorSession = null;
                        activityHost.refreshTheme(false);
                    }
                });
        update.run();
    }

    static void permissions(MainActivity activityHost) {
        activityHost.row(
                activityHost.page,
                SystemSurfaces.available()
                        ? (UiStrings.english(activityHost) ? "Notifications & " : "通知与")
                                + UiStrings.t(activityHost, SystemSurfaces.title())
                        : "通知栏",
                activityHost.notificationAllowed() ? "已允许" : "未允许",
                () -> {
                    activityHost.startActivity(
                            new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(
                                            Settings.EXTRA_APP_PACKAGE,
                                            activityHost.getPackageName()));
                });
        activityHost.row(
                activityHost.page,
                "后台运行",
                "系统设置",
                () ->
                        activityHost.startActivity(
                                new Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:" + activityHost.getPackageName()))));
        activityHost.row(
                activityHost.page,
                "可见额度页读取",
                "可选",
                () ->
                        UiStyle.show(
                                activityHost
                                        .dialogBuilder()
                                        .setTitle("可选无障碍读取")
                                        .setMessage("只读取ChatGPT可见使用情况文字，账户查询不需要此权限。")
                                        .setPositiveButton(
                                                "系统设置",
                                                (d, w) ->
                                                        activityHost.startActivity(
                                                                new Intent(
                                                                        Settings
                                                                                .ACTION_ACCESSIBILITY_SETTINGS)))
                                        .setNegativeButton("取消", null)));
        if (SystemSurfaces.available()) {
            String title = SystemSurfaces.title() + "状态";
            activityHost.row(
                    activityHost.page,
                    title,
                    "查看",
                    () -> activityHost.info(title, Surfaces.liveStatus(activityHost)));
        }
        activityHost.row(activityHost.page, "导出诊断", "", () -> activityHost.export());
    }

    static void manual(MainActivity activityHost) {
        EditText input = new EditText(activityHost);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setHint(UiStrings.t(activityHost, "0–100，例如 72.5"));
        AlertDialog dialog =
                activityHost
                        .dialogBuilder()
                        .setTitle("剩余百分比 · 手动记录")
                        .setView(input)
                        .setPositiveButton("保存", null)
                        .setNegativeButton("取消", null)
                        .create();
        UiStyle.prepare(dialog);
        dialog.setOnShowListener(
                d -> {
                    UiHaptics.bind(
                            dialog.getButton(-1),
                            v -> {
                                try {
                                    Store.save(
                                            activityHost,
                                            activityHost.section == Routes.QUOTA_DETAIL
                                                    ? activityHost.sectionScope
                                                    : Store.scope(activityHost.uiContext()),
                                            Double.parseDouble(input.getText().toString()),
                                            "手动记录");
                                    dialog.dismiss();
                                    activityHost.render();
                                } catch (Exception e) {
                                    UiHaptics.reject(v);
                                    input.setError(UiStrings.t(activityHost, "请输入 0 到 100"));
                                }
                            });
                });
        dialog.show();
    }

    static void export(MainActivity activityHost) {
        String t =
                "GPT 额度窗 "
                        + activityHost.appVersion()
                        + "\nAndroid="
                        + Build.VERSION.SDK_INT
                        + " "
                        + Build.MANUFACTURER
                        + " "
                        + Build.MODEL
                        + "\n"
                        + Store.status(activityHost)
                        + "\n"
                        + Store.next(activityHost)
                        + "\n"
                        + (Store.snapshot(activityHost, System.currentTimeMillis())
                                        .attemptedAtMillis
                                        .isPresent()
                                ? FailureAdvice.message(
                                        Store.snapshot(activityHost, System.currentTimeMillis())
                                                .error)
                                : "尚未查询")
                        + "\n"
                        + "Device="
                        + DeviceCapabilities.current().brand
                        + "/"
                        + DeviceCapabilities.current().model
                        + " ROM="
                        + DeviceCapabilities.current().system
                        + "\n"
                        + DeviceCapabilities.diagnostic()
                        + "\n"
                        + Surfaces.liveStatus(activityHost)
                        + "\n查询间隔="
                        + ScheduleReceiver.interval(activityHost.uiContext())
                        + "分钟。诊断不包含账号、Cookie 或登录凭据。"
                        + MonitorDiagnostics.report(activityHost);
        activityHost.startActivity(
                Intent.createChooser(
                        new Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, UiStrings.t(activityHost, t)),
                        UiStrings.t(activityHost, "导出诊断文本")));
    }
}
