package com.shwan.quotaglass.core;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Local observations only. Range totals retain intervals that cannot be assigned to a day. */
public final class QuotaAnalysis {

    private QuotaAnalysis() {}

    public static final long LATEST = Long.MIN_VALUE;

    /** Calendar navigation is bounded to the existing 90-day retention, never a fixed 24h day. */
    public static final class Range {

        public final LocalDate first, last;
        public final long from, until, earliestEndDay, todayDay;

        public final int count;

        public final boolean latest;

        private Range(long now, ZoneId zone, int count, long endDay) {
            if (count != 7 && count != 30)
                throw new IllegalArgumentException("7 or 30 days required");
            LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
            todayDay = today.toEpochDay();
            earliestEndDay = todayDay - 90 + count;
            long lastDay =
                    endDay == LATEST
                            ? todayDay
                            : Math.max(earliestEndDay, Math.min(todayDay, endDay));
            last = LocalDate.ofEpochDay(lastDay);
            first = last.minusDays(count - 1);
            latest = lastDay == todayDay;
            this.count = count;
            from = first.atStartOfDay(zone).toInstant().toEpochMilli();
            until = latest ? now : last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        }

        public boolean canPrevious() {
            return last.toEpochDay() > earliestEndDay;
        }

        public boolean canNext() {
            return !latest;
        }

        public long previous() {
            return Math.max(earliestEndDay, last.toEpochDay() - count);
        }

        public long next() {
            long next = Math.min(todayDay, last.toEpochDay() + count);
            return next == todayDay ? LATEST : next;
        }
    }

    public static Range range(long now, ZoneId zone, int count, long endDay) {
        return new Range(now, Objects.requireNonNull(zone), count, endDay);
    }

    /** An actual saved observation, including invalid/excluded records as explicit gaps. */
    public static final class Observation {

        public final long at, start;
        public final double remaining, consumed;
        public final boolean included, identityUncertain;

        private Observation(
                QuotaHistory.Sample sample,
                QuotaHistory.Interval interval,
                boolean included,
                boolean uncertain) {
            at = sample.at;
            this.included = included;
            identityUncertain = uncertain;
            remaining = included ? sample.remaining * 100 : Double.NaN;
            start = interval == null ? at : interval.start;
            consumed = interval == null ? Double.NaN : interval.consumed;
        }
    }

    public static final class Day {

        public final long start, end, lastAt;
        public final double consumed, remaining;

        public final boolean partial;

        public final List<Observation> observations;

        private Day(Accumulator a) {
            start = a.start;
            end = a.end;
            lastAt = a.lastAt;
            consumed = a.consumed;
            remaining = a.remaining;
            partial = a.partial();
            observations = Collections.unmodifiableList(a.observations);
        }
    }

    public static final class Cycle {

        public final long start, reset, lastAt;
        public final double consumed, remaining;
        public final boolean partial, ongoing, identityUncertain, superseded;

        public final List<Observation> observations;

        private Cycle(Accumulator a, long now) {
            start = a.start;
            reset = a.end;
            lastAt = a.lastAt;
            consumed = a.consumed;
            remaining = a.remaining;
            partial = a.partial();
            identityUncertain = a.identityUncertain;
            superseded = a.superseded;
            ongoing = reset > now && !identityUncertain && !superseded;
            observations = Collections.unmodifiableList(a.observations);
        }
    }

    public static final class Result {

        public final List<Day> days;

        public final List<Cycle> cycles;

        public final long start, now, duration;

        public final ZoneId zone;

        public final double consumed, unallocated;

        public final int recordedDays;

        public final boolean partial;

        public final Range range;

        private Result(
                List<Day> days,
                List<Cycle> cycles,
                Accumulator range,
                long now,
                long duration,
                ZoneId zone,
                double unallocated,
                Range dates) {
            this.days = Collections.unmodifiableList(days);
            this.cycles = Collections.unmodifiableList(cycles);
            start = range.start;
            this.now = now;
            this.duration = duration;
            this.zone = zone;
            consumed = range.consumed;
            partial = range.partial();
            this.unallocated = unallocated;
            this.range = dates;
            int count = 0;
            for (Day day : days) if (day.lastAt > 0) count++;
            recordedDays = count;
        }
    }

    private static final class Accumulator {

        final long start, end, target;
        long covered, lastAt;
        double consumed = Double.NaN, remaining = Double.NaN;
        boolean gap, identityUncertain, superseded;

        final List<Observation> observations = new ArrayList<>();

        Accumulator(long start, long end, long now) {
            this.start = start;
            this.end = end;
            target = Math.min(end, now);
            covered = start;
        }

        void observe(QuotaHistory.Sample s) {
            lastAt = s.at;
            remaining = s.remaining * 100;
        }

        void interval(QuotaHistory.Interval i) {
            if (i.start > covered) gap = true;
            covered = Math.max(covered, i.end);
            consumed = Double.isNaN(consumed) ? i.consumed : consumed + i.consumed;
        }

        boolean partial() {
            return Double.isNaN(consumed) || gap || covered < target;
        }
    }

