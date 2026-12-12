package com.shwan.quotaglass;

import android.content.Context;

public class V22Test {
    static void check(boolean b, String message) {
        if (!b)
            throw new AssertionError(message);
    }

    public static void main(String[] args) {
        Context c = new Context();
        Store.p(c)
                .edit()
                .putInt("live_mode", 2)
                .putInt("notification_mode", 2)
                .putFloat("v1", 68)
                .putFloat("v2", 24)
                .apply();
        check(NotificationContent.line(c, 1).equals("5H限额  剩余 68%"), "labeled 5H");
        check(NotificationContent.line(c, 2).equals("本周限额  剩余 24%"), "labeled weekly");
        String text = NotificationContent.expanded(c, "notification");
        check(
                text.indexOf("5H限额") < text.indexOf("本周限额") && text.contains("\n\n"),
                "separate blocks");
        check(NotificationContent.chip(c, 1).equals("5H68%"), "chip labeled");
        check(NotificationContent.chip(c, 2).equals("周24%"), "weekly chip");
        int cases = 0;
        for (int s : new int[] {1, 2})
            for (int value : new int[] {0, 1, 24, 99, 100}) {
                Store.p(c).edit().putFloat("v" + s, value).apply();
                check(NotificationContent.chip(c, s).length() < 7, "chip length");
                check(NotificationContent.line(c, s).contains(value + "%"), "exact value");
                cases++;
            }
        Store.p(c).edit().remove("v1").apply();
        check(NotificationContent.chip(c, 1).equals("5H—"), "unknown not zero");
        Store.p(c).edit().putInt("scope", 2).putInt("scope_second", 1).apply();
        check(NotificationContent.expanded(c, "live").startsWith("本周限额"), "selection order");
        Store.p(c).edit().putLong("d1", 86400).apply();
        check(NotificationContent.chip(c, 1) == null, "long label omitted");
        System.out.println(
                "PASS V0.22 dual rows, independent values, order, unknown and "
                        + cases
                        + " chip bounds");
    }
}
