package com.shwan.quotaglass;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.PlanUsage;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Process-session owner: bounded results, account epochs and one physical flight per client. Pages
 * submit demand; only the latest queued daily selection is read. No views or disk writes.
 */
final class AnalysisSession {

    static final long CACHE_MS = 5 * 60 * 1000L;

    static final class Daily {

        ActivityUsage data;

        ActivityUsageClient.Outcome outcome;

        long readAt;
    }

    private static AnalysisSession instance;

    static AnalysisSession get(Context context) {
        synchronized (Vault.class) {
            if (instance == null) instance = new AnalysisSession(context.getApplicationContext());
            instance.reconcile();
            return instance;
        }
    }

    private final Context app;

    private final Handler main = new Handler(Looper.getMainLooper());

    private final Set<Runnable> observers = new LinkedHashSet<>();

    private final Daily[] daily = new Daily[8];

    private String owner, auth;
    private long generation, epoch;

    private boolean authBlocked;

    // Physical flights survive identity invalidation until their callbacks release the client.
    private ActivityUsageClient.Request dailyFlight, queuedDaily;

    private long dailyEpoch;

    ActivityUsageClient.Request pending;

    PlanUsage plan;

    long planReadAt;

    PlanUsageClient.Outcome planOutcome;

    boolean planLoading;

    private boolean planFlight, queuedPlan;
    private long planSequence, planFlightId;
    private LocalDate planDate, planAttemptDate;

    private AnalysisSession(Context app) {
        this.app = app;
        for (int i = 0; i < daily.length; i++) daily[i] = new Daily();
        reconcile();
        Store.p(app).registerOnSharedPreferenceChangeListener(identityChanged);
    }

    private final SharedPreferences.OnSharedPreferenceChangeListener identityChanged =
            (p, key) -> {
                if (key == null
                        || QuotaHistoryStore.ACCOUNT.equals(key)
                        || PreferenceKeys.SESSION.equals(key)
                        || "query_auth_state".equals(key)) {
                    synchronized (Vault.class) {
                        reconcile();
                    }
                    changed();
                }
            };

    private void clear() {
        epoch++;
        for (int i = 0; i < daily.length; i++) daily[i] = new Daily();
        plan = null;
        planReadAt = 0;
        planOutcome = null;
        pending = null;
        planLoading = false;
        planDate = null;
        planAttemptDate = null;
        queuedDaily = null;
        queuedPlan = false;
        authBlocked = false;
    }

    private void reconcile() {
        String nextOwner = Store.p(app).getString(QuotaHistoryStore.ACCOUNT, "");
        long nextGeneration = QueryState.generation(app);
        String nextAuth = Store.p(app).getString("query_auth_state", "");
        if (owner == null
                || !owner.equals(nextOwner)
                || generation != nextGeneration
                || "EXPIRED".equals(nextAuth) && !nextAuth.equals(auth)) clear();
        owner = nextOwner;
        generation = nextGeneration;
        auth = nextAuth;
    }

    long identityVersion() {
        synchronized (Vault.class) {
            reconcile();
            return epoch;
        }
    }

    static int slot(ActivityUsage.Metric metric, int days) {
        return metric.ordinal() * 2 + (days == 30 ? 1 : 0);
    }

    Daily daily(ActivityUsage.Metric metric, int days) {
        synchronized (Vault.class) {
            reconcile();
            return daily[slot(metric, days)];
        }
    }

    void observe(Runnable observer) {
        observers.add(observer);
    }

    void remove(Runnable observer) {
        observers.remove(observer);
    }

    private final Runnable notifyObservers =
            () -> {
                synchronized (Vault.class) {
                    reconcile();
                }
                for (Runnable observer : observers.toArray(new Runnable[0])) observer.run();
            };

    private void changed() {
        main.removeCallbacks(notifyObservers);
        main.post(notifyObservers);
    }

    private static boolean fresh(long readAt) {
        long age = System.currentTimeMillis() - readAt;
        return readAt > 0 && age >= 0 && age < CACHE_MS;
    }

    static boolean same(ActivityUsageClient.Request a, ActivityUsageClient.Request b) {
        return a != null
                && b != null
                && a.metric == b.metric
                && a.start.equals(b.start)
                && a.end.equals(b.end);
    }

    private static int days(ActivityUsageClient.Request request) {
        return (int) ChronoUnit.DAYS.between(request.start, request.end) + 1;
    }

    boolean waitingDaily(ActivityUsage.Metric metric, int days) {
        synchronized (Vault.class) {
            reconcile();
            return same(queuedDaily, new ActivityUsageClient.Request(metric, days));
        }
    }

    boolean waitingPlan() {
        synchronized (Vault.class) {
            reconcile();
            return queuedPlan;
        }
    }

    boolean authorizationRequired() {
        synchronized (Vault.class) {
            reconcile();
            return authBlocked || "EXPIRED".equals(auth);
        }
    }

    void stopDaily() {
        synchronized (Vault.class) {
            queuedDaily = null;
        }
    }

    void stopPlan() {
        synchronized (Vault.class) {
            queuedPlan = false;
        }
    }

    void ensureDaily(ActivityUsage.Metric metric, int days) {
        selectDaily(metric, days, false);
    }

    void loadDaily(ActivityUsage.Metric metric, int days) {
        selectDaily(metric, days, true);
    }

