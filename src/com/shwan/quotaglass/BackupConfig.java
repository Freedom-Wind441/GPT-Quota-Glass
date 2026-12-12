package com.shwan.quotaglass;

import com.shwan.quotaglass.core.RefreshPolicy;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Backup format 1 config contract. Validate before any durable state mutation. */
final class BackupConfig {

    static final String COLOR_SOURCE = "theme_color_source",
            CUSTOM_COLOR = "theme_custom_seed",
            MOTION = "motion_mode";

    static final Set<String> FLAGS =
            new HashSet<>(
                    Arrays.asList(
                            "poll",
                            "notify",
                            "flash",
                            "low_enabled",
                            "setup",
                            "onboarding_v20",
                            "material_auto",
                            "adaptive_enabled",
                            "consumption_alerts",
                            "periodic_broadcast"));

    static final Map<String, Integer> MAX = new HashMap<>();

    static {
        MAX.put(PreferenceKeys.FONT_MODE, 4);
        MAX.put(PreferenceKeys.LANGUAGE, 1);
        MAX.put(PreferenceKeys.THEME_MODE, 2);
        MAX.put(COLOR_SOURCE, 2);
        MAX.put(MOTION, 2);
        MAX.put("material", 2);
        MAX.put("appearance_schema", 1);
        MAX.put("glass_transparency", 100);
        MAX.put("scope", 3);
        MAX.put("scope_second", 3);
        MAX.put("widget_mode", 2);
        MAX.put("notification_mode", 2);
        MAX.put("live_mode", 2);
        MAX.put("live_style_mode", 1);
        MAX.put("low_threshold", 100);
        MAX.put("consumption_threshold", 25);
        MAX.put("consumption_mode", 2);
    }

    static boolean allowed(String key) {
        return FLAGS.contains(key)
                || MAX.containsKey(key)
                || key.equals("theme_seed")
                || key.equals(CUSTOM_COLOR)
                || intervalKey(key);
    }

    static boolean intervalKey(String key) {
        return key.equals("interval")
                || key.equals("adaptive_interval")
                || key.equals("consumption_interval")
                || key.equals("periodic_interval");
    }

    static Map<String, Object> validate(Map<String, ?> input) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, ?> entry : input.entrySet()) {
            String k = entry.getKey();
            if (!allowed(k)) continue;
            Object v = entry.getValue();
            if (FLAGS.contains(k)) {
                if (!(v instanceof Boolean))
                    throw new IllegalArgumentException("Invalid boolean preference");
                out.put(k, v);
                continue;
            }
            if (!(v instanceof Number))
                throw new IllegalArgumentException("Invalid numeric preference");
            Number n = (Number) v;
            double d = n.doubleValue();
            long l = n.longValue();
            if (!Double.isFinite(d) || d != l || l < Integer.MIN_VALUE || l > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Invalid integer preference");
            int value = (int) l;
            if (intervalKey(k)) {
                boolean valid = false;
                for (int m : RefreshPolicy.allowedMinutes()) if (value == m) valid = true;
                if (!valid) throw new IllegalArgumentException("Invalid interval");
            } else if (k.equals("consumption_threshold") && value < 1) {
                throw new IllegalArgumentException("Invalid decline threshold");
            } else if (!k.equals("theme_seed")
                    && !k.equals(CUSTOM_COLOR)
                    && (value < 0 || value > MAX.get(k)))
                throw new IllegalArgumentException("Preference out of range");
            out.put(k, value);
        }
        return Collections.unmodifiableMap(out);
    }
}