    private static boolean usable(QuotaHistory.Sample s) {
        return s.known()
                && s.source == QuotaSnapshot.Source.ACCOUNT_API
                && s.duration > 0
                && s.duration <= 31536000L
                && s.reset > s.at;
    }

    public static long start(long now, ZoneId zone, int days) {
        if (days != 7 && days != 30) throw new IllegalArgumentException("7 or 30 days required");
        return Instant.ofEpochMilli(now)
                .atZone(zone)
                .toLocalDate()
                .minusDays(days - 1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli();
    }

    public static Result aggregate(
            List<QuotaHistory.Sample> input, String periodId, long now, ZoneId zone, int count) {
        return aggregate(input, periodId, now, zone, count, LATEST);
    }

    public static Result aggregate(
            List<QuotaHistory.Sample> input,
            String periodId,
            long now,
            ZoneId zone,
            int count,
            long endDay) {
        Objects.requireNonNull(periodId);
        Objects.requireNonNull(zone);
        Range dates = range(now, zone, count, endDay);
        long from = dates.from, until = dates.until;
        // Storage replaces (period,at); preserve the same last-write semantics for callers too.
        TreeMap<Long, QuotaHistory.Sample> ordered = new TreeMap<>();
        for (QuotaHistory.Sample s : input)
            if (periodId.equals(s.periodId) && (dates.latest ? s.at <= until : s.at < until))
                ordered.put(s.at, s);
        long duration = 0;
        for (QuotaHistory.Sample s : ordered.values())
            if (s.at >= from && usable(s)) duration = s.duration;
        List<Accumulator> dayData = new ArrayList<>();
        ZonedDateTime cursor = Instant.ofEpochMilli(from).atZone(zone);
        for (int i = 0; i < count; i++) {
            ZonedDateTime next = cursor.plusDays(1);
            dayData.add(
                    new Accumulator(
                            cursor.toInstant().toEpochMilli(),
                            next.toInstant().toEpochMilli(),
                            until));
            cursor = next;
        }
        Accumulator range = new Accumulator(from, until, until);
        List<Accumulator> cycles = new ArrayList<>();
        Accumulator currentCycle = null;
        QuotaHistory.Sample lastIdentity = null;
        Map<Long, Accumulator> identities = new HashMap<>();
        // Resolve candidate status before accounting: a later correction invalidates
        // accumulation of BOTH candidates, including drops seen before the correction.
        for (QuotaHistory.Sample s : ordered.values()) {
            if (!usable(s) || s.duration != duration) continue;
            if (currentCycle == null || currentCycle.end != s.reset) {
                boolean uncertain =
                        lastIdentity != null
                                && (s.at < lastIdentity.reset || s.reset <= lastIdentity.reset);
                if (currentCycle != null) {
                    currentCycle.superseded = true;
                    if (uncertain) currentCycle.identityUncertain = true;
                }
                currentCycle =
                        new Accumulator(Math.max(0, s.reset - duration * 1000L), s.reset, until);
                currentCycle.identityUncertain = uncertain;
                cycles.add(currentCycle);
            }
            identities.put(s.at, currentCycle);
            lastIdentity = s;
        }
        double unallocated = 0;
        QuotaHistory.Sample previous = null;
        for (QuotaHistory.Sample s : ordered.values()) {
            boolean included = usable(s) && s.duration == duration;
            Accumulator identity = identities.get(s.at);
            boolean uncertain = identity != null && identity.identityUncertain;
            QuotaHistory.Interval interval =
                    included && previous != null ? QuotaHistory.between(previous, s) : null;
            if (uncertain) interval = null;
            if (interval != null && interval.start < from) interval = null;
            Observation observation = new Observation(s, interval, included, uncertain);
            if (s.at >= from) dayData.get(index(dayData, s.at)).observations.add(observation);
            if (!included) {
                previous = null;
                continue;
            }
            if (s.at >= from) {
                Accumulator day = dayData.get(index(dayData, s.at));
                day.observe(s);
                Accumulator cycle = identity;
                cycle.observe(s);
                cycle.observations.add(observation);
                if (interval != null) {
                    if (!Double.isNaN(interval.consumed) && interval.start >= from) {
                        range.interval(interval);
                        cycle.interval(interval);
                        int first = index(dayData, interval.start);
                        int last =
                                index(
                                        dayData,
                                        interval.end > interval.start
                                                ? interval.end - 1
                                                : interval.end);
                        if (first >= 0 && first == last) dayData.get(first).interval(interval);
                        else unallocated += interval.consumed;
                    }
                }
            }
            previous = s;
        }
        List<Day> days = new ArrayList<>();
        for (Accumulator a : dayData) days.add(new Day(a));
        List<Cycle> review = new ArrayList<>();
        for (int i = cycles.size() - 1; i >= 0; i--)
            if (!cycles.get(i).observations.isEmpty()) review.add(new Cycle(cycles.get(i), now));
        return new Result(days, review, range, now, duration, zone, unallocated, dates);
    }

    private static int index(List<Accumulator> days, long at) {
        for (int i = 0; i < days.size(); i++)
            if (at >= days.get(i).start && at < days.get(i).end) return i;
        return -1;
    }
}
