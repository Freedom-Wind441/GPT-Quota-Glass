package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.Metric;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Read-on-demand daily metrics, separate denominators and truthful range/freshness. */
final class ActivityUsagePage extends LinearLayout {

    private final MainActivity activity;

    private final BooleanSupplier available;

    private final TextView metricButton,
            fetch,
            refresh,
            status,
            summary,
            units,
            overviewTitle,
            basis,
            grouping,
            more,
            diagnostics;

    private final GlassLayout overview;

    private final LinearLayout days;

    private final GlassSegmentedControl ranges;

    private final TextView listToggle, listCaption;

    private final LinearLayout composition;

    private ActivityUsage composedData;

    private ActivityUsage.Day composedDay;

    private String composedDimension;

    private final ActivityUsageChart chart;

    private final TextView chartScale, chartLegend, selectedValue, selectedDetails, rangeCaption;

    private final AnalysisSession session;

    private AnalysisReadingState.Reading reading;

    private final Map<LocalDate, DayRow> rows = new LinkedHashMap<>();

    private ActivityUsage renderedData;

    private long observedIdentity = Long.MIN_VALUE;

    private final Runnable changed = this::sessionChanged;

    private void sessionChanged() {
        long identity = session.identityVersion();
        boolean replaced = observedIdentity != identity;
        observedIdentity = identity;
        render();
        if (replaced) activate();
    }

    private ViewTreeObserver scrollObserver;

    private boolean restoringScroll;

    private final ViewTreeObserver.OnScrollChangedListener scrolled = this::savePosition;

    private void savePosition() {
        ScrollView scroll = AnalysisReadingState.scroll(this);
        if (!restoringScroll && scroll != null && reading != null && available.getAsBoolean())
            reading.scroll = scroll.getScrollY();
    }

    private final String[] metricNames = {"每日用量", "消息轮次", "技能使用", "插件调用"};

    private final String[] dimensionNames = {"模型", "功能", "界面", "发起方式"};

    private final String[] dimensions = {"model", "thread_source", "surface", "turn_trigger"};

    private ThemeColors colors;

    private AlertDialog dialog;

    private boolean archiveOpen;

    private DetailPosition detailPosition;

    private ViewTreeObserver detailObserver;

    private ViewTreeObserver.OnPreDrawListener detailRestore;

