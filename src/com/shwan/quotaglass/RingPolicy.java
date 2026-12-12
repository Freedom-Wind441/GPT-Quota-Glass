package com.shwan.quotaglass;

final class RingPolicy {

    static float sweep(float value) {
        return 360 * Math.max(0, Math.min(100, value)) / 100;
    }

    static String label(boolean known, double value) {
        if (!known) return "—";
        return ActivityUsageFormat.percent(value) + "%";
    }
}
