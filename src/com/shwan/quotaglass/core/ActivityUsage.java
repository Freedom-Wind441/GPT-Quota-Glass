package com.shwan.quotaglass.core;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Server activity only. Missing days and totals never mean zero or remaining quota. */
public final class ActivityUsage {

    public enum Metric {
        USAGE,
        MESSAGES,
        SKILLS,
        PLUGINS
    }

    public final Metric metric;

    public final LocalDate start, end;

    public final String units;

    public final Long dataAsOf;

    public final List<Day> days;

    public ActivityUsage(
            Metric metric,
            LocalDate start,
            LocalDate end,
            String units,
            Long asOf,
            List<Day> days) {
        this.metric = metric;
        this.start = start;
        this.end = end;
        this.units = units;
        dataAsOf = asOf;
        this.days = Collections.unmodifiableList(new ArrayList<>(days));
    }

    public static final class Day {

        public final LocalDate date;

        public final Double total;

        public final Map<String, Map<String, Double>> groups;

        public Day(LocalDate date, Double total, Map<String, Map<String, Double>> groups) {
            this.date = date;
            this.total = total;
            Map<String, Map<String, Double>> copy = new LinkedHashMap<>();
            for (Map.Entry<String, Map<String, Double>> group : groups.entrySet())
                copy.put(
                        group.getKey(),
                        Collections.unmodifiableMap(new LinkedHashMap<>(group.getValue())));
            this.groups = Collections.unmodifiableMap(copy);
        }
    }

    public int knownDays() {
        int count = 0;
        for (Day day : days) if (day.total != null) count++;
        return count;
    }

    /**
     * Value availability and temporal coverage are independent. The daily contract has no
     * final-accounting flag: even an elapsed date cannot be certified final.
     */
    public enum Completeness {
        CUTOFF_UNKNOWN,
        NOT_FULL_DAY,
        UNCONFIRMED
    }

    public Completeness completeness(Day day) {
        if (dataAsOf == null) return Completeness.CUTOFF_UNKNOWN;
        long endExclusive =
                day.date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        return dataAsOf < endExclusive ? Completeness.NOT_FULL_DAY : Completeness.UNCONFIRMED;
    }

    public int unfinishedDays() {
        int count = 0;
        for (Day day : days) if (completeness(day) == Completeness.NOT_FULL_DAY) count++;
        return count;
    }

    /**
     * Only counts and credits have an additive unit in the observed client contract. A percent
     * value without its denominator is not a cross-date quantity.
     */
    public boolean canSumDays() {
        return metric != Metric.USAGE || "credits".equals(units);
    }

    public boolean isPercent() {
        return "percent".equalsIgnoreCase(units) || "%".equals(units);
    }

    public Double knownTotal() {
        if (!canSumDays()) return null;
        Double total = null;
        for (Day day : days) if (day.total != null) total = (total == null ? 0 : total) + day.total;
        return total;
    }

    public enum Comparison {
        UNAVAILABLE,
        UNIT_MISMATCH,
        DIFFERENT_UPDATE,
        UPDATE_UNKNOWN,
        MATCH,
        CONFLICT
    }

    public static final class Overlap {

        public final Comparison comparison;

        public final int comparedDays, differingDays;

        public final LocalDate firstDifference;

        private Overlap(Comparison comparison, int compared, int different, LocalDate first) {
            this.comparison = comparison;
            comparedDays = compared;
            differingDays = different;
            firstDifference = first;
        }
    }

    /**
     * Compare, never splice, two original range responses. Equal freshness is a comparison
     * precondition, not proof that the server used the same denominator or snapshot.
     */
    public Overlap compareOverlap(ActivityUsage other) {
        if (other == null || metric != other.metric)
            return new Overlap(Comparison.UNAVAILABLE, 0, 0, null);
        if (!Objects.equals(units, other.units))
            return new Overlap(Comparison.UNIT_MISMATCH, 0, 0, null);
        Map<LocalDate, Day> byDate = new HashMap<>();
        for (Day day : other.days) byDate.put(day.date, day);
        int compared = 0, different = 0;
        LocalDate first = null;
        for (Day day : days) {
            Day peer = byDate.get(day.date);
            if (peer == null) continue;
            if (day.total == null
                    && peer.total == null
                    && day.groups.isEmpty()
                    && peer.groups.isEmpty()) continue;
            compared++;
            if (!sameNumber(day.total, peer.total) || !sameGroups(day.groups, peer.groups)) {
                different++;
                if (first == null || day.date.isBefore(first)) first = day.date;
            }
        }
        Comparison state =
                compared == 0
                        ? Comparison.UNAVAILABLE
                        : dataAsOf == null || other.dataAsOf == null
                                ? Comparison.UPDATE_UNKNOWN
                                : !dataAsOf.equals(other.dataAsOf)
                                        ? Comparison.DIFFERENT_UPDATE
                                        : different == 0 ? Comparison.MATCH : Comparison.CONFLICT;
        return new Overlap(state, compared, different, first);
    }

    private static boolean sameNumber(Double a, Double b) {
        if (Objects.equals(a, b)) return true;
        if (a == null || b == null || a == 0 || b == 0) return false;
        return Math.abs(a - b) <= 8 * Math.max(Math.ulp(a), Math.ulp(b));
    }

    private static boolean sameGroups(
            Map<String, Map<String, Double>> a, Map<String, Map<String, Double>> b) {
        if (!a.keySet().equals(b.keySet())) return false;
        for (String dimension : a.keySet()) {
            Map<String, Double> x = a.get(dimension), y = b.get(dimension);
            if (!x.keySet().equals(y.keySet())) return false;
            for (String name : x.keySet()) if (!sameNumber(x.get(name), y.get(name))) return false;
        }
        return true;
    }
}