    private void selectDaily(ActivityUsage.Metric metric, int days, boolean force) {
        synchronized (Vault.class) {
            QuotaHistoryStore.currentAccount(app);
            reconcile();
            ActivityUsageClient.Request request = new ActivityUsageClient.Request(metric, days);
            queuedDaily = null;
            if (!force && (authBlocked || "EXPIRED".equals(auth))) return;
            if (dailyFlight != null && dailyEpoch == epoch && same(dailyFlight, request)) return;
            Daily entry = daily[slot(metric, days)];
            if (!force
                    && entry.outcome != null
                    && entry.outcome.start.equals(request.start)
                    && entry.outcome.end.equals(request.end)) {
                // Errors require explicit retry; valid empty results are cached too.
                if (entry.outcome.status != ActivityUsageClient.Status.READY || fresh(entry.readAt))
                    return;
            }
            queuedDaily = request;
            startDaily();
        }
        changed();
    }

    private void startDaily() {
        if (dailyFlight != null || queuedDaily == null) return;
        final ActivityUsageClient.Request request = queuedDaily;
        queuedDaily = null;
        dailyFlight = request;
        pending = request;
        final long token = epoch;
        dailyEpoch = token;
        ActivityUsageClient.fetch(
                app,
                request,
                result ->
                        main.post(
                                () -> {
                                    synchronized (Vault.class) {
                                        reconcile();
                                        if (dailyFlight != request) return;
                                        dailyFlight = null;
                                        if (token == epoch && pending == request) {
                                            pending = null;
                                            if (ActivityUsageClient.current(app, result)) {
                                                ActivityUsageClient.Outcome outcome = result;
                                                if (outcome.metric != request.metric
                                                        || !request.start.equals(outcome.start)
                                                        || !request.end.equals(outcome.end)
                                                        || outcome.status
                                                                        == ActivityUsageClient
                                                                                .Status.READY
                                                                && (outcome.data == null
                                                                        || outcome.data.metric
                                                                                != request.metric
                                                                        || !request.start.equals(
                                                                                outcome.data.start)
                                                                        || !request.end.equals(
                                                                                outcome.data
                                                                                        .end))) {
                                                    outcome =
                                                            new ActivityUsageClient.Outcome(
                                                                    ActivityUsageClient.Status
                                                                            .PAYLOAD,
                                                                    null,
                                                                    owner,
                                                                    generation,
                                                                    request.metric,
                                                                    request.start,
                                                                    request.end,
                                                                    ActivityUsageClient.Phase
                                                                            .FORMAT,
                                                                    result.http,
                                                                    result.bytes,
                                                                    result.readAt);
                                                }
                                                if (outcome.status
                                                                == ActivityUsageClient.Status.AUTH
                                                        || outcome.status
                                                                == ActivityUsageClient.Status
                                                                        .CANCELLED) {
                                                    clear();
                                                    authBlocked = true;
                                                }
                                                Daily entry =
                                                        daily[slot(request.metric, days(request))];
                                                entry.outcome = outcome;
                                                if (outcome.status
                                                        == ActivityUsageClient.Status.READY) {
                                                    entry.data = outcome.data;
                                                    entry.readAt = outcome.readAt;
                                                    authBlocked = false;
                                                }
                                            }
                                        }
                                        startDaily();
                                    }
                                    changed();
                                }));
    }

    void ensurePlan() {
        selectPlan(false);
    }

    void loadPlan() {
        selectPlan(true);
    }

    private void selectPlan(boolean force) {
        synchronized (Vault.class) {
            QuotaHistoryStore.currentAccount(app);
            reconcile();
            queuedPlan = false;
            if (!force && (authBlocked || "EXPIRED".equals(auth))) return;
            if (planLoading) return;
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            if (!force
                    && planOutcome != null
                    && today.equals(planAttemptDate)
                    && (planOutcome.status != PlanUsageClient.Status.READY
                            || today.equals(planDate) && fresh(planReadAt))) return;
            queuedPlan = true;
            startPlan();
        }
        changed();
    }

    private void startPlan() {
        if (planFlight || !queuedPlan) return;
        queuedPlan = false;
        planFlight = true;
        planLoading = true;
        final long token = epoch;
        final LocalDate requestedDate = LocalDate.now(ZoneOffset.UTC);
        final long flight = ++planSequence;
        planFlightId = flight;
        PlanUsageClient.fetch(
                app,
                result ->
                        main.post(
                                () -> {
                                    synchronized (Vault.class) {
                                        reconcile();
                                        if (planFlightId != flight) return;
                                        planFlightId = 0;
                                        planFlight = false;
                                        if (token == epoch
                                                && planLoading
                                                && PlanUsageClient.current(app, result)) {
                                            PlanUsageClient.Outcome outcome = result;
                                            if (outcome.status == PlanUsageClient.Status.READY
                                                    && outcome.data == null)
                                                outcome =
                                                        new PlanUsageClient.Outcome(
                                                                PlanUsageClient.Status.PAYLOAD,
                                                                null,
                                                                owner,
                                                                generation);
                                            if (outcome.status == PlanUsageClient.Status.AUTH
                                                    || outcome.status
                                                            == PlanUsageClient.Status.CANCELLED) {
                                                clear();
                                                authBlocked = true;
                                            }
                                            planLoading = false;
                                            planOutcome = outcome;
                                            planAttemptDate = requestedDate;
                                            if (outcome.status == PlanUsageClient.Status.READY) {
                                                plan = outcome.data;
                                                planReadAt = System.currentTimeMillis();
                                                planDate = requestedDate;
                                                authBlocked = false;
                                            }
                                        }
                                        startPlan();
                                    }
                                    changed();
                                }));
    }
}
