package com.shwan.quotaglass;

import android.graphics.Color;

/** Exercise production foreground policy against independently composed UI surfaces. */
public final class DockAppearanceTest {
    public static void main(String[] args) {
        int count = 0;
        double minimum = 100;
        for (boolean dark : new boolean[] {false, true})
            for (int hue = 0; hue < 360; hue += 15)
                for (float saturation : new float[] {0, .25f, .65f, 1})
                    for (float value : new float[] {0, .2f, .5f, .8f, 1}) {
                        ThemeColors colors =
                                new ThemeColors(
                                        Color.HSVToColor(new float[] {hue, saturation, value}),
                                        dark);
                        for (int mode = 0; mode < 3; mode++) {
                            DockAppearance.Selection appearance =
                                    DockAppearance.selection(colors, mode);
                            int foreground = appearance.foreground;
                            float opacity = mode == 0 ? .10f : mode == 1 ? .48f : .86f;
                            if (DockAppearance.opacity(mode) != opacity)
                                throw new AssertionError("Paint contract changed");
                            if (appearance.fill != colors.fill)
                                throw new AssertionError("Dock modified the selected base color");
                            double actualMin = Double.POSITIVE_INFINITY;
                            for (int background :
                                    new int[] {colors.background, colors.card, colors.tint})
                                for (float highlight : new float[] {0, 10 / 255f}) {
                                    int surface = mix(background, appearance.fill, opacity);
                                    surface = mix(surface, 0xffffffff, highlight);
                                    double contrast = ThemeColors.contrast(foreground, surface);
                                    actualMin = Math.min(actualMin, contrast);
                                    minimum = Math.min(minimum, contrast);
                                    count++;
                                }
                            if (actualMin < 4.5) {
                                for (int candidate : new int[]{colors.fg, colors.accent, 0xffffffff, 0xff191919, 0xff000000}) {
                                    double candidateMin = Double.POSITIVE_INFINITY;
                                    for (int background : new int[]{colors.background, colors.card, colors.tint})
                                        for (float highlight : new float[]{0,10 / 255f})
                                            candidateMin = Math.min(candidateMin, ThemeColors.contrast(candidate, mix(mix(background, appearance.fill, opacity), 0xffffffff, highlight)));
                                    if (candidateMin > actualMin + 1e-9) throw new AssertionError("Dock failed to select best available foreground");
                                }
                            }
                        }
                    }
        System.out.println(
                "PASS Dock chosen fill and foreground: "
                        + count
                        + " compositions, minimum="
                        + minimum
                        + " (host color model; some combinations have less than 4.5 contrast)");
    }

    static int mix(int a, int b, float t) {
        return Color.rgb(
                Math.round(Color.red(a) * (1 - t) + Color.red(b) * t),
                Math.round(Color.green(a) * (1 - t) + Color.green(b) * t),
                Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }
}
