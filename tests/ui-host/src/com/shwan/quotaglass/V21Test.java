package com.shwan.quotaglass;

import android.content.Context;

public class V21Test {
    static void check(boolean b, String s) {
        if (!b)
            throw new AssertionError(s);
    }

    public static void main(String[] args) {
        Context c = new Context();
        check(Store.shortTitle(c, 1).equals("5H限额"), "default 5H");
        check(Store.shortTitle(c, 2).equals("本周限额"), "default week");
        Store.p(c).edit().putLong("d1", 3600).apply();
        check(Store.shortTitle(c, 1).equals("1H限额"), "unexpected window");
        Store.p(c).edit().putLong("d2", 604800).apply();
        check(Store.title(c, 2).contains("本周限额"), "weekly title");
        check(new WidgetLayoutPolicy(259, 160, 1, true).stacked, "narrow stacks");
        check(!new WidgetLayoutPolicy(260, 160, 1, true).stacked, "wide side by side");
        check(!new WidgetLayoutPolicy(120, 80, 1, true).details, "tiny omits detail");
        check(new WidgetLayoutPolicy(120, 240, 1, true).details, "tall narrow detail");
        check(!new WidgetLayoutPolicy(320, 160, 1.5f, true).details, "scaled fonts reserve room");
        check(new WidgetLayoutPolicy(320, 200, 1, true).full, "large detail");
        int cases = 0;
        for (int w : new int[] {120, 180, 220, 259, 260, 320, 400})
            for (int h : new int[] {80, 100, 120, 180, 240, 320})
                for (float scale : new float[] {1, 1.3f, 1.5f, 2})
                    for (boolean dual : new boolean[] {false, true}) {
                        WidgetLayoutPolicy p = new WidgetLayoutPolicy(w, h, scale, dual);
                        check(!p.full || p.details, "full implies details");
                        check(!p.stacked || dual, "stacked only dual");
                        cases++;
                    }
        System.out.println(
                "PASS V0.21 naming, boundary decisions and " + cases + " size/font cases");
    }
}
