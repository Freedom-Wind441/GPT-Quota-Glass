package com.shwan.quotaglass;

import com.shwan.quotaglass.core.AlertRule;

public final class AlertPolicy {

    static boolean shouldAlert(double value, int threshold, boolean latched) {
        return AlertRule.shouldAlert(value / 100, threshold / 100.0, latched);
    }
}
