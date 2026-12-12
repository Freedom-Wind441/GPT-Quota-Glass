package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.shwan.quotaglass.core.QuotaAnalysis;
import com.shwan.quotaglass.core.QuotaHistory;
import com.shwan.quotaglass.data.LegacyQuotaMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Native local analysis. No network access; query results refresh this owner in place. */
final class QuotaAnalysisPage extends LinearLayout {

    private final MainActivity activity;

    private final LinearLayout localBody, localResults;

    private final TextView sources;

    private final AccountUsagePage accountPage;

    private final TextView status, summary, coverage, selectedValue, selectedStatus, unallocated;

    private final LinearLayout cycles;

    private final QuotaAnalysisChart chart;

    private final GlassSegmentedControl ranges;

    private final TextView windows;

    private final GlassLayout localTrend;

    private final TextView cycleToggle, cycleEmpty;

    private final LinearLayout cycleBody;

    private boolean cyclesOpen;

    private final TextView more;

    private final TextView previousRange, nextRange, dateRange, latestRange;

    private Dialog activeDialog;

    private ThemeColors colors;

    private QuotaAnalysis.Result result, renderedCycles;

    private final Map<QuotaAnalysis.Cycle, TextView> cycleStates = new LinkedHashMap<>();

    private int cycleRows;

    private int request, selected, visibleCycles = 6;

    private String account;

    private long requestedDay = Long.MIN_VALUE;

    private ZoneId requestedZone;

    private final SharedPreferences.OnSharedPreferenceChangeListener accountListener =
            (p, key) -> {
                if (QuotaHistoryStore.ACCOUNT.equals(key)) {
                    clear();
                    reload();
                }
            };

