package com.shwan.quotaglass.data;

import com.shwan.quotaglass.core.PlatformReading;
import com.shwan.quotaglass.core.QuotaMath;
import com.shwan.quotaglass.core.QuotaSnapshot;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;

/** Parse percentages only with an explicit period. Commit only after complete validation. */
public final class OpenAiUsageParser {

    public static final class ParseFailure extends Exception {

        private static final long serialVersionUID = 1L;

        public final QuotaSnapshot.Error error;

        ParseFailure(QuotaSnapshot.Error e) {
            error = e;
        }
    }

    public static final class Window {

        public final int scope;

        public final double remaining;

        public final long reset, seconds;

        public Window(int s, double r, long t, long d) {
            scope = s;
            remaining = r;
            reset = t;
            seconds = d;
        }
    }

    public static List<Window> parse(String raw) throws Exception {
        JSONObject root = new JSONObject(raw);
        JSONObject rate = root.optJSONObject("rate_limit");
        if (rate == null) throw new ParseFailure(QuotaSnapshot.Error.UNSUPPORTED);
        List<Window> out = new ArrayList<>();
        String[] keys = {"primary_window", "secondary_window"};
        for (int i = 0; i < 2; i++) {
            JSONObject w = rate.optJSONObject(keys[i]);
            if (w == null) continue;
            double used = w.getDouble("used_percent");
            Object d = w.get("limit_window_seconds"), r = w.opt("reset_at");
            if (!(d instanceof Number)
                    || ((Number) d).doubleValue() != ((Number) d).longValue()
                    || (r != null
                            && r != JSONObject.NULL
                            && (!(r instanceof Number)
                                    || ((Number) r).doubleValue() != ((Number) r).longValue())))
                throw new ParseFailure(QuotaSnapshot.Error.PAYLOAD);
            long duration = ((Number) d).longValue(),
                    reset = r == null || r == JSONObject.NULL ? 0 : ((Number) r).longValue();
            if (!Double.isFinite(used)
                    || used < 0
                    || used > 100
                    || duration <= 0
                    || duration > 31536000L
                    || reset < 0
                    || reset > 4102444800L) throw new ParseFailure(QuotaSnapshot.Error.PAYLOAD);
            out.add(new Window(i + 1, QuotaMath.remainingPercent(used), reset, duration));
        }
        if (out.isEmpty()) throw new ParseFailure(QuotaSnapshot.Error.PAYLOAD);
        return out;
    }

    /** Convert OpenAI wire data to provider-labelled, typed subscription observations. */
    public static List<PlatformReading> readings(String raw, long observedAt) throws Exception {
        List<PlatformReading> out = new ArrayList<>();
        for (Window w : parse(raw))
            out.add(
                    new PlatformReading(
                            "openai",
                            Optional.empty(),
                            "openai:codex:" + (w.scope == 1 ? "primary" : "secondary"),
                            PlatformReading.Kind.SUBSCRIPTION_REMAINING_RATIO,
                            "ratio",
                            OptionalDouble.of(w.remaining / 100),
                            OptionalLong.of(w.seconds),
                            w.reset == 0 ? OptionalLong.empty() : OptionalLong.of(w.reset * 1000),
                            OptionalLong.of(observedAt),
                            QuotaSnapshot.State.KNOWN,
                            QuotaSnapshot.Source.ACCOUNT_API,
                            QuotaSnapshot.Freshness.FRESH));
        return Collections.unmodifiableList(out);
    }

    /** Compatibility bridge for the existing Codex cache and UI. */
    public static List<QuotaSnapshot.Period> periods(String raw, long observedAt) throws Exception {
        List<QuotaSnapshot.Period> out = new ArrayList<>();
        for (PlatformReading r : readings(raw, observedAt))
            out.add(r.toQuotaPeriod("openai", "openai:codex:"));
        return Collections.unmodifiableList(out);
    }
}
