package com.shwan.quotaglass.core;

/** Per-session, per-window decisions. A reset estimate is never treated as proof of recovery. */
public final class ClaudeRecoveryPolicy {

    public static final long RETRY = 15 * 60000L;

    public static final class State {

        public final boolean lowNotified, waiting;

        public final long reset;

        public State(boolean lowNotified, boolean waiting, long reset) {
            this.lowNotified = lowNotified;
            this.waiting = waiting;
            this.reset = reset > 0 ? reset : 0;
        }
    }

    public static final class Result {

        public final State next;

        public final boolean low, recovered;

        public final long deadline;

        private Result(State next, boolean low, boolean recovered, long deadline) {
            this.next = next;
            this.low = low;
            this.recovered = recovered;
            this.deadline = deadline;
        }

        public State acceptLow() {
            return new State(true, next.waiting, next.reset);
        }
    }

    public static State empty() {
        return new State(false, false, 0);
    }

    public static Result observe(State s, double used, long reset, long now, int threshold) {
        if (s == null) throw new IllegalArgumentException("state required");
        if (!Double.isFinite(used) || used < 0 || used > 100)
            return new Result(s, false, false, deadline(s, now));
        threshold = Math.max(0, Math.min(100, threshold));
        double remaining = 100 - used;
        boolean recovered = s.waiting && remaining > 0;
        boolean low = remaining <= threshold && !s.lowNotified && !recovered;
        boolean latched = remaining > threshold ? false : s.lowNotified;
        boolean waiting = remaining == 0;
        long nextReset = waiting ? (reset > 0 ? reset : s.waiting ? s.reset : 0) : 0;
        State next = new State(latched, waiting, nextReset);
        return new Result(next, low, recovered, deadline(next, now));
    }

    private static long deadline(State s, long now) {
        if (!s.waiting || s.reset <= 0) return 0;
        return s.reset > now ? s.reset : now + RETRY;
    }

    private ClaudeRecoveryPolicy() {}
}
