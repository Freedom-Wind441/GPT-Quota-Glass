package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.shwan.quotaglass.core.QuotaHistory;
import com.shwan.quotaglass.data.LegacyQuotaMapper;

import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Presentation-only range/selection state. All I/O is delegated to the ordered storage worker. */
final class QuotaRecordsPage extends LinearLayout {

    private final MainActivity activity;

    private boolean seven;

    private String accountKey;

    private ThemeColors colors;

    private final TextView status, retry;
    private final Card remaining, consumption;

    private QuotaHistory.Series series;

    private ZoneId loadedZone;

    private long requestedDay = Long.MIN_VALUE;

    private ZoneId requestedZone;

    private int selected, request;

    private final String[] titles;

    QuotaRecordsPage(MainActivity activity, boolean seven) {
        super(activity);
        this.activity = activity;
        this.seven = seven;
        colors = new ThemeColors(activity);
        setOrientation(VERTICAL);
        titles =
                new String[] {
                    Store.shortTitle(activity, 1).replace("限额", ""),
                    Store.shortTitle(activity, 2).replace("限额", "")
                };
        status = copy("正在读取本地记录…", 13, false);
        status.setPadding(0, dp(8), 0, dp(12));
        addView(status);
        retry = copy("重新读取记录", 14, true);
        retry.setMinHeight(dp(48));
        retry.setGravity(Gravity.CENTER_VERTICAL);
        retry.setPadding(dp(10), 0, dp(10), 0);
        UiStyle.textAction(retry);
        retry.setVisibility(GONE);
        UiHaptics.bind(
                retry,
                v -> {
                    if (isAttachedToWindow()) reload();
                });
        addView(retry, new LinearLayout.LayoutParams(-2, -2));
        remaining = new Card(false);
        consumption = new Card(true);
        addView(remaining);
        addView(consumption);
    }

    private int dp(float n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private TextView copy(String raw, float size, boolean foreground) {
        TextView t = new TextView(getContext());
        UiStyle.font(t);
        t.setText(UiStrings.t(getContext(), raw));
        t.setTextSize(size);
        t.setTextColor(foreground ? colors.fg : colors.muted);
        t.setTag(foreground ? "theme:fg" : "theme:muted");
        return t;
    }

    void palette(ThemeColors value) {
        colors = value;
        remaining.palette(value);
        consumption.palette(value);
        status.setTextColor(colors.muted);
        retry.setTextColor(colors.fg);
        UiStyle.textActionPalette(retry);
        if (series != null) selection(selected);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        reload();
    }

    @Override
    protected void onDetachedFromWindow() {
        request++;
        super.onDetachedFromWindow();
    }

    void range(boolean value) {
        if (seven == value) return;
        seven = value;
        clear();
        consumption.heading.setText(UiStrings.t(getContext(), seven ? "每日消耗" : "时段消耗"));
        reload();
    }

    private void clear() {
        series = null;
        remaining.visibility();
        remaining.chart.data(null, 0);
        consumption.chart.data(null, 0);
        remaining.heading.setText(UiStrings.t(getContext(), "剩余额度"));
        remaining.when.setText("—");
        consumption.when.setText("—");
        for (Card card : new Card[] {remaining, consumption})
            for (TextView value : card.values) value.setText("—");
        status.setText(UiStrings.t(getContext(), "正在读取本地记录…"));
    }

    void reload() {
        retry.setVisibility(GONE);
        status.setText(UiStrings.t(getContext(), "正在读取本地记录…"));
        String currentKey = Store.p(getContext()).getString(QuotaHistoryStore.ACCOUNT, "");
        if (accountKey != null && !accountKey.equals(currentKey)) clear();
        final boolean rangeSeven = seven;
        final int token = ++request;
        Context app = getContext().getApplicationContext();
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        requestedDay = day(now, zone);
        requestedZone = zone;
        long from =
                Instant.ofEpochMilli(now)
                        .atZone(zone)
                        .toLocalDate()
                        .minusDays(rangeSeven ? 6 : 0)
                        .atStartOfDay(zone)
                        .toInstant()
                        .toEpochMilli();
        QuotaHistoryStore.execute(
                () -> {
                    try {
                        final String key;
                        final List<QuotaHistory.Sample> samples;
                        synchronized (Vault.class) {
                            key = QuotaHistoryStore.currentAccount(app);
                            samples = QuotaHistoryStore.load(app, from);
                        }
                        QuotaHistory.Series next =
                                QuotaHistory.aggregate(
                                        samples,
                                        LegacyQuotaMapper.id(1),
                                        LegacyQuotaMapper.id(2),
                                        now,
                                        zone,
                                        rangeSeven);
                        post(
                                () -> {
                                    if (token != request || !isAttachedToWindow()) return;
                                    if (!key.equals(
                                            Store.p(app)
                                                    .getString(QuotaHistoryStore.ACCOUNT, ""))) {
                                        reload();
                                        return;
                                    }
                                    accountKey = key;
                                    series = next;
                                    loadedZone = zone;
                                    selected = series.initialSelection;
                                    long remembered =
                                            seven
                                                    ? activity.recordsSevenAt
                                                    : activity.recordsTodayAt;
                                    for (int i = 0; i < series.buckets.size(); i++)
                                        if (series.buckets.get(i).start == remembered) selected = i;
                                    status.setText(
                                            UiStrings.t(
                                                    getContext(),
                                                    Store.p(app)
                                                                    .getBoolean(
                                                                            "history_storage_error",
                                                                            false)
                                                            ? "部分记录未能保存，请检查存储空间。"
                                                            : next.buckets.stream()
                                                                            .noneMatch(
                                                                                    b ->
                                                                                            b.observed[
                                                                                                                    0]
                                                                                                            > 0
                                                                                                    || b.observed[
                                                                                                                    1]
                                                                                                            > 0)
                                                                    ? "暂无记录，刷新额度后开始保存。"
                                                                    : "记录仅保存在本机"));
                                    remaining.chart.data(series, selected);
                                    consumption.chart.data(series, selected);
                                    selection(selected);
                                });
                    } catch (RuntimeException e) {
                        post(
                                () -> {
                                    if (token == request && isAttachedToWindow()) {
                                        requestedDay = Long.MIN_VALUE;
                                        status.setText(
                                                UiStrings.t(getContext(), "记录读取失败，请检查存储空间后重试。")
                                                        + (series == null
                                                                ? ""
                                                                : "\n"
                                                                        + UiStrings.t(
                                                                                getContext(),
                                                                                "仍显示上次成功读取的数据")));
                                        retry.setVisibility(VISIBLE);
                                    }
                                });
                    }
                });
    }

    private static long day(long time, ZoneId zone) {
        return Instant.ofEpochMilli(time).atZone(zone).toLocalDate().toEpochDay();
    }

    /** Existing foreground ticks keep "Today" correct without issuing quota requests. */
    static void refreshClock(View view) {
        if (view instanceof QuotaRecordsPage) {
            QuotaRecordsPage records = (QuotaRecordsPage) view;
            ZoneId zone = ZoneId.systemDefault();
            long today = day(System.currentTimeMillis(), zone);
            if (records.series != null
                    && (!zone.equals(records.loadedZone) || today != day(records.series.now, zone))
                    && (!zone.equals(records.requestedZone) || today != records.requestedDay))
                records.reload();
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) refreshClock(group.getChildAt(i));
        }
    }

