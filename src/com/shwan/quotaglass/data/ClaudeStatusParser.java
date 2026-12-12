package com.shwan.quotaglass.data;

import org.json.JSONObject;

import java.util.OptionalDouble;
import java.util.OptionalLong;

/** Parses documented Claude Code status-line fields; no credentials or external I/O. */
public final class ClaudeStatusParser {

    public static final class Window {

        public final OptionalDouble used;

        public final OptionalLong resetMillis;

        public final boolean invalid;

        private Window(OptionalDouble used, OptionalLong resetMillis, boolean invalid) {
            this.used = used;
            this.resetMillis = resetMillis;
            this.invalid = invalid;
        }
    }

    public static final class Result {

        public final Window fiveHour, sevenDay;

        public final OptionalLong capturedAt;

        private Result(Window fiveHour, Window sevenDay, OptionalLong capturedAt) {
            this.fiveHour = fiveHour;
            this.sevenDay = sevenDay;
            this.capturedAt = capturedAt;
        }
    }

    private ClaudeStatusParser() {}

    public static Result parse(String raw) throws Exception {
        JSONObject root = new JSONObject(raw);
        JSONObject limits = root.optJSONObject("rate_limits");
        if (limits == null) throw new IllegalArgumentException("Missing rate_limits");
        OptionalLong captured = OptionalLong.empty();
        Object at = root.opt("captured_at_ms");
        if ("quota-glass-claude-statusline-v1".equals(root.optString("format"))
                && at instanceof Number) {
            double d = ((Number) at).doubleValue();
            long n = ((Number) at).longValue();
            if (Double.isFinite(d) && d == n && n > 0 && n <= 4102444800000L)
                captured = OptionalLong.of(n);
        }
        return new Result(window(limits, "five_hour"), window(limits, "seven_day"), captured);
    }

    private static Window window(JSONObject limits, String key) {
        Object raw = limits.opt(key);
        if (raw == null || raw == JSONObject.NULL)
            return new Window(OptionalDouble.empty(), OptionalLong.empty(), false);
        if (!(raw instanceof JSONObject))
            return new Window(OptionalDouble.empty(), OptionalLong.empty(), true);
        JSONObject data = (JSONObject) raw;
        Object rawUsed = data.opt("used_percentage"), rawReset = data.opt("resets_at");
        OptionalDouble used = OptionalDouble.empty();
        OptionalLong reset = OptionalLong.empty();
        boolean invalid = false;
        if (rawUsed != null && rawUsed != JSONObject.NULL) {
            if (rawUsed instanceof Number) {
                double v = ((Number) rawUsed).doubleValue();
                if (Double.isFinite(v) && v >= 0 && v <= 100) used = OptionalDouble.of(v);
                else invalid = true;
            } else invalid = true;
        }
        if (rawReset != null && rawReset != JSONObject.NULL) {
            if (rawReset instanceof Number) {
                double d = ((Number) rawReset).doubleValue();
                long v = ((Number) rawReset).longValue();
                if (Double.isFinite(d) && d == v && v > 0 && v <= 4102444800L)
                    reset = OptionalLong.of(v * 1000L);
                else invalid = true;
            } else invalid = true;
        }
        return new Window(used, reset, invalid);
    }
}
