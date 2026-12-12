package com.shwan.quotaglass.core;

import java.util.OptionalDouble;
import java.util.OptionalLong;

/** Gemini Apps percentages are observed independently for each subscription window. */
public enum GeminiQuota {
    FIVE("gemini.five_hour", 18_000),
    WEEK("gemini.week", 604_800);

    public final String id;
    public final long seconds;

    GeminiQuota(String id, long seconds) {
        this.id = id;
        this.seconds = seconds;
    }

    public Double used(GeminiReading reading) {
        return reading == null ? null : this == FIVE ? reading.fiveUsed : reading.weekUsed;
    }

    public long reset(GeminiReading reading) {
        return reading == null ? 0 : this == FIVE ? reading.fiveReset : reading.weekReset;
    }

    public String resetLabel(GeminiReading reading) {
        return reading == null
                ? ""
                : this == FIVE ? reading.fiveResetLabel : reading.weekResetLabel;
    }

    public OptionalDouble remaining(GeminiReading reading) {
        Double used = used(reading);
        return used == null ? OptionalDouble.empty() : OptionalDouble.of((100 - used) / 100);
    }

    public boolean expired(GeminiReading reading, long now) {
        long reset = reset(reading);
        return reset > 0 && reset <= now;
    }

    public QuotaSnapshot.Period display(GeminiReading reading, long now) {
        OptionalDouble value = expired(reading, now) ? OptionalDouble.empty() : remaining(reading);
        return new QuotaSnapshot.Period(
                id,
                OptionalLong.of(seconds),
                value,
                reset(reading) == 0 ? OptionalLong.empty() : OptionalLong.of(reset(reading)),
                reading == null ? OptionalLong.empty() : OptionalLong.of(reading.observedAt),
                value.isPresent() ? QuotaSnapshot.State.KNOWN : QuotaSnapshot.State.UNKNOWN,
                reading == null ? QuotaSnapshot.Source.UNKNOWN : QuotaSnapshot.Source.VISIBLE_PAGE,
                reading == null
                        ? QuotaSnapshot.Freshness.NO_DATA
                        : expired(reading, now) || now - reading.observedAt > 3_600_000
                                ? QuotaSnapshot.Freshness.STALE
                                : QuotaSnapshot.Freshness.FRESH);
    }

    private boolean comparable(GeminiReading previous, GeminiReading current) {
        return used(previous) != null
                && used(current) != null
                && previous.account.equals(current.account)
                && previous.tier.equals(current.tier)
                && previous.observedAt < current.observedAt;
    }

    /** Only direct increases between two readings in the same known cycle count. */
    public OptionalDouble consumed(GeminiReading previous, GeminiReading current) {
        if (!comparable(previous, current)
                || reset(previous) != reset(current)
                || reset(current) <= current.observedAt
                || used(current) < used(previous)) return OptionalDouble.empty();
        return OptionalDouble.of(used(current) - used(previous));
    }

    public boolean recovered(GeminiReading previous, GeminiReading current) {
        return comparable(previous, current)
                && used(previous) == 100
                && used(current) < 100
                && reset(previous) > previous.observedAt
                && reset(previous) <= current.observedAt
                && reset(current) > current.observedAt;
    }
}
