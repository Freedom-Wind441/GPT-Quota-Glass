package com.shwan.quotaglass;

import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Settings information architecture; quota calculation and platform execution stay in their owners.
 */
final class SettingsPages {

    static void home(MainActivity a) {
        a.settingsGroup("个性化", true);
        a.settingsRow("外观", "theme", () -> a.openSection(Routes.APPEARANCE));
        a.settingsRow("字体", "font", () -> a.chooseFont());
        a.settingsRow("语言", PreferenceKeys.LANGUAGE, () -> a.chooseLanguage());
        a.settingsRow("显示", "display", () -> a.openSection(Routes.DISPLAY));
        a.settingsSeparator();
        a.settingsGroup("账户与数据", false);
        a.settingsRow("更换平台", "platform", a::choosePlatform);
        a.settingsRow("账户与平台", "account", () -> a.openSection(Routes.ACCOUNT));
        for (PlatformRegistry.Definition platform : PlatformRegistry.ALL)
            if (platform.shortcut)
                a.settingsRow(
                        platform.name + " 用量",
                        "platformUsage:" + platform.id,
                        () -> PlatformRegistry.session(a, platform.id).read());
        a.settingsRow(
                a.isCodex() ? "更新与通知" : "Codex 更新与通知", "", () -> a.openSection(Routes.UPDATES));
        a.settingsRow(a.isCodex() ? "存储管理" : "Codex 存储管理", "", () -> a.openSection(Routes.STORAGE));
        choice(
                a,
                "备份与恢复",
                "",
                () ->
                        UiStyle.show(
                                a.dialogBuilder()
                                        .setTitle("备份与恢复")
                                        .setItems(
                                                new String[] {"保存加密备份", "恢复加密备份"},
                                                (d, n) -> {
                                                    a.backup = new Backup(a);
                                                    a.backup.start(n == 1);
                                                })
                                        .setNegativeButton("取消", null)));
        a.settingsSeparator();
        a.settingsGroup("应用与支持", false);
        a.settingsRow("权限与诊断", "permission", () -> a.openSection(Routes.PERMISSIONS));
        a.settingsRow(
                "使用引导",
                "",
                () -> {
                    a.wizard = true;
                    a.wizardQueriedSession = null;
                    a.step = 0;
                    a.showPlatformIntroAgain();
                    a.section = Routes.ROOT;
                    a.sectionHistory.clear();
                    a.navigate();
                });
        a.settingsRow("关于本应用", "version", () -> a.openSection(Routes.ABOUT));
        a.settingsSeparator();
    }

    private static void choice(MainActivity a, String title, String key, Runnable click) {
        a.settingsRow(title, key, click);
        ViewGroup row = (ViewGroup) a.page.getChildAt(a.page.getChildCount() - 1);
        ((TextView) row.getChildAt(row.getChildCount() - 1)).setText("⌄");
    }

    static void display(MainActivity a) {
        a.group(a.isCodex() ? "首页" : "Codex 首页", "");
        a.sharedSelection();
        a.group("显示位置", "");
        featureEntries(a, FeatureModule.Placement.DISPLAY);
    }

    static void notifications(MainActivity a) {
        a.group("额度更新", "");
        a.polling();
        a.group("通知提醒", "");
        a.alerts();
        MonitorSettings.notifications(a);
        a.surfacePermission();
        featureEntries(a, FeatureModule.Placement.UPDATES);
    }

    static void featureEntries(MainActivity a, FeatureModule.Placement placement) {
        DeviceProfile device = DeviceCapabilities.current();
        for (FeatureModule feature : AppFeatures.REGISTRY.available(placement, device))
            a.row(
                    a.page,
                    feature.title(device),
                    feature.enabledPreference().isEmpty()
                            ? ""
                            : a.enabledSummary(feature.enabledPreference()),
                    () -> a.openSection(feature.route()),
                    "");
    }

    static void onboarding(MainActivity a, LinearLayout parent) {
        for (FeatureModule feature :
                AppFeatures.REGISTRY.available(
                        FeatureModule.Placement.DISPLAY, DeviceCapabilities.current()))
            parent.addView(
                    new FeaturePage(a, feature, true), new LinearLayout.LayoutParams(-1, -2));
    }

    static void surface(MainActivity a, int target) {
        FeatureModule feature = AppFeatures.REGISTRY.route(target);
        if (feature != null && AppFeatures.allowed(target)) {
            a.page.addView(
                    new FeaturePage(a, feature, false), new LinearLayout.LayoutParams(-1, -2));
            if (target == 5) {
                a.previews();
                a.button(a.page, "添加桌面组件", a::pin);
            }
        }
    }

    static void refresh(View view) {
        if (view == null) return;
        if (view instanceof TextView
                && view.getTag() instanceof String
                && ((String) view.getTag()).startsWith("monitor:")) MonitorSettings.refresh(view);
        if (view instanceof SettingsSurfacePage) ((SettingsSurfacePage) view).bind();
        if (view instanceof FeaturePage) ((FeaturePage) view).bind();
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) refresh(group.getChildAt(i));
        }
    }

    private SettingsPages() {}
}
