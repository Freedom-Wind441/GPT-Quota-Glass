package com.shwan.quotaglass;

import android.content.SharedPreferences;

/** Local visual selection; cancel never writes saved preferences. */
final class ColorEditSession {

    final SharedPreferences saved;

    final int original;

    final boolean hadOriginal;

    final int originalSource, originalCustom;
    final boolean hadSource, hadCustom;

    int selected;

    ColorEditSession(SharedPreferences saved) {
        this(saved, ColorPreferences.manual(saved));
    }

    ColorEditSession(SharedPreferences saved, int initial) {
        this.saved = saved;
        hadOriginal = saved.contains("theme_seed");
        original = saved.getInt("theme_seed", 0xff007aff);
        hadSource = saved.contains(ColorPreferences.SOURCE);
        hadCustom = saved.contains(ColorPreferences.CUSTOM);
        originalSource = ColorPreferences.source(saved);
        originalCustom = saved.getInt(ColorPreferences.CUSTOM, original);
        selected = initial;
    }

    boolean save() {
        // A stale panel cannot replace a later valid color submission.
        if (saved.contains("theme_seed") != hadOriginal
                || saved.getInt("theme_seed", 0xff007aff) != original
                || saved.contains(ColorPreferences.SOURCE) != hadSource
                || ColorPreferences.source(saved) != originalSource
                || saved.contains(ColorPreferences.CUSTOM) != hadCustom
                || saved.getInt(ColorPreferences.CUSTOM, original) != originalCustom) return false;
        if (saved.edit()
                .putInt("theme_seed", selected)
                .putInt(ColorPreferences.CUSTOM, selected)
                .putInt(ColorPreferences.SOURCE, ColorPreferences.CUSTOM_COLOR)
                .commit()) return true;
        // Android commit can update memory even if persistence fails.
        if (saved.getInt("theme_seed", 0xff007aff) == selected) {
            SharedPreferences.Editor e = saved.edit();
            if (hadOriginal) e.putInt("theme_seed", original);
            else e.remove("theme_seed");
            if (hadSource) e.putInt(ColorPreferences.SOURCE, originalSource);
            else e.remove(ColorPreferences.SOURCE);
            if (hadCustom) e.putInt(ColorPreferences.CUSTOM, originalCustom);
            else e.remove(ColorPreferences.CUSTOM);
            e.commit();
        }
        return false;
    }
}
