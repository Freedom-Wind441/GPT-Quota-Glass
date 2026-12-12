package com.shwan.quotaglass;

import android.content.Context;
import android.content.SharedPreferences;

import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.core.QuotaSnapshot.Error;
import com.shwan.quotaglass.core.QuotaSnapshot.Period;
import com.shwan.quotaglass.core.QuotaSnapshot.State;
import com.shwan.quotaglass.data.LegacyQuotaMapper;
import com.shwan.quotaglass.repository.QuotaRepository;

import java.util.Objects;
import java.util.OptionalLong;
import java.util.function.BooleanSupplier;

/**
 * Legacy schema bridge. No surface side effects; compare/merge/write under the account lock. apply
 * is an in-memory commit with asynchronous disk persistence, not a disk transaction.
 */
final class AndroidQuotaCache implements QuotaRepository.Cache {

    private final Context context;

    private final long expectedGeneration;

    private final BooleanSupplier allowed;

    AndroidQuotaCache(Context c) {
        this(c, -1, () -> true);
    }

    AndroidQuotaCache(Context c, long expectedGeneration) {
        this(c, expectedGeneration, () -> true);
    }

    AndroidQuotaCache(Context c, long expectedGeneration, BooleanSupplier allowed) {
        context = c;
        this.expectedGeneration = expectedGeneration;
        this.allowed = Objects.requireNonNull(allowed);
    }

    public long generation() {
        if (expectedGeneration >= 0) return expectedGeneration;
        synchronized (Vault.class) {
            return QueryState.generation(context);
        }
    }

    public QuotaRepository.Receipt commit(
            long epoch, QuotaRepository.Batch incoming, Error error, long attempted) {
        synchronized (Vault.class) {
            if (!allowed.getAsBoolean() || epoch != QueryState.generation(context)) return null;
            if (error == Error.NONE
                    && (incoming == null
                            || incoming.account == null
                            || !"openai".equals(incoming.account.provider)
                            || !incoming.account.id.isPresent()
                            || !incoming.account
                                    .id
                                    .get()
                                    .equals(QuotaHistoryStore.currentAccount(context))))
                throw new IllegalArgumentException("Missing or mismatched account owner");
            QuotaSnapshot next =
                    QuotaRepository.merge(
                            Store.snapshot(context, attempted), incoming, error, attempted);
            for (Period p : next.periods)
                if (slot(p.id) < 0)
                    throw new IllegalArgumentException("Legacy cache cannot store period");
            SharedPreferences.Editor edit = Store.p(context).edit();
            if (error == Error.NONE)
                for (Period p : next.periods) {
                    int scope = slot(p.id);
                    if (scope < 0)
                        throw new IllegalArgumentException("Legacy cache cannot store period");
                    if (p.state == State.UNKNOWN && p.source == QuotaSnapshot.Source.UNKNOWN)
                        edit.remove("v" + scope)
                                .remove("r" + scope)
                                .remove("d" + scope)
                                .remove("t" + scope)
                                .remove("s" + scope);
                    else if (p.source == QuotaSnapshot.Source.ACCOUNT_API) {
                        edit.putFloat("v" + scope, (float) (p.remaining.getAsDouble() * 100));
                        putTime(edit, "r" + scope, p.resetAtMillis);
                        putTime(edit, "d" + scope, p.durationSeconds);
                        putTime(edit, "t" + scope, p.observedAtMillis);
                        edit.putString("s" + scope, "账户接口");
                    }
                }
            if (error == Error.NONE)
                edit.remove("query_error").putLong("query_success_at", attempted);
            else edit.putString("query_error", LegacyQuotaMapper.errorKey(error));
            edit.putString("query_auth_state", next.account.authentication.name())
                    .remove("query_status")
                    .putLong("query_at", attempted)
                    .apply();
            long version = QueryState.changed(context);
            QuotaHistoryStore.record(
                    context,
                    incoming == null ? null : incoming.periods,
                    attempted,
                    error != Error.NONE,
                    true);
            // Read persisted float rounding once; every recipient sees this exact immutable
            // snapshot.
            return new QuotaRepository.Receipt(epoch, version, Store.snapshot(context, attempted));
        }
    }

    static void putTime(SharedPreferences.Editor e, String key, OptionalLong v) {
        if (v.isPresent()) e.putLong(key, v.getAsLong());
        else e.remove(key);
    }

    static int slot(String id) {
        return LegacyQuotaMapper.slot(id);
    }
}
