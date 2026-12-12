package com.shwan.quotaglass.data;

import com.shwan.quotaglass.core.GeminiReading;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.util.Locale;

/** Validates the bounded JSON envelope from the same-origin Gemini bridge. */
public final class GeminiWebParser {

    public static final class Failure extends Exception {

        private static final long serialVersionUID = 1L;

        public final String kind;

        public Failure(String kind) {
            super(kind);
            this.kind = kind;
        }
    }

    public static GeminiReading parse(String raw, String requestId, long observedAt)
            throws Failure {
        if (raw == null || raw.length() > 262144) throw new Failure("payload");
        try {
            JSONObject value = new JSONObject(raw);
            if (requestId == null
                    || requestId.isEmpty()
                    || !requestId.equals(value.optString("requestId"))) throw new Failure("stale");
            String kind = value.optString("kind", "payload");
            if (!"success".equals(kind)) throw new Failure(kind);
            String account = value.optString("account", "").trim().toLowerCase(Locale.ROOT);
            if (!account.matches("[^\\s@]{1,128}@[^\\s@]{1,190}")) throw new Failure("identity");
            JSONArray pools = value.getJSONArray("pools");
            Double five = null, week = null;
            long fiveReset = 0, weekReset = 0;
            String fiveLabel = "", weekLabel = "";
            boolean sawFive = false, sawWeek = false;
            for (int i = 0; i < pools.length(); i++) {
                JSONObject pool = pools.getJSONObject(i);
                String type = pool.optString("poolType");
                if ("GXU_FIVE_HOURLY".equals(type)) {
                    if (sawFive) throw new Failure("payload");
                    sawFive = true;
                    five = percent(pool);
                    fiveReset = reset(pool.optString("windowRefreshesAt"));
                    fiveLabel = label(pool);
                } else if ("GXU_WEEKLY".equals(type)) {
                    if (sawWeek) throw new Failure("payload");
                    sawWeek = true;
                    week = percent(pool);
                    weekReset = reset(pool.optString("windowRefreshesAt"));
                    weekLabel = label(pool);
                }
            }
            if (five == null && week == null) throw new Failure("unsupported");
            return new GeminiReading(
                    account,
                    value.optString("tier"),
                    five,
                    week,
                    fiveReset,
                    weekReset,
                    observedAt,
                    fiveLabel,
                    weekLabel);
        } catch (Failure failure) {
            throw failure;
        } catch (Exception invalid) {
            throw new Failure("payload");
        }
    }

    private static Double percent(JSONObject pool) throws Failure {
        Object raw = pool.opt("percentageUsed");
        if (raw == null || raw == JSONObject.NULL) return null;
        if (!(raw instanceof Number)) throw new Failure("payload");
        double fraction = ((Number) raw).doubleValue();
        if (Double.isNaN(fraction)
                || Double.isInfinite(fraction)
                || fraction < 0
                || fraction > 1
                || Double.isInfinite(fraction * 100)) throw new Failure("payload");
        return fraction * 100;
    }

    private static long reset(String text) {
        try {
            return Math.max(0, Instant.parse(text).toEpochMilli());
        } catch (Exception invalid) {
            return 0;
        }
    }

    private static String label(JSONObject pool) throws Failure {
        String text = pool.optString("resetLabel", "");
        if (text.length() > 128 || text.matches("(?s).*[\\p{Cntrl}].*"))
            throw new Failure("payload");
        return text;
    }

    public static String save(GeminiReading reading) {
        try {
            JSONObject value =
                    new JSONObject()
                            .put("account", reading.account)
                            .put("tier", reading.tier)
                            .put("observedAt", reading.observedAt);
            JSONArray pools = new JSONArray();
            pools.put(
                    savedPool("GXU_FIVE_HOURLY", reading.fiveUsed, reading.fiveReset)
                            .put("resetLabel", reading.fiveResetLabel));
            pools.put(
                    savedPool("GXU_WEEKLY", reading.weekUsed, reading.weekReset)
                            .put("resetLabel", reading.weekResetLabel));
            return value.put("pools", pools)
                    .put("requestId", "cache")
                    .put("kind", "success")
                    .toString();
        } catch (Exception invalid) {
            throw new IllegalArgumentException("Invalid Gemini reading", invalid);
        }
    }

    private static JSONObject savedPool(String type, Double used, long reset) throws Exception {
        JSONObject result =
                new JSONObject()
                        .put("poolType", type)
                        .put("percentageUsed", used == null ? JSONObject.NULL : used / 100);
        if (reset > 0) result.put("windowRefreshesAt", Instant.ofEpochMilli(reset).toString());
        return result;
    }

    public static GeminiReading restore(String raw) {
        try {
            long at = new JSONObject(raw).getLong("observedAt");
            return at > 0 ? parse(raw, "cache", at) : null;
        } catch (Exception invalid) {
            return null;
        }
    }

    private GeminiWebParser() {}
}
