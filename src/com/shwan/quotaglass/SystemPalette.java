package com.shwan.quotaglass;

import android.content.Context;
import android.content.res.Resources;
import android.os.Build;

/** Android tonal palette adapter. Reads system resources, never the wallpaper or user prefs. */
final class SystemPalette {

    final int primary, container, background, surface, foreground, muted;

    private SystemPalette(Context c, boolean dark) {
        primary =
                c.getColor(
                        dark
                                ? android.R.color.system_accent1_200
                                : android.R.color.system_accent1_600);
        container =
                c.getColor(
                        dark
                                ? android.R.color.system_accent1_700
                                : android.R.color.system_accent1_100);
        background =
                c.getColor(
                        dark
                                ? android.R.color.system_neutral1_900
                                : android.R.color.system_neutral1_10);
        surface =
                c.getColor(
                        dark
                                ? android.R.color.system_neutral1_800
                                : android.R.color.system_neutral1_50);
        foreground =
                c.getColor(
                        dark
                                ? android.R.color.system_neutral1_50
                                : android.R.color.system_neutral1_900);
        muted =
                c.getColor(
                        dark
                                ? android.R.color.system_neutral2_200
                                : android.R.color.system_neutral2_700);
    }

    static SystemPalette read(Context c, boolean dark) {
        if (Build.VERSION.SDK_INT < 31) return null;
        try {
            return new SystemPalette(c, dark);
        } catch (Resources.NotFoundException unavailable) {
            return null;
        }
    }
}
