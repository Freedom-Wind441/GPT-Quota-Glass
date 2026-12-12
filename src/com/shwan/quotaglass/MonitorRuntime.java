package com.shwan.quotaglass;

import android.content.Context;
import android.os.SystemClock;

import com.shwan.quotaglass.core.ConsumptionMonitor;
import com.shwan.quotaglass.core.ExhaustionWait;
import com.shwan.quotaglass.core.PeriodicBroadcast;
import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.core.RefreshPolicy;
import com.shwan.quotaglass.repository.QuotaRepository;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalLong;

/** Account-locked coordinator. Core owns decisions; Android owns clocks and durable state. */
final class MonitorRuntime {

    static final String ENABLED = "adaptive_enabled", ALERTS = "consumption_alerts";
    static final String INTERVAL = "adaptive_interval", THRESHOLD = "consumption_threshold";
    static final String MODE = "consumption_mode", TIME = "consumption_interval";
    static final String PERIODIC = "periodic_broadcast", PERIODIC_INTERVAL = "periodic_interval";

    static final String STATE = "monitor_state";

    static long anchorWall = System.currentTimeMillis(),
            anchorElapsed = SystemClock.elapsedRealtime();

    static long now() {
        synchronized (Vault.class) {
            return anchorWall + SystemClock.elapsedRealtime() - anchorElapsed;
        }
    }

    static boolean configured(Context c) {
        return Store.p(c).getBoolean(ENABLED, false);
    }

    static boolean enabled(Context c) {
        return configured(c) && ScheduleReceiver.enabled(c) && Vault.connected(c);
    }

    static boolean periodicEnabled(Context c) {
        return Store.p(c).getBoolean(PERIODIC, false) && ScheduleReceiver.enabled(c);
    }

    static boolean managed(Context c) {
        return enabled(c) || periodicEnabled(c);
    }

    static int periodicMinutes(Context c) {
        return RefreshPolicy.intervalMinutes(Store.p(c).getInt(PERIODIC_INTERVAL, 60));
    }

    static void periodicChanged(Context c) {
        synchronized (Vault.class) {
            ConsumptionMonitor.State s = load(c);
            s.broadcastNext =
                    Store.p(c).getBoolean(PERIODIC, false)
                            ? now() + periodicMinutes(c) * 60000L
                            : 0;
            s.broadcastAttempt = 0;
            s.broadcastQueryAt = 0;
            save(c, s);
        }
    }

