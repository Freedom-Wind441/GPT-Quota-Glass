package com.shwan.quotaglass;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/** Display projection only. Never used to decide exhaustion, recovery or accounting. */
final class ActivityUsageFormat {

    private ActivityUsageFormat() {}

    private static boolean valid(Double n) {
        return n != null && Double.isFinite(n) && n >= 0;
    }

    static String value(Double n, boolean count) {
        if (!valid(n)) return "—";
        if (count) {
            try {
                return BigDecimal.valueOf(n).toBigIntegerExact().toString();
            } catch (ArithmeticException fractional) {
                return "—";
            }
        }
        if (n > 0 && n < .1) return "<0.1";
        return rounded(n, 1);
    }

    static String compact(Double n, boolean count) {
        return value(n, count);
    }

    static String overview(Double n, boolean count) {
        return value(n, count);
    }

    static String detail(Double n, boolean count) {
        if (count || !valid(n)) return value(n, count);
        if (n > 0 && n < .01)
            return BigDecimal.valueOf(n)
                    .round(new MathContext(2, RoundingMode.HALF_UP))
                    .stripTrailingZeros()
                    .toString();
        return rounded(n, 2);
    }

    private static String rounded(double n, int places) {
        BigDecimal number = BigDecimal.valueOf(n);
        if (n >= 1e9)
            return number.round(new MathContext(4, RoundingMode.HALF_UP))
                    .stripTrailingZeros()
                    .toString();
        return number.setScale(places, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /** Remaining quota is bounded: rounded display must not assert zero or full. */
    static String percent(double n) {
        if (!Double.isFinite(n) || n < 0) return "—";
        if (n > 0 && n < .1) return "<0.1";
        String text = rounded(n, 1);
        if (n < 100 && n > 99.9 && text.equals("100")) return ">99.9";
        if (n > 100 && text.equals("100")) return ">100";
        return text;
    }

    static String chip(double n) {
        if (!Double.isFinite(n) || n < 0) return "—";
        long rounded = Math.round(n);
        if (n > 0 && rounded == 0) return "<1";
        if (n < 100 && rounded == 100) return ">99";
        return Long.toString(rounded);
    }

    /** A lower bound rounds down so display never overstates the recorded minimum. */
    static String lowerBound(double n) {
        if (!Double.isFinite(n) || n < 0) return "—";
        if (n > 0 && n < .1) return ">0";
        return "≥"
                + BigDecimal.valueOf(n)
                        .setScale(1, RoundingMode.DOWN)
                        .stripTrailingZeros()
                        .toPlainString();
    }

    static String axis(double n) {
        if (!Double.isFinite(n) || n < 0) return "—";
        BigDecimal b =
                BigDecimal.valueOf(n)
                        .round(new MathContext(3, RoundingMode.HALF_UP))
                        .stripTrailingZeros();
        return n > 0 && n < .0001 || n >= 1e6 ? b.toString() : b.toPlainString();
    }

    /** Parsed, unrounded value for deliberate inspection, not an assertion of accuracy. */
    static String raw(Double n, boolean count) {
        if (count || !valid(n)) return value(n, count);
        return n == 0 ? "0" : BigDecimal.valueOf(n).stripTrailingZeros().toString();
    }
}
