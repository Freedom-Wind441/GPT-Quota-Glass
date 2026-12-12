package com.shwan.quotaglass.core;

/** Validated immutable history returned with the matching verified session result. */
public final class ClaudeHistoryBatch {

    private final int[] windows;

    private final long[] times, resets;

    private final double[] values;

    private ClaudeHistoryBatch(int[] w, long[] t, long[] r, double[] v) {
        windows = w.clone();
        times = t.clone();
        resets = r.clone();
        values = v.clone();
    }

    public static ClaudeHistoryBatch create(int[] w, long[] t, long[] r, double[] v) {
        if (w == null
                || t == null
                || r == null
                || v == null
                || w.length > 200
                || t.length != w.length
                || r.length != w.length
                || v.length != w.length) return null;
        for (int i = 0; i < w.length; i++)
            if ((w[i] != 1 && w[i] != 2)
                    || t[i] <= 0
                    || r[i] < 0
                    || !Double.isFinite(v[i])
                    || v[i] < 0
                    || v[i] > 100) return null;
        return new ClaudeHistoryBatch(w, t, r, v);
    }

    public int size() {
        return windows.length;
    }

    public int window(int i) {
        return windows[i];
    }

    public long at(int i) {
        return times[i];
    }

    public long reset(int i) {
        return resets[i];
    }

    public double used(int i) {
        return values[i];
    }
}
