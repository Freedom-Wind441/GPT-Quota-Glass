package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Bitmap;

public final class ThemeBrightnessRegression {
    public static void main(String[] args) {
        Context c = new Context();
        Store.p(c).edit().putFloat("v1", 65).apply();
        int count = 0;
        for (int base :
                new int[] {
                    0xff267a65,
                    0xff2678d6,
                    0xff8758d1,
                    0xffdf634c,
                    0xffc38a16,
                    0xffc64380,
                    0xff2d8cf7,
                    0xff81f234
                }) {
            float[] hsv = new float[3];
            Color.colorToHSV(base, hsv);
            for (float brightness : new float[] {0, .5f, 1})
                for (boolean dark : new boolean[] {false, true}) {
                    hsv[2] = brightness;
                    int selected = Color.HSVToColor(hsv);
                    ThemeColors t = new ThemeColors(selected, dark);
                    if (t.fill != selected || WidgetArt.progressColor(selected) != selected)
                        throw new AssertionError("selected brightness lost");
                    if (ThemeColors.contrast(t.onFill, t.fill) < 4.5
                            || ThemeColors.contrast(t.accent, t.card) < 4.5)
                        throw new AssertionError("text contrast");
                    if (t.dataFill() != selected)
                        throw new AssertionError("chart changed the selected color");
                    for (boolean vertical : new boolean[] {false, true}) {
                        Bitmap art = WidgetArt.bar(c, 1, vertical, selected);
                        if (art.colors.get(1) != selected)
                            throw new AssertionError("bar brightness lost");
                    }
                    count++;
                }
        }
        int previous = -1;
        for (float brightness : new float[]{.6f,.8f,1f}) {
            int color = new ThemeColors(Color.HSVToColor(new float[]{212,.82f,brightness}),false).dataFill();
            int sum = Color.red(color)+Color.green(color)+Color.blue(color);
            if (sum <= previous) throw new AssertionError("chart brightness collapsed");
            previous = sum;
        }
        System.out.println(
                "PASS "
                        + count
                        + " preset/custom x low/mid/high x light/dark production palettes; bar commands retain selected brightness, text contrast >=4.5 (host stubs)");
    }
}
