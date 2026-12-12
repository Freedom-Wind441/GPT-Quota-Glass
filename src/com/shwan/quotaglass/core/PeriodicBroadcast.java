package com.shwan.quotaglass.core;

/** Independent report deadline. Query completions alone must never move the report cadence. */
public final class PeriodicBroadcast {

    public static long deadline(ConsumptionMonitor.State state) {
        if (state.broadcastNext <= 0) return 0;
        return Math.max(
                state.broadcastNext,
                Math.max(state.broadcastAttempt, state.lastPosted) + ConsumptionMonitor.COOLDOWN);
    }

    public static boolean due(ConsumptionMonitor.State state, long now) {
        long deadline = deadline(state);
        return deadline > 0 && now >= deadline;
    }

    public static void initialize(ConsumptionMonitor.State state, long now, long interval) {
        if (state.broadcastNext <= 0)
            state.broadcastNext = now + Math.max(ConsumptionMonitor.COOLDOWN, interval);
    }

    public static void accepted(ConsumptionMonitor.State state, long now, long interval) {
        long span = Math.max(ConsumptionMonitor.COOLDOWN, interval);
        long old = state.broadcastNext > 0 ? state.broadcastNext : now;
        // Coalesce missed deadlines. Never emit a backlog or let manual queries postpone reports.
        state.broadcastNext = old > now ? old : old + ((now - old) / span + 1) * span;
    }

    private PeriodicBroadcast() {}
}