    QuotaAnalysisPage(MainActivity activity) {
        super(activity);
        this.activity = activity;
        colors = new ThemeColors(activity);
        cyclesOpen = activity.analysisReview;
        visibleCycles = activity.analysisVisibleCycles;
        setOrientation(VERTICAL);
        sources = copy("", 16, true);
        sources.setMinHeight(dp(52));
        sources.setGravity(Gravity.CENTER_VERTICAL);
        sources.setPadding(dp(12), dp(6), dp(12), dp(6));
        AnalysisUi.click(sources, t("分析对象"), this::chooseObject);
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        AnalysisUi.slot(header, sources, new LinearLayout.LayoutParams(0, -2, 1));
        TextView refreshCurrent =
                AnalysisUi.compact(
                        activity,
                        header,
                        "刷新",
                        () -> {
                            if (activity.analysisMode == 0) reload();
                            else accountPageRefresh();
                        });
        AnalysisUi.place(refreshCurrent, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams sourceParams = new LinearLayout.LayoutParams(-1, -2);
        sourceParams.topMargin = dp(12);
        addView(header, sourceParams);
        localBody = new LinearLayout(activity);
        localBody.setOrientation(VERTICAL);
        addView(localBody);
        AnalysisUi.Filters filters = new AnalysisUi.Filters(activity);
        ranges =
                new GlassSegmentedControl(
                        activity,
                        new String[] {"7天", "30天"},
                        activity.analysisDays == 30 ? 1 : 0,
                        index -> {
                            if (!available()) return false;
                            activity.analysisDays = index == 0 ? 7 : 30;
                            activity.analysisSelectedAt = -1;
                            visibleCycles = activity.analysisVisibleCycles = 6;
                            clear();
                            reload();
                            return true;
                        });
        filters.addView(ranges, new LinearLayout.LayoutParams(0, -2, 1));
        windows = AnalysisUi.compact(activity, filters, "", this::chooseWindow);
        AnalysisUi.place(windows, new LinearLayout.LayoutParams(0, -2, 1));
        addSpaced(filters, 12, 4);
        LinearLayout dates = new LinearLayout(activity);
        dates.setOrientation(HORIZONTAL);
        previousRange = navigation("‹", "上一时段", () -> shiftRange(false));
        dateRange = navigation("", "选择结束日期", this::pickDate);
        nextRange = navigation("›", "下一时段", () -> shiftRange(true));
        dates.addView(previousRange, new LinearLayout.LayoutParams(dp(48), -2));
        AnalysisUi.slot(dates, dateRange, new LinearLayout.LayoutParams(0, -2, 1));
        ((LinearLayout) dateRange.getParent()).setGravity(Gravity.CENTER_HORIZONTAL);
        dates.addView(nextRange, new LinearLayout.LayoutParams(dp(48), -2));
        addSpaced(dates, 0, 0);
        latestRange = navigation("返回最近记录", "返回最近记录", () -> endDate(QuotaAnalysis.LATEST));
        AnalysisUi.slot(localBody, latestRange, new LinearLayout.LayoutParams(-1, -2));
        updateDates();
        status = copy("正在读取本地记录…", 13, false);
        status.setMinHeight(dp(24));
        addSpaced(status, 0, 4);
        localResults = new LinearLayout(activity);
        localResults.setOrientation(VERTICAL);
        localBody.addView(localResults);
        localTrend = card();
        selectedValue = copy("", 14, false);
        localTrend.addView(selectedValue);
        summary = copy("—", 30, true);
        summary.setMinHeight(dp(48));
        bold(summary);
        AnalysisUi.numbers(summary, true);
        localTrend.addView(summary);
        selectedStatus = copy("", 13, false);
        localTrend.addView(selectedStatus);
        selectedStatus.setVisibility(GONE);
        chart = new QuotaAnalysisChart(activity, this::select);
        localTrend.addView(
                chart,
                new LinearLayout.LayoutParams(
                        -1,
                        dp(
                                188
                                        + Math.max(
                                                        0,
                                                        getResources().getConfiguration().fontScale
                                                                - 1)
                                                * 45)));
        coverage = copy("", 13, false);
        addSpaced(localTrend, coverage, 10, 4);
        unallocated = copy("", 13, false);
        localTrend.addView(unallocated);
        unallocated.setVisibility(GONE);
        AnalysisUi.compact(activity, localTrend, "查看当日明细", this::dayDetail);
        cycleToggle = copy("周期复盘", 15, true);
        cycleToggle.setVisibility(GONE);
        cycleBody = new LinearLayout(activity);
        cycleBody.setOrientation(VERTICAL);
        localResults.addView(cycleBody);
        cycleEmpty = copy("暂无周期记录", 20, true);
        cycleEmpty.setMinHeight(dp(96));
        cycleBody.addView(cycleEmpty);
        cycles = new LinearLayout(activity);
        cycles.setOrientation(VERTICAL);
        cycleBody.addView(cycles);
        more =
                AnalysisUi.compact(
                        activity,
                        cycleBody,
                        "显示更多周期",
                        () -> {
                            visibleCycles += 6;
                            activity.analysisVisibleCycles = visibleCycles;
                            renderCycles();
                        });
        more.setVisibility(GONE);
        AnalysisUi.compact(
                activity,
                localBody,
                "查看额度记录",
                () -> {
                    if (available()) activity.switchTab(1);
                });
        AnalysisUi.Filters footer = new AnalysisUi.Filters(activity);
        localBody.addView(footer);
        TextView refresh = AnalysisUi.compact(activity, footer, "重新读取记录", this::reload);
        AnalysisUi.place(refresh, new LinearLayout.LayoutParams(0, -2, 1));
        accountPage =
                new AccountUsagePage(
                        activity,
                        () ->
                                activity.presentationActive
                                        && activity.analysisMode == 1
                                        && !activity.paging
                                        && activity.previewScroll == null
                                        && activity.inCurrent(this));
        addView(accountPage);
        localBody.setVisibility(activity.analysisMode == 0 ? VISIBLE : GONE);
        accountPage.setVisibility(activity.analysisMode == 1 ? VISIBLE : GONE);
        updateObject();
        updateCycleVisibility();
    }

    private void chooseWindow() {
        if (!available()) return;
        closeDialog();
        String[] labels = {Store.shortTitle(activity, 1), Store.shortTitle(activity, 2)};
        AlertDialog next =
                activity.dialogBuilder()
                        .setTitle(t("额度窗口"))
                        .setSingleChoiceItems(
                                labels,
                                activity.analysisWindow,
                                (d, which) -> {
                                    if (activeDialog == d && available() && isAttachedToWindow()) {
                                        activity.analysisWindow = which;
                                        clear();
                                        reload();
                                    }
                                    d.dismiss();
                                })
                        .setNegativeButton(t("取消"), null)
                        .create();
        next.setOnDismissListener(
                d -> {
                    if (activeDialog == next) activeDialog = null;
                });
        activeDialog = next;
        UiStyle.prepare(next);
        next.show();
    }

    private void accountPageRefresh() {
        if (accountPage != null) accountPage.refreshCurrent();
    }

    private int objectIndex() {
        return activity.analysisMode == 0
                ? cyclesOpen ? 6 : 5
                : activity.accountSection == 0 ? 4 : activity.activityMetric;
    }

    private String objectName() {
        if (activity.analysisMode == 0) return cyclesOpen ? "本机 · 周期复盘" : "本机 · 观测消耗";
        if (activity.accountSection == 0) return "账户 · 套餐周期";
        return new String[] {"账户 · 每日用量", "账户 · 消息轮次", "账户 · 技能使用", "账户 · 插件调用"}
                [activity.activityMetric];
    }

    private void updateObject() {
        sources.setText(t(objectName()) + " ›");
        sources.setContentDescription(t("分析对象") + "，" + t(objectName()));
    }

    private void chooseObject() {
        if (activity.paging || activity.previewScroll != null || !activity.inCurrent(this)) return;
        closeDialog();
        String[] names = {
            "账户 · 每日用量",
            "账户 · 消息轮次",
            "账户 · 技能使用",
            "账户 · 插件调用",
            "账户 · 套餐周期",
            "本机 · 观测消耗",
            "本机 · 周期复盘"
        };
        for (int i = 0; i < names.length; i++) names[i] = t(names[i]);
        long identity = AnalysisSession.get(activity).identityVersion();
        AlertDialog next =
                activity.dialogBuilder()
                        .setTitle(t("分析对象"))
                        .setSingleChoiceItems(
                                names,
                                objectIndex(),
                                (d, which) -> {
                                    if (activeDialog == d
                                            && isAttachedToWindow()
                                            && activity.inCurrent(this)
                                            && !activity.paging
                                            && activity.previewScroll == null
                                            && identity
                                                    == AnalysisSession.get(activity)
                                                            .identityVersion()
                                            && which >= 0
                                            && which < names.length) {
                                        accountPage.inactive();
                                        request++;
                                        if (which < 5) {
                                            activity.analysisMode = 1;
                                            activity.accountSection = which == 4 ? 0 : 1;
                                            if (which < 4) activity.activityMetric = which;
                                        } else {
                                            activity.analysisMode = 0;
                                            activity.analysisReview = cyclesOpen = which == 6;
                                        }
                                        updateObject();
                                        showSource();
                                    }
                                    d.dismiss();
                                })
                        .setNegativeButton(t("取消"), null)
                        .create();
        next.setOnDismissListener(
                d -> {
                    if (activeDialog == next) activeDialog = null;
                });
        activeDialog = next;
        UiStyle.prepare(next);
        next.show();
    }

    private void updateCycleVisibility() {
        cycleBody.setVisibility(cyclesOpen ? VISIBLE : GONE);
        localTrend.setVisibility(cyclesOpen ? GONE : VISIBLE);
        cycleToggle.setText(t("周期复盘") + (cyclesOpen ? " −" : " ›"));
        cycleToggle.setStateDescription(t(cyclesOpen ? "收起周期" : "查看周期"));
    }

    private void showSource() {
        closeDialog();
        accountPage.inactive();
        localBody.setVisibility(activity.analysisMode == 0 ? VISIBLE : GONE);
        accountPage.setVisibility(activity.analysisMode == 1 ? VISIBLE : GONE);
        if (activity.analysisMode == 0) reload();
        else accountPage.select();
        updateCycleVisibility();
    }

    private boolean available() {
        return activity.analysisMode == 0
                && !activity.paging
                && activity.previewScroll == null
                && activity.inCurrent(this);
    }

    private QuotaAnalysis.Range dates() {
        return QuotaAnalysis.range(
                System.currentTimeMillis(),
                ZoneId.systemDefault(),
                activity.analysisDays,
                activity.analysisEndDay);
    }

    private TextView navigation(String label, String description, Runnable action) {
        TextView view = copy(label, 16, true);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(48));
        view.setPadding(dp(4), dp(8), dp(4), dp(8));
        view.setFocusable(true);
        view.setContentDescription(t(description));
        view.setAccessibilityDelegate(
                new View.AccessibilityDelegate() {

                    @Override
                    public void onInitializeAccessibilityNodeInfo(
                            View v, AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(v, info);
                        info.setClassName("android.widget.Button");
                    }
                });
        UiStyle.textAction(view);
        UiStyle.touch(view);
        UiHaptics.bind(
                view,
                v -> {
                    if (view.isEnabled() && available()) action.run();
                });
        return view;
    }

