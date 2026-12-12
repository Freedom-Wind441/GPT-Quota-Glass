package com.shwan.quotaglass.core;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Confirmed zero is a wait state. A deadline is never evidence of recovery. */
public final class ExhaustionWait {

    public static final class Window {

        public long reset, observed, duration;

        public boolean recovered;
    }

    public static void observe(
            ConsumptionMonitor.State state, List<QuotaSnapshot.Period> periods, long now) {
        Set<String> present = new HashSet<>();
        for (QuotaSnapshot.Period p : periods) {
            present.add(p.id);
            if (p.source != QuotaSnapshot.Source.ACCOUNT_API
                    || p.state != QuotaSnapshot.State.KNOWN
                    || p.freshness != QuotaSnapshot.Freshness.FRESH
                    || !p.observedAtMillis.isPresent()
                    || p.observedAtMillis.getAsLong() > now + 5000L) continue;
            Window old = state.exhausted.get(p.id);
            long at = p.observedAtMillis.getAsLong(), duration = p.durationSeconds.orElse(0);
            if (old != null && at <= old.observed) continue;
            if (old != null && old.duration != duration) {
                state.exhausted.remove(p.id);
                old = null;
            }
            if (p.remaining.getAsDouble() == 0) {
                Window w = old == null ? new Window() : old;
                w.reset = p.resetAtMillis.orElse(0);
                w.duration = duration;
                w.observed = at;
                w.recovered = false;
                state.exhausted.put(p.id, w);
            } else if (old != null) {
                old.recovered = true;
                old.observed = at;
            }
        }
        // A successful authoritative batch can remove a window; that is not a recovery.
        state.exhausted.keySet().retainAll(present);
    }

    public static boolean waiting(ConsumptionMonitor.State state) {
        for (Window w : state.exhausted.values()) if (!w.recovered) return true;
        return false;
    }

    public static long nextCheck(ConsumptionMonitor.State state, long interval) {
        long next = Long.MAX_VALUE;
        for (Window w : state.exhausted.values())
            if (!w.recovered) {
                long due =
                        w.reset > w.observed
                                ? w.reset
                                : w.observed + Math.max(ConsumptionMonitor.COOLDOWN, interval);
                next = Math.min(next, due);
            }
        return next;
    }

    private ExhaustionWait() {}
}
