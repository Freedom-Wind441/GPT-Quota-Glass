package com.shwan.quotaglass;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.shwan.quotaglass.core.RefreshPolicy;

import java.util.Arrays;

/** Existing settings components and instantaneous preferences; no query or quota calculation. */
final class MonitorSettings {

    static void updates(MainActivity a) {
        LinearLayout parent = a.block();
        SettingsReveal details = new SettingsReveal(a);
        boolean polling = a.prefs().getBoolean("poll", false);
        a.toggle(
                parent,
                "自动查询",
                polling,
                (v, on) -> {
                    if (!active(a, parent)) return;
                    a.prefs().edit().putBoolean("poll", on).apply();
                    if (!on && MonitorRuntime.configured(a)) MonitorRuntime.resetBaselines(a);
                    if (on) updateDetails(a, details);
                    details.expanded(on, true);
                    a.planSaved();
                    refresh(a.page);
                });
        parent.addView(details);
        if (polling) updateDetails(a, details);
        details.expanded(polling, false);
        if (!(GeminiRefresh.selected(a) ? a.platforms.geminiReading != null : Vault.connected(a)))
            a.row(parent, "连接账户", "自动查询需要连接账户", () -> a.openSection(Routes.ACCOUNT));
    }

    private static void updateDetails(MainActivity a, SettingsReveal parent) {
        parent.removeAllViews();
        a.chooseInterval(parent, () -> updateDetails(a, parent));
        SettingsReveal strategy = new SettingsReveal(a);
        a.toggle(
                parent,
                "自适应额度监测",
                MonitorRuntime.configured(a),
                (v, on) -> {
                    if (!active(a, parent) || !a.prefs().getBoolean("poll", false)) return;
                    a.prefs().edit().putBoolean(MonitorRuntime.ENABLED, on).apply();
                    MonitorRuntime.resetBaselines(a);
                    if (on) activeDetails(a, strategy);
                    strategy.expanded(on, true);
                    a.planSaved();
                    refresh(a.page);
                });
        parent.addView(strategy);
        if (MonitorRuntime.configured(a)) activeDetails(a, strategy);
        strategy.expanded(MonitorRuntime.configured(a), false);
    }

    private static void activeDetails(MainActivity a, SettingsReveal parent) {
        parent.removeAllViews();
        int count = 0;
        for (int minutes : ScheduleReceiver.MINUTES)
            if (minutes <= ScheduleReceiver.interval(a)) count++;
        final int[] minutes = Arrays.copyOf(ScheduleReceiver.MINUTES, count);
        final String[] labels = Arrays.copyOf(ScheduleReceiver.LABELS, count);
        a.row(
                parent,
                "使用中检测间隔",
                MonitorRuntime.activeInterval(a) + " 分钟",
                () -> {
                    if (!strategyActive(a, parent)) return;
                    SettingsSelector.show(
                            a,
                            "使用中检测间隔",
                            labels,
                            index(MonitorRuntime.activeInterval(a), minutes),
                            n -> {
                                if (!strategyActive(a, parent)) return;
                                a.prefs()
                                        .edit()
                                        .putInt(MonitorRuntime.INTERVAL, minutes[n])
                                        .apply();
                                a.planSaved();
                                activeDetails(a, parent);
                            });
                });
        TextView status = a.text(UiStrings.t(a, MonitorRuntime.status(a)), 14, a.muted);
        status.setTag("monitor:status");
        parent.addView(status);
    }

    private static boolean strategyActive(MainActivity a, View view) {
        return active(a, view)
                && a.prefs().getBoolean("poll", false)
                && MonitorRuntime.configured(a);
    }

    static void notifications(MainActivity a) {
        LinearLayout parent = a.block();
        SettingsReveal consumption = new SettingsReveal(a);
        boolean consume = a.prefs().getBoolean(MonitorRuntime.ALERTS, false);
        a.toggle(
                parent,
                "消耗播报",
                consume,
                (v, on) -> {
                    if (!active(a, parent)) return;
                    a.prefs().edit().putBoolean(MonitorRuntime.ALERTS, on).apply();
                    if (on) consumptionDetails(a, consumption);
                    consumption.expanded(on, true);
                });
        parent.addView(consumption);
        if (consume) consumptionDetails(a, consumption);
        consumption.expanded(consume, false);
        LinearLayout periodic = a.block();
        SettingsReveal details = new SettingsReveal(a);
        boolean enabled = a.prefs().getBoolean(MonitorRuntime.PERIODIC, false);
        a.toggle(
                periodic,
                "定期额度播报",
                enabled,
                (v, on) -> {
                    if (!active(a, periodic)) return;
                    a.prefs().edit().putBoolean(MonitorRuntime.PERIODIC, on).apply();
                    MonitorRuntime.periodicChanged(a);
                    a.planSaved();
                    if (on) periodicDetails(a, details);
                    details.expanded(on, true);
                });
        periodic.addView(details);
        if (enabled) periodicDetails(a, details);
        details.expanded(enabled, false);
    }

    private static boolean active(MainActivity a, View view) {
        return a.inCurrent(view) && !a.paging && a.previewScroll == null;
    }

    private static boolean consumptionActive(MainActivity a, View view) {
        return active(a, view) && a.prefs().getBoolean(MonitorRuntime.ALERTS, false);
    }

