package com.shwan.quotaglass;

import android.content.Context;

import com.shwan.quotaglass.core.PlanUsage;
import com.shwan.quotaglass.data.PlanUsageParser;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** One on-demand, read-only request. Never commits quota, credentials or history. */
final class PlanUsageClient {

    static final String PATH = "/backend-api/wham/usage/plan_limit_history?days=7";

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

    static final class Outcome {

        final Status status;

        final PlanUsage data;

        final String owner;

        final long generation;

        Outcome(Status status, PlanUsage data, String owner, long generation) {
            this.status = status;
            this.data = data;
            this.owner = owner;
            this.generation = generation;
        }
    }

    private static final AtomicBoolean busy = new AtomicBoolean();

    private static final ExecutorService worker =
            Executors.newSingleThreadExecutor(
                    r -> {
                        Thread thread = new Thread(r, "quota-plan-usage");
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

    static void fetch(Context context, Consumer<Outcome> callback) {
        Context app = context.getApplicationContext();
        final String owner;
        final long generation;
        synchronized (Vault.class) {
            owner = QuotaHistoryStore.currentAccount(app);
            generation = QueryState.generation(app);
        }
        if (!busy.compareAndSet(false, true)) {
            callback.accept(new Outcome(Status.BUSY, null, owner, generation));
            return;
        }
        worker.execute(
                () -> {
                    Status status = Status.CANCELLED;
                    PlanUsage data = null;
                    try {
                        String token;
                        synchronized (Vault.class) {
                            if (!current(
                                    app, new Outcome(Status.CANCELLED, null, owner, generation)))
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
                        try {
                            raw = QueryClient.get(PATH, token);
                        } catch (QueryClient.HttpError error) {
                            status =
                                    error.code == 401
                                            ? Status.AUTH
                                            : error.code == 403 || error.code == 404
                                                    ? Status.UNSUPPORTED
                                                    : error.code == 429
                                                            ? Status.LIMITED
                                                            : Status.NETWORK;
                            return;
                        } catch (QueryClient.PayloadTooLarge tooLarge) {
                            status = Status.PAYLOAD;
                            return;
                        } catch (Exception network) {
                            status = Status.NETWORK;
                            return;
                        }
                        try {
                            data = PlanUsageParser.parse(raw);
                            status = Status.READY;
                        } catch (Exception malformed) {
                            status = Status.PAYLOAD;
                        }
                    } finally {
                        busy.set(false);
                        callback.accept(new Outcome(status, data, owner, generation));
                    }
                });
    }
}
