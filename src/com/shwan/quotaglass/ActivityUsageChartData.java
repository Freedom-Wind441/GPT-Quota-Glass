package com.shwan.quotaglass;

import com.shwan.quotaglass.core.ActivityUsage;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;

/** Presentation projection. Never changes the server totals or fills missing dates. */
final class ActivityUsageChartData {

    final List<ActivityUsage.Day> days;

    final List<String> models;

    final boolean stacked;

    ActivityUsageChartData(ActivityUsage data) {
        List<ActivityUsage.Day> ordered = new ArrayList<>();
        if (data != null) ordered.addAll(data.days);
        ordered.sort(Comparator.comparing(day -> day.date));
        days = Collections.unmodifiableList(ordered);
        SortedSet<String> names = new TreeSet<>();
        // USAGE.total is explicitly derived from model credits by ActivityUsageParser.
        // MESSAGES has an independent total; equal numbers alone do not prove scope.
        boolean valid = data != null && data.metric == ActivityUsage.Metric.USAGE;
        boolean known = false;
        for (ActivityUsage.Day day : days) {
            if (day.total == null) continue;
            known = true;
            Map<String, Double> values = day.groups.get("model");
            if (values == null || !Double.isFinite(day.total) || day.total < 0) {
                valid = false;
                continue;
            }
            BigDecimal sum = BigDecimal.ZERO;
            for (Map.Entry<String, Double> entry : values.entrySet()) {
                Double n = entry.getValue();
                if (n == null || !Double.isFinite(n) || n < 0) {
                    valid = false;
                    continue;
                }
                sum = sum.add(BigDecimal.valueOf(n));
                names.add(entry.getKey());
            }
            // Allow only accumulation roundoff, never a relative percentage discrepancy.
            double tolerance = Math.ulp(day.total) * Math.max(8, values.size() * 2);
            if (sum.subtract(BigDecimal.valueOf(day.total))
                            .abs()
                            .compareTo(BigDecimal.valueOf(tolerance))
                    > 0) valid = false;
        }
        stacked = valid && known && !names.isEmpty();
        models =
                stacked
                        ? Collections.unmodifiableList(new ArrayList<>(names))
                        : Collections.emptyList();
    }

    // Up to six named bands; beyond six, five names plus an explicit aggregate.
    int bands() {
        return Math.min(6, models.size());
    }

    boolean other(int band) {
        return models.size() > 6 && band == 5;
    }

    String name(int band) {
        return other(band) ? null : models.get(band);
    }

    double value(ActivityUsage.Day day, int band) {
        Map<String, Double> values = day.groups.get("model");
        if (values == null) return 0;
        if (!other(band)) return values.getOrDefault(models.get(band), 0d);
        double result = 0;
        for (int i = 5; i < models.size(); i++) result += values.getOrDefault(models.get(i), 0d);
        return result;
    }
}
