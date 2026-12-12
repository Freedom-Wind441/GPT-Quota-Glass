package com.shwan.quotaglass.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.Set;

/** Immutable, credential-free contract; timestamps are Unix epoch milliseconds. */
public final class QuotaSnapshot {

    public enum Authentication {
        UNSIGNED_IN,
        CONNECTED_UNVERIFIED,
        AUTHENTICATED,
        EXPIRED,
        UNKNOWN
    }

    public enum Error {
        NONE,
        NETWORK,
        TIMEOUT,
        AUTHENTICATION,
        ACCESS_BLOCKED,
        RATE_LIMITED,
        SERVER,
        PAYLOAD,
        UNSUPPORTED,
        UNKNOWN
    }

    public enum State {
        KNOWN,
        UNKNOWN,
        UNSUPPORTED,
        INVALID
    }

    public enum Freshness {
        NO_DATA,
        FRESH,
        STALE,
        LAST_KNOWN_AFTER_FAILURE
    }

    public enum Source {
        ACCOUNT_API,
        MANUAL,
        VISIBLE_PAGE,
        UNKNOWN
    }

    public static final class Account {

        public final String provider;

        public final Optional<String> id;

        public final Authentication authentication;

        public Account(String provider, Optional<String> id, Authentication authentication) {
            this.provider = nonempty(provider);
            this.id = Objects.requireNonNull(id);
            if (id.isPresent()) nonempty(id.get());
            this.authentication = Objects.requireNonNull(authentication);
        }
    }

    public static final class Period {

        public final String id;

        public final OptionalLong durationSeconds, resetAtMillis, observedAtMillis;

        public final OptionalDouble remaining;

        public final State state;

        public final Source source;

        public final Freshness freshness;

        public Period(
                String id,
                OptionalLong durationSeconds,
                OptionalDouble remaining,
                OptionalLong resetAtMillis,
                OptionalLong observedAtMillis,
                State state,
                Source source,
                Freshness freshness) {
            this.id = nonempty(id);
            this.durationSeconds = positive(durationSeconds);
            this.resetAtMillis = nonnegative(resetAtMillis);
            this.observedAtMillis = nonnegative(observedAtMillis);
            this.remaining = Objects.requireNonNull(remaining);
            this.state = Objects.requireNonNull(state);
            this.source = Objects.requireNonNull(source);
            this.freshness = Objects.requireNonNull(freshness);
            if ((state == State.KNOWN) != remaining.isPresent())
                throw new IllegalArgumentException("State/value mismatch");
            if (remaining.isPresent()
                    && (!Double.isFinite(remaining.getAsDouble())
                            || remaining.getAsDouble() < 0
                            || remaining.getAsDouble() > 1))
                throw new IllegalArgumentException("Invalid ratio");
            if ((freshness == Freshness.NO_DATA) == observedAtMillis.isPresent())
                throw new IllegalArgumentException("Freshness/time mismatch");
        }

        public OptionalDouble used() {
            return remaining.isPresent()
                    ? OptionalDouble.of(1 - remaining.getAsDouble())
                    : OptionalDouble.empty();
        }
    }

    public final Account account;

    public final List<Period> periods;

    public final OptionalLong fetchedAtMillis, attemptedAtMillis;

    public final Error error;

    public QuotaSnapshot(
            Account account,
            List<Period> periods,
            OptionalLong fetchedAtMillis,
            OptionalLong attemptedAtMillis,
            Error error) {
        this.account = Objects.requireNonNull(account);
        this.error = Objects.requireNonNull(error);
        ArrayList<Period> copy = new ArrayList<>(Objects.requireNonNull(periods));
        Set<String> ids = new HashSet<>();
        for (Period p : copy)
            if (!ids.add(Objects.requireNonNull(p).id))
                throw new IllegalArgumentException("Duplicate period id");
        this.periods = Collections.unmodifiableList(copy);
        this.fetchedAtMillis = nonnegative(fetchedAtMillis);
        this.attemptedAtMillis = nonnegative(attemptedAtMillis);
    }

    private static String nonempty(String value) {
        if (Objects.requireNonNull(value).trim().isEmpty())
            throw new IllegalArgumentException("Empty id");
        return value;
    }

    private static OptionalLong nonnegative(OptionalLong value) {
        Objects.requireNonNull(value);
        if (value.isPresent() && value.getAsLong() < 0)
            throw new IllegalArgumentException("Negative time");
        return value;
    }

    private static OptionalLong positive(OptionalLong value) {
        nonnegative(value);
        if (value.isPresent() && value.getAsLong() == 0)
            throw new IllegalArgumentException("Zero duration");
        return value;
    }
}