    private void updateDates() {
        QuotaAnalysis.Range dates = dates();
        activity.analysisEndDay = dates.latest ? QuotaAnalysis.LATEST : dates.last.toEpochDay();
        dateRange.setText(
                dates.latest
                        ? t("截至今天")
                        : t("截至")
                                + " "
                                + dates.last.format(DateTimeFormatter.ofPattern("yyyy/MM/dd")));
        dateRange.setContentDescription(t("选择结束日期") + "，" + dateRange.getText());
        previousRange.setEnabled(dates.canPrevious());
        nextRange.setEnabled(dates.canNext());
        latestRange.setVisibility(dates.latest ? GONE : VISIBLE);
        for (int i = 0; i < 2; i++)
            ((TextView) ranges.getChildAt(i)).setText(t(i == 0 ? "7天" : "30天"));
    }

    private void shiftRange(boolean forward) {
        QuotaAnalysis.Range dates = dates();
        if (forward ? dates.canNext() : dates.canPrevious())
            endDate(forward ? dates.next() : dates.previous());
    }

    private void endDate(long endDay) {
        if (!available()) return;
        activity.analysisEndDay = endDay;
        activity.analysisSelectedAt = -1;
        visibleCycles = activity.analysisVisibleCycles = 6;
        clear();
        updateDates();
        reload();
    }

