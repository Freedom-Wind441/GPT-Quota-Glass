package com.shwan.quotaglass.core;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Observations and conservative interval accounting. No Android, storage or UI dependencies. */
public final class QuotaHistory {

    private QuotaHistory() {}

    /** A measured interval; NaN means its consumption cannot be established. */
    public static final class Interval {

        public final long start, end;

        public final double consumed;

        public final boolean reset;

        private Interval(long start, long end, double consumed, boolean reset) {
            this.start = start;
            this.end = end;
            this.consumed = consumed;
            this.reset = reset;
        }
    }

    public static Interval between(Sample previous, Sample current) {
        long start = previous.at;
        boolean compatible =
                previous.known()
                        && current.known()
                        && previous.periodId.equals(current.periodId)
                        && current.at > previous.at
                        && current.source == previous.source
                        && current.duration > 0
                        && current.duration == previous.duration;
        boolean reset =
                compatible
                        && previous.reset > 0
                        && current.at >= previous.reset
                        && current.reset > previous.reset;
        double delta = Double.NaN;
        if (compatible
                && current.reset > 0
                && current.reset == previous.reset
                && current.at < current.reset
                && previous.at < current.reset
                && current.remaining <= previous.remaining + .000001)
            delta = Math.max(0, previous.remaining - current.remaining) * 100;
        else if (reset
                && Math.abs(current.reset - previous.reset - current.duration * 1000L) <= 1000) {
            start = previous.reset;
            delta = (1 - current.remaining) * 100;
        }
        return new Interval(start, current.at, delta, reset);
    }

    public static final class Sample {

        public final String periodId;

        public final long at, reset, duration;

        // NaN is an attempted observation without a value.
        public final double remaining;

        public final QuotaSnapshot.Source source;

        public Sample(
                String id,
                long at,
                long reset,
                long duration,
                double remaining,
                QuotaSnapshot.Source source) {
            if (id == null
                    || id.isEmpty()
                    || at < 0
                    || reset < 0
                    || duration < 0
                    || !Double.isNaN(remaining)
                            && (!Double.isFinite(remaining) || remaining < 0 || remaining > 1))
                throw new IllegalArgumentException("Invalid history sample");
            this.periodId = id;
            this.at = at;
            this.reset = reset;
            this.duration = duration;
            this.remaining = remaining;
            this.source = Objects.requireNonNull(source);
        }

        public boolean known() {
            return !Double.isNaN(remaining);
        }

        public static Sample of(QuotaSnapshot.Period p) {
            if (!p.observedAtMillis.isPresent())
                throw new IllegalArgumentException("Unobserved period");
            return new Sample(
                    p.id,
                    p.observedAtMillis.getAsLong(),
                    p.resetAtMillis.orElse(0),
                    p.durationSeconds.orElse(0),
                    p.remaining.orElse(Double.NaN),
                    p.source);
        }
    }

    public static final class Bucket {

        public final long start, end;
        public final String tick, point, interval;

        public final double[] remaining = {Double.NaN, Double.NaN};

        public final long[] observed = {0, 0};

        public final long[] duration = {0, 0};

        public final double[] consumed = {Double.NaN, Double.NaN};

        public final boolean[] partial = {true, true};

        public final long[] reset = {0, 0};

        private Bucket(long start, long end, String tick, String point, String interval) {
            this.start = start;
            this.end = end;
            this.tick = tick;
            this.point = point;
            this.interval = interval;
        }
    }

    public static final class Series {

        public final List<Bucket> buckets;

        public final boolean sevenDays;

        public final long now;

        public final int initialSelection;

        private Series(List<Bucket> buckets, boolean seven, long now, int selection) {
            this.buckets = Collections.unmodifiableList(buckets);
            this.sevenDays = seven;
            this.now = now;
            this.initialSelection = selection;
        }
    }

