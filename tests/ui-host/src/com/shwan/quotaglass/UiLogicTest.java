package com.shwan.quotaglass;

import android.content.Context;

public class UiLogicTest {
    static void check(boolean b, String m) {
        if (!b)
            throw new AssertionError(m);
    }

    public static void main(String[] args) {
        Context c = new Context();
        int n = 0;
        for (int first = 0; first < 4; first++)
            for (int second = 0; second < 4; second++)
                for (int mode = 0; mode < 3; mode++) {
                    Store.p(c)
                            .edit()
                            .putInt("scope", first)
                            .putInt("scope_second", second)
                            .putInt("widget_mode", mode)
                            .apply();
                    int[] s = Store.selection(c, "widget");
                    check(s.length == (mode == 2 ? 2 : 1), "count");
                    if (mode == 2)
                        check(s[0] != s[1], "duplicate");
                    check(Store.summary(c, "widget").contains("—"), "unknown");
                    n++;
                }
        Store.p(c)
                .edit()
                .putInt("scope", 1)
                .putInt("scope_second", 2)
                .putInt("widget_mode", 2)
                .putInt("notification_mode", 0)
                .putInt("live_mode", 1)
                .putFloat("v1", 75.5f)
                .putFloat("v2", 22f)
                .apply();
        check(
                Store.summary(c, "widget").contains("75.5%")
                        && Store.summary(c, "widget").contains("22%"),
                "dual values");
        check(!Store.summary(c, "notification").contains("22%"), "independent notification");
        check(!Store.summary(c, "live").contains("75.5%"), "independent live");
        int colors = 0;
        for (int hue = 0; hue < 360; hue += 5)
            for (float sat : new float[] {0, .2f, .8f, 1})
                for (float val : new float[] {0, .15f, .6f, 1})
                    for (boolean dark : new boolean[] {false, true}) {
                        int seed = android.graphics.Color.HSVToColor(new float[] {hue, sat, val});
                        ThemeColors t = new ThemeColors(seed, dark);
                        check(ThemeColors.contrast(t.accent, t.card) >= 4.5, "accent contrast");
                        check(ThemeColors.contrast(t.onAccent, t.accent) >= 4.5, "button contrast");
                        check(ThemeColors.contrast(t.fg, t.card) >= 4.5, "text contrast");
                        check(ThemeColors.contrast(t.muted, t.background) >= 4.5, "muted contrast");
                        colors++;
                    }
        System.out.println(
                "PASS "
                        + n
                        + " dual selection combinations, independent surface settings, missing values; "
                        + colors
                        + " palette contrast cases");
    }
}
