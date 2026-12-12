package com.shwan.quotaglass;

import android.content.Context;
import android.os.SystemClock;
import android.util.Base64;

import com.shwan.quotaglass.core.ExhaustionWait;
import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.data.OpenAiUsageParser;
import com.shwan.quotaglass.repository.QuotaRepository;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.text.SimpleDateFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;

import javax.net.ssl.HttpsURLConnection;

public final class QueryClient {

    static final Object LOCK = new Object();

    private static final Object FLIGHTS = new Object();

    private static final Map<Long, Flight> flights = new HashMap<>();

    private static long announcedGeneration = -1, announcedVersion = -1;

    private static final class Flight {

        final long epoch;

        boolean done, cancelled, rebound;

        QuotaRepository.Receipt receipt;

        RuntimeException failure;

        Flight(long epoch) {
            this.epoch = epoch;
        }
    }

    static String get(String path, String token) throws Exception {
        return get(null, 0, path, token);
    }

    static String getUsageCategories(String path, String token) throws Exception {
        return get(null, 0, path, token, true);
    }

    private static String get(Context c, long epoch, String path, String token) throws Exception {
        return get(c, epoch, path, token, false);
    }

    private static String get(Context c, long epoch, String path, String token, boolean categories)
            throws Exception {
        long started = SystemClock.elapsedRealtime();
        MonitorDiagnostics.Phase phase = MonitorDiagnostics.Phase.CONNECT;
        int status = 0;
        QuotaSnapshot.Error error = QuotaSnapshot.Error.NONE;
        HttpsURLConnection h =
                (HttpsURLConnection) new URI("https://chatgpt.com" + path).toURL().openConnection();
        h.setInstanceFollowRedirects(false);
        h.setConnectTimeout(8000);
        h.setReadTimeout(8000);
        h.setRequestProperty("Authorization", "Bearer " + token);
        h.setRequestProperty("Accept", "application/json");
        h.setRequestProperty("User-Agent", "QuotaGlass/" + BuildIdentity.version(c));
        if (categories) h.setRequestProperty("x-openai-codex-usage-categories", "1");
        try {
            String[] parts = token.split("\\.");
            if (parts.length > 1) {
                JSONObject claims =
                        new JSONObject(
                                new String(
                                        Base64.decode(
                                                parts[1],
                                                Base64.URL_SAFE
                                                        | Base64.NO_WRAP
                                                        | Base64.NO_PADDING),
                                        "UTF-8"));
                JSONObject auth = claims.optJSONObject("https://api.openai.com/auth");
                if (auth != null) {
                    String id = auth.optString("chatgpt_account_id", "");
                    if (id.matches("[A-Za-z0-9_-]{1,128}"))
                        h.setRequestProperty("ChatGPT-Account-Id", id);
                }
            }
        } catch (Exception ignored) {
            Diagnostics.failure("QueryClient-fallback", ignored);
        }
        try {
            h.connect();
            phase = MonitorDiagnostics.Phase.RESPONSE;
            int code = h.getResponseCode();
            status = code;
            if (code != 200) throw new HttpError(code, retryAfter(h.getHeaderField("Retry-After")));
            phase = MonitorDiagnostics.Phase.BODY;
            try (InputStream in = h.getInputStream();
                    ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] b = new byte[4096];
                int n;
                while ((n = in.read(b)) != -1) {
                    out.write(b, 0, n);
                    if (out.size() > 262144) throw new PayloadTooLarge();
                }
                phase = MonitorDiagnostics.Phase.COMPLETE;
                return out.toString("UTF-8");
            }
        } catch (Exception failure) {
            error = classify(failure);
            throw failure;
        } finally {
            try {
                h.disconnect();
            } catch (RuntimeException ignored) {
                Diagnostics.failure("QueryClient-fallback", ignored);
            }
            if (c != null)
                MonitorDiagnostics.http(
                        c,
                        epoch,
                        path.contains("/wham/")
                                ? MonitorDiagnostics.Endpoint.WHAM
                                : MonitorDiagnostics.Endpoint.CODEX,
                        phase,
                        status,
                        started,
                        error);
        }
    }

    static class HttpError extends Exception {

        private static final long serialVersionUID = 1L;

        final int code;

        final long retryAfterMillis;

        HttpError(int c) {
            this(c, 0);
        }

        HttpError(int c, long delay) {
            super("HTTP " + c);
            code = c;
            retryAfterMillis = delay;
        }
    }

    static long retryAfter(String value) {
        if (value == null) return 0;
        try {
            return Math.min(
                    86400000L, Math.min(86400L, Math.max(0, Long.parseLong(value.trim()))) * 1000L);
        } catch (NumberFormatException date) {
            try {
                SimpleDateFormat f =
                        new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);
                f.setLenient(false);
                return Math.min(
                        86400000L,
                        Math.max(0, f.parse(value).getTime() - System.currentTimeMillis()));
            } catch (Exception malformed) {
                return 0;
            }
        }
    }

    public static QuotaRepository.Receipt query(Context c, boolean announce) {
        return queryIf(c, announce, () -> true);
    }

    static QuotaRepository.Receipt queryIf(Context c, boolean announce, BooleanSupplier allowed) {
        return queryIf(c, announce, allowed, false, true);
    }

    public static QuotaRepository.Receipt queryManual(Context c, boolean announce) {
        return queryIf(c, announce, () -> true, true, true);
    }

    private static QuotaRepository.Receipt queryIf(
            Context c,
            boolean announce,
            BooleanSupplier allowed,
            boolean manual,
            boolean retryCancelled) {
        final long epoch;
        synchronized (Vault.class) {
            epoch = QueryState.generation(c);
        }
        final Flight flight;
        final boolean leader;
        synchronized (FLIGHTS) {
            Flight current = flights.get(epoch);
            leader = current == null;
            flight = leader ? new Flight(epoch) : current;
            if (leader) flights.put(epoch, flight);
        }
        if (leader) {
            try {
                if (allowed.getAsBoolean()) {
                    flight.receipt = executeQuery(c, flight, allowed, manual);
                } else flight.cancelled = true;
            } catch (RuntimeException failure) {
                flight.failure = failure;
            } finally {
                synchronized (FLIGHTS) {
                    flight.done = true;
                    flights.remove(epoch, flight);
                    FLIGHTS.notifyAll();
                }
            }
        } else {
            synchronized (FLIGHTS) {
                while (!flight.done) {
                    try {
                        FLIGHTS.wait();
                    } catch (InterruptedException cancelled) {
                        Thread.currentThread().interrupt();
                        return null;
                    }
                }
            }
        }
        if (flight.failure != null) throw flight.failure;
        if (flight.rebound && retryCancelled && flight.receipt == null && allowed.getAsBoolean())
            return queryIf(c, announce, allowed, manual, false);
        if (!leader
                && retryCancelled
                && (flight.cancelled || manual && flight.receipt == null)
                && allowed.getAsBoolean()) {
            synchronized (Vault.class) {
                if (epoch != QueryState.generation(c)) return null;
            }
            // A joined job can be cancelled or held by background-only backoff before HTTP.
            // A live caller gets one replacement with its own admission rules, never a loop.
            return queryIf(c, announce, allowed, manual, false);
        }
        if (announce && allowed.getAsBoolean() && flight.receipt != null)
            feedback(c, flight.receipt);
        return flight.receipt;
    }

    private static QuotaRepository.Receipt executeQuery(
            Context c, Flight flight, BooleanSupplier allowed, boolean manual) {
        synchronized (LOCK) {
            synchronized (Vault.class) {
                if (!allowed.getAsBoolean()) {
                    flight.cancelled = true;
                    return null;
                }
                if (flight.epoch != QueryState.generation(c)
                        || !MonitorRuntime.beginQuery(c, manual)) return null;
                MonitorDiagnostics.record(c, MonitorDiagnostics.Event.QUERY_STARTED);
                Surfaces.attempt("live query state", () -> SystemSurfaces.querying(c));
            }
            final QuotaSnapshot.Account owner;
            synchronized (Vault.class) {
                if (flight.epoch != QueryState.generation(c)) return null;
                owner =
                        new QuotaSnapshot.Account(
                                "openai",
                                Optional.of(QuotaHistoryStore.currentAccount(c)),
                                QuotaSnapshot.Authentication.CONNECTED_UNVERIFIED);
            }
            final String[] credential = new String[1];
            QuotaRepository repo =
                    new QuotaRepository(
                            new CodexQuotaProvider(
                                    () -> {
                                        final String token;
                                        synchronized (Vault.class) {
                                            // Never borrow a new session for an old flight.
                                            if (flight.epoch != QueryState.generation(c))
                                                throw new IllegalStateException(
                                                        "Query account changed");
                                            token = Vault.get(c);
                                            credential[0] = token;
                                        }
                                        try {
                                            return get(
                                                    c,
                                                    flight.epoch,
                                                    "/backend-api/wham/usage",
                                                    token);
                                        } catch (HttpError e) {
                                            if (e.code == 404)
                                                return get(
                                                        c,
                                                        flight.epoch,
                                                        "/backend-api/codex/usage",
                                                        token);
                                            throw e;
                                        }
                                    },
                                    e ->
                                            new QuotaRepository.Failure(
                                                    classify(e),
                                                    e instanceof HttpError
                                                            ? ((HttpError) e).retryAfterMillis
                                                            : 0),
                                    System::currentTimeMillis,
                                    owner,
                                    () ->
                                            flight.rebound =
                                                    CodexAccountBinding.bindVerified(
                                                            c,
                                                            credential[0],
                                                            flight.epoch,
                                                            allowed)),
                            new AndroidQuotaCache(c, flight.epoch, allowed),
                            System::currentTimeMillis);
            QuotaRepository.Receipt receipt = repo.query();
            if (receipt != null)
                Surfaces.attempt("monitor completion", () -> MonitorRuntime.completed(c, receipt));
            publish(c, receipt, false);
            return receipt;
        }
    }

    static QuotaSnapshot.Error classify(Exception e) {
        if (e instanceof HttpError) {
            int code = ((HttpError) e).code;
            return code == 401
                    ? QuotaSnapshot.Error.AUTHENTICATION
                    : code == 403
                            ? QuotaSnapshot.Error.ACCESS_BLOCKED
                            : code == 429
                                    ? QuotaSnapshot.Error.RATE_LIMITED
                                    : code == 404
                                            ? QuotaSnapshot.Error.UNSUPPORTED
                                            : QuotaSnapshot.Error.SERVER;
        }
        if (e instanceof SocketTimeoutException) return QuotaSnapshot.Error.TIMEOUT;
        if (e instanceof OpenAiUsageParser.ParseFailure)
            return ((OpenAiUsageParser.ParseFailure) e).error;
        if (e instanceof JSONException || e instanceof PayloadTooLarge)
            return QuotaSnapshot.Error.PAYLOAD;
        if (e instanceof IOException) return QuotaSnapshot.Error.NETWORK;
        // Missing credentials or local decryption failure does not prove server expiration.
        return QuotaSnapshot.Error.UNKNOWN;
    }

    static void publish(Context c, QuotaRepository.Receipt r, boolean announce) {
        synchronized (Vault.class) {
            if (!QueryState.current(c, r)) return;
            Store.withSnapshot(
                    r.snapshot,
                    () -> {
                        Surfaces.attempt("live completion", () -> SystemSurfaces.completed(c));
                        Surfaces.refresh(c);
                        if (!MonitorRuntime.managed(c)
                                && !ExhaustionWait.waiting(MonitorRuntime.load(c))
                                && !(ConsumptionAlerts.postedGeneration == r.generation
                                        && ConsumptionAlerts.postedVersion == r.version)
                                && r.snapshot.error == QuotaSnapshot.Error.NONE)
                            Surfaces.attempt("low quota alert", () -> LowAlerts.evaluate(c));
                        if (announce) Surfaces.queryResult(c, r.snapshot.error);
                        Surfaces.attempt("query UI update", () -> UiQueryTask.updated(c, r));
                    });
        }
    }

    static void feedback(Context c, QuotaRepository.Receipt r) {
        synchronized (Vault.class) {
            if (QueryState.current(c, r)
                    && (announcedGeneration != r.generation || announcedVersion != r.version)) {
                if (ExhaustionWait.waiting(MonitorRuntime.load(c))) return;
                if (ConsumptionAlerts.postedGeneration == r.generation
                        && ConsumptionAlerts.postedVersion == r.version) return;
                announcedGeneration = r.generation;
                announcedVersion = r.version;
                Store.withSnapshot(r.snapshot, () -> Surfaces.queryResult(c, r.snapshot.error));
            }
        }
    }

    public static String run(Context c, boolean announce) {
        QuotaRepository.Receipt r = query(c, announce);
        synchronized (Vault.class) {
            return QueryState.current(c, r)
                    ? FailureAdvice.message(r.snapshot.error)
                    : "账号连接已更改，本次结果已丢弃";
        }
    }

    static class PayloadTooLarge extends Exception {

        private static final long serialVersionUID = 1L;
    }
}