    private static String periodTitle(long seconds, String fallback) {
        if (seconds <= 0) return fallback;
        if (seconds == 604800) return "本周";
        return seconds % 3600 == 0
                ? seconds / 3600 + "H"
                : seconds % 60 == 0 ? seconds / 60 + "分钟" : seconds + "秒";
    }

    private void selection(int index) {
        if (series == null) return;
        selected = index;
        QuotaHistory.Bucket b = series.buckets.get(index);
        if (seven) activity.recordsSevenAt = b.start;
        else activity.recordsTodayAt = b.start;
        remaining.update(b);
        consumption.update(b);
        remaining.chart.select(index);
        consumption.chart.select(index);
    }

    private final class Card extends GlassLayout {

        final boolean usage;

        final QuotaHistoryChart chart;

        final TextView heading, when;
        final TextView[] names = new TextView[2], values = new TextView[2];

        final LinearLayout[] metrics = new LinearLayout[2];

        private boolean inlineMetrics;

        Card(boolean usage) {
            super(QuotaRecordsPage.this.getContext());
            this.usage = usage;
            setClipChildren(true);
            setClipToPadding(true);
            setOrientation(VERTICAL);
            setPadding(dp(16), dp(16), dp(16), dp(10));
            setTag("theme:card");
            GlassMaterial.attach(this, GlassMaterial.Role.CARD, 24);
            LinearLayout.LayoutParams outer = new LinearLayout.LayoutParams(-1, -2);
            outer.bottomMargin = dp(16);
            setLayoutParams(outer);
            LinearLayout header = new LinearLayout(getContext());
            header.setGravity(Gravity.CENTER_VERTICAL);
            heading = copy(usage ? (seven ? "每日消耗" : "时段消耗") : "剩余额度", 17, true);
            heading.setTypeface(UiStyle.typeface(getContext(), true));
            header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
            addView(header);
            when = copy("—", 13, false);
            addView(when);
            LinearLayout metricRow = new LinearLayout(getContext());
            for (int slot = 0; slot < 2; slot++) {
                LinearLayout metric = new LinearLayout(getContext());
                metric.setOrientation(VERTICAL);
                metric.setPadding(0, dp(12), 0, dp(8));
                names[slot] = copy(titles[slot], 13, false);
                values[slot] = copy("—", 26, true);
                values[slot].setTypeface(UiStyle.typeface(getContext(), true));
                metric.addView(names[slot]);
                metric.addView(values[slot]);
                metrics[slot] = metric;
                metricRow.addView(metric, new LinearLayout.LayoutParams(0, -2, 1));
            }
            addView(metricRow);
            visibility();
            chart = new QuotaHistoryChart(getContext(), usage, QuotaRecordsPage.this::selection);
            float scale = getResources().getConfiguration().fontScale;
            addView(
                    chart,
                    new LinearLayout.LayoutParams(-1, dp(170 + Math.max(0, scale - 1) * 36)));
            if (usage) {
                TextView legend = copy("○ 0 · — · ∧ ≥0", 12, false);
                legend.setContentDescription(UiStrings.t(getContext(), "○ 零 · — 未知 · ∧ ≥0"));
                legend.setPadding(0, dp(4), 0, 0);
                addView(legend);
            }
        }

