package com.shwan.quotaglass;

import android.widget.LinearLayout;

import java.util.function.BooleanSupplier;

/** Two account views, preserving each page's own range, result and lifecycle. */
final class AccountUsagePage extends LinearLayout {

    private final MainActivity activity;

    private final PlanUsagePage plan;

    private final ActivityUsagePage daily;

    AccountUsagePage(MainActivity activity, BooleanSupplier available) {
        super(activity);
        this.activity = activity;
        setOrientation(VERTICAL);
        plan =
                new PlanUsagePage(
                        activity, () -> available.getAsBoolean() && activity.accountSection == 0);
        daily =
                new ActivityUsagePage(
                        activity, () -> available.getAsBoolean() && activity.accountSection == 1);
        addView(plan);
        addView(daily);
        show(activity.accountSection);
    }

    private void show(int index) {
        inactive();
        plan.setVisibility(index == 0 ? VISIBLE : GONE);
        daily.setVisibility(index == 1 ? VISIBLE : GONE);
        if (index == 0) plan.refreshClock();
        else daily.refreshClock();
        restoreReading();
        activate();
    }

    void refreshCurrent() {
        if (activity.accountSection == 0) plan.load();
        else daily.load();
    }

    void select() {
        show(activity.accountSection);
    }

    void activate() {
        if (plan != null && daily != null) {
            if (plan.getVisibility() == VISIBLE) plan.activate();
            else daily.activate();
        }
    }

    void refreshClock() {
        plan.refreshClock();
        daily.refreshClock();
    }

    void restoreReading() {
        if (plan != null && daily != null) {
            if (getVisibility() == VISIBLE) {
                if (plan.getVisibility() == VISIBLE) plan.restoreScroll();
                else daily.restoreScroll();
            }
        }
    }

    void inactive() {
        if (plan != null) plan.inactive();
        if (daily != null) daily.inactive();
    }

    void palette(ThemeColors colors) {
        plan.palette(colors);
        daily.palette(colors);
    }
}
