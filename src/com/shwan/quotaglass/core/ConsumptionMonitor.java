package com.shwan.quotaglass.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reducer owned by one coordinator. All time and persistence are supplied by the platform. */
public final class ConsumptionMonitor {

    // 0.1 percentage point, conservative initial resolution.
    public static final double MIN_DROP = .001;

    public static final long COOLDOWN = 300000L;

    public static final int AMOUNT = 0, TIME = 1, EITHER = 2;

    public static final class Window {

        public QuotaSnapshot.Period previous;

        public double reported, activityBaseline;
        public long reportedAt, cycle, duration, lastDeclineAt, consumedObservation;

        public boolean pendingStart;
    }

    public static final class State {

        public final Map<String, Window> windows = new LinkedHashMap<>();

        public final Map<String, ExhaustionWait.Window> exhausted = new LinkedHashMap<>();

        public boolean active, waiting = true, authenticationBlocked;
        public int quiet, failures;
        public long lastValid, lastPosted, lastAttempt, riskAttempt, retryAt;
        public long broadcastNext, broadcastAttempt, broadcastQueryAt;

        public QuotaSnapshot.Error retryError = QuotaSnapshot.Error.UNKNOWN;

        public long hardRetryAt, manualRetryAt;
    }

    public static final class Change {

        public final String id;

        public final double remaining, decline;
        public final long observed, cycle;

        public final boolean beginning;

        Change(String id, Window w) {
            this.id = id;
            remaining = w.previous.remaining.getAsDouble();
            decline = Math.max(0, w.reported - remaining) * 100;
            observed = w.previous.observedAtMillis.getAsLong();
            cycle = w.cycle;
            beginning = w.pendingStart;
        }
    }

    public static boolean usable(QuotaSnapshot.Period p) {
        return p != null
                && p.state == QuotaSnapshot.State.KNOWN
                && p.source == QuotaSnapshot.Source.ACCOUNT_API
                && p.observedAtMillis.isPresent()
                && p.durationSeconds.isPresent()
                && p.resetAtMillis.isPresent()
                && p.resetAtMillis.getAsLong() > p.observedAtMillis.getAsLong();
    }

    public static boolean comparable(QuotaSnapshot.Period a, QuotaSnapshot.Period b) {
        return usable(a)
                && usable(b)
                && a.id.equals(b.id)
                && a.durationSeconds.equals(b.durationSeconds)
                && a.resetAtMillis.equals(b.resetAtMillis)
                && b.observedAtMillis.getAsLong() > a.observedAtMillis.getAsLong();
    }

    public static void observe(State s, List<QuotaSnapshot.Period> periods, long now) {
        s.failures = 0;
        s.retryAt = 0;
        s.authenticationBlocked = false;
        s.hardRetryAt = 0;
        s.retryError = QuotaSnapshot.Error.NONE;
        boolean compared = false, drop = false, valid = false, newObservation = false;
        Set<String> present = new HashSet<>();
        for (QuotaSnapshot.Period p : periods) {
            present.add(p.id);
            if (!usable(p) || p.observedAtMillis.getAsLong() > now + 5000L) {
                s.windows.remove(p.id);
                continue;
            }
            valid = true;
            Window w = s.windows.get(p.id);
            if (w != null
                    && w.previous != null
                    && p.observedAtMillis.getAsLong() <= w.previous.observedAtMillis.getAsLong())
                continue;
            newObservation = true;
            if (w == null
                    || !comparable(w.previous, p)
                    || p.remaining.getAsDouble()
                            > w.previous.remaining.getAsDouble() + MIN_DROP / 100) {
                if (w != null
                        && w.previous == null
                        && w.cycle == p.resetAtMillis.getAsLong()
                        && w.duration == p.durationSeconds.getAsLong()
                        && p.remaining.getAsDouble() <= w.activityBaseline + MIN_DROP / 100) {
                    // Retain unannounced changes after a gap, but require another comparable
                    // observation before declaring renewed activity or notifying consumption.
                    w.previous = p;
                    w.activityBaseline = p.remaining.getAsDouble();
                    continue;
                }
                w = new Window();
                w.previous = p;
                w.reported = p.remaining.getAsDouble();
                w.activityBaseline = w.reported;
                w.cycle = p.resetAtMillis.getAsLong();
                w.duration = p.durationSeconds.getAsLong();
                w.reportedAt = now;
                s.windows.put(p.id, w);
                continue;
            }
            compared = true;
            if (w.activityBaseline - p.remaining.getAsDouble() >= MIN_DROP - 1e-12) {
                if (!s.active) w.pendingStart = true;
                w.activityBaseline = p.remaining.getAsDouble();
                w.lastDeclineAt = p.observedAtMillis.getAsLong();
                drop = true;
            }
            w.previous = p;
        }
        s.windows.keySet().retainAll(present);
        if (!newObservation && valid) return;
        if (valid) s.lastValid = now;
        if (drop) {
            s.active = true;
            s.quiet = 0;
            s.waiting = false;
        } else if (compared) {
            s.waiting = false;
            if (s.active && ++s.quiet >= 3) {
                s.active = false;
                s.quiet = 0;
            }
        } else {
            s.active = false;
            s.quiet = 0;
            s.waiting = true;
        }
    }

