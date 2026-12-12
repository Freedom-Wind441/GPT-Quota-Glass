package com.shwan.quotaglass;

/**
 * One route identity supplies both page title and back destination label. Existing ids retained.
 */
final class SettingsRoutes {

    static String title(int section) {
        FeatureModule feature = AppFeatures.REGISTRY.route(section);
        if (feature != null) {
            DeviceProfile device = DeviceCapabilities.current();
            return feature.available(device) ? feature.title(device) : "设置";
        }
        switch (section) {
            case Routes.ACCOUNT:
                return "账户";
            case Routes.APPEARANCE:
                return "外观";
            case Routes.PERMISSIONS:
                return "权限与诊断";
            case Routes.ABOUT:
                return "关于本应用";
            case Routes.UPDATES:
                return "更新与通知";
            case Routes.LOW_ALERT:
                return "低额度提醒";
            case Routes.SCOPE:
                return "额度选择";
            case Routes.PRIVACY:
                return "用户隐私政策";
            case Routes.DISPLAY:
                return "显示";
            case Routes.LEGACY_UPDATES:
                return "更新与通知";
            case Routes.STORAGE:
                return "存储管理";
            default:
                return "设置";
        }
    }

    private SettingsRoutes() {}
}
