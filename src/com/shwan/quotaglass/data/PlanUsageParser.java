package com.shwan.quotaglass.data;

import com.shwan.quotaglass.core.PlanUsage;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Explicit installed-client contract; no coercion of missing values to zero. */
public final class PlanUsageParser {

    private PlanUsageParser() {}

    private static String text(JSONObject o, String key) throws Exception {
        Object value = o.get(key);
        if (!(value instanceof String)
                || ((String) value).isEmpty()
                || ((String) value).length() > 160
                || ((String) value).codePoints().anyMatch(Character::isISOControl))
            throw new Exception("Invalid text");
        return (String) value;
    }

    private static boolean flag(JSONObject o, String key) throws Exception {
        Object value = o.get(key);
        if (!(value instanceof Boolean)) throw new Exception("Invalid flag");
        return (Boolean) value;
    }

    private static Double number(JSONObject o, String key, boolean nullable) throws Exception {
        Object value = o.get(key);
        if (value == JSONObject.NULL && nullable) return null;
        if (!(value instanceof Number)) throw new Exception("Invalid number");
        double n = ((Number) value).doubleValue();
        if (!Double.isFinite(n) || n < 0 || n > 1000000000) throw new Exception("Invalid number");
        return n;
    }

    private static Long time(JSONObject o, String key, boolean nullable) throws Exception {
        if (nullable && o.get(key) == JSONObject.NULL) return null;
        return OffsetDateTime.parse(text(o, key)).toInstant().toEpochMilli();
    }

    public static PlanUsage parse(String raw) throws Exception {
        if (raw == null || raw.length() > 262144) throw new Exception("Invalid size");
        JSONObject root = new JSONObject(raw);
        Long asOf = time(root, "data_as_of", true), coverage = time(root, "coverage_start", true);
        boolean complete = flag(root, "coverage_complete");
        boolean approximate = !root.has("approximate") || flag(root, "approximate");
        Double tolerance = number(root, "boundary_tolerance_seconds", true);
        JSONArray periods = root.getJSONArray("periods");
        if (periods.length() > 512) throw new Exception("Too many periods");
        Set<String> ids = new HashSet<>();
        List<PlanUsage.Period> result = new ArrayList<>();
        Set<String> dimensions =
                new HashSet<>(Arrays.asList("thread_source", "turn_trigger", "model", "surface"));
        for (int i = 0; i < periods.length(); i++) {
            JSONObject period = periods.getJSONObject(i);
            String id = text(period, "id");
            if (!ids.add(id)) throw new Exception("Duplicate period");
            double minutes = number(period, "window_minutes", false);
            if (minutes != 300 && minutes != 10080) throw new Exception("Unsupported window");
            Map<String, Map<String, Double>> groups = null;
            if (period.get("breakdowns") != JSONObject.NULL) {
                JSONArray breakdowns = period.getJSONArray("breakdowns");
                if (breakdowns.length() > 4) throw new Exception("Too many dimensions");
                groups = new LinkedHashMap<>();
                for (int j = 0; j < breakdowns.length(); j++) {
                    JSONObject breakdown = breakdowns.getJSONObject(j);
                    String dimension = text(breakdown, "dimension");
                    if (!dimensions.contains(dimension) || groups.containsKey(dimension))
                        throw new Exception("Invalid dimension");
                    JSONArray rows = breakdown.getJSONArray("rows");
                    if (rows.length() > 128) throw new Exception("Too many rows");
                    Map<String, Double> values = new LinkedHashMap<>();
                    for (int k = 0; k < rows.length(); k++) {
                        JSONObject row = rows.getJSONObject(k);
                        String key = text(row, "key");
                        if (values.containsKey(key)) throw new Exception("Duplicate category");
                        values.put(key, number(row, "basis_points", false));
                    }
                    groups.put(dimension, values);
                }
            }
            result.add(
                    new PlanUsage.Period(
                            id,
                            text(period, "plan_type"),
                            (int) minutes,
                            time(period, "starts_at", false),
                            time(period, "ends_at", false),
                            flag(period, "accounting_complete"),
                            number(period, "used_basis_points", true),
                            groups));
        }
        result.sort(Comparator.comparingLong((PlanUsage.Period p) -> p.end).reversed());
        return new PlanUsage(asOf, coverage, complete, approximate, tolerance, result);
    }
}
