package com.shwan.quotaglass;

import android.content.Context;

public class V12Test {
    static void check(boolean b, String m) {
        if (!b)
            throw new AssertionError(m);
    }

    public static void main(String[] a) {
        boolean latched = false;
        int alerts = 0;
        for (double v : new double[] {25, 20, 19, 5, 22, 19, 19}) {
            if (AlertPolicy.shouldAlert(v, 20, latched)) {
                alerts++;
                latched = true;
            }
            if (v > 20)
                latched = false;
        }
        check(alerts == 2, "crossing and repeat suppression");
        check(!AlertPolicy.shouldAlert(Double.NaN, 20, false), "NaN");
        check(!AlertPolicy.shouldAlert(-1, 20, false), "invalid");
        check(AlertPolicy.shouldAlert(0, 0, false), "zero threshold");
        Context c = new Context();
        check(Store.freshness(c, 1).equals("尚未取得数据"), "unknown");
        long now = System.currentTimeMillis();
        Store.p(c).edit().putLong("t1", now).apply();
        check(Store.freshness(c, 1).equals("刚更新"), "fresh");
        Store.p(c).edit().putLong("t1", now - 3600000).apply();
        check(Store.freshness(c, 1).contains("数据较旧"), "stale");
        Store.p(c).edit().putLong("query_at", now).putString("query_error", "network").apply();
        check(Store.freshness(c, 1).contains("上次记录"), "failed old record");
        Store.p(c).edit().putFloat("v1", 12).putLong("r1", now - 1).apply();
        check(Store.reset(c, 1).equals("重置时间已到") && Store.value(c, 1).equals("12%"), "reset no fabricated refill");
        System.out.println(
                "PASS V0.12 alert crossing, repeat suppression, threshold bounds, missing/fresh/stale/failure/reset states");
    }
}
