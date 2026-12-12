package com.shwan.quotaglass;

import java.util.Locale;
import java.util.Map;

/** Immutable, Android-free device evidence. Brand/model describe hardware, not ROM capability. */
public final class DeviceProfile {

    public enum SystemFamily {
        COLOR_OS,
        HYPER_OS,
        OXYGEN_OS,
        REALME_UI,
        OTHER,
        UNKNOWN
    }

    public final String brand, manufacturer, model, display, systemVersion;

    public final int sdk;

    public final SystemFamily system;

    private DeviceProfile(
            String brand,
            String manufacturer,
            String model,
            String display,
            int sdk,
            SystemFamily system,
            String version) {
        this.brand = clean(brand);
        this.manufacturer = clean(manufacturer);
        this.model = clean(model);
        this.display = clean(display);
        this.sdk = sdk;
        this.system = system;
        systemVersion = clean(version);
    }

    public boolean fluidCloudSupported() {
        return system == SystemFamily.COLOR_OS && sdk >= 36;
    }

    static DeviceProfile unresolved(
            String brand, String manufacturer, String model, String display, int sdk) {
        return new DeviceProfile(
                brand, manufacturer, model, display, sdk, SystemFamily.UNKNOWN, "");
    }

    public static DeviceProfile resolve(
            String brand,
            String manufacturer,
            String model,
            String display,
            int sdk,
            Map<String, String> properties) {
        String rom = get(properties, "ro.rom.version");
        String markers = (clean(display) + " " + rom).toLowerCase(Locale.ROOT);
        String oxygen =
                first(
                        get(properties, "ro.oxygen.version"),
                        get(properties, "ro.build.version.oxygen"));
        String realme = get(properties, "ro.build.version.realmeui");
        String color =
                first(
                        get(properties, "ro.build.version.oplusrom"),
                        get(properties, "ro.build.version.opporom"));
        SystemFamily family;
        String version = "";
        // Forks can retain Oplus compatibility properties. Explicit conflicting evidence wins.
        if (!get(properties, "ro.mi.os.version.name").isEmpty() || markers.contains("hyperos")) {
            family = SystemFamily.HYPER_OS;
            version = get(properties, "ro.mi.os.version.name");
        } else if (!oxygen.isEmpty() || markers.contains("oxygen")) {
            family = SystemFamily.OXYGEN_OS;
            version = oxygen;
        } else if (!realme.isEmpty() || markers.contains("realme")) {
            family = SystemFamily.REALME_UI;
            version = realme;
        } else if (!get(properties, "ro.lineage.version").isEmpty()
                || markers.contains("lineage")
                || markers.contains("hydrogen")
                || markers.contains("pixel experience")) {
            family = SystemFamily.OTHER;
        } else if (markers.contains("coloros") || markers.contains("color os")) {
            family = SystemFamily.COLOR_OS;
            version = color;
        } else if (color.matches("(?i)V?\\d{1,2}(?:\\.\\d+){0,3}")
                && (equals(brand, "oppo") || equals(manufacturer, "oppo"))
                && !equals(brand, "realme")
                && !equals(brand, "oneplus")) {
            family = SystemFamily.COLOR_OS;
            version = color;
        } else if (color.matches("(?i)V?\\d{1,2}(?:\\.\\d+){0,3}")
                && !equals(brand, "realme")
                && (equals(brand, "oneplus") || equals(manufacturer, "oneplus"))
                && !markers.contains("(ex01)")
                && (equals(get(properties, "ro.vendor.oplus.regionmark"), "cn")
                        || markers.contains("(cn01)"))) {
            family = SystemFamily.COLOR_OS;
            version = color;
        } else family = SystemFamily.UNKNOWN;
        return new DeviceProfile(brand, manufacturer, model, display, sdk, family, version);
    }

    private static boolean equals(String a, String b) {
        return clean(a).equalsIgnoreCase(b);
    }

    private static String first(String a, String b) {
        return a.isEmpty() ? b : a;
    }

    private static String get(Map<String, String> p, String key) {
        return clean(p.get(key));
    }

    private static String clean(String s) {
        if (s == null) return "";
        s = s.trim();
        if ("unknown".equalsIgnoreCase(s) || "null".equalsIgnoreCase(s)) return "";
        return s.replace('\n', ' ').replace('\r', ' ');
    }
}
