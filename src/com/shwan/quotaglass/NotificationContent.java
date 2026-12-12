package com.shwan.quotaglass;

import android.content.Context;

/** One unambiguous quota per line; the compact chip follows the first configured item. */
public final class NotificationContent {

    public static String line(Context c, int scope) {
        return Store.shortTitle(c, scope) + "  剩余 " + Store.value(c, scope);
    }

    public static String expanded(Context c, String surface) {
        return Store.readFrame(c, () -> expandedFrame(c, surface));
    }

    static String expandedFrame(Context c, String surface) {
        StringBuilder b = new StringBuilder();
        for (int scope : Store.selection(c, surface)) {
            if (b.length() > 0) b.append("\n\n");
            b.append(line(c, scope)).append("\n").append(Store.freshness(c, scope));
            long reset = Store.period(c, scope).resetAtMillis.orElse(0);
            if (reset > 0)
                b.append(" · ")
                        .append(
                                reset <= System.currentTimeMillis()
                                        ? "待查询确认"
                                        : "重置 " + Store.time(reset));
        }
        return b.toString();
    }

    public static String chip(Context c, int scope) {
        String label = Store.shortTitle(c, scope);
        String prefix =
                label.equals("本周限额")
                        ? "周"
                        : label.endsWith("限额") ? label.substring(0, label.length() - 2) : label;
        if (prefix.length() > 2) return null;
        String value =
                QuotaText.known(Store.period(c, scope))
                        ? ActivityUsageFormat.chip(QuotaText.percent(Store.period(c, scope))) + "%"
                        : "—";
        return prefix + value;
    }
}