    private void closeDialog() {
        Dialog old = activeDialog;
        activeDialog = null;
        if (old != null) old.dismiss();
    }

    private void pickDate() {
        if (!available() || !isAttachedToWindow()) return;
        closeDialog();
        QuotaAnalysis.Range dates = dates();
        String owner = Store.p(getContext()).getString(QuotaHistoryStore.ACCOUNT, "");
        DatePickerDialog picker =
                new DatePickerDialog(
                        activity,
                        (view, year, month, day) -> {
                            if (available()
                                    && isAttachedToWindow()
                                    && owner.equals(
                                            Store.p(getContext())
                                                    .getString(QuotaHistoryStore.ACCOUNT, "")))
                                endDate(LocalDate.of(year, month + 1, day).toEpochDay());
                        },
                        dates.last.getYear(),
                        dates.last.getMonthValue() - 1,
                        dates.last.getDayOfMonth());
        ZoneId zone = ZoneId.systemDefault();
        picker.getDatePicker()
                .setMinDate(
                        LocalDate.ofEpochDay(dates.earliestEndDay)
                                .atStartOfDay(zone)
                                .toInstant()
                                .toEpochMilli());
        picker.getDatePicker()
                .setMaxDate(
                        LocalDate.ofEpochDay(dates.todayDay)
                                .atStartOfDay(zone)
                                .toInstant()
                                .toEpochMilli());
        picker.setTitle(t("选择结束日期"));
        picker.setOnDismissListener(
                dialog -> {
                    if (activeDialog == picker) activeDialog = null;
                });
        UiStyle.prepare(picker);
        activeDialog = picker;
        picker.show();
    }