    /** The caller supplies stable period IDs and the device time zone explicitly. */
    public static Series aggregate(
            List<Sample> samples,
            String first,
            String second,
            long now,
            ZoneId zone,
            boolean seven) {
        ZonedDateTime today =
                Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone);
        ZonedDateTime cursor = seven ? today.minusDays(6) : today;
        ZonedDateTime stop = today.plusDays(1);
        DateTimeFormatter hour = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
        DateTimeFormatter date = DateTimeFormatter.ofPattern("MM/dd", Locale.ROOT);
        List<Bucket> buckets = new ArrayList<>();
        while (cursor.isBefore(stop)) {
            ZonedDateTime end = seven ? cursor.plusDays(1) : cursor.plusHours(1);
            String tick = cursor.format(seven ? date : hour);
            buckets.add(
                    new Bucket(
                            cursor.toInstant().toEpochMilli(),
                            end.toInstant().toEpochMilli(),
                            tick,
                            tick,
                            seven ? tick : tick + "–" + end.format(hour)));
            cursor = end;
        }
        List<Sample> ordered = new ArrayList<>(samples);
        ordered.sort(Comparator.comparingLong(s -> s.at));
        String[] ids = {first, second};
        int selection = seven ? buckets.size() - 1 : 0;
        for (int i = 0; i < buckets.size(); i++) if (buckets.get(i).start <= now) selection = i;
        for (int slot = 0; slot < 2; slot++) {
            Sample prev = null;
            long[] coveredFrom = new long[buckets.size()], coveredTo = new long[buckets.size()];
            boolean[] interrupted = new boolean[buckets.size()];
            Arrays.fill(coveredFrom, Long.MAX_VALUE);
            for (Sample s : ordered) {
                if (!s.periodId.equals(ids[slot]) || s.at > now) continue;
                int index = index(buckets, s.at);
                if (index >= 0 && s.known()) {
                    Bucket b = buckets.get(index);
                    b.remaining[slot] = s.remaining * 100;
                    b.observed[slot] = s.at;
                    b.duration[slot] = s.duration;
                }
                if (!s.known()) {
                    if (index >= 0) interrupted[index] = true;
                    prev = null;
                    continue;
                }
                if (prev != null && s.at > prev.at) {
                    Interval interval = between(prev, s);
                    if (interval.reset && index >= 0) buckets.get(index).reset[slot] = prev.reset;
                    long start = interval.start;
                    double delta = interval.consumed;
                    if (interval.reset && !Double.isNaN(delta) && index >= 0)
                        interrupted[index] = true;
                    int from = index(buckets, start);
                    int ending = index(buckets, s.at > start ? s.at - 1 : s.at);
                    if (!Double.isNaN(delta) && ending >= 0 && from == ending) {
                        Bucket b = buckets.get(ending);
                        b.consumed[slot] =
                                Double.isNaN(b.consumed[slot]) ? delta : b.consumed[slot] + delta;
                        coveredFrom[ending] = Math.min(coveredFrom[ending], start);
                        coveredTo[ending] = Math.max(coveredTo[ending], s.at);
                    } else {
                        // An interval crossing midnight/hour boundaries cannot be distributed
                        // without inventing when the consumption happened.
                        for (int j = 0; j < buckets.size(); j++)
                            if (buckets.get(j).end > start && buckets.get(j).start <= s.at)
                                interrupted[j] = true;
                    }
                }
                prev = s;
            }
            for (int i = 0; i < buckets.size(); i++) {
                Bucket b = buckets.get(i);
                b.partial[slot] =
                        interrupted[i]
                                || coveredFrom[i] > b.start
                                || coveredTo[i] < Math.min(now, b.end);
            }
        }
        long last = -1;
        for (int i = 0; i < buckets.size(); i++)
            for (long observed : buckets.get(i).observed)
                if (observed > last && observed > 0) {
                    last = observed;
                    selection = i;
                }
        return new Series(buckets, seven, now, selection);
    }

    private static int index(List<Bucket> buckets, long at) {
        for (int i = 0; i < buckets.size(); i++)
            if (at >= buckets.get(i).start && at < buckets.get(i).end) return i;
        return -1;
    }
}
