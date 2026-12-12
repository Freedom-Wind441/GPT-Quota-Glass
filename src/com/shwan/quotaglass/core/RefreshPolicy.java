package com.shwan.quotaglass.core;

/** Rules only. Platform owns clocks, alarms, jobs and user-facing labels. */
public final class RefreshPolicy {

    private static final int[] MINUTES = {5, 10, 15, 30, 60, 180, 300};

    private RefreshPolicy() {}

    public static int[] allowedMinutes() {
        return MINUTES.clone();
    }

    public static int intervalMinutes(int requested) {
        for (int value : MINUTES) if (requested == value) return requested;
        return 15;
    }

    // Preserve legacy freshness rule exactly, including unvalidated stored intervals.
    public static long staleAfterMillis(int storedInterval) {
        return Math.max(30L, (long) storedInterval * 2) * 60000L;
    }

    public static long ageMillis(long observedAt, long now) {
        if (observedAt < 0 || now < 0) throw new IllegalArgumentException("Negative timestamp");
        return now > observedAt ? now - observedAt : 0;
    }

    public static boolean stale(long observedAt, long now, int storedInterval) {
        return ageMillis(observedAt, now) > staleAfterMillis(storedInterval);
    }
}
