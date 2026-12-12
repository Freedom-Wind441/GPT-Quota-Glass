package com.shwan.quotaglass.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Server accounting, distinct from sampled remaining quota and local history. */
public final class PlanUsage {

    public final Long dataAsOf, coverageStart;
    public final boolean coverageComplete, approximate;

    public final Double boundaryToleranceSeconds;

    public final List<Period> periods;

    public PlanUsage(
            Long asOf,
            Long start,
            boolean complete,
            boolean approximate,
            Double tolerance,
            List<Period> periods) {
        dataAsOf = asOf;
        coverageStart = start;
        coverageComplete = complete;
        this.approximate = approximate;
        boundaryToleranceSeconds = tolerance;
        this.periods = Collections.unmodifiableList(new ArrayList<>(periods));
    }

    public static final class Period {

        public enum TimeState {
            NOT_STARTED,
            IN_PROGRESS,
            ENDED
        }

        /** Half-open period [start,end); independent of snapshot completeness. */
        public TimeState stateAt(long at) {
            return at < start
                    ? TimeState.NOT_STARTED
                    : at < end ? TimeState.IN_PROGRESS : TimeState.ENDED;
        }

        public final String id, plan;

        public final int minutes;

        public final long start, end;

        public final boolean accountingComplete;

        public final Double usedBasisPoints;

        /** null means attribution is unavailable, including when total usage is known. */
        public final Map<String, Map<String, Double>> breakdowns;

        public Period(
                String id,
                String plan,
                int minutes,
                long start,
                long end,
                boolean complete,
                Double used,
                Map<String, Map<String, Double>> groups) {
            if (end <= start || minutes != 300 && minutes != 10080)
                throw new IllegalArgumentException("Invalid plan period");
            this.id = Objects.requireNonNull(id);
            this.plan = Objects.requireNonNull(plan);
            this.minutes = minutes;
            this.start = start;
            this.end = end;
            accountingComplete = complete;
            usedBasisPoints = used;
            if (groups == null) breakdowns = null;
            else {
                Map<String, Map<String, Double>> copy = new LinkedHashMap<>();
                for (Map.Entry<String, Map<String, Double>> entry : groups.entrySet())
                    copy.put(
                            entry.getKey(),
                            Collections.unmodifiableMap(new LinkedHashMap<>(entry.getValue())));
                breakdowns = Collections.unmodifiableMap(copy);
            }
        }
    }
}
