package com.shwan.quotaglass.core;

/** Domain percentages enter as 0..100; snapshots expose ratios 0..1. */
public final class QuotaMath {

    private QuotaMath() {}

    public static double requirePercent(double value) {
        if (!Double.isFinite(value) || value < 0 || value > 100)
            throw new IllegalArgumentException("Invalid percentage");
        return value;
    }

    public static double remainingPercent(double usedPercent) {
        return 100 - requirePercent(usedPercent);
    }

    public static double ratio(double remainingPercent) {
        return requirePercent(remainingPercent) / 100;
    }
}
