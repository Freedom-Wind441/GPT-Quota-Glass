package com.shwan.quotaglass;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ScrollView;

import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.PlanUsage;

import java.lang.ref.WeakReference;

/** Presentation-only reading positions. Bound to the exact result, never persisted to disk. */
final class AnalysisReadingState {

    static final class Reading {

        WeakReference<Object> result = new WeakReference<>(null);

        int visible, dimension, scroll;

        boolean listOpen;

        String expanded, selectedDate;

        Reading(int batch) {
            visible = batch;
        }

        void clear(int batch) {
            result.clear();
            visible = batch;
            expanded = null;
            selectedDate = null;
            scroll = 0;
            listOpen = false;
        }

        void bindDaily(ActivityUsage next) {
            Object previous = result.get();
            if (previous == next) return;
            if (previous instanceof ActivityUsage && next != null) {
                ActivityUsage old = (ActivityUsage) previous;
                if (old.metric == next.metric
                        && old.start.equals(next.start)
                        && old.end.equals(next.end)) {
                    result = new WeakReference<>(next);
                    if (selectedDate != null
                            && next.days.stream()
                                    .noneMatch(day -> day.date.toString().equals(selectedDate)))
                        selectedDate = null;
                    if (expanded != null
                            && next.days.stream()
                                    .noneMatch(day -> day.date.toString().equals(expanded)))
                        expanded = null;
                    return;
                }
            }
            bind(next, 7);
        }

        void bindPlan(PlanUsage next) {
            Object previous = result.get();
            if (previous == next) return;
            if (previous instanceof PlanUsage && next != null) {
                PlanUsage old = (PlanUsage) previous;
                boolean samePeriods = old.periods.size() == next.periods.size();
                for (int i = 0; samePeriods && i < next.periods.size(); i++)
                    samePeriods = old.periods.get(i).id.equals(next.periods.get(i).id);
                if (samePeriods) {
                    result = new WeakReference<>(next);
                    return;
                }
            }
            bind(next, 6);
        }

        void bind(Object next, int batch) {
            if (result.get() == next) return;
            result = new WeakReference<>(next);
            visible = batch;
            expanded = null;
            selectedDate = null;
            scroll = 0;
            listOpen = false;
        }
    }

    private long identity = Long.MIN_VALUE;

    void sync(long next) {
        if (identity == next) return;
        identity = next;
        for (Reading item : daily) item.clear(7);
        for (Reading item : plan) item.clear(6);
    }

    final Reading[] daily = new Reading[8], plan = new Reading[2];

    AnalysisReadingState() {
        for (int i = 0; i < daily.length; i++) daily[i] = new Reading(7);
        for (int i = 0; i < plan.length; i++) plan[i] = new Reading(6);
    }

    static ScrollView scroll(View view) {
        for (ViewParent p = view.getParent(); p != null; p = p.getParent())
            if (p instanceof ScrollView) return (ScrollView) p;
        return null;
    }

    static int position(View view, int fallback) {
        if (view instanceof ActivityUsagePage)
            return ((ActivityUsagePage) view).readingPosition(fallback);
        if (view instanceof PlanUsagePage) return ((PlanUsagePage) view).readingPosition(fallback);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                int value = position(group.getChildAt(i), Integer.MIN_VALUE);
                if (value != Integer.MIN_VALUE) return value;
            }
        }
        return fallback;
    }
}