    static boolean periodicAvailable(Context c) {
        try {
            return Surfaces.canPost(c, ConsumptionAlerts.PERIODIC_CHANNEL);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static long nextDeadline(Context c, long regularAt) {
        synchronized (Vault.class) {
            ConsumptionMonitor.State s = load(c);
            if (s.authenticationBlocked
                    || "EXPIRED".equals(Store.p(c).getString("query_auth_state", "")))
                return Long.MAX_VALUE;
            long target = regularAt;
            if (ExhaustionWait.waiting(s)) {
                long due = ExhaustionWait.nextCheck(s, ScheduleReceiver.interval(c) * 60000L);
                long logical = due <= now() ? now() + ConsumptionMonitor.COOLDOWN : due;
                return System.currentTimeMillis()
                        + Math.max(logical - now(), Math.max(0, s.retryAt - now()));
            }
            if (periodicEnabled(c) && periodicAvailable(c)) {
                if (s.broadcastNext <= 0) {
                    PeriodicBroadcast.initialize(s, now(), periodicMinutes(c) * 60000L);
                    save(c, s);
                }
                long due = queryDeadline(c, s);
                // A queued/offline query must not turn an overdue report into an alarm loop.
                long logical = due <= now() ? now() + ConsumptionMonitor.COOLDOWN : due;
                target =
                        Math.min(target, System.currentTimeMillis() + Math.max(1, logical - now()));
            }
            long wait = Math.max(0, s.retryAt - now());
            return Math.max(target, System.currentTimeMillis() + wait);
        }
    }

    static boolean reportQueryDue(Context c) {
        synchronized (Vault.class) {
            ConsumptionMonitor.State s = load(c);
            if (ExhaustionWait.waiting(s))
                return ExhaustionWait.nextCheck(s, ScheduleReceiver.interval(c) * 60000L) <= now();
            return periodicEnabled(c)
                    && periodicAvailable(c)
                    && s.broadcastNext > 0
                    && queryDeadline(c, s) <= now();
        }
    }

    private static long queryDeadline(Context c, ConsumptionMonitor.State s) {
        int interval = enabled(c) && s.active ? activeInterval(c) : ScheduleReceiver.interval(c);
        long retrySpan = Math.min(periodicMinutes(c), interval) * 60000L;
        return Math.max(PeriodicBroadcast.deadline(s), s.broadcastQueryAt + retrySpan);
    }

    static void reportQueryScheduled(Context c) {
        synchronized (Vault.class) {
            if (!periodicEnabled(c)) return;
            ConsumptionMonitor.State s = load(c);
            if (PeriodicBroadcast.due(s, now())) {
                s.broadcastQueryAt = now();
                save(c, s);
            }
        }
    }

    static int activeInterval(Context c) {
        return Math.min(
                ScheduleReceiver.interval(c),
                RefreshPolicy.intervalMinutes(Store.p(c).getInt(INTERVAL, 5)));
    }

    static ConsumptionMonitor.State load(Context c) {
        ConsumptionMonitor.State s = new ConsumptionMonitor.State();
        try {
            JSONObject j = new JSONObject(Store.p(c).getString(STATE, "{}"));
            if (!j.optString("account").equals(Store.p(c).getString(QuotaHistoryStore.ACCOUNT, "")))
                return s;
            JSONArray waits = j.optJSONArray("exhausted");
            if (waits != null)
                for (int i = 0; i < waits.length(); i++) {
                    JSONObject v = waits.getJSONObject(i);
                    ExhaustionWait.Window w = new ExhaustionWait.Window();
                    w.reset = v.optLong("reset");
                    w.observed = v.optLong("observed");
                    w.duration = v.optLong("duration");
                    w.recovered = v.optBoolean("recovered");
                    s.exhausted.put(v.getString("id"), w);
                }
            long at = j.optLong("saved");
            if (at > now() + 5000L) {
                // A restarted process can see a wall clock earlier than its last save.
                // Comparisons are unsafe, but a bounded outstanding retry must survive.
                s.authenticationBlocked = j.optBoolean("auth");
                s.failures = Math.max(0, Math.min(8, j.optInt("failures")));
                long retry = j.optLong("retry");
                long remaining = retry > at ? Math.min(86400000L, retry - at) : 0;
                s.retryAt = remaining > 0 ? now() + remaining : 0;
                retryMetadata(c, j, s);
                s.hardRetryAt = rebase(j.optLong("hard_retry"), at, 86400000L);
                if (s.retryError == QuotaSnapshot.Error.RATE_LIMITED && !j.has("hard_retry"))
                    s.hardRetryAt = s.retryAt;
                s.manualRetryAt = rebase(j.optLong("manual_retry"), at, 10000L);
                for (ExhaustionWait.Window w : s.exhausted.values()) w.observed = now();
                s.lastPosted = now();
                s.lastAttempt = now();
                s.broadcastNext =
                        Store.p(c).getBoolean(PERIODIC, false)
                                ? now() + periodicMinutes(c) * 60000L
                                : 0;
                save(c, s);
                return s;
            }
            s.active = j.optBoolean("active");
            s.waiting = j.optBoolean("waiting", true);
            s.authenticationBlocked = j.optBoolean("auth");
            s.quiet = j.optInt("quiet");
            s.failures = j.optInt("failures");
            s.lastValid = j.optLong("valid");
            s.lastPosted = j.optLong("posted");
            s.lastAttempt = j.optLong("attempt");
            s.retryAt = j.optLong("retry");
            retryMetadata(c, j, s);
            s.riskAttempt = j.optLong("risk_attempt");
            s.broadcastNext = j.optLong("broadcast_next");
            s.broadcastAttempt = j.optLong("broadcast_attempt");
            s.broadcastQueryAt = j.optLong("broadcast_query_at");
            JSONArray values = j.optJSONArray("windows");
            if (values != null)
                for (int i = 0; i < values.length(); i++) {
                    JSONObject v = values.getJSONObject(i);
                    ConsumptionMonitor.Window w = new ConsumptionMonitor.Window();
                    w.reported = v.getDouble("reported");
                    w.activityBaseline = v.optDouble("activity_baseline", w.reported);
                    w.cycle = v.getLong("cycle");
                    w.reportedAt = v.optLong("reported_at");
                    w.pendingStart = v.optBoolean("start");
                    w.duration = v.optLong("duration");
                    w.lastDeclineAt = v.optLong("decline_at");
                    w.consumedObservation = v.optLong("consumed_observation");
                    if (v.has("at"))
                        w.previous =
                                new QuotaSnapshot.Period(
                                        v.getString("id"),
                                        OptionalLong.of(v.getLong("duration")),
                                        OptionalDouble.of(v.getDouble("value")),
                                        OptionalLong.of(w.cycle),
                                        OptionalLong.of(v.getLong("at")),
                                        QuotaSnapshot.State.KNOWN,
                                        QuotaSnapshot.Source.ACCOUNT_API,
                                        QuotaSnapshot.Freshness.FRESH);
                    if (w.previous != null) {
                        if (w.reportedAt == 0)
                            w.reportedAt = w.previous.observedAtMillis.getAsLong();
                        if (!v.has("decline_at")
                                && w.reported - w.previous.remaining.getAsDouble()
                                        >= ConsumptionMonitor.MIN_DROP)
                            w.lastDeclineAt = w.previous.observedAtMillis.getAsLong();
                    }
                    s.windows.put(v.getString("id"), w);
                }
        } catch (Exception malformed) {
            return new ConsumptionMonitor.State();
        }
        ConsumptionMonitor.expire(s, now(), activeInterval(c));
        return s;
    }

    private static long rebase(long deadline, long saved, long limit) {
        return deadline > saved ? now() + Math.min(limit, deadline - saved) : 0;
    }

    private static void retryMetadata(Context c, JSONObject j, ConsumptionMonitor.State s) {
        try {
            s.retryError =
                    j.has("retry_error")
                            ? QuotaSnapshot.Error.valueOf(j.optString("retry_error"))
                            : Store.snapshot(c, System.currentTimeMillis()).error;
        } catch (RuntimeException damaged) {
            s.retryError = QuotaSnapshot.Error.UNKNOWN;
        }
        s.hardRetryAt = Math.max(0, j.optLong("hard_retry"));
        if (!j.has("hard_retry") && s.retryError == QuotaSnapshot.Error.RATE_LIMITED)
            s.hardRetryAt = s.retryAt;
        s.manualRetryAt = Math.max(0, j.optLong("manual_retry"));
    }

    static void save(Context c, ConsumptionMonitor.State s) {
        try {
            JSONObject j =
                    new JSONObject()
                            .put("account", QuotaHistoryStore.currentAccount(c))
                            .put("saved", now())
                            .put("active", s.active)
                            .put("waiting", s.waiting)
                            .put("auth", s.authenticationBlocked)
                            .put("quiet", s.quiet)
                            .put("failures", s.failures)
                            .put("valid", s.lastValid)
                            .put("posted", s.lastPosted)
                            .put("attempt", s.lastAttempt)
                            .put("retry", s.retryAt)
                            .put("broadcast_next", s.broadcastNext)
                            .put("broadcast_attempt", s.broadcastAttempt)
                            .put("risk_attempt", s.riskAttempt)
                            .put("broadcast_query_at", s.broadcastQueryAt)
                            .put("retry_error", s.retryError.name())
                            .put("hard_retry", s.hardRetryAt)
                            .put("manual_retry", s.manualRetryAt);
            JSONArray waits = new JSONArray();
            for (Map.Entry<String, ExhaustionWait.Window> e : s.exhausted.entrySet()) {
                ExhaustionWait.Window w = e.getValue();
                waits.put(
                        new JSONObject()
                                .put("id", e.getKey())
                                .put("reset", w.reset)
                                .put("observed", w.observed)
                                .put("duration", w.duration)
                                .put("recovered", w.recovered));
            }
            j.put("exhausted", waits);
            JSONArray values = new JSONArray();
            for (Map.Entry<String, ConsumptionMonitor.Window> e : s.windows.entrySet()) {
                ConsumptionMonitor.Window w = e.getValue();
                JSONObject v =
                        new JSONObject()
                                .put("id", e.getKey())
                                .put("reported", w.reported)
                                .put("cycle", w.cycle)
                                .put("activity_baseline", w.activityBaseline)
                                .put("reported_at", w.reportedAt)
                                .put("start", w.pendingStart)
                                .put("duration", w.duration)
                                .put("decline_at", w.lastDeclineAt)
                                .put("consumed_observation", w.consumedObservation);
                if (w.previous != null)
                    v.put("at", w.previous.observedAtMillis.getAsLong())
                            .put("duration", w.previous.durationSeconds.getAsLong())
                            .put("value", w.previous.remaining.getAsDouble());
                values.put(v);
            }
            j.put("windows", values);
            // Durable state must precede completion. Failure conservatively disables new
            // announcements.
            if (!Store.p(c).edit().putString(STATE, j.toString()).commit())
                Store.p(c).edit().putBoolean("monitor_storage_error", true).apply();
            else Store.p(c).edit().remove("monitor_storage_error").apply();
        } catch (JSONException invalid) {
            throw new IllegalStateException(invalid);
        }
    }

    static void reset(Context c) {
        resetBaselines(c);
    }

    static void resetBaselines(Context c) {
        synchronized (Vault.class) {
            ConsumptionMonitor.State s = load(c);
            s.windows.clear();
            s.active = false;
            s.waiting = true;
            s.quiet = 0;
            s.lastPosted = 0;
            save(c, s);
        }
    }

    static void clockChanged(Context c) {
        synchronized (Vault.class) {
            ConsumptionMonitor.State s = load(c);
            long remaining = Math.max(0, s.retryAt - now());
            long hardRemaining = Math.max(0, s.hardRetryAt - now()),
                    manualRemaining = Math.max(0, s.manualRetryAt - now());
            anchorWall = System.currentTimeMillis();
            anchorElapsed = SystemClock.elapsedRealtime();
            for (ExhaustionWait.Window w : s.exhausted.values()) w.observed = now();
            s.windows.clear();
            s.active = false;
            s.waiting = true;
            s.lastPosted = now();
            s.quiet = 0;
            s.lastAttempt = now();
            s.riskAttempt = 0;
            s.retryAt = now() + Math.min(86400000L, remaining);
            s.hardRetryAt = hardRemaining > 0 ? now() + Math.min(86400000L, hardRemaining) : 0;
            s.manualRetryAt = manualRemaining > 0 ? now() + Math.min(10000L, manualRemaining) : 0;
            if (Store.p(c).getBoolean(PERIODIC, false)) {
                s.broadcastNext = now() + periodicMinutes(c) * 60000L;
                s.broadcastAttempt = now();
                s.broadcastQueryAt = 0;
            }
            save(c, s);
        }
    }

    static long blockedUntil(Context c) {
        synchronized (Vault.class) {
            ConsumptionMonitor.State s = load(c);
            return s.authenticationBlocked
                            || "EXPIRED".equals(Store.p(c).getString("query_auth_state", ""))
                    ? Long.MAX_VALUE
                    : Math.max(
                            ConsumptionMonitor.queryBlockedUntil(s, false),
                            ExhaustionWait.waiting(s)
                                    ? ExhaustionWait.nextCheck(
                                            s, ScheduleReceiver.interval(c) * 60000L)
                                    : 0);
        }
    }

    static long manualBlockedUntil(Context c) {
        synchronized (Vault.class) {
            ConsumptionMonitor.State s = load(c);
            return "EXPIRED".equals(Store.p(c).getString("query_auth_state", ""))
                    ? Long.MAX_VALUE
                    : ConsumptionMonitor.queryBlockedUntil(s, true);
        }
    }

    static boolean beginQuery(Context c, boolean manual) {
        synchronized (Vault.class) {
            if ((manual ? manualBlockedUntil(c) : blockedUntil(c)) > now()) return false;
            if (manual) {
                ConsumptionMonitor.State s = load(c);
                s.manualRetryAt = now() + 10000L;
                save(c, s);
            }
            return true;
        }
    }

    static String manualWaitMessage(Context c) {
        synchronized (Vault.class) {
            long blocked = manualBlockedUntil(c);
            if (blocked == Long.MAX_VALUE) return UiStrings.t(c, "等待重新连接");
            long seconds = Math.max(0, (blocked - now() + 999) / 1000);
            if (seconds == 0) return UiStrings.t(c, "查询已暂缓，请稍后重试");
            ConsumptionMonitor.State s = load(c);
            return UiStrings.t(c, s.hardRetryAt > now() ? "服务端要求等待" : "请稍后重试")
                    + " · "
                    + seconds
                    + " "
                    + UiStrings.t(c, "秒");
        }
    }

    /**
     * Rechecked under QueryClient's account lock before HTTP; never reuses an old failure as
     * success.
     */
    static boolean scheduledQueryNeeded(Context c, long expectedAttempt) {
        synchronized (Vault.class) {
            ConsumptionMonitor.State s = load(c);
            if (ExhaustionWait.waiting(s))
                return ExhaustionWait.nextCheck(s, ScheduleReceiver.interval(c) * 60000L) <= now();
            long attempted = Store.p(c).getLong("query_at", 0);
            return attempted == 0
                    || attempted == expectedAttempt
                    || System.currentTimeMillis() - attempted >= effectiveInterval(c) * 60000L
                    || reportQueryDue(c);
        }
    }

    static int effectiveInterval(Context c) {
        synchronized (Vault.class) {
            ConsumptionMonitor.State s = load(c);
            return enabled(c) && s.active ? activeInterval(c) : ScheduleReceiver.interval(c);
        }
    }

    static String status(Context c) {
        synchronized (Vault.class) {
            if (!configured(c)) return "";
            if (!Vault.connected(c)) return "连接账户后开始监测";
            if (!ScheduleReceiver.enabled(c)) return "监测已暂停";
            ConsumptionMonitor.State s = load(c);
            if (Store.p(c).getBoolean("monitor_storage_error", false)) return "监测状态保存失败";
            if (s.authenticationBlocked
                    || "EXPIRED".equals(Store.p(c).getString("query_auth_state", "")))
                return "等待重新连接";
            if (ExhaustionWait.waiting(s)) return "额度已用尽 · 等待重置";
            if (s.retryAt > now()) return "等待重试";
            return s.waiting
                    ? "等待有效数据"
                    : s.active ? "近期有消耗 · 目标" + activeInterval(c) + "分钟检测" : "常规监测";
        }
    }

    static String homeStatus(Context c) {
        synchronized (Vault.class) {
            if (configured(c)) return status(c);
            if (!Store.p(c).getBoolean(PERIODIC, false)) return "";
            if (!Vault.connected(c)) return "连接账户后开始播报";
            if (!ScheduleReceiver.enabled(c)) return "定期播报已暂停";
            if (Store.p(c).getBoolean("monitor_storage_error", false)) return "监测状态保存失败";
            long blocked = blockedUntil(c);
            if (blocked == Long.MAX_VALUE) return "等待重新连接";
            if (blocked > now()) return "等待重试";
            if (ExhaustionWait.waiting(load(c))) return "额度已用尽 · 等待重置";
            if (!periodicAvailable(c)) return "定期播报受限";
            return "定期播报 · 目标" + periodicMinutes(c) + "分钟";
        }
    }

    static void completed(Context c, QuotaRepository.Receipt r) {
        boolean current = false;
        try {
            synchronized (Vault.class) {
                if (!QueryState.current(c, r)) return;
                current = true;
                MonitorDiagnostics.record(
                        c,
                        r.snapshot.error == QuotaSnapshot.Error.NONE
                                ? MonitorDiagnostics.Event.QUERY_SUCCESS
                                : MonitorDiagnostics.Event.QUERY_FAILURE,
                        r.snapshot.error);
                ConsumptionMonitor.State s = load(c);
                if (r.snapshot.error != QuotaSnapshot.Error.NONE) {
                    ConsumptionMonitor.failure(s, r.snapshot.error, now(), r.retryAfterMillis);
                } else if (enabled(c)) ConsumptionMonitor.observe(s, r.observations, now());
                else {
                    s.retryAt = 0;
                    s.failures = 0;
                    s.authenticationBlocked = false;
                    s.hardRetryAt = 0;
                    s.retryError = QuotaSnapshot.Error.NONE;
                }
                if (r.snapshot.error == QuotaSnapshot.Error.NONE)
                    ExhaustionWait.observe(s, r.observations, now());
                if (periodicEnabled(c))
                    PeriodicBroadcast.initialize(s, now(), periodicMinutes(c) * 60000L);
                save(c, s);
                QuotaRecovery.publish(c, r, s);
                if (managed(c)
                        && !ExhaustionWait.waiting(s)
                        && !(ConsumptionAlerts.postedGeneration == r.generation
                                && ConsumptionAlerts.postedVersion == r.version)) {
                    List<ConsumptionMonitor.Change> changes =
                            enabled(c)
                                            && r.snapshot.error == QuotaSnapshot.Error.NONE
                                            && Store.p(c).getBoolean(ALERTS, false)
                                            && !Store.p(c)
                                                    .getBoolean("monitor_storage_error", false)
                                    ? ConsumptionMonitor.candidates(
                                            s,
                                            Store.p(c).getInt(MODE, 0),
                                            Store.p(c).getInt(THRESHOLD, 5),
                                            RefreshPolicy.intervalMinutes(
                                                            Store.p(c).getInt(TIME, 5))
                                                    * 60000L,
                                            now())
                                    : Collections.emptyList();
                    ConsumptionAlerts.publish(
                            c,
                            r,
                            s,
                            changes,
                            periodicEnabled(c) && PeriodicBroadcast.due(s, now()));
                }
            }
        } finally {
            // Lock order: never enter the scheduler while holding the account lock.
            if (current) ScheduleReceiver.completed(c);
        }
    }

    private MonitorRuntime() {}
}
