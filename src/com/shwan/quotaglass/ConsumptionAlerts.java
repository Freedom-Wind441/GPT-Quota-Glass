package com.shwan.quotaglass;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.shwan.quotaglass.core.ConsumptionMonitor;
import com.shwan.quotaglass.core.PeriodicBroadcast;
import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.data.LegacyQuotaMapper;
import com.shwan.quotaglass.repository.QuotaRepository;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One accepted event, one notification. Consumption and periodic baselines remain independent. */
final class ConsumptionAlerts {

    static final int ID = 84;

    static final String CHANNEL = "consumption_quota", PERIODIC_CHANNEL = "periodic_quota";
    static long postedGeneration = -1, postedVersion = -1;

    static void publish(
            Context c,
            QuotaRepository.Receipt receipt,
            ConsumptionMonitor.State state,
            List<ConsumptionMonitor.Change> candidates,
            boolean periodic) {
        try {
            publishEvent(c, receipt, state, candidates, periodic);
        } catch (RuntimeException failed) {
            Store.p(c).edit().putBoolean("monitor_notification_error", true).apply();
            MonitorDiagnostics.record(c, MonitorDiagnostics.Event.NOTIFICATION_FAILED);
            Log.w("QuotaGlass", "Quota broadcast not accepted", failed);
        }
    }

    private static void publishEvent(
            Context c,
            QuotaRepository.Receipt receipt,
            ConsumptionMonitor.State state,
            List<ConsumptionMonitor.Change> candidates,
            boolean periodic) {
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        boolean success = receipt.snapshot.error == QuotaSnapshot.Error.NONE;
        int threshold = Store.p(c).getInt("low_threshold", 20);
        List<QuotaSnapshot.Period> lows = new ArrayList<>();
        if (success) {
            for (QuotaSnapshot.Period p : receipt.observations) {
                if (LowAlerts.pending(c, p, threshold)) lows.add(p);
            }
        }
        if (candidates.isEmpty() && lows.isEmpty() && !periodic) return;
        long now = MonitorRuntime.now();
        boolean risk = !lows.isEmpty();
        long lastFailedAttempt =
                risk ? state.riskAttempt : Math.max(state.lastAttempt, state.broadcastAttempt);
        if (Store.p(c).getBoolean("monitor_notification_error", false)
                && now - lastFailedAttempt < ConsumptionMonitor.COOLDOWN) return;
        List<ConsumptionMonitor.Change> changes = candidates;
        String channel;
        if (risk && eligible(c, manager, "low_quota", "低额度提醒")) {
            channel = "low_quota";
        } else {
            lows.clear();
            risk = false;
            if (!changes.isEmpty() && eligible(c, manager, CHANNEL, "消耗播报")) {
                channel = CHANNEL;
            } else {
                changes = Collections.emptyList();
                if (periodic && eligible(c, manager, PERIODIC_CHANNEL, "定期额度播报")) {
                    channel = PERIODIC_CHANNEL;
                } else {
                    MonitorDiagnostics.record(c, MonitorDiagnostics.Event.NOTIFICATION_BLOCKED);
                    return;
                }
            }
        }
        if (risk || !changes.isEmpty()) state.lastAttempt = now;
        if (risk) state.riskAttempt = now;
        if (periodic) state.broadcastAttempt = now;
        MonitorRuntime.save(c, state);
        if (Store.p(c).getBoolean("monitor_storage_error", false)) return;
        Map<String, String> lines = new LinkedHashMap<>();
        boolean start = false;
        if (periodic && success) {
            for (QuotaSnapshot.Period p : receipt.observations) {
                if (p.source == QuotaSnapshot.Source.ACCOUNT_API && QuotaText.known(p))
                    lines.put(p.id, remaining(p));
            }
        }
        for (ConsumptionMonitor.Change change : changes) {
            QuotaSnapshot.Period p =
                    receipt.observations.stream()
                            .filter(v -> v.id.equals(change.id))
                            .findFirst()
                            .orElse(null);
            if (p == null) continue;
            start |= change.beginning;
            lines.put(
                    change.id,
                    remaining(p)
                            + (change.beginning ? " · 观察区间下降" : " · 自上次消耗提醒下降")
                            + number(change.decline)
                            + "个百分点");
        }
        for (QuotaSnapshot.Period p : lows) {
            String base = lines.get(p.id);
            lines.put(p.id, (base == null ? remaining(p) : base) + " · 额度较低");
        }
        String title =
                risk
                        ? "剩余额度较低"
                        : start
                                ? "观察到账户额度下降"
                                : !changes.isEmpty()
                                        ? "额度消耗更新"
                                        : success ? "定期额度播报" : "定期额度播报 · 未更新";
        String body =
                success
                        ? String.join("\n", lines.values())
                        : "本次查询未更新\n" + FailureAdvice.message(receipt.snapshot.error);
        long observed =
                receipt.observations.stream()
                        .filter(p -> p.observedAtMillis.isPresent())
                        .mapToLong(p -> p.observedAtMillis.getAsLong())
                        .max()
                        .orElse(System.currentTimeMillis());
        if (success)
            body +=
                    "\n"
                            + new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(observed))
                            + "更新";
        Intent open =
                new Intent(c, MainActivity.class)
                        .setAction("com.shwan.quotaglass.CONSUMPTION_RECORDS");
        Notification.Builder builder =
                Surfaces.builder(c, channel)
                        .setContentTitle(UiStrings.t(c, title))
                        .setContentText(UiStrings.t(c, body))
                        .setStyle(new Notification.BigTextStyle().bigText(UiStrings.t(c, body)))
                        .setAutoCancel(true)
                        .setContentIntent(
                                PendingIntent.getActivity(
                                        c,
                                        ID,
                                        InternalNavigation.authorize(c, open),
                                        PendingIntent.FLAG_IMMUTABLE
                                                | PendingIntent.FLAG_UPDATE_CURRENT));
        Surfaces.prepareAccount(c);
        manager.notify(ID, builder.build());
        postedGeneration = receipt.generation;
        postedVersion = receipt.version;
        MonitorDiagnostics.record(c, MonitorDiagnostics.Event.NOTIFICATION_ACCEPTED);
        Surfaces.attempt("quota broadcast identity", () -> Surfaces.published(c, ID));
        ConsumptionMonitor.posted(state, changes, now);
        if (periodic)
            PeriodicBroadcast.accepted(state, now, MonitorRuntime.periodicMinutes(c) * 60000L);
        for (QuotaSnapshot.Period p : lows) {
            LowAlerts.accepted(c, p);
        }
        MonitorRuntime.save(c, state);
        Store.p(c).edit().remove("monitor_notification_error").apply();
    }

    private static boolean eligible(
            Context c, NotificationManager manager, String channel, String title) {
        try {
            manager.createNotificationChannel(
                    new NotificationChannel(
                            channel,
                            UiStrings.t(c, title),
                            NotificationManager.IMPORTANCE_DEFAULT));
            return Surfaces.canPost(c, channel);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static String remaining(QuotaSnapshot.Period p) {
        return QuotaText.title(p, LegacyQuotaMapper.slot(p.id))
                + "剩余"
                + ActivityUsageFormat.percent(QuotaText.percent(p))
                + "%";
    }

    static String number(double value) {
        return ActivityUsageFormat.value(value, false);
    }

    private ConsumptionAlerts() {}
}
