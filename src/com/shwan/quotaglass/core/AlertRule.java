package com.shwan.quotaglass.core;

/** A known ratio crossing the configured ratio threshold may alert once per period latch. */
public final class AlertRule {

    private AlertRule() {}

    public static boolean shouldAlert(double remaining, double threshold, boolean latched) {
        return Double.isFinite(remaining)
                && remaining >= 0
                && remaining <= 1
                && remaining <= threshold
                && !latched;
    }
}
