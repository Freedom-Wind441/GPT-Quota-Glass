package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Bitmap;

/** Executes production drawing commands against recording Canvas stubs; not native pixel QA. */
public final class WidgetArtTest {
    static void check(boolean v, String s) {
        if (!v)
            throw new AssertionError(s);
    }

    public static void main(String[] args) {
        Context c = new Context();
        int cases = 0;
        for (float value : new float[] {100, 65, 9, 0})
            for (boolean vertical : new boolean[] {false, true})
                for (int seed : new int[] {0xff267a65, 0xff2678d6, 0xff8758d1, 0xffdf634c}) {
                    Store.p(c).edit().putFloat("v1", value).apply();
                    Bitmap b = WidgetArt.bar(c, 1, vertical, seed);
                    check(!b.mutable, "immutable publication");
                    check(b.rectangles.size() == (value > 0 ? 2 : 1), "zero leaves neutral track");
                    if (value > 0) {
                        float[] fill = b.rectangles.get(1);
                        check(
                                Math.abs(
                                                (vertical ? fill[3] - fill[1] : fill[2])
                                                        - 96 * value / 100)
                                        < .001,
                                "remaining proportion");
                        if (vertical) {
                            check(fill[3] == 96, "fixed bottom");
                            check(
                                    Math.abs(fill[1] - 96 * (1 - value / 100)) < .001,
                                    "upper edge follows remaining");
                        }
                        check(
                                b.colors.get(1) == WidgetArt.progressColor(seed),
                                "active theme color reaches draw command");
                    }
                    cases++;
                }
        Store.p(c).edit().remove("v1").apply();
        check(
                WidgetArt.bar(c, 1, true, 0xff267a65).rectangles.size() == 1,
                "unknown has no fabricated fill");
        check(
                WidgetArt.progressColor(0xff2678d6) != WidgetArt.progressColor(0xffdf634c),
                "preset changes active color");
        System.out.println(
                "PASS "
                        + cases
                        + " production bar draw-command cases: 100/65/9/0, bottom anchor, theme colors and missing quota (HOST STUBS)");
    }
}
