package com.shwan.quotaglass;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;

import com.shwan.quotaglass.core.ConsumptionMonitor;
import com.shwan.quotaglass.core.ExhaustionWait;
import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.data.LegacyQuotaMapper;
import com.shwan.quotaglass.repository.QuotaRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Optional notification adapter; the system runs the clock without a ticking service. */
final class QuotaRecovery {

    static final int WAIT = 85, RECOVERED = 86;

    static String waitIdentity = "";

    static final String CHANNEL = "quota_wait", RECOVERY_CHANNEL = "quota_recovery";

    static void publish(
            Context c, QuotaRepository.Receipt receipt, ConsumptionMonitor.State state) {
        if (!ScheduleReceiver.enabled(c)) {
            cancelWait(c);
            return;
        }
        if (Store.p(c).getBoolean("monitor_storage_error", false)) return;
        Surfaces.prepareAccount(c);
        Surfaces.attempt("quota reset countdown", () -> countdown(c, state));
        if (receipt.snapshot.error != QuotaSnapshot.Error.NONE) return;
        List<QuotaSnapshot.Period> recovered = new ArrayList<>();
        for (QuotaSnapshot.Period p : receipt.observations) {
            ExhaustionWait.Window w = state.exhausted.get(p.id);
            if (w != null
                    && w.recovered
                    && p.remaining.isPresent()
                    && p.remaining.getAsDouble() > 0) recovered.add(p);
        }
        if (recovered.isEmpty()) return;
        Surfaces.attempt(
                "quota recovery",
                () -> {
                    NotificationManager manager = c.getSystemService(NotificationManager.class);
                    manager.createNotificationChannel(
                            new NotificationChannel(
                                    RECOVERY_CHANNEL,
                                    UiStrings.t(c, "额度恢复通知"),
                                    NotificationManager.IMPORTANCE_DEFAULT));
                    if (!Surfaces.canPost(c, RECOVERY_CHANNEL)) return;
                    List<String> lines = new ArrayList<>();
                    for (QuotaSnapshot.Period p : recovered)
                        lines.add(
                                QuotaText.title(p, LegacyQuotaMapper.slot(p.id))
                                        + " · "
                                        + UiStrings.t(c, "剩余")
                                        + " "
                                        + ActivityUsageFormat.percent(QuotaText.percent(p))
                                        + "%");
                    String body = String.join("\n", lines);
                    manager.notify(
                            RECOVERED,
                            Surfaces.builder(c, RECOVERY_CHANNEL)
                                    .setContentTitle(UiStrings.t(c, "额度已恢复"))
                                    .setContentText(UiStrings.t(c, body))
                                    .setStyle(
                                            new Notification.BigTextStyle()
                                                    .bigText(UiStrings.t(c, body)))
                                    .setAutoCancel(true)
                                    .build());
                    Surfaces.published(c, RECOVERED);
                    for (QuotaSnapshot.Period p : recovered) state.exhausted.remove(p.id);
                    // Restart ordinary reports after this recovery, rather than delivering a
                    // backlog.
                    if (MonitorRuntime.periodicEnabled(c)) {
                        state.broadcastNext =
                                MonitorRuntime.now() + MonitorRuntime.periodicMinutes(c) * 60000L;
                        state.broadcastQueryAt = 0;
                    }
                    MonitorRuntime.save(c, state);
                    ConsumptionAlerts.postedGeneration = receipt.generation;
                    ConsumptionAlerts.postedVersion = receipt.version;
                });
    }

    static void sync(Context c) {
        synchronized (Vault.class) {
            if (!ScheduleReceiver.enabled(c)) {
                cancelWait(c);
                return;
            }
            Surfaces.prepareAccount(c);
            Surfaces.attempt("quota reset countdown", () -> countdown(c, MonitorRuntime.load(c)));
        }
    }

    private static void cancelWait(Context c) {
        c.getSystemService(NotificationManager.class).cancel(WAIT);
        waitIdentity = "";
    }

    private static void countdown(Context c, ConsumptionMonitor.State state) {
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        long reset = Long.MAX_VALUE;
        List<String> lines = new ArrayList<>();
        StringBuilder identity = new StringBuilder();
        for (Map.Entry<String, ExhaustionWait.Window> entry : state.exhausted.entrySet()) {
            ExhaustionWait.Window w = entry.getValue();
            if (w.recovered) continue;
            int scope = LegacyQuotaMapper.slot(entry.getKey());
            boolean future = w.reset > MonitorRuntime.now();
            if (future) reset = Math.min(reset, w.reset);
            String status =
                    future ? "预计重置 " + Store.time(w.reset) : w.reset > 0 ? "待查询确认" : "重置 · —";
            lines.add(Store.shortTitle(c, scope) + " · " + status);
            identity.append(entry.getKey())
                    .append(':')
                    .append(w.reset)
                    .append(':')
                    .append(future)
                    .append(';');
        }
        if (lines.isEmpty()) {
            manager.cancel(WAIT);
            waitIdentity = "";
            return;
        }
        String key = QuotaHistoryStore.currentAccount(c) + ":" + identity;
        if (key.equals(waitIdentity)) return;
        manager.createNotificationChannel(
                new NotificationChannel(
                        CHANNEL, UiStrings.t(c, "额度重置倒计时"), NotificationManager.IMPORTANCE_LOW));
        if (!Surfaces.canPost(c, CHANNEL)) return;
        String body = UiStrings.t(c, String.join("\n", lines));
        Notification.Builder b =
                Surfaces.builder(c, CHANNEL)
                        .setContentTitle(UiStrings.t(c, "额度已用尽 · 等待重置"))
                        .setContentText(body)
                        .setStyle(new Notification.BigTextStyle().bigText(body))
                        .setOnlyAlertOnce(true)
                        .setShowWhen(false);
        if (reset != Long.MAX_VALUE)
            b.setWhen(reset)
                    .setShowWhen(true)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setTimeoutAfter(Math.max(1, reset - MonitorRuntime.now()));
        manager.notify(WAIT, b.build());
        Surfaces.published(c, WAIT);
        waitIdentity = key;
    }

    private QuotaRecovery() {}
}
