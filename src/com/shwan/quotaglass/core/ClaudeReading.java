package com.shwan.quotaglass.core;

/** A single organization's transient consumer-subscription observation. -1 denotes unknown. */
public final class ClaudeReading {

    public final String organization;

    public final double fiveUsed, weekUsed;
    public final long fiveReset, weekReset, observedAt;

    private ClaudeReading(
            String organization,
            double fiveUsed,
            double weekUsed,
            long fiveReset,
            long weekReset,
            long observedAt) {
        this.organization = organization;
        this.fiveUsed = fiveUsed;
        this.weekUsed = weekUsed;
        this.fiveReset = fiveReset;
        this.weekReset = weekReset;
        this.observedAt = observedAt;
    }

    public static ClaudeReading create(
            String organization,
            double five,
            double week,
            long fiveReset,
            long weekReset,
            long observed) {
        if (organization == null
                || organization.trim().isEmpty()
                || organization.length() > 120
                || !valid(five)
                || !valid(week)
                || (five < 0 && week < 0)
                || observed <= 0
                || fiveReset < 0
                || weekReset < 0) return null;
        return new ClaudeReading(organization, five, week, fiveReset, weekReset, observed);
    }

    private static boolean valid(double n) {
        return Double.isFinite(n) && (n == -1 || n >= 0 && n <= 100);
    }
}