    public static void failure(State s, QuotaSnapshot.Error error, long now, long retryAfter) {
        s.active = false;
        s.waiting = true;
        s.quiet = 0;
        for (Window w : s.windows.values()) w.previous = null;
        s.authenticationBlocked = error == QuotaSnapshot.Error.AUTHENTICATION;
        s.failures = Math.min(8, s.failures + 1);
        long base = error == QuotaSnapshot.Error.RATE_LIMITED ? 900000L : 300000L;
        long delay = Math.min(18000000L, base * (1L << Math.min(6, s.failures - 1)));
        s.retryAt = now + Math.max(delay, Math.min(86400000L, Math.max(0, retryAfter)));
        s.retryError = error;
        s.hardRetryAt = error == QuotaSnapshot.Error.RATE_LIMITED || retryAfter > 0 ? s.retryAt : 0;
    }

    /** Explicit user requests may bypass only local network/timeout backoff. */
    public static long queryBlockedUntil(State s, boolean manual) {
        if (s.authenticationBlocked) return Long.MAX_VALUE;
        if (!manual) return Math.max(s.retryAt, s.hardRetryAt);
        boolean soft =
                s.retryError == QuotaSnapshot.Error.NETWORK
                        || s.retryError == QuotaSnapshot.Error.TIMEOUT;
        return Math.max(s.manualRetryAt, Math.max(s.hardRetryAt, soft ? 0 : s.retryAt));
    }

    public static void expire(State s, long now, int activeMinutes) {
        if (s.active && now - s.lastValid > Math.max(1800000L, activeMinutes * 180000L)) {
            s.active = false;
            s.waiting = true;
            s.quiet = 0;
            for (Window w : s.windows.values()) w.previous = null;
        }
    }

    public static List<Change> candidates(State s, double thresholdPoints, long now) {
        return candidates(s, AMOUNT, thresholdPoints, COOLDOWN, now);
    }

    public static List<Change> candidates(
            State s, int mode, double thresholdPoints, long interval, long now) {
        List<Change> out = new ArrayList<>();
        if (s.waiting || now - s.lastPosted < COOLDOWN || now - s.lastAttempt < COOLDOWN)
            return out;
        for (Map.Entry<String, Window> e : s.windows.entrySet()) {
            Window w = e.getValue();
            if (w.previous == null || !usable(w.previous)) continue;
            double delta = w.reported - w.previous.remaining.getAsDouble();
            boolean amount = delta * 100 + 1e-9 >= thresholdPoints;
            boolean timed =
                    now - w.reportedAt >= Math.max(COOLDOWN, interval)
                            && w.lastDeclineAt > w.consumedObservation;
            boolean selected = mode == TIME ? timed : mode == EITHER ? amount || timed : amount;
            if (delta >= MIN_DROP - 1e-12 && (w.pendingStart || selected))
                out.add(new Change(e.getKey(), w));
        }
        return out;
    }

    /** Only call after the platform accepted the notification. No user-read claim. */
    public static void posted(State s, List<Change> sent, long now) {
        for (Change change : sent) {
            Window w = s.windows.get(change.id);
            if (w != null && w.cycle == change.cycle) {
                w.reported = change.remaining;
                w.reportedAt = now;
                w.pendingStart = false;
                w.consumedObservation = change.observed;
            }
        }
        s.lastPosted = now;
    }

    private ConsumptionMonitor() {}
}