    private int dp(float n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private TextView copy(String raw, float size, boolean foreground) {
        TextView view = new TextView(getContext());
        UiStyle.font(view);
        view.setIncludeFontPadding(true);
        view.setText(UiStrings.t(getContext(), raw));
        view.setTextSize(size);
        view.setTextColor(foreground ? colors.fg : colors.muted);
        view.setTag(foreground ? "theme:fg" : "theme:muted");
        return view;
    }

    private void bold(TextView text) {
        text.setTypeface(UiStyle.typeface(getContext(), true));
    }

    private void addSpaced(View child, int top, int bottom) {
        addSpaced(localBody, child, top, bottom);
    }

    private void addSpaced(LinearLayout parent, View child, int top, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(top);
        p.bottomMargin = dp(bottom);
        parent.addView(child, p);
    }

    private GlassLayout card() {
        GlassLayout view = new GlassLayout(getContext());
        view.setOrientation(VERTICAL);
        view.setPadding(dp(16), dp(18), dp(16), dp(10));
        view.setTag("theme:card");
        GlassMaterial.attach(view, GlassMaterial.Role.CARD, 24);
        addSpaced(localResults, view, 0, 16);
        return view;
    }

    private String t(String raw) {
        return UiStrings.t(getContext(), raw);
    }

    private String date(long time, String pattern) {
        ZoneId zone = result == null ? ZoneId.systemDefault() : result.zone;
        return Instant.ofEpochMilli(time).atZone(zone).format(DateTimeFormatter.ofPattern(pattern));
    }

    private String value(double amount, boolean partial) {
        return Double.isNaN(amount)
                ? "—"
                : (partial
                                ? ActivityUsageFormat.lowerBound(amount)
                                : ActivityUsageFormat.compact(amount, false))
                        + " "
                        + t("个百分点");
    }

    private String duration(long seconds) {
        if (seconds == 604800) return t("每周");
        return seconds % 3600 == 0
                ? seconds / 3600 + "H"
                : seconds % 60 == 0 ? seconds / 60 + t("分钟") : seconds + t("秒");
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Store.p(getContext()).registerOnSharedPreferenceChangeListener(accountListener);
        reload();
    }

    @Override
    protected void onDetachedFromWindow() {
        request++;
        closeDialog();
        Store.p(getContext()).unregisterOnSharedPreferenceChangeListener(accountListener);
        super.onDetachedFromWindow();
    }

    private void clear() {
        closeDialog();
        localResults.setVisibility(VISIBLE);
        result = null;
        chart.data(null, 0);
        if (chart.getVisibility() == VISIBLE) chart.setVisibility(INVISIBLE);
        summary.setText(t("正在读取…"));
        coverage.setText("");
        selectedValue.setText("—");
        selectedStatus.setText("—");
        unallocated.setVisibility(GONE);
        cycleEmpty.setVisibility(VISIBLE);
        cycles.removeAllViews();
        cycleStates.clear();
        renderedCycles = null;
        cycleRows = 0;
        more.setVisibility(GONE);
        status.setText(t("正在读取本地记录…"));
        status.setVisibility(VISIBLE);
    }

    void reload() {
        if (!isAttachedToWindow() || activity.analysisMode != 0) return;
        updateDates();
        String keyNow = Store.p(getContext()).getString(QuotaHistoryStore.ACCOUNT, "");
        if (account != null && !account.equals(keyNow)) clear();
        int token = ++request, days = activity.analysisDays, window = activity.analysisWindow;
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        long endDay = activity.analysisEndDay;
        requestedDay = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay();
        requestedZone = zone;
        Context app = getContext().getApplicationContext();
        QuotaHistoryStore.execute(
                () -> {
                    try {
                        String key;
                        long version;
                        List<QuotaHistory.Sample> samples;
                        synchronized (Vault.class) {
                            key = QuotaHistoryStore.currentAccount(app);
                            version = QueryState.version(app);
                            // Identity can be revised before the displayed range. Use the same
                            // bounded retained context for 7/30 days so candidate status agrees.
                            samples = QuotaHistoryStore.load(app, 0);
                        }
                        QuotaAnalysis.Result next =
                                QuotaAnalysis.aggregate(
                                        samples,
                                        LegacyQuotaMapper.id(window + 1),
                                        now,
                                        zone,
                                        days,
                                        endDay);
                        final String owner = key;
                        final long revision = version;
                        post(
                                () -> {
                                    if (token != request
                                            || !isAttachedToWindow()
                                            || activity.analysisMode != 0) return;
                                    synchronized (Vault.class) {
                                        if (!owner.equals(
                                                        Store.p(app)
                                                                .getString(
                                                                        QuotaHistoryStore.ACCOUNT,
                                                                        ""))
                                                || revision != QueryState.version(app)) {
                                            reload();
                                            return;
                                        }
                                    }
                                    account = owner;
                                    result = next;
                                    localResults.setVisibility(VISIBLE);
                                    windows.setText(
                                            t(Store.shortTitle(activity, window + 1)) + " ›");
                                    boolean hasTrend =
                                            next.days.stream()
                                                    .anyMatch(day -> !Double.isNaN(day.consumed));
                                    chart.setVisibility(hasTrend ? VISIBLE : GONE);
                                    status.setText(
                                            t(next.recordedDays == 0 ? "暂无可分析的账户记录" : "本机记录")
                                                    + (Store.p(app)
                                                                    .getBoolean(
                                                                            "history_storage_error",
                                                                            false)
                                                            ? " · " + t("部分记录未能保存")
                                                            : ""));
                                    status.setVisibility(VISIBLE);
                                    summary.setText(t(hasTrend ? "所选日期" : "尚无可比较的消耗"));
                                    summary.setTextSize(hasTrend ? 30 : 22);
                                    coverage.setText(
                                            t("有记录")
                                                    + " "
                                                    + next.recordedDays
                                                    + " / "
                                                    + days
                                                    + " "
                                                    + t("天")
                                                    + (next.duration > 0
                                                            ? " · " + duration(next.duration)
                                                            : "")
                                                    + "\n"
                                                    + t("手机时区")
                                                    + " · "
                                                    + next.range.first.format(
                                                            DateTimeFormatter.ofPattern(
                                                                    "yyyy/MM/dd"))
                                                    + " – "
                                                    + next.range.last.format(
                                                            DateTimeFormatter.ofPattern("MM/dd")));
                                    selected = next.days.size() - 1;
                                    for (int i = 0; i < next.days.size(); i++)
                                        if (next.days.get(i).start == activity.analysisSelectedAt)
                                            selected = i;
                                    chart.data(next, selected);
                                    select(selected);
                                    unallocated.setVisibility(
                                            next.unallocated > .000001 ? VISIBLE : GONE);
                                    unallocated.setText(
                                            t("跨日未分配") + " " + value(next.unallocated, false));
                                    renderCycles();
                                });
                    } catch (RuntimeException failure) {
                        post(
                                () -> {
                                    if (token != request
                                            || !isAttachedToWindow()
                                            || activity.analysisMode != 0) return;
                                    if (result == null) clear();
                                    requestedDay = Long.MIN_VALUE;
                                    status.setText(t("记录读取失败，请检查存储空间后重试。"));
                                });
                    }
                });
    }

    private void select(int index) {
        if (result == null) return;
        selected = Math.max(0, Math.min(result.days.size() - 1, index));
        QuotaAnalysis.Day day = result.days.get(selected);
        if (activity.inCurrent(this)) activity.analysisSelectedAt = day.start;
        selectedValue.setText(date(day.start, "yyyy/MM/dd") + " · " + t("所选日期"));
        boolean hasTrend = result.days.stream().anyMatch(item -> !Double.isNaN(item.consumed));
        summary.setText(
                hasTrend
                        ? Double.isNaN(day.consumed) ? "—" : value(day.consumed, day.partial)
                        : t("尚无可比较的消耗"));
        selectedStatus.setText(
                t(
                        day.lastAt == 0 && day.observations.isEmpty()
                                ? "暂无记录"
                                : Double.isNaN(day.consumed)
                                        ? "暂无可比较记录"
                                        : day.partial ? "观测不完整" : "观测区间完整"));
        String window =
                result.duration > 0
                        ? duration(result.duration)
                        : t(Store.shortTitle(activity, activity.analysisWindow + 1));
        String spokenValue = Double.isNaN(day.consumed) ? t("未知") : summary.getText().toString();
        if (spokenValue.startsWith("≥")) spokenValue = t("至少") + " " + spokenValue.substring(1);
        else if (spokenValue.startsWith(">"))
            spokenValue = t("大于") + " " + spokenValue.substring(1);
        else if (spokenValue.startsWith("<"))
            spokenValue = t("小于") + " " + spokenValue.substring(1);
        String chartState =
                selectedValue.getText()
                        + "，"
                        + window
                        + "，"
                        + spokenValue
                        + "，"
                        + selectedStatus.getText();
        chart.select(selected);
        chart.setContentDescription(t("每日观测消耗"));
        chart.setStateDescription(chartState);
    }

    private void dayDetail() {
        if (result == null || !available()) return;
        QuotaAnalysis.Day day = result.days.get(selected);
        detail(
                date(day.start, "yyyy/MM/dd"),
                t("记录到的消耗")
                        + "："
                        + value(day.consumed, day.partial)
                        + "\n"
                        + t("最后有效剩余")
                        + "："
                        + (Double.isNaN(day.remaining)
                                ? "—"
                                : ActivityUsageFormat.percent(day.remaining) + "%")
                        + (day.lastAt > 0
                                ? "\n" + t("截至") + " " + date(day.lastAt, "MM/dd HH:mm")
                                : ""),
                day.observations);
    }

    private void detail(
            String title, String description, List<QuotaAnalysis.Observation> observations) {
        if (!available() || !isAttachedToWindow()) return;
        closeDialog();
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(VERTICAL);
        body.setPadding(dp(20), dp(8), dp(20), dp(12));
        body.addView(copy(description, 14, true));
        TextView heading =
                copy(
                        Store.shortTitle(activity, activity.analysisWindow + 1) + " · " + t("观测记录"),
                        17,
                        true);
        bold(heading);
        addSpaced(body, heading, 18, 8);
        LinearLayout rows = new LinearLayout(activity);
        rows.setOrientation(VERTICAL);
        body.addView(rows);
        TextView count = copy("", 13, false);
        body.addView(count);
        TextView expand = navigation("显示更多记录", "显示更多记录", () -> {});
        AnalysisUi.slot(body, expand, new LinearLayout.LayoutParams(-1, -2));
        int[] shown = {0};
        Runnable append =
                () -> {
                    int stop = Math.min(observations.size(), shown[0] + 20);
                    while (shown[0] < stop) {
                        QuotaAnalysis.Observation observation =
                                observations.get(observations.size() - 1 - shown[0]++);
                        TextView row =
                                copy(
                                        date(observation.at, "MM/dd HH:mm:ss")
                                                + " · "
                                                + (Double.isNaN(observation.remaining)
                                                        ? "—"
                                                        : ActivityUsageFormat.percent(
                                                                        observation.remaining)
                                                                + "%")
                                                + "\n"
                                                + (observation.identityUncertain
                                                        ? "—"
                                                        : observation.included
                                                                ? t("本次观测消耗")
                                                                        + "："
                                                                        + value(
                                                                                observation
                                                                                        .consumed,
                                                                                false)
                                                                : t("未纳入统计"))
                                                + (Double.isNaN(observation.consumed)
                                                        ? ""
                                                        : "\n"
                                                                + date(
                                                                        observation.start,
                                                                        "MM/dd HH:mm:ss")
                                                                + " – "
                                                                + date(
                                                                        observation.at,
                                                                        "MM/dd HH:mm:ss")),
                                        14,
                                        true);
                        row.setPadding(0, dp(10), 0, dp(10));
                        rows.addView(row);
                    }
                    count.setText(t("已显示") + " " + shown[0] + " / " + observations.size());
                    expand.setVisibility(shown[0] < observations.size() ? VISIBLE : GONE);
                };
        UiHaptics.bind(expand, v -> append.run());
        append.run();
        if (observations.isEmpty()) rows.addView(copy("暂无记录", 14, false));
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(body);
        AlertDialog dialog =
                activity.dialogBuilder()
                        .setTitle(title)
                        .setView(scroll)
                        .setPositiveButton("关闭", null)
                        .create();
        dialog.setOnDismissListener(
                closed -> {
                    if (activeDialog == dialog) activeDialog = null;
                });
        UiStyle.prepare(dialog);
        activeDialog = dialog;
        dialog.show();
    }

    private void renderCycles() {
        if (renderedCycles != result) {
            cycles.removeAllViews();
            cycleStates.clear();
            cycleRows = 0;
            renderedCycles = result;
        }
        more.setVisibility(GONE);
        if (result == null) return;
        if (result.cycles.isEmpty() && cycles.getChildCount() == 0) {
            addSpaced(cycles, copy("暂无可分析的周期", 14, false), 8, 12);
            return;
        }
        for (int i = cycleRows; i < Math.min(visibleCycles, result.cycles.size()); i++) {
            QuotaAnalysis.Cycle cycle = result.cycles.get(i);
            LinearLayout row = new LinearLayout(getContext());
            row.setOrientation(VERTICAL);
            row.setPadding(0, dp(12), 0, dp(12));
            row.setMinimumHeight(dp(64));
            String title =
                    date(cycle.start, "MM/dd HH:mm") + " – " + date(cycle.reset, "MM/dd HH:mm");
            AnalysisUi.ValueRow columns =
                    new AnalysisUi.ValueRow(
                            activity, title, value(cycle.consumed, cycle.partial) + "  ›", true);
            row.addView(columns);
            TextView cycleState = copy(cycleState(cycle), 13, false);
            cycleStates.put(cycle, cycleState);
            row.addView(cycleState);
            row.setFocusable(true);
            row.setContentDescription(title + "，" + value(cycle.consumed, cycle.partial));
            row.setTag("theme:row");
            row.setBackground(UiStyle.ripple(getContext(), UiStyle.round(0, dp(12)), dp(12)));
            UiStyle.touch(row);
            UiHaptics.bind(
                    row,
                    v ->
                            detail(
                                    t("周期复盘"),
                                    title
                                            + "\n\n"
                                            + t("范围内观测消耗")
                                            + "："
                                            + value(cycle.consumed, cycle.partial)
                                            + "\n"
                                            + t("最后有效剩余")
                                            + "："
                                            + ActivityUsageFormat.percent(cycle.remaining)
                                            + "%"
                                            + "\n"
                                            + t("截至")
                                            + " "
                                            + date(cycle.lastAt, "MM/dd HH:mm"),
                                    cycle.observations));
            if (i > 0) {
                View divider = new View(getContext());
                divider.setTag("theme:analysis-divider");
                divider.setBackgroundColor(ThemeColors.blend(colors.card, colors.muted, .15f));
                cycles.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
            }
            cycles.addView(row);
        }
        cycleRows = Math.min(visibleCycles, result.cycles.size());
        more.setVisibility(visibleCycles < result.cycles.size() ? VISIBLE : GONE);
    }

    void palette(ThemeColors value) {
        colors = value;
        GlassMaterial.palette(localTrend, value);
        accountPage.palette(value);
        ranges.palette(value);
        chart.palette(value);
        AnalysisUi.palette(this, value);
        more.setTextColor(value.accent);
        UiStyle.textActionPalette(more);
    }

    void refreshClock() {
        if (activity.analysisMode != 0) {
            accountPage.refreshClock();
            return;
        }
        for (Map.Entry<QuotaAnalysis.Cycle, TextView> entry : cycleStates.entrySet())
            entry.getValue().setText(cycleState(entry.getKey()));
        ZoneId zone = ZoneId.systemDefault();
        long today = Instant.now().atZone(zone).toLocalDate().toEpochDay();
        boolean reset =
                result != null
                        && result.cycles.stream()
                                .anyMatch(
                                        cycle ->
                                                cycle.ongoing
                                                        && cycle.reset
                                                                <= System.currentTimeMillis());
        if (!zone.equals(requestedZone) || requestedDay != today || reset) reload();
    }

    private String cycleState(QuotaAnalysis.Cycle cycle) {
        if (cycle.identityUncertain) return "—";
        if (cycle.superseded) return t("已被后续观测替代");
        return t(cycle.reset <= System.currentTimeMillis() ? "已到重置时间" : "按时间进行中")
                + " · "
                + t("最后观测")
                + " "
                + date(cycle.lastAt, "MM/dd HH:mm");
    }

    static void activateAccount(View view) {
        if (view instanceof QuotaAnalysisPage) {
            ((QuotaAnalysisPage) view).accountPage.activate();
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) activateAccount(group.getChildAt(i));
        }
    }

    static void refreshClock(View view) {
        if (view instanceof QuotaAnalysisPage) {
            ((QuotaAnalysisPage) view).refreshClock();
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) refreshClock(group.getChildAt(i));
        }
    }
}
