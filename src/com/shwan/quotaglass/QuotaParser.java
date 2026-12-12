package com.shwan.quotaglass;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Conservative, screen-text-only parser. Returns no record for ambiguous layouts. */
public final class QuotaParser {

    public static final class Reading {

        public final int scope;

        public final double remaining;

        public Reading(int s, double r) {
            scope = s;
            remaining = r;
        }
    }

    static final Pattern P =
            Pattern.compile("(?<![\\d.])(100(?:[.,]0+)?|[0-9]{1,2}(?:[.,][0-9]+)?)\\s*[%％]");

    public static boolean heading(String s) {
        String t = s.trim().toLowerCase(Locale.ROOT);
        return t.equals("usage")
                || t.equals("usage & billing")
                || t.equals("使用情况")
                || t.equals("使用情况与账单")
                || t.equals("用量")
                || t.equals("用量与账单");
    }

    public static List<Reading> parse(List<String> lines) {
        boolean gate = false;
        for (String s : lines) if (heading(s)) gate = true;
        if (!gate) return Collections.emptyList();
        Map<Integer, Reading> found = new LinkedHashMap<>();
        Set<Integer> bad = new HashSet<>();
        int scope = -1;
        int age = 999;
        for (int i = 0; i < lines.size(); i++) {
            String s = lines.get(i).toLowerCase(Locale.ROOT).trim();
            int detected = scopeOf(s);
            if (detected >= 0) {
                scope = detected;
                age = 0;
            } else age++;
            if (scope < 0 || age > 4) continue;
            Matcher m = P.matcher(s);
            if (!m.find()) continue;
            String number = m.group(1);
            if (m.find()) {
                bad.add(scope);
                continue;
            }
            boolean remaining = remaining(s), used = used(s);
            // Support a standalone percentage followed by a direction label; never infer direction.
            if (!remaining && !used && s.matches("[0-9.,]+\\s*[%％]")) {
                String label =
                        i + 1 < lines.size()
                                ? lines.get(i + 1).toLowerCase(Locale.ROOT).trim()
                                : "";
                if (label.length() < 32) {
                    remaining = remaining(label);
                    used = used(label);
                }
            }
            if (remaining == used) continue;
            double p = Double.parseDouble(number.replace(',', '.'));
            double r = remaining ? p : 100 - p;
            Reading prev = found.get(scope);
            if (prev != null && Math.abs(prev.remaining - r) > 0.01) bad.add(scope);
            found.put(scope, new Reading(scope, r));
        }
        List<Reading> out = new ArrayList<>();
        for (Map.Entry<Integer, Reading> e : found.entrySet())
            if (!bad.contains(e.getKey())) out.add(e.getValue());
        return out;
    }

    static boolean remaining(String s) {
        return s.contains("remaining") || s.contains("剩余") || s.contains("剩餘");
    }

    static boolean used(String s) {
        return s.contains("used") || s.contains("已用") || s.contains("已使用");
    }

    static int scopeOf(String s) {
        if (s.contains("5-hour")
                || s.contains("5 hour")
                || s.contains("five-hour")
                || s.contains("5 小时")
                || s.contains("5小时")
                || s.contains("五小时")) return 1;
        if (s.contains("weekly")
                || s.contains("week limit")
                || s.contains("每周")
                || s.contains("周额度")
                || s.contains("本周")) return 2;
        if (s.contains("monthly") || s.contains("每月") || s.contains("月度") || s.contains("本月"))
            return 3;
        return -1;
    }
}