        void palette(ThemeColors value) {
            GlassMaterial.palette(this, value);
            chart.palette(value);
            heading.setTextColor(value.fg);
            when.setTextColor(value.muted);
            for (TextView v : values) v.setTextColor(value.fg);
        }

        void visibility() {
            boolean inline = !usage && seven;
            metrics[0].setVisibility(inline ? GONE : VISIBLE);
            if (inlineMetrics == inline) return;
            inlineMetrics = inline;
            for (int slot = 0; slot < metrics.length; slot++) {
                metrics[slot].setOrientation(inline ? HORIZONTAL : VERTICAL);
                names[slot].setLayoutParams(new LinearLayout.LayoutParams(inline ? -2 : -1, -2));
                LinearLayout.LayoutParams value =
                        new LinearLayout.LayoutParams(inline ? -2 : -1, -2);
                value.leftMargin = inline ? dp(10) : 0;
                values[slot].setLayoutParams(value);
            }
        }

        void update(QuotaHistory.Bucket b) {
            visibility();
            if (!usage) {
                String title =
                        seven && b.duration[1] > 0
                                ? UiStrings.t(getContext(), periodTitle(b.duration[1], titles[1]))
                                        + " · "
                                        + UiStrings.t(getContext(), "剩余额度")
                                : UiStrings.t(getContext(), "剩余额度");
                heading.setText(title);
            }
            long latest = Math.max(b.observed[0], b.observed[1]);
            String time =
                    usage
                            ? b.interval
                            : seven
                                    ? b.tick + (b.observed[1] > 0 ? " · 最后一次记录" : " · 暂无记录")
                                    : latest > 0
                                            ? new SimpleDateFormat("HH:mm", Locale.ROOT)
                                                    .format(new Date(latest))
                                            : b.interval;
            when.setText(UiStrings.t(getContext(), time));
            StringBuilder description = new StringBuilder(time);
            for (int slot = 0; slot < 2; slot++) {
                double v = usage ? b.consumed[slot] : b.remaining[slot];
                String value =
                        Double.isNaN(v)
                                ? "—"
                                : (usage
                                                ? (b.partial[slot]
                                                        ? ActivityUsageFormat.lowerBound(v)
                                                        : ActivityUsageFormat.value(v, false))
                                                : ActivityUsageFormat.percent(v))
                                        + (usage ? "" : "%");
                values[slot].setText(value);
                String periodTitle = periodTitle(b.duration[slot], titles[slot]);
                String name = periodTitle;
                if (!usage && !seven && b.observed[slot] > 0 && b.observed[slot] != latest)
                    name +=
                            " · "
                                    + new SimpleDateFormat("HH:mm", Locale.ROOT)
                                            .format(new Date(b.observed[slot]));
                names[slot].setText(UiStrings.t(getContext(), name + (usage ? " · 个百分点" : "")));
                GradientDrawable dot = new GradientDrawable();
                dot.setShape(GradientDrawable.RECTANGLE);
                dot.setCornerRadius(dp(2));
                dot.setColor(chart.shade(slot, b));
                dot.setSize(
                        dp(!usage && !seven && slot == 1 ? 14 : 7),
                        dp(!usage && !seven && slot == 1 ? 2 : 7));
                names[slot].setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
                names[slot].setCompoundDrawablePadding(dp(6));
                names[slot].setTextColor(colors.muted);
                if (usage || !seven || slot == 1) {
                    String spoken = Double.isNaN(v) ? "未知" : value;
                    if (spoken.startsWith("≥")) spoken = "至少 " + spoken.substring(1);
                    else if (spoken.startsWith(">")) spoken = "大于 " + spoken.substring(1);
                    else if (spoken.startsWith("<")) spoken = "小于 " + spoken.substring(1);
                    description
                            .append("，")
                            .append(periodTitle)
                            .append(" ")
                            .append(spoken)
                            .append(usage ? " 个百分点" : "");
                    if (usage && !Double.isNaN(v) && b.partial[slot]) description.append("，观测不完整");
                }
            }
            chart.setContentDescription(heading.getText());
            chart.setStateDescription(UiStrings.t(getContext(), description));
        }
    }
}