    ActivityUsagePage(MainActivity activity, BooleanSupplier available) {
        super(activity);
        this.activity = activity;
        this.available = available;
        session = AnalysisSession.get(activity);
        colors = new ThemeColors(activity);
        setOrientation(VERTICAL);
        AnalysisUi.Filters filters = new AnalysisUi.Filters(activity);
        ranges =
                new GlassSegmentedControl(
                        activity,
                        new String[] {"7天", "30天"},
                        activity.activityDays == 30 ? 1 : 0,
                        index -> {
                            if (!available.getAsBoolean()) return false;
                            savePosition();
                            activity.activityDays = index == 0 ? 7 : 30;
                            render();
                            restoreScroll();
                            activate();
                            return true;
                        });
        filters.addView(ranges, new LayoutParams(0, -2, 1));
        rangeCaption = copy("", 13, false);
        rangeCaption.setPadding(dp(12), 0, 0, 0);
        filters.addView(rangeCaption, new LayoutParams(0, -2, 1));
        add(filters, 12, 8);
        // The workspace owns metric selection; keep one entry rather than another navigation row.
        metricButton = copy("", 14, true);
        AnalysisUi.click(metricButton, t("统计指标"), this::chooseMetric);
        status = copy("正在读取…", 13, false);
        status.setMinHeight(dp(24));
        add(status, 0, 4);
        fetch =
                AnalysisUi.compact(
                        activity,
                        this,
                        "重试所选统计",
                        () -> {
                            if (!available.getAsBoolean()) return;
                            AnalysisSession.Daily current =
                                    session.daily(metric(), activity.activityDays);
                            if (current.outcome != null
                                            && current.outcome.status
                                                    == ActivityUsageClient.Status.AUTH
                                    || current.outcome == null && session.authorizationRequired())
                                activity.openSection(Routes.ACCOUNT);
                            else load();
                        });
        overview = card();
        overviewTitle = copy("", 15, true);
        overviewTitle.setVisibility(GONE);
        LinearLayout selected = new LinearLayout(activity);
        selected.setOrientation(HORIZONTAL);
        selected.setGravity(Gravity.CENTER_VERTICAL);
        selectedValue = copy("", 14, false);
        selectedValue.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        selected.addView(selectedValue, new LayoutParams(0, -2, 1));
        overview.addView(selected);
        summary = copy("—", 32, true);
        summary.setMinHeight(dp(48));
        summary.setTypeface(UiStyle.typeface(activity, true));
        AnalysisUi.numbers(summary, true);
        overview.addView(summary);
        units = copy("", 13, false);
        overview.addView(units);
        refresh = AnalysisUi.compact(activity, overview, "刷新", this::load);
        chartScale = copy("", 13, false);
        chartScale.setVisibility(GONE);
        chart = new ActivityUsageChart(activity, this::selectDate, this::showSelectedDetails);
        overview.addView(
                chart,
                new LayoutParams(
                        -1,
                        dp(
                                188
                                        + Math.max(
                                                        0,
                                                        getResources().getConfiguration().fontScale
                                                                - 1)
                                                * 45)));
        chartLegend = copy("", 12, false);
        overview.addView(chartLegend);
        basis = copy("", 13, false);
        basis.setPadding(0, dp(10), 0, dp(10));
        overview.addView(basis);
        AnalysisUi.Filters groupingRow = new AnalysisUi.Filters(activity);
        overview.addView(groupingRow);
        grouping = AnalysisUi.compact(activity, groupingRow, "按模型", this::chooseDimension);
        AnalysisUi.place(grouping, new LayoutParams(0, -2, 1));
        selectedDetails =
                AnalysisUi.compact(activity, groupingRow, "查看全部分项 ›", this::showSelectedDetails);
        AnalysisUi.place(selectedDetails, new LayoutParams(0, -2, 1));
        composition = new LinearLayout(activity);
        composition.setOrientation(VERTICAL);
        composition.setMinimumHeight(
                dp(3 * (16 + 24 * getResources().getConfiguration().fontScale)));
        overview.addView(composition);
        listToggle = AnalysisUi.compact(activity, this, "全部日期 ›", this::showArchive);
        listCaption = copy("", 12, false);
        days = new LinearLayout(activity);
        days.setOrientation(VERTICAL);
        days.setVisibility(GONE);
        more =
                AnalysisUi.action(
                        activity,
                        new LinearLayout(activity),
                        "显示更多日期",
                        () -> {
                            if (available.getAsBoolean() && reading != null) {
                                reading.visible += 7;
                                render();
                            }
                        },
                        false);
        ((LinearLayout) more.getParent()).removeView(more);
        AnalysisUi.Filters auxiliary = new AnalysisUi.Filters(activity);
        diagnostics =
                AnalysisUi.compact(
                        activity,
                        auxiliary,
                        "读取诊断",
                        () -> {
                            if (available.getAsBoolean()) diagnostic();
                        });
        AnalysisUi.place(diagnostics, new LayoutParams(0, -2, 1));
        diagnostics.setTextColor(colors.muted);
        diagnostics.setTag("theme:muted");
        UiStyle.textActionPalette(diagnostics);
        add(auxiliary, 8, 8);
        render();
    }

    private String t(String raw) {
        return UiStrings.t(getContext(), raw);
    }

