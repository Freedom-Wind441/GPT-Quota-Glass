package com.shwan.quotaglass;

import android.content.Context;
import android.content.SharedPreferences;

import com.shwan.quotaglass.core.GeminiReading;
import com.shwan.quotaglass.data.GeminiWebParser;

import org.json.JSONArray;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Gemini-only observations. Browser credentials stay in the dedicated WebView process. */
final class GeminiStore {

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("gemini_observations_v1", Context.MODE_PRIVATE);
    }

    static GeminiReading current(Context context) {
        SharedPreferences prefs = preferences(context);
        String account = prefs.getString("active_account", "");
        if (new java.io.File(context.getNoBackupFilesDir(), CURRENT).exists())
            return published(context);
        return GeminiWebParser.restore(prefs.getString("snapshot_" + account, ""));
    }

    static GeminiReading published(Context context) {
        return GeminiWebParser.restore(SnapshotFile.read(context, CURRENT));
    }

    private static final String CURRENT = "gemini-current-v1.json";
    private static final String ROUTE = "gemini-usage-route-v1.txt";
    private static final int HISTORY_LIMIT = 2500;

    static String route(Context context, GeminiReading reading) {
        if (reading == null) return "";
        String prefix = reading.accountKey() + "\n";
        String saved = SnapshotFile.read(context, ROUTE);
        return saved.startsWith(prefix) ? saved.substring(prefix.length()) : "";
    }

    private static String historyFile(String key) {
        return "gemini-history-" + key + ".json";
    }

    static List<GeminiReading> observations(Context context, GeminiReading active) {
        if (active == null) return Collections.emptyList();
        List<GeminiReading> rows = new ArrayList<>();
        JSONArray stored = readArray(SnapshotFile.read(context, historyFile(active.accountKey())));
        long previous = 0;
        for (int i = 0; i < stored.length(); i++) {
            GeminiReading observation = row(stored, i, active.account);
            if (observation == null
                    || !active.account.equals(observation.account)
                    || observation.observedAt <= previous
                    || observation.observedAt > active.observedAt) continue;
            rows.add(observation);
            previous = observation.observedAt;
        }
        if (previous < active.observedAt) rows.add(active);
        return Collections.unmodifiableList(rows);
    }

    static GeminiReading previous(Context context, GeminiReading active) {
        List<GeminiReading> rows = observations(context, active);
        return rows.size() < 2 ? null : rows.get(rows.size() - 2);
    }

    static void migrate(Context context, GeminiReading active) {
        if (active == null) return;
        String path = historyFile(active.accountKey());
        if (!SnapshotFile.read(context, path).isEmpty()) return;
        JSONArray old = history(context, active.accountKey());
        if (old.length() == 0) return;
        try {
            SnapshotFile.write(context, path, compactHistory(old, active.account).toString());
        } catch (IOException error) {
            Diagnostics.failure("gemini-history-migration", error);
        }
    }

    static void save(Context context, GeminiReading reading) {
        save(context, reading, "");
    }

    static void save(Context context, GeminiReading reading, String route) {
        SharedPreferences prefs = preferences(context);
        String key = reading.accountKey();
        String snapshot = GeminiWebParser.save(reading);
        GeminiReading previous = published(context);
        if (previous != null && previous.observedAt >= reading.observedAt)
            throw new IllegalArgumentException("Out of order Gemini observation");
        String path = historyFile(key);
        String existing = SnapshotFile.read(context, path);
        JSONArray old = existing.isEmpty() ? history(context, key) : readArray(existing);
        JSONArray next = new JSONArray();
        try {
            for (int i = Math.max(0, old.length() - HISTORY_LIMIT + 1); i < old.length(); i++) {
                Object value = old.opt(i);
                if (value instanceof JSONArray) {
                    JSONArray compact = (JSONArray) value;
                    if (compact.optLong(0) < reading.observedAt) next.put(compact);
                } else {
                    GeminiReading original = row(old, i, reading.account);
                    if (original != null && original.observedAt < reading.observedAt)
                        next.put(compact(original));
                }
            }
            next.put(compact(reading));
            int first = 0;
            String encoded = next.toString();
            while (encoded.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 250_000) {
                next.remove(0);
                encoded = next.toString();
                if (++first >= HISTORY_LIMIT) throw new IOException("Gemini history size");
            }
            SnapshotFile.write(context, path, encoded);
            if (!route.isEmpty()) SnapshotFile.write(context, ROUTE, key + "\n" + route);
            SnapshotFile.write(context, CURRENT, snapshot);
        } catch (IOException error) {
            throw new IllegalStateException("Reading persistence failed", error);
        }
        prefs.edit()
                .putString("active_account", key)
                .putString("snapshot_" + key, snapshot)
                .apply();
    }

    private static JSONArray compactHistory(JSONArray old, String account) {
        JSONArray rows = new JSONArray();
        for (int i = 0; i < old.length(); i++) {
            GeminiReading reading = row(old, i, account);
            if (reading != null) rows.put(compact(reading));
        }
        return rows;
    }

    private static JSONArray compact(GeminiReading reading) {
        return new JSONArray()
                .put(reading.observedAt)
                .put(reading.tier)
                .put((Object) reading.fiveUsed)
                .put(reading.fiveReset)
                .put((Object) reading.weekUsed)
                .put(reading.weekReset);
    }

    private static GeminiReading row(JSONArray rows, int index, String account) {
        JSONArray compact = rows.optJSONArray(index);
        if (compact == null) {
            GeminiReading old = GeminiWebParser.restore(rows.optString(index));
            return old != null && account.equals(old.account) ? old : null;
        }
        if (compact.length() != 6 || compact.optLong(0) <= 0) return null;
        return new GeminiReading(
                account,
                compact.optString(1),
                used(compact, 2),
                used(compact, 4),
                Math.max(0, compact.optLong(3)),
                Math.max(0, compact.optLong(5)),
                compact.optLong(0));
    }

    private static Double used(JSONArray row, int index) {
        double value = row.optDouble(index, Double.NaN);
        return Double.isFinite(value) && value >= 0 && value <= 100 ? value : null;
    }

    private static JSONArray readArray(String raw) {
        try {
            return new JSONArray(raw);
        } catch (Exception invalid) {
            return new JSONArray();
        }
    }

    private static JSONArray history(Context context, String key) {
        try {
            return new JSONArray(preferences(context).getString("history_" + key, "[]"));
        } catch (Exception invalid) {
            return new JSONArray();
        }
    }

    static void disconnect(Context context) {
        try {
            SnapshotFile.write(context, CURRENT, "");
            SnapshotFile.write(context, ROUTE, "");
        } catch (IOException error) {
            throw new IllegalStateException("Disconnect persistence failed", error);
        }
        preferences(context).edit().remove("active_account").apply();
    }

    private GeminiStore() {}
}
