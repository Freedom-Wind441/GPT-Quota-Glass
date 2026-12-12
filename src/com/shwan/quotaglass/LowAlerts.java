package com.shwan.quotaglass;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;

import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.data.LegacyQuotaMapper;

import java.util.ArrayList;
import java.util.List;

public final class LowAlerts {

    static boolean shouldAlert(double value, int threshold, boolean latched) {
        return AlertPolicy.shouldAlert(value, threshold, latched);
    }

    static void evaluate(Context c) {
        Store.frame(c, () -> evaluateFrame(c));
    }

    static void evaluateFrame(Context c) {
        int threshold = Store.p(c).getInt("low_threshold", 20);
        List<QuotaSnapshot.Period> pending = new ArrayList<>();
        // Observation/latch maintenance does not depend on permission or channel availability.
        for (int scope = 1; scope <= 2; scope++) {
            QuotaSnapshot.Period period = Store.period(c, scope);
            if (pending(c, period, threshold)) pending.add(period);
        }
        if (pending.isEmpty() || !Surfaces.permission(c)) return;
        Surfaces.prepareAccount(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled()) return;
        nm.createNotificationChannel(
                new NotificationChannel(
                        "low_quota",
                        UiStrings.t(c, "低额度提醒"),
                        NotificationManager.IMPORTANCE_DEFAULT));
        boolean eligible = Surfaces.canPost(c, "low_quota");
        for (QuotaSnapshot.Period period : pending) {
            int scope = LegacyQuotaMapper.slot(period.id);
            if (eligible) {
                try {
                    nm.notify(
                            90 + scope,
                            Surfaces.builder(c, "low_quota")
                                    .setContentTitle(
                                            UiStrings.t(c, Store.shortTitle(c, scope) + "剩余额度较低"))
                                    .setContentText(
                                            UiStrings.t(
                                                    c,
                                                    Store.value(c, scope)
                                                            + " · 提醒阈值 "
                                                            + threshold
                                                            + "%"))
                                    .setAutoCancel(true)
                                    .build());
                    Surfaces.published(c, 90 + scope);
                    accepted(c, period);
                } catch (SecurityException ignored) {
                    Diagnostics.failure("LowAlerts-fallback", ignored);
                }
            }
        }
    }

    /**
     * Shared by manual and managed notifications; missing old cycle metadata preserves
     * deduplication.
     */
    static boolean pending(Context c, QuotaSnapshot.Period period, int threshold) {
        if (!QuotaText.known(period) || period.source != QuotaSnapshot.Source.ACCOUNT_API)
            return false;
        int scope = LegacyQuotaMapper.slot(period.id);
        String key = "low_latched_id_" + period.id, legacy = "low_latched_" + scope;
        String cycleKey = "low_cycle_" + scope, durationKey = "low_duration_" + scope;
        SharedPreferences prefs = Store.p(c);
        boolean latched = prefs.getBoolean(key, prefs.getBoolean(legacy, false));
        long cycle = period.resetAtMillis.orElse(0), duration = period.durationSeconds.orElse(0);
        boolean knownCycle = cycle > 0 && duration > 0;
        boolean newCycle =
                knownCycle
                        && prefs.contains(cycleKey)
                        && (duration != prefs.getLong(durationKey, 0)
                                || cycle > prefs.getLong(cycleKey, 0)
                                        && period.observedAtMillis.orElse(0)
                                                >= prefs.getLong(cycleKey, 0));
        SharedPreferences.Editor edit = prefs.edit();
        if (newCycle || QuotaText.percent(period) > threshold) {
            latched = false;
            edit.putBoolean(key, false).putBoolean(legacy, false);
        }
        if (knownCycle) edit.putLong(cycleKey, cycle).putLong(durationKey, duration);
        edit.apply();
        return prefs.getBoolean("low_enabled", false)
                && shouldAlert(QuotaText.percent(period), threshold, latched);
    }

    static void accepted(Context c, QuotaSnapshot.Period period) {
        int scope = LegacyQuotaMapper.slot(period.id);
        Store.p(c)
                .edit()
                .putBoolean("low_latched_id_" + period.id, true)
                .putBoolean("low_latched_" + scope, true)
                .apply();
    }
}
