package com.shwan.quotaglass;

import android.content.Context;
import android.os.SystemClock;

import com.shwan.quotaglass.core.QuotaSnapshot;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Bounded local operational evidence. Never accepts raw responses, identities or exception text.
 */
final class MonitorDiagnostics {

    static final String KEY = "monitor_diagnostics";

    static final int LIMIT = 16;

    enum Event {
        QUERY_STARTED,
        QUERY_SUCCESS,
        QUERY_FAILURE,
        NOTIFICATION_ACCEPTED,
        NOTIFICATION_FAILED,
        NOTIFICATION_BLOCKED,
        HTTP_ATTEMPT
    }

    enum Endpoint {
        WHAM,
        CODEX
    }

    enum Phase {
        CONNECT,
        RESPONSE,
        BODY,
        COMPLETE
    }

    static void record(Context c, Event event) {
        record(c, event, QuotaSnapshot.Error.NONE);
    }

    static void record(Context c, Event event, QuotaSnapshot.Error error) {
        record(c, event, error, null);
    }

    static void http(
            Context c,
            long epoch,
            Endpoint endpoint,
            Phase phase,
            int status,
            long started,
            QuotaSnapshot.Error error) {
        try {
            synchronized (Vault.class) {
                if (epoch != QueryState.generation(c)) return;
                JSONObject detail =
                        new JSONObject()
                                .put("endpoint", endpoint.name())
                                .put("phase", phase.name())
                                .put("http_status", status >= 100 && status <= 599 ? status : 0)
                                .put(
                                        "duration_ms",
                                        Math.max(
                                                0,
                                                Math.min(
                                                        120000L,
                                                        SystemClock.elapsedRealtime() - started)));
                record(c, Event.HTTP_ATTEMPT, error, detail);
            }
        } catch (Exception unavailable) {
            Diagnostics.failure("MonitorDiagnostics-fallback", unavailable);
            /* Optional, fixed-enum evidence only. */
        }
    }

    private static void record(
            Context c, Event event, QuotaSnapshot.Error error, JSONObject detail) {
        try {
            synchronized (Vault.class) {
                JSONObject state = sanitized(c), counts = state.getJSONObject("counts");
                counts.put(event.name(), Math.min(1000000000L, counts.optLong(event.name()) + 1));
                JSONArray before = state.getJSONArray("events"), after = new JSONArray();
                for (int i = Math.max(0, before.length() - LIMIT + 1); i < before.length(); i++)
                    after.put(before.getJSONObject(i));
                JSONObject entry =
                        new JSONObject()
                                .put("event", event.name())
                                .put("error", error.name())
                                .put("wall", System.currentTimeMillis())
                                .put("elapsed", SystemClock.elapsedRealtime())
                                .put("planned", Math.max(0, Store.p(c).getLong("next", 0)));
                if (detail != null) {
                    entry.put("endpoint", detail.getString("endpoint"))
                            .put("phase", detail.getString("phase"))
                            .put("http_status", detail.getInt("http_status"))
                            .put("duration_ms", detail.getLong("duration_ms"));
                }
                after.put(entry);
                state.put("events", after);
                Store.p(c).edit().putString(KEY, state.toString()).apply();
            }
        } catch (Exception unavailable) {
            Diagnostics.failure("MonitorDiagnostics-fallback", unavailable);
            // Evidence is optional; it must never change a query or publication result.
        }
    }

    static JSONObject sanitized(Context c) throws JSONException {
        String raw = Store.p(c).getString(KEY, "{}");
        JSONObject before;
        try {
            before = raw.length() <= 65536 ? new JSONObject(raw) : new JSONObject();
        } catch (JSONException broken) {
            before = new JSONObject();
        }
        JSONObject after = new JSONObject(), counts = new JSONObject();
        JSONObject oldCounts = before.optJSONObject("counts");
        for (Event event : Event.values())
            counts.put(
                    event.name(),
                    oldCounts == null
                            ? 0
                            : Math.max(0, Math.min(1000000000L, oldCounts.optLong(event.name()))));
        JSONArray oldEvents = before.optJSONArray("events"), events = new JSONArray();
        if (oldEvents != null)
            for (int i = Math.max(0, oldEvents.length() - LIMIT); i < oldEvents.length(); i++) {
                try {
                    JSONObject old = oldEvents.getJSONObject(i);
                    Event event = Event.valueOf(old.getString("event"));
                    QuotaSnapshot.Error error =
                            QuotaSnapshot.Error.valueOf(old.optString("error", "NONE"));
                    JSONObject entry =
                            new JSONObject()
                                    .put("event", event.name())
                                    .put("error", error.name())
                                    .put("wall", Math.max(0, old.optLong("wall")))
                                    .put("elapsed", Math.max(0, old.optLong("elapsed")))
                                    .put("planned", Math.max(0, old.optLong("planned")));
                    if (event == Event.HTTP_ATTEMPT) {
                        Endpoint endpoint = Endpoint.valueOf(old.getString("endpoint"));
                        Phase phase = Phase.valueOf(old.getString("phase"));
                        int status = old.optInt("http_status");
                        entry.put("endpoint", endpoint.name())
                                .put("phase", phase.name())
                                .put("http_status", status >= 100 && status <= 599 ? status : 0)
                                .put(
                                        "duration_ms",
                                        Math.max(0, Math.min(120000L, old.optLong("duration_ms"))));
                    }
                    events.put(entry);
                } catch (Exception invalid) {
                    Diagnostics.failure("MonitorDiagnostics-fallback", invalid);
                    /* Ignore malformed evidence only. */
                }
            }
        return after.put("counts", counts).put("events", events);
    }

    static String report(Context c) {
        try {
            synchronized (Vault.class) {
                JSONObject state = sanitized(c);
                StringBuilder out =
                        new StringBuilder(
                                "\nN4 diagnostics (local; counters are not power measurements)");
                out.append("\nautomatic_query=")
                        .append(Store.p(c).getBoolean("poll", false))
                        .append(" adaptive=")
                        .append(MonitorRuntime.configured(c))
                        .append(" periodic=")
                        .append(Store.p(c).getBoolean(MonitorRuntime.PERIODIC, false))
                        .append("\nregular_minutes=")
                        .append(ScheduleReceiver.interval(c))
                        .append(" effective_minutes=")
                        .append(MonitorRuntime.effectiveInterval(c))
                        .append("\nstate=")
                        .append(MonitorRuntime.homeStatus(c));
                out.append("\ncounts=").append(state.getJSONObject("counts").toString());
                out.append("\nevents=").append(state.getJSONArray("events").toString());
                return out.toString();
            }
        } catch (Exception unavailable) {
            return "\nN4 diagnostics unavailable";
        }
    }

    private MonitorDiagnostics() {}
}