    private Metric metric() {
        return Metric.values()[activity.activityMetric];
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView copy(String raw, float size, boolean primary) {
        TextView view = new TextView(getContext());
        UiStyle.font(view);
        view.setIncludeFontPadding(true);
        view.setText(t(raw));
        view.setTextSize(size);
        view.setTextColor(primary ? colors.fg : colors.muted);
        view.setTag(primary ? "theme:fg" : "theme:muted");
        return view;
    }

    private void add(View view, int top, int bottom) {
        LayoutParams p = new LayoutParams(-1, -2);
        p.topMargin = dp(top);
        p.bottomMargin = dp(bottom);
        addView(view, p);
    }

    private GlassLayout card() {
        GlassLayout card = new GlassLayout(getContext());
        card.setOrientation(VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setTag("theme:card");
        GlassMaterial.attach(card, GlassMaterial.Role.CARD, 24);
        add(card, 0, 8);
        return card;
    }

    private String date(long time) {
        return Instant.ofEpochMilli(time)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"));
    }

    private String completeness(ActivityUsage.Day day, ActivityUsage data) {
        switch (data.completeness(day)) {
            case NOT_FULL_DAY:
                return t("当日数据未完整");
            case CUTOFF_UNKNOWN:
                return t("完整性未确认");
            default:
                return t("完整性未确认");
        }
    }

    private String amount(Double value, ActivityUsage data) {
        return ActivityUsageFormat.compact(value, data.metric != Metric.USAGE);
    }

    private String unit(ActivityUsage data) {
        if (data.metric == Metric.USAGE && data.isPercent()) return t("模型合计（%）");
        return data.metric == Metric.USAGE
                ? (data.units.equals("credits") ? t("套餐用量积分") : t("用量单位") + " (" + data.units + ")")
                : t(data.metric == Metric.MESSAGES ? "轮次" : "次");
    }

    void inactive() {
        savePosition();
        session.stopDaily();
        chart.cancelInput();
        closeDialog();
    }

    private void closeDialog() {
        cancelDetailRestore();
        detailPosition = null;
        AlertDialog old = dialog;
        dialog = null;
        archiveOpen = false;
        if (old != null) old.dismiss();
        days.setVisibility(GONE);
    }

    private void cancelDetailRestore() {
        if (detailObserver != null && detailObserver.isAlive() && detailRestore != null)
            detailObserver.removeOnPreDrawListener(detailRestore);
        detailObserver = null;
        detailRestore = null;
    }

    /** Restore after layout and native focus return, only to the same account/result/reading. */
    private final class DetailPosition {

        final ActivityUsage data = renderedData;

        final AnalysisReadingState.Reading owner = reading;

        final View anchor;

        final int scroll, anchorY;

        DetailPosition(View anchor) {
            this.anchor = anchor;
            ScrollView parent = AnalysisReadingState.scroll(ActivityUsagePage.this);
            scroll = parent == null ? 0 : parent.getScrollY();
            int[] location = new int[2];
            if (anchor != null) anchor.getLocationInWindow(location);
            anchorY = location[1];
        }

        void restore() {
            if (!isAttachedToWindow()
                    || !available.getAsBoolean()
                    || reading != owner
                    || owner.result.get() != data) return;
            ScrollView parent = AnalysisReadingState.scroll(ActivityUsagePage.this);
            if (parent == null) return;
            int target = scroll;
            if (anchor != null && anchor.isAttachedToWindow()) {
                int[] location = new int[2];
                anchor.getLocationInWindow(location);
                target = parent.getScrollY() + location[1] - anchorY;
            }
            parent.scrollTo(0, Math.max(0, target));
            owner.scroll = parent.getScrollY();
        }
    }

    private void restoreDetailPosition(DetailPosition position) {
        cancelDetailRestore();
        detailObserver = getViewTreeObserver();
        detailRestore =
                () -> {
                    cancelDetailRestore();
                    position.restore();
                    return true;
                };
        detailObserver.addOnPreDrawListener(detailRestore);
        requestLayout();
        invalidate();
    }

    private void choose(String heading, String[] labels, int selected, IntConsumer accept) {
        if (!available.getAsBoolean()) return;
        closeDialog();
        AlertDialog next =
                activity.dialogBuilder()
                        .setTitle(t(heading))
                        .setSingleChoiceItems(
                                labels,
                                selected,
                                (d, which) -> {
                                    if (dialog == d && available.getAsBoolean()) {
                                        Metric previousMetric = metric();
                                        int previousDays = activity.activityDays;
                                        accept.accept(which);
                                        render();
                                        restoreScroll();
                                        if (previousMetric != metric()
                                                || previousDays != activity.activityDays)
                                            activate();
                                    }
                                    d.dismiss();
                                })
                        .setNegativeButton("取消", null)
                        .create();
        next.setOnDismissListener(
                d -> {
                    if (dialog == next) dialog = null;
                });
        dialog = next;
        UiStyle.prepare(next);
        next.show();
    }

    private void chooseMetric() {
        String[] labels = new String[metricNames.length];
        for (int i = 0; i < labels.length; i++) labels[i] = t(metricNames[i]);
        choose(
                "统计指标",
                labels,
                activity.activityMetric,
                index -> {
                    activity.activityMetric = index;
                });
    }

    private void chooseDimension() {
        if (metric() == Metric.SKILLS || metric() == Metric.PLUGINS) return;
        int[] indices = metric() == Metric.MESSAGES ? new int[] {0, 2} : new int[] {0, 1, 2, 3};
        String[] labels = new String[indices.length];
        int selected = 0;
        for (int i = 0; i < indices.length; i++) {
            labels[i] = t(dimensionNames[indices[i]]);
            if (indices[i] == activity.activityDimension) selected = i;
        }
        choose(
                "查看分组",
                labels,
                selected,
                index -> {
                    reading.dimension = indices[index];
                    activity.activityDimension = indices[index];
                });
    }

    private String dimension() {
        if (metric() == Metric.SKILLS || metric() == Metric.PLUGINS) return "tool";
        if (metric() == Metric.MESSAGES && activity.activityDimension != 2) return "model";
        return dimensions[activity.activityDimension];
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        observedIdentity = session.identityVersion();
        session.observe(changed);
        render();
        post(this::activate);
        scrollObserver = getViewTreeObserver();
        scrollObserver.addOnScrollChangedListener(scrolled);
    }

    @Override
    protected void onDetachedFromWindow() {
        inactive();
        session.remove(changed);
        removeCallbacks(restorePosition);
        if (scrollObserver != null && scrollObserver.isAlive())
            scrollObserver.removeOnScrollChangedListener(scrolled);
        scrollObserver = null;
        super.onDetachedFromWindow();
    }

    private final Runnable restorePosition = this::restorePosition;

    private void restorePosition() {
        if (!isAttachedToWindow() || !available.getAsBoolean()) {
            restoringScroll = false;
            return;
        }
        ScrollView scroll = AnalysisReadingState.scroll(this);
        if (scroll != null) scroll.scrollTo(0, reading.scroll);
        restoringScroll = false;
    }

    void restoreScroll() {
        restoringScroll = true;
        removeCallbacks(restorePosition);
        post(restorePosition);
    }

    int readingPosition(int fallback) {
        return available.getAsBoolean()
                        || activity.analysisMode == 1 && activity.accountSection == 1
                ? reading.scroll
                : fallback;
    }

    void refreshClock() {
        render();
    }

    void activate() {
        if (isAttachedToWindow() && available.getAsBoolean())
            session.ensureDaily(metric(), activity.activityDays);
    }

    void load() {
        if (!isAttachedToWindow() || !available.getAsBoolean()) return;
        session.loadDaily(metric(), activity.activityDays);
        render();
    }

    private String error(ActivityUsageClient.Status status) {
        switch (status) {
            case AUTH:
                return t("请重新连接账户");
            case UNSUPPORTED:
                return t("账户暂不支持");
            case LIMITED:
                return t("请求频繁，请稍后重试");
            case PAYLOAD:
                return t("数据格式不兼容");
            case BUSY:
                return t("正在读取其他分析");
            case CANCELLED:
                return t("账户已变化，请重新读取");
            default:
                return t("读取失败，请检查网络");
        }
    }

    private void diagnostic() {
        ActivityUsageClient.Outcome outcome =
                session.daily(metric(), activity.activityDays).outcome;
        if (outcome == null) {
            activity.info("读取诊断", t("尚未读取此项统计"));
            return;
        }
        String body =
                activity.appVersion()
                        + "\n"
                        + t(metricNames[outcome.metric.ordinal()])
                        + "\nUTC "
                        + outcome.start
                        + " – "
                        + outcome.end
                        + "\n"
                        + outcome.status.name()
                        + " / "
                        + outcome.phase.name()
                        + "\nHTTP "
                        + (outcome.http == 0 ? "—" : outcome.http)
                        + "\n"
                        + t("响应字节")
                        + " "
                        + outcome.bytes
                        + "\n"
                        + t("本机读取时间")
                        + " "
                        + Instant.ofEpochMilli(outcome.readAt)
                                .atZone(ZoneId.systemDefault())
                                .format(DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss XXX"))
                        + "\n"
                        + t("有已知总量的日期")
                        + " "
                        + (outcome.data == null ? "—" : outcome.data.knownDays())
                        + "\n"
                        + t("此状态不含账户标识、名称、凭据或原始响应，不会自动发送。");
        activity.info("读取诊断", body);
    }

    private void render() {
        if (days == null) return;
        AnalysisSession.Daily entry = session.daily(metric(), activity.activityDays);
        ActivityUsage data = entry.data;
        ActivityUsageClient.Outcome outcome = entry.outcome;
        activity.analysisReading.sync(session.identityVersion());
        AnalysisReadingState.Reading nextReading =
                activity.analysisReading
                        .daily[AnalysisSession.slot(metric(), activity.activityDays)];
        boolean contextChanged = reading != nextReading;
        boolean restore = contextChanged;
        reading = nextReading;
        reading.bindDaily(data);
        if (restore) restoreScroll();
        activity.activityDimension = reading.dimension;
        ActivityUsageClient.Request pending = session.pending;
        ActivityUsageClient.Request requested =
                new ActivityUsageClient.Request(metric(), activity.activityDays);
        boolean waiting = session.waitingDaily(metric(), activity.activityDays);
        boolean loading = AnalysisSession.same(pending, requested) || waiting;
        metricButton.setText(t(metricNames[activity.activityMetric]) + " ›");
        rangeCaption.setText(
                requested.start.format(DateTimeFormatter.ofPattern("MM/dd"))
                        + " – "
                        + requested.end.format(DateTimeFormatter.ofPattern("MM/dd"))
                        + " · UTC");
        ranges.selectValue(activity.activityDays == 30 ? 1 : 0);
        metricButton.setContentDescription(
                t("统计指标") + "，" + t(metricNames[activity.activityMetric]));
        ranges.setContentDescription(
                t("时间范围") + "，" + t(activity.activityDays == 30 ? "近30天" : "近7天"));
        fetch.setEnabled(!loading);
        refresh.setEnabled(!loading);
        boolean hasData = data != null && data.knownDays() > 0;
        boolean hasChart =
                hasData
                        || data != null
                                && data.days.stream()
                                        .anyMatch(
                                                day ->
                                                        day.groups.values().stream()
                                                                .anyMatch(
                                                                        values ->
                                                                                values != null
                                                                                        && !values
                                                                                                .isEmpty()));
        boolean auth =
                !loading
                        && (outcome != null && outcome.status == ActivityUsageClient.Status.AUTH
                                || outcome == null && session.authorizationRequired());
        boolean retry =
                !loading
                        && outcome != null
                        && outcome.status != ActivityUsageClient.Status.READY
                        && outcome.status != ActivityUsageClient.Status.UNSUPPORTED
                        && !auth;
        fetch.setVisibility(auth || retry ? VISIBLE : GONE);
        fetch.setText(t(auth ? "连接账户" : "重试所选统计"));
        fetch.setContentDescription(fetch.getText());
        refresh.setVisibility(GONE);
        overview.setVisibility(VISIBLE);
        diagnostics.setVisibility(outcome == null ? GONE : VISIBLE);
        String state;
        if (loading) {
            state =
                    t(waiting ? "等待读取" : "正在读取")
                            + " "
                            + t(metricNames[requested.metric.ordinal()])
                            + " · "
                            + activity.activityDays
                            + " "
                            + t("天")
                            + "\nUTC "
                            + requested.start
                            + " – "
                            + requested.end;
            if (data != null) state += "\n" + t("旧数据");
        } else if (outcome == null)
            state =
                    session.authorizationRequired()
                            ? error(ActivityUsageClient.Status.AUTH)
                            : t("尚未读取此项统计");
        else if (outcome.status == ActivityUsageClient.Status.READY) {
            state = t("读取完成");
        } else {
            state =
                    error(outcome.status)
                            + "\n"
                            + t(metricNames[outcome.metric.ordinal()])
                            + " · "
                            + activity.activityDays
                            + " "
                            + t("天")
                            + "\n"
                            + t("读取范围")
                            + "：UTC "
                            + outcome.start
                            + " – "
                            + outcome.end
                            + (data == null ? "" : "\n" + t("旧数据"));
        }
        if (data != null
                && entry.readAt > 0
                && (loading
                        || outcome != null && outcome.status != ActivityUsageClient.Status.READY))
            state +=
                    "\n"
                            + t("上次成功读取")
                            + " "
                            + date(entry.readAt)
                            + " · UTC "
                            + data.start
                            + " – "
                            + data.end;
        if (!loading
                && outcome != null
                && outcome.status == ActivityUsageClient.Status.READY
                && entry.readAt > 0) state += "\n" + t("上次成功读取") + " " + date(entry.readAt);
        status.setText(state);
        status.setContentDescription(state);
        status.setVisibility(VISIBLE);
        boolean failed =
                !loading && outcome != null && outcome.status != ActivityUsageClient.Status.READY;
        status.setTextColor(failed ? colors.fg : colors.muted);
        status.setTag(failed ? "theme:fg" : "theme:muted");
        String dimension = dimension();
        grouping.setVisibility(data == null || dimension.equals("tool") ? GONE : VISIBLE);
        int dimensionIndex = Arrays.asList(dimensions).indexOf(dimension);
        if (dimensionIndex >= 0) grouping.setText(t("按" + dimensionNames[dimensionIndex]) + " ›");
        grouping.setContentDescription(grouping.getText());
        more.setVisibility(GONE);
        if (renderedData != data || contextChanged) {
            closeDialog();
            chart.data(data, reading.selectedDate);
            ActivityUsage.Day selected = chart.selectedDay();
            reading.selectedDate = selected == null ? null : selected.date.toString();
        }
        // All-unknown responses remain empty; mixed/partial responses expose every date in the
        // plot.
        chart.setVisibility(hasChart ? VISIBLE : GONE);
        chartScale.setVisibility(GONE);
        chartLegend.setVisibility(hasChart ? VISIBLE : GONE);
        chartLegend.setText(chart.legend());
        selectedValue.setVisibility(VISIBLE);
        selectedDetails.setVisibility(hasChart ? VISIBLE : GONE);
        composition.setVisibility(hasChart ? VISIBLE : GONE);
        chartScale.setText(chart.scale());
        updateSelected();
        listToggle.setVisibility(data != null && !data.days.isEmpty() ? VISIBLE : GONE);
        listToggle.setText(t("全部日期") + " ›");
        listToggle.setContentDescription(listToggle.getText());
        listToggle.setStateDescription(t("查看日期列表"));
        days.setVisibility(archiveOpen ? VISIBLE : GONE);
        listCaption.setVisibility(GONE);
        listCaption.setText(data == null ? "" : "UTC · " + unit(data));
        summary.setVisibility(VISIBLE);
        units.setVisibility(VISIBLE);
        if (data == null) {
            summary.setText(t(loading ? "正在读取…" : "尚无结果"));
            selectedValue.setText(t("所选日期"));
            units.setText("");
            basis.setText(t(loading ? "正在读取所选统计" : "尚未读取此项统计"));
            days.removeAllViews();
            rows.clear();
            renderedData = null;
            return;
        }
        boolean freshRange =
                data.days.size() == activity.activityDays
                        && data.end.equals(LocalDate.now(ZoneOffset.UTC));
        overviewTitle.setText(
                t(metricNames[data.metric.ordinal()])
                        + " · "
                        + (freshRange
                                ? t(data.days.size() == 30 ? "近30天" : "近7天")
                                : data.days.size() + " " + t("天")));
        rangeCaption.setText(
                data.start.format(DateTimeFormatter.ofPattern("MM/dd"))
                        + " – "
                        + data.end.format(DateTimeFormatter.ofPattern("MM/dd"))
                        + " · UTC");
        ActivityUsage peer = session.daily(data.metric, activity.activityDays == 7 ? 30 : 7).data;
        ActivityUsage.Overlap overlap = data.compareOverlap(peer);
        basis.setText(
                t("账户统计")
                        + " · UTC · "
                        + data.knownDays()
                        + "/"
                        + data.days.size()
                        + (data.dataAsOf == null
                                ? ""
                                : "\n" + t("数据截至") + " " + date(data.dataAsOf)));
        if (overlap.comparison == ActivityUsage.Comparison.CONFLICT)
            basis.setText(basis.getText() + "\n" + t("7天与30天有差异"));
        if (overlap.comparison == ActivityUsage.Comparison.UNIT_MISMATCH)
            basis.setText(basis.getText() + "\n" + t("7天与30天单位不同"));
        if (!freshRange) basis.setText(basis.getText() + "\n" + t("旧范围"));
        if (renderedData != data) {
            days.removeAllViews();
            rows.clear();
            renderedData = data;
        }
        boolean hasRows =
                data.days.stream()
                        .anyMatch(
                                day ->
                                        day.total != null
                                                || day.groups.values().stream()
                                                        .anyMatch(
                                                                values ->
                                                                        values != null
                                                                                && !values
                                                                                        .isEmpty()));
        grouping.setVisibility(hasRows && !dimension.equals("tool") ? VISIBLE : GONE);
        // Even wholly unknown responses retain every queryable UTC date.
        for (int i = rows.size(); i < Math.min(reading.visible, data.days.size()); i++) {
            ActivityUsage.Day day = data.days.get(i);
            DayRow row = new DayRow(day, data);
            rows.put(day.date, row);
            days.addView(row.card, new LayoutParams(-1, -2));
        }
        more.setVisibility(archiveOpen && reading.visible < data.days.size() ? VISIBLE : GONE);
    }

    private void selectDate(LocalDate date) {
        if (!available.getAsBoolean()
                || renderedData == null
                || reading.result.get() != renderedData
                || renderedData.days.stream().noneMatch(day -> day.date.equals(date))) return;
        reading.selectedDate = date.toString();
        chart.select(date);
        updateSelected();
    }

    private ActivityUsage.Day selectedDay() {
        ActivityUsage data = reading == null ? null : (ActivityUsage) reading.result.get();
        if (data == null || reading.selectedDate == null) return null;
        for (ActivityUsage.Day day : data.days)
            if (day.date.toString().equals(reading.selectedDate)) return day;
        return null;
    }

    private void moveDate(int direction) {
        ActivityUsage.Day day = selectedDay();
        if (day != null) selectDate(day.date.plusDays(direction));
    }

    private String dailyValue(ActivityUsage.Day day, ActivityUsage data) {
        return "UTC "
                + day.date
                + " · "
                + (day.total == null ? t("当日总量未知") : amount(day.total, data))
                + " "
                + unit(data)
                + " · "
                + completeness(day, data);
    }

    private void updateSelected() {
        ActivityUsage.Day day = selectedDay();
        if (selectedValue == null) return;
        ActivityUsage data = reading == null ? null : (ActivityUsage) reading.result.get();
        String text = day == null || data == null ? "" : "UTC " + day.date;
        selectedValue.setText(text);
        if (data != null && day != null) {
            summary.setText(day.total == null ? "—" : amount(day.total, data));
            units.setText(
                    (data.metric == Metric.USAGE && data.isPercent() ? t("模型合计（%）") : unit(data))
                            + (data.metric == Metric.SKILLS || data.metric == Metric.PLUGINS
                                    ? " · " + t("前10项")
                                    : ""));
        }
        if (composition != null
                && (composedData != data
                        || composedDay != day
                        || !dimension().equals(composedDimension))) {
            composedData = data;
            composedDay = day;
            composedDimension = dimension();
            composition.removeAllViews();
            if (day != null && data != null) {
                appendDetails(composition, day, data);
                Map<String, Double> values = day.groups.get(dimension());
                selectedDetails.setText(
                        (values == null
                                        ? t("查看分项")
                                        : t("查看全部") + " " + values.size() + " " + t("项"))
                                + " ›");
            }
        }
        selectedDetails.setContentDescription(t("查看当日分项") + ", " + text);
    }

    private void showArchive() {
        if (!available.getAsBoolean()
                || renderedData == null
                || reading.result.get() != renderedData) return;
        savePosition();
        closeDialog();
        DetailPosition position = new DetailPosition(listToggle);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(VERTICAL);
        body.setPadding(dp(16), 0, dp(16), dp(8));
        body.addView(days);
        body.addView(more);
        days.setVisibility(VISIBLE);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(body);
        AlertDialog next =
                activity.dialogBuilder()
                        .setTitle(t("全部日期") + " · UTC")
                        .setView(scroll)
                        .setNegativeButton(t("关闭"), null)
                        .create();
        next.setOnDismissListener(
                d -> {
                    if (days.getParent() == body) body.removeView(days);
                    if (more.getParent() == body) body.removeView(more);
                    if (dialog != next) return;
                    dialog = null;
                    archiveOpen = false;
                    days.setVisibility(GONE);
                    restoreDetailPosition(position);
                });
        dialog = next;
        archiveOpen = true;
        more.setVisibility(reading.visible < renderedData.days.size() ? VISIBLE : GONE);
        UiStyle.prepare(next);
        next.show();
    }

    private void showSelectedDetails() {
        showDetails(null, selectedDetails);
    }

    private void showDetails(LocalDate date, View origin) {
        if (!available.getAsBoolean()
                || renderedData == null
                || reading.result.get() != renderedData) return;
        savePosition();
        closeDialog();
        chart.cancelInput();
        DetailPosition position = new DetailPosition(origin);
        if (date != null) selectDate(date);
        ActivityUsage.Day day = selectedDay();
        if (day == null) return;
        // A fixed-height panel keeps controls stationary while its independent body changes.
        LinearLayout panel =
                new LinearLayout(activity) {

                    @Override
                    protected void onMeasure(int width, int height) {
                        int limit =
                                Math.round(getResources().getDisplayMetrics().heightPixels * .6f);
                        if (MeasureSpec.getMode(height) != MeasureSpec.UNSPECIFIED)
                            limit = Math.min(limit, MeasureSpec.getSize(height));
                        super.onMeasure(
                                width, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.EXACTLY));
                    }
                };
        panel.setOrientation(VERTICAL);
        panel.setPadding(dp(16), 0, dp(16), dp(8));
        LinearLayout navigation = new LinearLayout(activity);
        navigation.setOrientation(HORIZONTAL);
        panel.addView(navigation);
        final Runnable[] bind = new Runnable[1];
        TextView previous =
                AnalysisUi.compact(
                        activity,
                        navigation,
                        "‹ 前一天",
                        () -> {
                            if (detailPosition == position
                                    && dialog != null
                                    && available.getAsBoolean()) {
                                moveDate(-1);
                                bind[0].run();
                            }
                        });
        TextView following =
                AnalysisUi.compact(
                        activity,
                        navigation,
                        "后一天 ›",
                        () -> {
                            if (detailPosition == position
                                    && dialog != null
                                    && available.getAsBoolean()) {
                                moveDate(1);
                                bind[0].run();
                            }
                        });
        AnalysisUi.place(previous, new LayoutParams(0, -2, 1));
        AnalysisUi.place(following, new LayoutParams(0, -2, 1));
        ScrollView scroll = new ScrollView(activity);
        panel.addView(scroll, new LayoutParams(-1, 0, 1));
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(VERTICAL);
        scroll.addView(body);
        AlertDialog next =
                activity.dialogBuilder()
                        .setTitle("UTC " + day.date)
                        .setView(panel)
                        .setNegativeButton(t("关闭"), null)
                        .create();
        bind[0] =
                () -> {
                    if (dialog != next
                            || !available.getAsBoolean()
                            || reading != position.owner
                            || reading.result.get() != position.data) return;
                    ActivityUsage.Day selected = selectedDay();
                    if (selected == null) return;
                    next.setTitle("UTC " + selected.date);
                    previous.setEnabled(selected.date.isAfter(position.data.start));
                    following.setEnabled(selected.date.isBefore(position.data.end));
                    body.removeAllViews();
                    String value =
                            selected.total == null
                                    ? "—"
                                    : ActivityUsageFormat.detail(
                                            selected.total, position.data.metric != Metric.USAGE);
                    body.addView(copy(value, 26, true));
                    body.addView(copy(unit(position.data), 13, false));
                    if (position.data.dataAsOf != null)
                        body.addView(
                                copy(t("数据截至") + " " + date(position.data.dataAsOf), 13, false));
                    int index = Arrays.asList(dimensions).indexOf(dimension());
                    if (index >= 0) body.addView(copy("按" + dimensionNames[index], 14, true));
                    appendDetails(body, selected, position.data, true);
                    AnalysisUi.compact(
                            activity,
                            body,
                            "查看未舍入数值",
                            () -> {
                                if (dialog != next || !available.getAsBoolean()) return;
                                StringBuilder raw =
                                        new StringBuilder("UTC " + selected.date + "\n");
                                raw.append(
                                                ActivityUsageFormat.raw(
                                                        selected.total,
                                                        position.data.metric != Metric.USAGE))
                                        .append("\n");
                                Map<String, Double> entries = selected.groups.get(dimension());
                                if (entries != null)
                                    for (Map.Entry<String, Double> row : entries.entrySet())
                                        raw.append("\n")
                                                .append(label(row.getKey()))
                                                .append("  ")
                                                .append(
                                                        ActivityUsageFormat.raw(
                                                                row.getValue(),
                                                                position.data.metric
                                                                        != Metric.USAGE));
                                activity.info("未舍入数值", raw.toString());
                            });
                    scroll.scrollTo(0, 0);
                };
        next.setOnDismissListener(
                d -> {
                    if (dialog != next) return;
                    dialog = null;
                    detailPosition = null;
                    restoreDetailPosition(position);
                });
        dialog = next;
        detailPosition = position;
        bind[0].run();
        UiStyle.prepare(next);
        next.show();
    }

    private void appendDetails(LinearLayout target, ActivityUsage.Day day, ActivityUsage data) {
        appendDetails(target, day, data, false);
    }

    private void appendDetails(
            LinearLayout target, ActivityUsage.Day day, ActivityUsage data, boolean detailed) {
        Map<String, Double> values = day.groups.get(dimension());
        if (values == null) target.addView(copy("—", 14, false));
        else if (values.isEmpty()) target.addView(copy("暂无分项记录", 14, false));
        else {
            List<Map.Entry<String, Double>> sorted = new ArrayList<>(values.entrySet());
            sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
            int visible = 0;
            for (Map.Entry<String, Double> row : sorted) {
                if (!detailed && visible++ >= 3) break;
                AnalysisUi.ValueRow entry =
                        new AnalysisUi.ValueRow(
                                activity,
                                label(row.getKey()),
                                (detailed
                                                ? ActivityUsageFormat.detail(
                                                        row.getValue(), data.metric != Metric.USAGE)
                                                : amount(row.getValue(), data))
                                        + (data.metric == Metric.USAGE ? "" : " " + unit(data)),
                                false);
                if (!detailed) {
                    entry.name.setSingleLine(true);
                    entry.name.setEllipsize(TextUtils.TruncateAt.END);
                }
                target.addView(entry);
            }
        }
    }

    private final class DayRow {

        final ActivityUsage.Day day;

        final ActivityUsage data;

        final ActivityUsageDateRow card;

        DayRow(ActivityUsage.Day day, ActivityUsage data) {
            this.day = day;
            this.data = data;
            String value =
                    day.total == null
                            ? "—"
                            : ActivityUsageFormat.compact(day.total, data.metric != Metric.USAGE);
            String state = "";
            card =
                    new ActivityUsageDateRow(
                            activity,
                            day.date.toString(),
                            value,
                            state,
                            dailyValue(day, data) + "，" + t("查看当日分项"),
                            this::open);
        }

        void open() {
            if (!available.getAsBoolean() || renderedData != data) return;
            showDetails(day.date, card);
        }
    }

    private String label(String raw) {
        if (dimension().equals("model") || dimension().equals("tool")) return raw;
        switch (raw) {
            case "unknown":
                return "—";
            case "other":
                return t("其他");
            case "CODEX_DESKTOP_APP":
            case "CODEX_WORK_DESKTOP":
            case "desktop_app":
            case "work_desktop":
                return t("桌面端");
            case "CODEX_WEB":
            case "CODEX_WORK_WEB":
            case "web":
            case "work_web":
                return t("网页端");
            case "CODEX_WORK_MOBILE":
            case "mobile":
            case "work_mobile":
                return t("移动端");
            case "subagent":
                return t("子智能体");
            case "aeon_child":
                return t("智能体创建的聊天");
            case "user":
            case "composer":
                return t("用户消息");
            case "automation_cron_scheduled":
                return t("自动任务");
            case "automation_heartbeat_scheduled":
                return t("定时跟进");
            default:
                return raw;
        }
    }

    void palette(ThemeColors value) {
        colors = value;
        GlassMaterial.palette(overview, value);
        ranges.palette(value);
        chart.palette(value);
        chartLegend.setText(chart.legend());
        AnalysisUi.palette(this, value);
    }
}