    private static void consumptionDetails(MainActivity a, SettingsReveal parent) {
        parent.removeAllViews();
        Runnable refresh = () -> consumptionDetails(a, parent);
        int mode = Math.max(0, Math.min(2, a.prefs().getInt(MonitorRuntime.MODE, 0)));
        String[] modes = {"按下降幅度", "按时间", "幅度或时间"};
        a.row(
                parent,
                "播报方式",
                modes[mode],
                () -> {
                    if (!consumptionActive(a, parent)) return;
                    SettingsSelector.show(
                            a,
                            "播报方式",
                            modes,
                            mode,
                            n -> {
                                if (!consumptionActive(a, parent)) return;
                                a.prefs().edit().putInt(MonitorRuntime.MODE, n).apply();
                                refresh.run();
                            });
                });
        if (mode != 1) amount(a, parent, refresh);
        if (mode != 0) minutes(a, parent, MonitorRuntime.TIME, "提醒间隔", 5, false, refresh);
        dependency(a, parent, "monitor:consumption");
    }

    private static void periodicDetails(MainActivity a, SettingsReveal parent) {
        parent.removeAllViews();
        minutes(
                a,
                parent,
                MonitorRuntime.PERIODIC_INTERVAL,
                "播报间隔",
                60,
                true,
                () -> periodicDetails(a, parent));
        dependency(a, parent, "monitor:periodic");
    }

    private static void dependency(MainActivity a, LinearLayout parent, String tag) {
        TextView status = a.text("", 13, a.muted);
        status.setTag(tag);
        parent.addView(status);
        refresh(status);
    }

    private static void amount(MainActivity a, LinearLayout parent, Runnable refresh) {
        int[] amounts = {1, 2, 5, 10, 20, 25};
        String[] labels = new String[amounts.length];
        int selected = 2;
        for (int i = 0; i < amounts.length; i++) {
            labels[i] = "每下降" + amounts[i] + "个百分点提醒";
            if (amounts[i] == a.prefs().getInt(MonitorRuntime.THRESHOLD, 5)) selected = i;
        }
        final int checked = selected;
        a.row(
                parent,
                "下降幅度",
                a.prefs().getInt(MonitorRuntime.THRESHOLD, 5) + " 个百分点",
                () ->
                        SettingsSelector.show(
                                a,
                                "下降幅度",
                                labels,
                                checked,
                                n -> {
                                    if (!consumptionActive(a, parent)) return;
                                    a.prefs()
                                            .edit()
                                            .putInt(MonitorRuntime.THRESHOLD, amounts[n])
                                            .apply();
                                    refresh.run();
                                }));
    }

    private static void minutes(
            MainActivity a,
            LinearLayout parent,
            String key,
            String title,
            int defaultValue,
            boolean reschedule,
            Runnable refresh) {
        int value = RefreshPolicy.intervalMinutes(a.prefs().getInt(key, defaultValue));
        a.row(
                parent,
                title,
                value + " 分钟",
                () ->
                        SettingsSelector.show(
                                a,
                                title,
                                ScheduleReceiver.LABELS,
                                index(value, ScheduleReceiver.MINUTES),
                                n -> {
                                    String enabled =
                                            reschedule
                                                    ? MonitorRuntime.PERIODIC
                                                    : MonitorRuntime.ALERTS;
                                    if (!active(a, parent) || !a.prefs().getBoolean(enabled, false))
                                        return;
                                    a.prefs()
                                            .edit()
                                            .putInt(key, ScheduleReceiver.MINUTES[n])
                                            .apply();
                                    if (reschedule) {
                                        MonitorRuntime.periodicChanged(a);
                                        a.planSaved();
                                    }
                                    refresh.run();
                                }));
    }

    static void home(MainActivity a, LinearLayout parent) {
        TextView status = a.text("", 13, a.muted);
        status.setTag("monitor:home");
        status.setGravity(Gravity.CENTER);
        parent.addView(status);
        refresh(status);
    }

    static void refresh(View view) {
        if (view instanceof TextView && "monitor:home".equals(view.getTag())) {
            Context context = view.getContext();
            String status =
                    GeminiRefresh.selected(context)
                            ? GeminiRefresh.status(context)
                            : MonitorRuntime.homeStatus(context);
            ((TextView) view).setText(UiStrings.t(view.getContext(), status));
            view.setVisibility(status.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (view instanceof TextView && "monitor:status".equals(view.getTag()))
            ((TextView) view)
                    .setText(
                            UiStrings.t(
                                    view.getContext(),
                                    GeminiRefresh.selected(view.getContext())
                                            ? GeminiRefresh.status(view.getContext())
                                            : MonitorRuntime.status(view.getContext())));
        if (view instanceof TextView
                && ("monitor:consumption".equals(view.getTag())
                        || "monitor:periodic".equals(view.getTag()))) {
            Context c = view.getContext();
            String status =
                    !Store.p(c).getBoolean("poll", false)
                            ? "自动查询已关闭"
                            : "monitor:consumption".equals(view.getTag())
                                            && !GeminiRefresh.selected(c)
                                            && !MonitorRuntime.configured(c)
                                    ? "需开启自适应监测"
                                    : "";
            ((TextView) view).setText(UiStrings.t(c, status));
            view.setVisibility(status.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) refresh(group.getChildAt(i));
        }
    }

    static int index(int minutes, int[] values) {
        for (int i = 0; i < values.length; i++) if (values[i] == minutes) return i;
        return 0;
    }

    private MonitorSettings() {}
}
