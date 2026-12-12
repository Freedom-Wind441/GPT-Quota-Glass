package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.shwan.quotaglass.core.PlanUsage;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** Service-accounted periods; kept separate from local observation accounting. */
final class PlanUsagePage extends LinearLayout {

    private final MainActivity activity;

    private final BooleanSupplier available;

    private final TextView status, fetch, refresh, grouping, more, overviewTitle, summary, basis;

    private final GlassLayout overview;

    private final LinearLayout periods, composition;

    private final TextView listToggle;

    private PlanUsage composedData;

    private PlanUsage.Period composedPeriod;

    private int composedDimension = -1;

    private final GlassSegmentedControl windows;

    private final TextView selectedDetails;

    private boolean archiveOpen;

    private final String[] dimensions = {"model", "thread_source", "surface", "turn_trigger"};

    private final String[] names = {"模型", "功能", "界面", "发起方式"};

    private ThemeColors colors;

    private PlanUsage data, renderedData;
    private int renderedWindow = -1, renderedDimension = -1;

    private final AnalysisSession session;

    private AnalysisReadingState.Reading reading;

    private final Map<String, PeriodRow> rows = new LinkedHashMap<>();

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

    private AlertDialog dialog;

    PlanUsagePage(MainActivity activity, BooleanSupplier available) {
        super(activity);
        this.activity = activity;
        this.available = available;
        session = AnalysisSession.get(activity);
        colors = new ThemeColors(activity);
        setOrientation(VERTICAL);
        windows =
                new GlassSegmentedControl(
                        activity,
                        new String[] {"5小时", "每周"},
                        activity.planWindow,
                        index -> {
                            if (!available.getAsBoolean()) return false;
                            savePosition();
                            closeDialog();
                            activity.planWindow = index;
                            render();
                            restoreScroll();
                            activate();
                            return true;
                        });
        add(windows, 12, 8);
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
                            if (session.planOutcome != null
                                            && session.planOutcome.status
                                                    == PlanUsageClient.Status.AUTH
                                    || session.planOutcome == null
                                            && session.authorizationRequired())
                                activity.openSection(Routes.ACCOUNT);
                            else load();
                        });
        overview = new GlassLayout(activity);
        overview.setOrientation(VERTICAL);
        overview.setPadding(dp(16), dp(14), dp(16), dp(14));
        overview.setTag("theme:card");
        GlassMaterial.attach(overview, GlassMaterial.Role.CARD, 24);
        add(overview, 0, 8);
        overviewTitle = copy("", 14, false);
        overview.addView(overviewTitle);
        summary = copy("—", 32, true);
        summary.setMinHeight(dp(48));
        summary.setTypeface(UiStyle.typeface(activity, true));
        AnalysisUi.numbers(summary, true);
        overview.addView(summary);
        overview.addView(copy("占本周期额度", 13, false));
        basis = copy("", 13, false);
        basis.setPadding(0, dp(10), 0, dp(10));
        overview.addView(basis);
        refresh = copy("刷新", 14, true);
        AnalysisUi.click(refresh, t("刷新"), this::load);
        AnalysisUi.Filters groupingRow = new AnalysisUi.Filters(activity);
        overview.addView(groupingRow);
        grouping = AnalysisUi.compact(activity, groupingRow, "按模型", this::choose);
        selectedDetails =
                AnalysisUi.compact(activity, groupingRow, "查看全部分项 ›", this::showSelectedDetails);
        AnalysisUi.place(grouping, new LayoutParams(0, -2, 1));
        AnalysisUi.place(selectedDetails, new LayoutParams(0, -2, 1));
        composition = new LinearLayout(activity);
        composition.setOrientation(VERTICAL);
        composition.setMinimumHeight(
                dp(3 * (16 + 24 * getResources().getConfiguration().fontScale)));
        overview.addView(composition);
        listToggle = AnalysisUi.compact(activity, this, "全部周期 ›", this::showArchive);
        periods = new LinearLayout(activity);
        periods.setOrientation(VERTICAL);
        periods.setVisibility(GONE);
        LinearLayout detached = new LinearLayout(activity);
        more =
                AnalysisUi.action(
                        activity,
                        detached,
                        "显示更多周期",
                        () -> {
                            if (available.getAsBoolean() && reading != null) {
                                reading.visible += 6;
                                render();
                            }
                        },
                        false);
        detached.removeView(more);
        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(HORIZONTAL);
        addView(footer);
        TextView reload = AnalysisUi.compact(activity, footer, "刷新", this::load);
        AnalysisUi.place(reload, new LayoutParams(0, -2, 1));
        render();
    }

    private String t(String raw) {
        return UiStrings.t(getContext(), raw);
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
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(top);
        p.bottomMargin = dp(bottom);
        addView(view, p);
    }

    private String date(long time) {
        return Instant.ofEpochMilli(time)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"));
    }

    private String periodState(PlanUsage.Period period, PlanUsage snapshot) {
        String current;
        switch (period.stateAt(System.currentTimeMillis())) {
            case NOT_STARTED:
                current = "周期尚未开始";
                break;
            case IN_PROGRESS:
                current = "周期进行中";
                break;
            default:
                current = "周期已结束";
        }
        String historical = "截止时间未知";
        if (snapshot.dataAsOf != null) {
            switch (period.stateAt(snapshot.dataAsOf)) {
                case NOT_STARTED:
                    historical = "更新时尚未开始";
                    break;
                case IN_PROGRESS:
                    historical = "更新时进行中";
                    break;
                default:
                    historical = "更新时已结束";
            }
        }
        return t(current)
                + (snapshot.dataAsOf != null
                                && period.stateAt(System.currentTimeMillis())
                                        != period.stateAt(snapshot.dataAsOf)
                        ? " · " + t(historical)
                        : "");
    }

    private String percent(Double points) {
        if (points == null) return "—";
        return ActivityUsageFormat.percent(points / 100) + "%";
    }

    private String title(int index) {
        return t("按" + names[index]);
    }

    void inactive() {
        savePosition();
        session.stopPlan();
        closeDialog();
    }

    private void closeDialog() {
        AlertDialog old = dialog;
        dialog = null;
        archiveOpen = false;
        if (old != null) old.dismiss();
        periods.setVisibility(GONE);
    }

    private void choose() {
        if (!available.getAsBoolean()) return;
        closeDialog();
        String[] labels = new String[names.length];
        for (int i = 0; i < names.length; i++) labels[i] = t(names[i]);
        AlertDialog next =
                activity.dialogBuilder()
                        .setTitle(t("查看分组"))
                        .setSingleChoiceItems(
                                labels,
                                activity.planDimension,
                                (d, which) -> {
                                    if (dialog == d && available.getAsBoolean()) {
                                        reading.dimension = which;
                                        activity.planDimension = which;
                                        render();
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
                        || activity.analysisMode == 1 && activity.accountSection == 0
                ? reading.scroll
                : fallback;
    }

    void refreshClock() {
        render();
    }

    void activate() {
        if (isAttachedToWindow() && available.getAsBoolean()) session.ensurePlan();
    }

    void load() {
        if (!isAttachedToWindow() || !available.getAsBoolean()) return;
        session.loadPlan();
        render();
    }

    private void renderStatus() {
        boolean waiting = session.waitingPlan();
        boolean loading = session.planLoading || waiting;
        fetch.setEnabled(!loading);
        refresh.setEnabled(!loading);
        boolean auth =
                !loading
                        && (session.planOutcome != null
                                        && session.planOutcome.status == PlanUsageClient.Status.AUTH
                                || session.planOutcome == null && session.authorizationRequired());
        boolean retry =
                !loading
                        && session.planOutcome != null
                        && session.planOutcome.status != PlanUsageClient.Status.READY
                        && session.planOutcome.status != PlanUsageClient.Status.UNSUPPORTED
                        && !auth;
        fetch.setVisibility(auth || retry ? VISIBLE : GONE);
        fetch.setText(t(auth ? "连接账户" : "重试所选统计"));
        fetch.setContentDescription(fetch.getText());
        if (loading) {
            status.setText(
                    t(waiting ? "等待读取" : "正在读取账户用量…")
                            + " · "
                            + t("近7天")
                            + (data == null
                                    ? ""
                                    : "\n"
                                            + t("旧数据")
                                            + (session.planReadAt > 0
                                                    ? " · "
                                                            + t("上次成功读取")
                                                            + " "
                                                            + date(session.planReadAt)
                                                    : "")));
            return;
        }
        PlanUsageClient.Outcome outcome = session.planOutcome;
        if (outcome == null) {
            status.setText(t(session.authorizationRequired() ? "请重新连接账户" : "尚未读取账户用量"));
            return;
        }
        if (outcome.status == PlanUsageClient.Status.READY) {
            status.setText(data == null ? t("账户用量尚未就绪") : t("读取完成"));
            return;
        }
        String message;
        switch (outcome.status) {
            case AUTH:
                message = "请重新连接账户";
                break;
            case UNSUPPORTED:
                message = "账户暂不支持";
                break;
            case LIMITED:
                message = "请求频繁，请稍后重试";
                break;
            case PAYLOAD:
                message = "数据格式不兼容";
                break;
            case BUSY:
                message = "正在读取其他分析";
                break;
            case CANCELLED:
                message = "账户已变化，请重新读取";
                break;
            default:
                message = "读取失败，请检查网络";
        }
        status.setText(
                t(message)
                        + "\n"
                        + t("读取账户用量")
                        + " · "
                        + t("近7天")
                        + (data == null
                                ? ""
                                : data.dataAsOf == null
                                        ? "\n" + t("旧数据")
                                        : "\n" + t("旧数据 · 截至") + " " + date(data.dataAsOf))
                        + (data != null && session.planReadAt > 0
                                ? "\n" + t("上次成功读取") + " " + date(session.planReadAt)
                                : "")
                        + (data != null && data.coverageStart != null
                                ? "\n" + t("覆盖起点") + " " + date(data.coverageStart)
                                : ""));
    }

    private String category(String key, String dimension) {
        if (dimension.equals("model") && !key.equals("unknown")) return key;
        switch (key) {
            case "unknown":
                return "—";
            case "other":
                return t("其他");
            case "user":
            case "composer":
                return t(dimension.equals("thread_source") ? "聊天" : "用户消息");
            case "subagent":
                return t("子智能体");
            case "aeon_child":
            case "agent_created_thread":
                return t("智能体创建的聊天");
            case "automation":
            case "automation_cron_scheduled":
                return t("自动任务");
            case "automation_heartbeat_scheduled":
                return t("定时跟进");
            case "guardian_review":
                return t("自动审查");
            case "code_review":
                return t("代码审查");
            case "desktop_app":
            case "work_desktop":
                return t("桌面端");
            case "web":
            case "work_web":
                return t("网页端");
            case "mobile":
            case "work_mobile":
                return t("移动端");
            default:
                return key;
        }
    }

    private void render() {
        AnalysisSession.get(activity);
        activity.analysisReading.sync(session.identityVersion());
        data = session.plan;
        AnalysisReadingState.Reading nextReading =
                activity.analysisReading.plan[activity.planWindow];
        boolean restore = reading != nextReading;
        reading = nextReading;
        reading.bindPlan(data);
        if (restore) restoreScroll();
        activity.planDimension = reading.dimension;
        renderStatus();
        status.setVisibility(VISIBLE);
        if (!session.planLoading
                && !session.waitingPlan()
                && session.planOutcome != null
                && session.planOutcome.status == PlanUsageClient.Status.READY
                && data != null
                && data.coverageComplete)
            status.setText(
                    session.planReadAt > 0
                            ? t("上次成功读取")
                                    + " "
                                    + Instant.ofEpochMilli(session.planReadAt)
                                            .atZone(ZoneId.systemDefault())
                                            .format(DateTimeFormatter.ofPattern("HH:mm"))
                            : t("读取完成"));
        grouping.setText(title(activity.planDimension) + " ›");
        PlanUsage.Period latest = null, selected = null;
        if (data != null) {
            for (PlanUsage.Period period : data.periods) {
                if (period.minutes != (activity.planWindow == 0 ? 300 : 10080)) continue;
                if (latest == null || period.start > latest.start) latest = period;
                if (period.id.equals(reading.expanded)) selected = period;
            }
        }
        if (selected != null) latest = selected;
        boolean usable = latest != null;
        if (!usable || data != null && !data.coverageComplete) status.setVisibility(VISIBLE);
        overview.setVisibility(VISIBLE);
        grouping.setVisibility(usable ? VISIBLE : GONE);
        selectedDetails.setVisibility(usable ? VISIBLE : GONE);
        listToggle.setVisibility(usable ? VISIBLE : GONE);
        listToggle.setText(t("全部周期") + " ›");
        listToggle.setContentDescription(listToggle.getText());
        listToggle.setStateDescription(t("查看周期列表"));
        grouping.setContentDescription(grouping.getText());
        periods.setVisibility(archiveOpen ? VISIBLE : GONE);
        if (!usable) {
            composition.removeAllViews();
            composedData = null;
            composedPeriod = null;
            overviewTitle.setText(t("所选周期"));
            summary.setText(t(session.planLoading ? "正在读取…" : "暂无该额度窗口的周期记录"));
            basis.setText(t("尚无可展示的周期读数"));
        }
        if (usable) {
            overviewTitle.setText(t("所选周期") + " · " + t(activity.planWindow == 0 ? "5小时" : "每周"));
            summary.setText(periodAmount(latest, data));
            String time =
                    dateShort(latest.start) + " – " + dateShort(latest.end) + " · " + t("手机时区");
            String state =
                    latest.stateAt(System.currentTimeMillis()) == PlanUsage.Period.TimeState.ENDED
                            ? "周期已结束"
                            : latest.stateAt(System.currentTimeMillis())
                                            == PlanUsage.Period.TimeState.IN_PROGRESS
                                    ? "周期进行中"
                                    : "周期尚未开始";
            basis.setText(
                    t("账户统计")
                            + " · "
                            + time
                            + "\n"
                            + t(state)
                            + (data.dataAsOf == null
                                    ? ""
                                    : " · " + t("数据截至") + " " + dateShort(data.dataAsOf)));
            appendComposition(latest);
        }
        more.setVisibility(GONE);
        if (renderedData != data || renderedWindow != activity.planWindow) {
            closeDialog();
            periods.removeAllViews();
            rows.clear();
            renderedData = data;
            renderedWindow = activity.planWindow;
            renderedDimension = activity.planDimension;
        } else if (renderedDimension != activity.planDimension) {
            renderedDimension = activity.planDimension;
            for (PeriodRow row : rows.values()) row.bindDetails();
        }
        if (data == null) return;
        int count = 0;
        for (PlanUsage.Period period : data.periods) {
            if (period.minutes != (activity.planWindow == 0 ? 300 : 10080)) continue;
            count++;
            if (count > reading.visible || rows.containsKey(period.id)) continue;
            PeriodRow row = new PeriodRow(period, data);
            rows.put(period.id, row);
            LayoutParams p = new LayoutParams(-1, -2);
            p.bottomMargin = dp(12);
            periods.addView(row.card, p);
        }
        for (PeriodRow row : rows.values()) {
            row.bindTime();
            row.bindDetails();
        }
        if (count == 0 && periods.getChildCount() == 0)
            periods.addView(copy("暂无该额度窗口的周期记录", 14, false));
        more.setVisibility(archiveOpen && count > reading.visible ? VISIBLE : GONE);
    }

    private void appendComposition(PlanUsage.Period period) {
        if (composedData == data
                && composedPeriod == period
                && composedDimension == activity.planDimension) return;
        composedData = data;
        composedPeriod = period;
        composedDimension = activity.planDimension;
        composition.removeAllViews();
        Map<String, Double> values =
                period.breakdowns == null
                        ? null
                        : period.breakdowns.get(dimensions[activity.planDimension]);
        selectedDetails.setText(
                (values == null ? t("查看分项") : t("查看全部") + " " + values.size() + " " + t("项"))
                        + " ›");
        if (values == null) composition.addView(copy("—", 14, false));
        else if (values.isEmpty()) composition.addView(copy("暂无分项记录", 14, false));
        else {
            List<Map.Entry<String, Double>> sorted = new ArrayList<>(values.entrySet());
            sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
            int count = 0;
            for (Map.Entry<String, Double> row : sorted) {
                if (count++ >= 3) break;
                AnalysisUi.ValueRow entry =
                        new AnalysisUi.ValueRow(
                                activity,
                                category(row.getKey(), dimensions[activity.planDimension]),
                                percent(row.getValue()),
                                false);
                entry.name.setSingleLine(true);
                entry.name.setEllipsize(TextUtils.TruncateAt.END);
                composition.addView(entry);
            }
        }
    }

    private final class PeriodRow {

        final PlanUsage.Period period;

        final PlanUsage ownerResult;

        final GlassLayout card;

        final AnalysisUi.ValueRow header;

        final TextView timeState;

        final LinearLayout details;

        PeriodRow(PlanUsage.Period period, PlanUsage result) {
            this.period = period;
            this.ownerResult = result;
            card = new GlassLayout(activity);
            card.setOrientation(VERTICAL);
            card.setPadding(dp(16), dp(14), dp(16), dp(14));
            card.setTag("theme:card");
            GlassMaterial.attach(card, GlassMaterial.Role.CARD, 24);
            String amount = periodAmount(period, result);
            header =
                    new AnalysisUi.ValueRow(
                            activity,
                            dateShort(period.start) + "\n– " + dateShort(period.end),
                            amount,
                            true);
            card.addView(header);
            timeState = copy(periodState(period, result), 13, false);
            card.addView(timeState);
            details = new LinearLayout(activity);
            details.setOrientation(VERTICAL);
            card.addView(details);
            bindDetails();
        }

        void bindTime() {
            header.name.setText(dateShort(period.start) + "\n– " + dateShort(period.end));
            timeState.setText(periodState(period, ownerResult));
            header.setContentDescription(
                    header.name.getText()
                            + "，"
                            + header.value.getText()
                            + "，"
                            + timeState.getText());
        }

        void bindDetails() {
            details.removeAllViews();
            details.setVisibility(GONE);
            header.disclosure(
                    period.id.equals(reading.expanded),
                    () -> {
                        if (!available.getAsBoolean()
                                || renderedData != ownerResult
                                || reading.result.get() != ownerResult) return;
                        reading.expanded = period.id;
                        closeDialog();
                        render();
                    });
        }
    }

    private String dateShort(long at) {
        return Instant.ofEpochMilli(at)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("MM/dd HH:mm"));
    }

    private String periodAmount(PlanUsage.Period period, PlanUsage owner) {
        String value = percent(period.usedBasisPoints);
        return owner.approximate && period.usedBasisPoints != null && !value.startsWith("≈")
                ? "≈" + value
                : value;
    }

    private void showArchive() {
        if (!available.getAsBoolean() || data == null || reading == null) return;
        savePosition();
        closeDialog();
        PlanUsage snapshot = data;
        AnalysisReadingState.Reading owner = reading;
        int position = reading.scroll;
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(VERTICAL);
        body.setPadding(dp(16), 0, dp(16), dp(8));
        body.addView(periods);
        body.addView(more);
        periods.setVisibility(VISIBLE);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(body);
        AlertDialog next =
                activity.dialogBuilder()
                        .setTitle(t("全部周期"))
                        .setView(scroll)
                        .setNegativeButton(t("关闭"), null)
                        .create();
        next.setOnDismissListener(
                d -> {
                    if (periods.getParent() == body) body.removeView(periods);
                    if (more.getParent() == body) body.removeView(more);
                    if (dialog != next) return;
                    dialog = null;
                    archiveOpen = false;
                    periods.setVisibility(GONE);
                    if (available.getAsBoolean() && data == snapshot && reading == owner) {
                        reading.scroll = position;
                        restoreScroll();
                    }
                });
        dialog = next;
        archiveOpen = true;
        more.setVisibility(
                rows.size()
                                < data.periods.stream()
                                        .filter(
                                                period ->
                                                        period.minutes
                                                                == (activity.planWindow == 0
                                                                        ? 300
                                                                        : 10080))
                                        .count()
                        ? VISIBLE
                        : GONE);
        UiStyle.prepare(next);
        next.show();
    }

    private void showSelectedDetails() {
        if (!available.getAsBoolean() || composedPeriod == null || composedData != data) return;
        closeDialog();
        PlanUsage snapshot = data;
        PlanUsage.Period selected = composedPeriod;
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(VERTICAL);
        body.setPadding(dp(16), 0, dp(16), dp(12));
        body.addView(copy(date(selected.start) + " – " + date(selected.end), 14, true));
        body.addView(copy(periodState(selected, snapshot), 13, false));
        body.addView(copy("占本周期额度", 13, false));
        Map<String, Double> values =
                selected.breakdowns == null
                        ? null
                        : selected.breakdowns.get(dimensions[activity.planDimension]);
        if (values == null) body.addView(copy("—", 14, false));
        else {
            List<Map.Entry<String, Double>> sorted = new ArrayList<>(values.entrySet());
            sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
            for (Map.Entry<String, Double> row : sorted)
                body.addView(
                        new AnalysisUi.ValueRow(
                                activity,
                                category(row.getKey(), dimensions[activity.planDimension]),
                                ActivityUsageFormat.detail(row.getValue() / 100, false) + "%",
                                false));
        }
        AnalysisUi.compact(
                activity,
                body,
                "查看未舍入数值",
                () -> {
                    if (!available.getAsBoolean() || data != snapshot) return;
                    StringBuilder raw = new StringBuilder();
                    if (values != null)
                        for (Map.Entry<String, Double> row : values.entrySet())
                            raw.append(row.getKey())
                                    .append("  ")
                                    .append(ActivityUsageFormat.raw(row.getValue() / 100, false))
                                    .append("%\n");
                    activity.info("未舍入数值", raw.toString());
                });
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(body);
        AlertDialog next =
                activity.dialogBuilder()
                        .setTitle(t("周期分项"))
                        .setView(scroll)
                        .setNegativeButton(t("关闭"), null)
                        .create();
        next.setOnDismissListener(
                d -> {
                    if (dialog == next) dialog = null;
                });
        dialog = next;
        UiStyle.prepare(next);
        next.show();
    }

    void palette(ThemeColors palette) {
        colors = palette;
        GlassMaterial.palette(overview, palette);
        for (PeriodRow row : rows.values()) GlassMaterial.palette(row.card, palette);
        windows.palette(palette);
        AnalysisUi.palette(this, palette);
    }
}
