package com.shwan.quotaglass;

public final class BrightnessTest {
    public static void main(String[] args) {
        for (boolean dark : new boolean[] {false, true}) {
            int previous = -1;
            for (float value : new float[] {.1f, .3f, .6f, .9f, 1f}) {
                int seed = android.graphics.Color.HSVToColor(new float[] {210, .8f, value});
                ThemeColors t = new ThemeColors(seed, dark);
                if (t.fill != seed)
                    throw new AssertionError("brightness must survive palette generation");
                if (previous == t.tint)
                    throw new AssertionError("surface tint must respond to brightness");
                if (ThemeColors.contrast(t.onFill, t.fill) < 4.5)
                    throw new AssertionError("fill label contrast");
                previous = t.tint;
            }
        }
        System.out.println(
                "PASS brightness propagation across light/dark themes and fill label contrast");
    }
}
