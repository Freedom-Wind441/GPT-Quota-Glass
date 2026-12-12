package com.shwan.quotaglass.data;

import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.Day;
import com.shwan.quotaglass.core.ActivityUsage.Metric;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The installed consumer client contract, validated atomically; no fabricated coverage. */
public final class ActivityUsageParser {

    private ActivityUsageParser() {}

    public static final class Invalid extends Exception {

        private static final long serialVersionUID = 1L;

        public Invalid() {
            super("Activity contract mismatch");
        }
    }

    private static String text(JSONObject object, String key) throws Exception {
        Object value = object.get(key);
        if (!(value instanceof String)) throw new Invalid();
        String s = (String) value;
        if (s.isEmpty()
                || s.length() > 160
                || s.codePoints()
                        .anyMatch(
                                c ->
                                        Character.isISOControl(c)
                                                || Character.getType(c) == Character.FORMAT))
            throw new Invalid();
        return s;
    }

    private static Double number(JSONObject object, String key, boolean nullable, boolean count)
            throws Exception {
        if (!object.has(key) || object.isNull(key)) {
            if (nullable) return null;
            throw new Invalid();
        }
        Object value = object.get(key);
        if (!(value instanceof Number)) throw new Invalid();
        double n = ((Number) value).doubleValue();
        if (!Double.isFinite(n) || n < 0 || n > 1e12 || count && Math.rint(n) != n)
            throw new Invalid();
        return n;
    }

    private static JSONArray array(JSONObject object, String key, boolean optional)
            throws Exception {
        if (optional && (!object.has(key) || object.isNull(key))) return null;
        JSONArray array = object.getJSONArray(key);
        if (array.length() > 128) throw new Invalid();
        return array;
    }

    private static Map<String, Double> rows(JSONArray rows, String key, String value, boolean count)
            throws Exception {
        if (rows == null) return null;
        Map<String, Double> values = new LinkedHashMap<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String name = text(row, key);
            Double n = number(row, value, false, count);
            // Repeated model labels can represent several server categories. Preserve their sum.
            values.put(name, values.getOrDefault(name, 0d) + n);
        }
        return values;
    }

    private static double sum(Map<String, Double> rows) {
        double total = 0;
        for (double n : rows.values()) total += n;
        return total;
    }

    public static ActivityUsage parse(String raw, Metric metric, LocalDate start, LocalDate end)
            throws Exception {
        if (raw == null
                || raw.length() > 262144
                || start == null
                || end == null
                || !(ChronoUnit.DAYS.between(start, end) == 6
                        || ChronoUnit.DAYS.between(start, end) == 29)) throw new Invalid();
        JSONObject root = new JSONObject(raw);
        Long asOf = null;
        if (root.has("data_freshness_ts") && !root.isNull("data_freshness_ts"))
            asOf = OffsetDateTime.parse(text(root, "data_freshness_ts")).toInstant().toEpochMilli();
        String units = metric == Metric.USAGE ? text(root, "units") : "count";
        JSONArray data = root.getJSONArray("data");
        if (data.length() > 30) throw new Invalid();
        Map<LocalDate, Day> days = new HashMap<>();
        for (int i = 0; i < data.length(); i++) {
            JSONObject day = data.getJSONObject(i);
            LocalDate date = LocalDate.parse(text(day, "date"));
            if (date.isBefore(start) || date.isAfter(end) || days.containsKey(date))
                throw new Invalid();
            Map<String, Map<String, Double>> groups = new LinkedHashMap<>();
            Double total = null;
            if (metric == Metric.USAGE) {
                Map<String, Double> models =
                        rows(array(day, "models", true), "model", "credits", false);
                if (models != null) {
                    groups.put("model", models);
                    total = sum(models);
                }
                JSONArray attribution = array(day, "attribution", true);
                if (attribution != null) {
                    String[] dimensions = {"thread_source", "surface", "turn_trigger"};
                    for (String dimension : dimensions) {
                        Map<String, Double> values = new LinkedHashMap<>();
                        for (int j = 0; j < attribution.length(); j++) {
                            JSONObject row = attribution.getJSONObject(j);
                            String key = text(row, dimension);
                            values.put(
                                    key,
                                    values.getOrDefault(key, 0d)
                                            + number(row, "value", false, false));
                        }
                        groups.put(dimension, values);
                    }
                }
            } else if (metric == Metric.MESSAGES) {
                Map<String, Double> models =
                        rows(array(day, "models", true), "model", "turns", true);
                Map<String, Double> clients =
                        rows(array(day, "clients", true), "client_id", "turns", true);
                if (models != null) groups.put("model", models);
                if (clients != null) groups.put("surface", clients);
                if (day.has("totals") && !day.isNull("totals"))
                    total = number(day.getJSONObject("totals"), "turns", true, true);
            } else {
                String field =
                        metric == Metric.SKILLS
                                ? "skill_usage_overviews"
                                : "plugin_usage_overviews";
                JSONArray overviews = array(day, field, true);
                // Both endpoints query only the server's top 10; never label this as all tools.
                if (overviews != null) {
                    Map<String, Double> values =
                            rows(overviews, "display_name", "invocation_counts", true);
                    groups.put("tool", values);
                    total = sum(values);
                }
            }
            days.put(date, new Day(date, total, groups));
        }
        List<Day> result = new ArrayList<>();
        for (LocalDate date = end; !date.isBefore(start); date = date.minusDays(1))
            result.add(
                    days.containsKey(date)
                            ? days.get(date)
                            : new Day(date, null, Collections.emptyMap()));
        return new ActivityUsage(metric, start, end, units, asOf, result);
    }
}
