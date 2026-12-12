package com.shwan.quotaglass;

import java.util.Arrays;

/** The single compile-time composition point. Register additional modules here. */
public final class AppFeatures {

    public static final FeatureRegistry REGISTRY =
            new FeatureRegistry(
                    Arrays.asList(
                            new Display(5, "widget", "桌面组件", ""),
                            new Display(6, "notification", "通知栏", "notify"),
                            new Display(7, "live", "流体云", "flash"),
                            PlatformRegistry.ALL.get(0),
                            PlatformRegistry.ALL.get(1),
                            PlatformRegistry.ALL.get(2)));

    public static boolean allowed(int route) {
        FeatureModule module = REGISTRY.route(route);
        return module != null && module.available(DeviceCapabilities.current());
    }

    static String structure() {
        DeviceProfile device = DeviceCapabilities.current();
        StringBuilder key = new StringBuilder();
        for (FeatureModule.Placement placement : FeatureModule.Placement.values())
            for (FeatureModule feature : REGISTRY.available(placement, device))
                key.append(feature.id()).append(':').append(feature.title(device)).append(';');
        return key.toString();
    }

    private static final class Display implements FeatureModule {

        private final int route;

        private final String id, title, preference;

        Display(int route, String id, String title, String preference) {
            this.route = route;
            this.id = id;
            this.title = title;
            this.preference = preference;
        }

        public int route() {
            return route;
        }

        public String id() {
            return id;
        }

        public String title() {
            return title;
        }

        public String title(DeviceProfile device) {
            SystemSurfaceAdapter adapter = route == 7 ? SystemSurfaces.resolve(device) : null;
            return adapter == null ? title : adapter.title();
        }

        public String enabledPreference() {
            return preference;
        }

        public Placement placement() {
            return Placement.DISPLAY;
        }

        public boolean available(DeviceProfile device) {
            return route != 7 || SystemSurfaces.resolve(device) != null;
        }

        public void settings(FeatureUi ui) {
            if (route == 7) {
                SystemSurfaceAdapter adapter = SystemSurfaces.resolve(ui.device());
                if (adapter != null) adapter.settings(ui);
            } else ui.displaySettings(route);
        }

        public void onboarding(FeatureUi ui) {
            if (route == 5) {
                ui.link("添加桌面组件", ui::pinWidget);
                return;
            }
            if (route == 7) {
                SystemSurfaceAdapter adapter = SystemSurfaces.resolve(ui.device());
                if (adapter != null) adapter.onboarding(ui);
                return;
            }
            String name = title(ui.device());
            ui.toggle(
                    name,
                    preference,
                    false,
                    on -> {
                        if (on) ui.notificationPermission();
                    });
        }
    }

    private AppFeatures() {}
}
