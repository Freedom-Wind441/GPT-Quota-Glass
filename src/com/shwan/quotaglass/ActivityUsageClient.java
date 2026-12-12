package com.shwan.quotaglass;

import android.content.Context;

import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import com.shwan.quotaglass.data.ActivityUsageParser;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** On-demand read, one metric per request. No quota, credential, history or notification writes. */
final class ActivityUsageClient {

    enum Status {
        READY,
        AUTH,
        UNSUPPORTED,
        LIMITED,
        NETWORK,
        PAYLOAD,
        BUSY,
        CANCELLED
    }

    enum Phase {
        IDENTITY,
        HTTP,
        BODY,
        FORMAT,
        COMPLETE,
        BUSY
    }

    static final class Request {

        final Metric metric;

        final LocalDate start, end;

        Request(Metric metric, int days) {
            if (metric == null || days != 7 && days != 30)
                throw new IllegalArgumentException("Activity range");
            this.metric = metric;
            end = LocalDate.now(ZoneOffset.UTC);
            start = end.minusDays(days - 1);
        }
    }

    static final class Outcome {

        final Status status;

        final ActivityUsage data;

        final String owner;

        final long generation;

        final Metric metric;

        final LocalDate start, end;

        final Phase phase;

        final int http, bytes;

        final long readAt;

        Outcome(
                Status status,
                ActivityUsage data,
                String owner,
                long generation,
                Metric metric,
                LocalDate start,
                LocalDate end,
                Phase phase,
                int http,
                int bytes,
                long readAt) {
            this.status = status;
            this.data = data;
            this.owner = owner;
            this.generation = generation;
            this.metric = metric;
            this.start = start;
            this.end = end;
            this.phase = phase;
            this.http = http;
            this.bytes = bytes;
            this.readAt = readAt;
        }
    }

    private static final AtomicBoolean busy = new AtomicBoolean();

    private static final ExecutorService worker =
            Executors.newSingleThreadExecutor(
                    r -> {
                        Thread thread = new Thread(r, "quota-daily-activity");
                        thread.setDaemon(true);
                        return thread;
                    });

    static boolean current(Context context, Outcome outcome) {
        synchronized (Vault.class) {
            return outcome.generation == QueryState.generation(context)
                    && outcome.owner.equals(
                            Store.p(context).getString(QuotaHistoryStore.ACCOUNT, ""));
        }
    }

    static String path(Metric metric, LocalDate start, LocalDate end) {
        String route;
        switch (metric) {
            case USAGE:
                route = "/usage/daily-token-usage-breakdown";
                break;
            case MESSAGES:
                route = "/analytics/daily-workspace-usage-counts";
                break;
            case SKILLS:
                route = "/analytics/daily-skill-usage-metrics";
                break;
            default:
                route = "/analytics/daily-plugin-usage-metrics";
        }
        return "/backend-api/wham"
                + route
                + "?start_date="
                + start
                + "&end_date="
                + end
                + "&group_by=day"
                + (metric == Metric.USAGE ? "" : "&workspace_user=true")
                + (metric == Metric.SKILLS
                        ? "&top_skill_limit=10"
                        : metric == Metric.PLUGINS ? "&top_plugin_limit=10" : "");
    }

    static void fetch(Context context, Metric metric, int days, Consumer<Outcome> callback) {
        fetch(context, new Request(metric, days), callback);
    }

    static void fetch(Context context, Request request, Consumer<Outcome> callback) {
        Metric metric = request.metric;
        Context app = context.getApplicationContext();
        final String owner;
        final long generation;
        LocalDate end = request.end, start = request.start;
        synchronized (Vault.class) {
            owner = QuotaHistoryStore.currentAccount(app);
            generation = QueryState.generation(app);
        }
        if (!busy.compareAndSet(false, true)) {
            callback.accept(
                    new Outcome(
                            Status.BUSY,
                            null,
                            owner,
                            generation,
                            metric,
                            start,
                            end,
                            Phase.BUSY,
                            0,
                            0,
                            System.currentTimeMillis()));
            return;
        }
        worker.execute(
                () -> {
                    Status status = Status.CANCELLED;
                    Phase phase = Phase.IDENTITY;
                    ActivityUsage data = null;
                    int http = 0, bytes = 0;
                    try {
                        String token;
                        synchronized (Vault.class) {
                            if (generation != QueryState.generation(app)
                                    || !owner.equals(
                                            Store.p(app).getString(QuotaHistoryStore.ACCOUNT, "")))
                                return;
                            try {
                                token = Vault.get(app);
                            } catch (Exception unavailable) {
                                status = Status.AUTH;
                                return;
                            }
                        }
                        if (token == null || token.isEmpty()) {
                            status = Status.AUTH;
                            return;
                        }
                        String raw;
                        phase = Phase.HTTP;
                        try {
                            raw =
                                    metric == Metric.USAGE
                                            ? QueryClient.getUsageCategories(
                                                    path(metric, start, end), token)
                                            : QueryClient.get(path(metric, start, end), token);
                            http = 200;
                        } catch (QueryClient.HttpError error) {
                            http = error.code;
                            status =
                                    http == 401
                                            ? Status.AUTH
                                            : http == 403 || http == 404
                                                    ? Status.UNSUPPORTED
                                                    : http == 429 ? Status.LIMITED : Status.NETWORK;
                            return;
                        } catch (QueryClient.PayloadTooLarge large) {
                            phase = Phase.BODY;
                            status = Status.PAYLOAD;
                            return;
                        } catch (Exception network) {
                            status = Status.NETWORK;
                            return;
                        }
                        phase = Phase.FORMAT;
                        try {
                            bytes = raw == null ? 0 : raw.getBytes(StandardCharsets.UTF_8).length;
                            data = ActivityUsageParser.parse(raw, metric, start, end);
                            status = Status.READY;
                            phase = Phase.COMPLETE;
                        } catch (Exception invalid) {
                            status = Status.PAYLOAD;
                        }
                    } finally {
                        busy.set(false);
                        callback.accept(
                                new Outcome(
                                        status,
                                        data,
                                        owner,
                                        generation,
                                        metric,
                                        start,
                                        end,
                                        phase,
                                        http,
                                        bytes,
                                        System.currentTimeMillis()));
                    }
                });
    }
}
