package com.shwan.quotaglass;

import android.content.Context;

import com.shwan.quotaglass.core.QuotaSnapshot;

/**
 * A read-only, process-local revision. No token, Activity or mutable quota store is exported.
 * Deferred consumers must run publication through runIfCurrent, not isCurrent followed by a later
 * write.
 */
public final class QuotaRevision {

    public final QuotaSnapshot snapshot;

    public final long generation, version;

    private final Context context;

    private QuotaRevision(Context context, QuotaSnapshot snapshot, long generation, long version) {
        this.context = context;
        this.snapshot = snapshot;
        this.generation = generation;
        this.version = version;
    }

    public static QuotaRevision capture(Context context) {
        Context app = context.getApplicationContext();
        synchronized (Vault.class) {
            return new QuotaRevision(
                    app,
                    Store.snapshot(app, System.currentTimeMillis()),
                    Store.frameGeneration(app),
                    Store.frameVersion(app));
        }
    }

    public boolean isCurrent() {
        synchronized (Vault.class) {
            return current();
        }
    }

    private boolean current() {
        return generation == QueryState.generation(context)
                && version == QueryState.version(context);
    }

    /**
     * True means this current callback ran without RuntimeException, never proof of system
     * delivery.
     */
    public boolean runIfCurrent(Runnable publication) {
        synchronized (Vault.class) {
            if (!current()) return false;
            final boolean[] ran = {false};
            Store.withSnapshot(
                    snapshot, () -> ran[0] = Surfaces.attempt("feature revision", publication));
            return ran[0];
        }
    }
}
