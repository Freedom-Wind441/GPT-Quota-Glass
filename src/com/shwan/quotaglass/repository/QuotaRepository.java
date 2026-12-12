package com.shwan.quotaglass.repository;

import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.core.QuotaSnapshot.Account;
import com.shwan.quotaglass.core.QuotaSnapshot.Authentication;
import com.shwan.quotaglass.core.QuotaSnapshot.Error;
import com.shwan.quotaglass.core.QuotaSnapshot.Freshness;
import com.shwan.quotaglass.core.QuotaSnapshot.Period;
import com.shwan.quotaglass.core.QuotaSnapshot.State;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.Set;

/**
 * Pure coordination. Cache must atomically compare epoch, read, merge and commit. Sources are
 * called exactly once. No rendering, notifications, raw JSON or credentials.
 */
public final class QuotaRepository {

    public interface Source {

        Batch fetch(long observedAt) throws Failure;
    }

    public interface Clock {

        long now();
    }

    public interface Cache {

        long generation();

        // Return null if epoch changed. Implementations serialize merge/commit with account
        // changes.
        Receipt commit(long generation, Batch batch, Error error, long attemptedAt);
    }

    public static final class Batch {

        public final String namespace;

        public final List<Period> periods;

        public final Account account;

        public Batch(String namespace, List<Period> periods) {
            this(namespace, periods, null);
        }

        public Batch(String namespace, List<Period> periods, Account account) {
            if (Objects.requireNonNull(namespace).isEmpty())
                throw new IllegalArgumentException("Empty namespace");
            this.namespace = namespace;
            this.periods = Collections.unmodifiableList(new ArrayList<>(periods));
            this.account = account;
        }
    }

    public static final class Failure extends Exception {

        private static final long serialVersionUID = 1L;

        public final Error error;

        public final long retryAfterMillis;

        public Failure(Error error) {
            this(error, 0);
        }

        public Failure(Error error, long retryAfterMillis) {
            this.error = Objects.requireNonNull(error);
            this.retryAfterMillis = Math.max(0, retryAfterMillis);
        }
    }

    public static final class Receipt {

        public final long generation, version;

        public final QuotaSnapshot snapshot;

        public final List<Period> observations;

        public final long retryAfterMillis;

        public Receipt(long generation, long version, QuotaSnapshot snapshot) {
            this(generation, version, snapshot, Collections.emptyList(), 0);
        }

        public Receipt(
                long generation,
                long version,
                QuotaSnapshot snapshot,
                List<Period> observations,
                long retryAfterMillis) {
            this.generation = generation;
            this.version = version;
            this.snapshot = Objects.requireNonNull(snapshot);
            this.observations = Collections.unmodifiableList(new ArrayList<>(observations));
            this.retryAfterMillis = Math.max(0, retryAfterMillis);
        }
    }

    private final Source source;

    private final Cache cache;

    private final Clock clock;

    public QuotaRepository(Source source, Cache cache, Clock clock) {
        this.source = Objects.requireNonNull(source);
        this.cache = Objects.requireNonNull(cache);
        this.clock = Objects.requireNonNull(clock);
    }

    public Receipt query() {
        long generation = cache.generation();
        Batch batch = null;
        Error error = Error.NONE;
        long retryAfter = 0;
        try {
            batch = Objects.requireNonNull(source.fetch(clock.now()));
            List<Period> periods = batch.periods;
            Set<String> ids = new HashSet<>();
            if (periods.isEmpty()) throw new Failure(Error.PAYLOAD);
            for (Period p : periods)
                if (p == null
                        || !ids.add(p.id)
                        || p.state != State.KNOWN
                        || p.source != SourceEnum.API
                        || !p.id.startsWith(batch.namespace)) throw new Failure(Error.PAYLOAD);
        } catch (Failure failure) {
            error = failure.error;
            retryAfter = failure.retryAfterMillis;
            batch = null;
        } catch (RuntimeException invalid) {
            error = Error.PAYLOAD;
            batch = null;
        }
        Receipt committed = cache.commit(generation, batch, error, clock.now());
        return committed == null
                ? null
                : new Receipt(
                        committed.generation,
                        committed.version,
                        committed.snapshot,
                        batch == null ? Collections.emptyList() : batch.periods,
                        retryAfter);
    }

    // Avoid collision with the capability interface Source.
    private static final class SourceEnum {

        static final QuotaSnapshot.Source API = QuotaSnapshot.Source.ACCOUNT_API;
    }

    public static QuotaSnapshot merge(
            QuotaSnapshot previous, Batch batch, Error error, long attempted) {
        if (batch != null
                && batch.account != null
                && (!batch.account.provider.equals(previous.account.provider)
                        || !batch.account.id.isPresent()
                        || !batch.account.id.equals(previous.account.id)))
            throw new IllegalArgumentException("Batch account does not match snapshot");
        List<Period> incoming = batch == null ? Collections.emptyList() : batch.periods;
        Map<String, Period> next = new LinkedHashMap<>();
        Set<String> ids = new HashSet<>();
        for (Period p : incoming) ids.add(p.id);
        for (Period p : previous.periods) {
            if (error == Error.NONE
                    && p.source == QuotaSnapshot.Source.ACCOUNT_API
                    && batch != null
                    && p.id.startsWith(batch.namespace)
                    && !ids.contains(p.id))
                next.put(
                        p.id,
                        new Period(
                                p.id,
                                OptionalLong.empty(),
                                OptionalDouble.empty(),
                                OptionalLong.empty(),
                                OptionalLong.empty(),
                                State.UNKNOWN,
                                QuotaSnapshot.Source.UNKNOWN,
                                Freshness.NO_DATA));
            else if (error != Error.NONE
                    && p.observedAtMillis.isPresent()
                    && attempted > p.observedAtMillis.getAsLong())
                next.put(
                        p.id,
                        new Period(
                                p.id,
                                p.durationSeconds,
                                p.remaining,
                                p.resetAtMillis,
                                p.observedAtMillis,
                                p.state,
                                p.source,
                                Freshness.LAST_KNOWN_AFTER_FAILURE));
            else next.put(p.id, p);
        }
        if (error == Error.NONE) for (Period p : incoming) next.put(p.id, p);
        Authentication authentication =
                error == Error.NONE
                        ? Authentication.AUTHENTICATED
                        : error == Error.AUTHENTICATION
                                ? Authentication.EXPIRED
                                : error == Error.UNKNOWN
                                                && previous.account.authentication
                                                        != Authentication.UNSIGNED_IN
                                        ? Authentication.UNKNOWN
                                        : previous.account.authentication;
        return new QuotaSnapshot(
                new Account(previous.account.provider, previous.account.id, authentication),
                new ArrayList<>(next.values()),
                error == Error.NONE ? OptionalLong.of(attempted) : previous.fetchedAtMillis,
                OptionalLong.of(attempted),
                error);
    }
}
