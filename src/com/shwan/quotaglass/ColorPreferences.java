package com.shwan.quotaglass;

import android.content.SharedPreferences;

/** Color intent is independent of material, night mode and transient system resources. */
final class ColorPreferences {

    static final String SOURCE = "theme_color_source", CUSTOM = "theme_custom_seed";
    static final int PRESET = 0, DYNAMIC = 1, CUSTOM_COLOR = 2, DEFAULT = 0xff007aff;

    static final String[] NAMES = {"青绿", "海蓝", "紫色", "珊瑚", "琥珀", "玫红"};

    static final int[] SEEDS = {
        0xff267a65, 0xff2678d6, 0xff8758d1, 0xffdf634c, 0xffc38a16, 0xffc64380
    };

    static int source(SharedPreferences p) {
        try {
            return Math.max(0, Math.min(2, p.getInt(SOURCE, PRESET)));
        } catch (ClassCastException damaged) {
            return PRESET;
        }
    }

    static int manual(SharedPreferences p) {
        try {
            return p.getInt("theme_seed", DEFAULT);
        } catch (ClassCastException damaged) {
            return DEFAULT;
        }
    }

    static boolean preset(int seed) {
        for (int value : SEEDS) if (value == seed) return true;
        return false;
    }

    static boolean customSelected(SharedPreferences p) {
        return source(p) != DYNAMIC && (source(p) == CUSTOM_COLOR || !preset(manual(p)));
    }

    static void choosePreset(SharedPreferences p, int seed) {
        p.edit().putInt(SOURCE, PRESET).putInt("theme_seed", seed).apply();
    }

    static void chooseDynamic(SharedPreferences p) {
        p.edit().putInt(SOURCE, DYNAMIC).apply();
    }

    private ColorPreferences() {}
}
