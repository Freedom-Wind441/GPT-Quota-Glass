package com.shwan.quotaglass.core;

import com.shwan.quotaglass.core.QuotaSnapshot.Freshness;
import com.shwan.quotaglass.core.QuotaSnapshot.Period;
import com.shwan.quotaglass.core.QuotaSnapshot.Source;
import com.shwan.quotaglass.core.QuotaSnapshot.State;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;

/** Typed, credential-free observation. Unknown is distinct from numeric zero. */
public final class PlatformReading {

    public enum Kind {
        SUBSCRIPTION_REMAINING_RATIO,
        SUBSCRIPTION_USED_RATIO,
        MONEY_BALANCE,
        TOKEN_USAGE
    }

    public final String platform, metricId, unit;

    public final Optional<String> accountId;

    public final Kind kind;

    public final OptionalDouble value;

    public final OptionalLong durationSeconds, resetAtMillis, observedAtMillis;

    public final State state;

    public final Source source;

    public final Freshness freshness;

    public PlatformReading(
            String platform,
            Optional<String> accountId,
            String metricId,
            Kind kind,
            String unit,
            OptionalDouble value,
            OptionalLong durationSeconds,
            OptionalLong resetAtMillis,
            OptionalLong observedAtMillis,
            State state,
            Source source,
            Freshness freshness) {
        this.platform = nonempty(platform);
        this.accountId = Objects.requireNonNull(accountId);
        if (accountId.isPresent()) nonempty(accountId.get());
        this.metricId = nonempty(metricId);
        this.kind = Objects.requireNonNull(kind);
        this.unit = nonempty(unit);
        this.value = Objects.requireNonNull(value);
        this.durationSeconds = time(durationSeconds, true);
        this.resetAtMillis = time(resetAtMillis, false);
        this.observedAtMillis = time(observedAtMillis, false);
        this.state = Objects.requireNonNull(state);
        this.source = Objects.requireNonNull(source);
        this.freshness = Objects.requireNonNull(freshness);
        boolean ratio =
                kind == Kind.SUBSCRIPTION_REMAINING_RATIO || kind == Kind.SUBSCRIPTION_USED_RATIO;
        if ((ratio && !unit.equals("ratio"))
                || (kind == Kind.TOKEN_USAGE && !unit.equals("tokens"))
                || (kind == Kind.MONEY_BALANCE && !unit.matches("[A-Z]{3}")))
            throw new IllegalArgumentException("Metric unit mismatch");
        if ((state == State.KNOWN) != value.isPresent())
            throw new IllegalArgumentException("State/value mismatch");
        if (value.isPresent()) {
            double v = value.getAsDouble();
            if (!Double.isFinite(v)
                    || v < 0
                    || (ratio && v > 1)
                    || (kind == Kind.TOKEN_USAGE && v != Math.rint(v)))
                throw new IllegalArgumentException("Invalid metric value");
        }
        if ((freshness == Freshness.NO_DATA) == observedAtMillis.isPresent())
            throw new IllegalArgumentException("Freshness/time mismatch");
    }

    /**
     * The legacy view can store only remaining ratios in its explicit platform namespace. It has no
     * account-id slot, so account-bound data must not be projected into it.
     */
    public Period toQuotaPeriod(String expectedPlatform, String expectedNamespace) {
        if (!platform.equals(nonempty(expectedPlatform))
                || !metricId.startsWith(nonempty(expectedNamespace))
                || accountId.isPresent()
                || kind != Kind.SUBSCRIPTION_REMAINING_RATIO)
            throw new IllegalArgumentException("Incompatible legacy quota projection");
        return new Period(
                metricId,
                durationSeconds,
                value,
                resetAtMillis,
                observedAtMillis,
                state,
                source,
                freshness);
    }

    private static String nonempty(String s) {
        if (Objects.requireNonNull(s).trim().isEmpty())
            throw new IllegalArgumentException("Empty field");
        return s;
    }

    private static OptionalLong time(OptionalLong v, boolean positive) {
        Objects.requireNonNull(v);
        if (v.isPresent() && (v.getAsLong() < 0 || (positive && v.getAsLong() == 0)))
            throw new IllegalArgumentException("Invalid time");
        return v;
    }
}
