package com.shwan.quotaglass;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import com.shwan.quotaglass.core.*;
import com.shwan.quotaglass.data.LegacyQuotaMapper;
import java.util.*;
import java.time.*;
import java.lang.reflect.*;
import java.nio.file.*;
import org.json.*;

public class ChartTest {
    static int count;

    static void check(boolean value, String why) {
        count++;
        if (!value) throw new AssertionError(why);
    }

    static Object field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    static long base = Instant.parse("2026-10-12T00:00:00Z").toEpochMilli();

    static void sample(int slot, int day, double hour, double value, double reset) {
        QuotaHistoryStore.samples.add(
                new QuotaHistory.Sample(
                        LegacyQuotaMapper.id(slot),
                        base + day * 86400000L + (long) (hour * 3600000),
                        base + day * 86400000L + (long) (reset * 3600000),
                        slot == 1 ? 18000 : 604800,
                        value,
                        QuotaSnapshot.Source.ACCOUNT_API));
    }

    public static void main(String[] args) throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        long now = base + (long) (15.5 * 3600000);
        for (int day = -6; day <= 0; day++) {
            sample(1, day, 1, .9, 5);
            sample(1, day, 1.5, .2 + (day + 6) * .02, 5);
            sample(1, day, 5.1, .95, 10);
            sample(1, day, 5.5, .4, 10);
            sample(1, day, 9.5, .1, 10);
            sample(1, day, 10.1, .9, 15);
            sample(1, day, 10.5, .8, 15);
            sample(1, day, 14, .5, 15);
            sample(1, day, 14.25, .36, 15);
            sample(2, day, 1, .985 + (day + 6) * -.01, 168 - day * 24);
            sample(2, day, 1.5, .978 + (day + 6) * -.01, 168 - day * 24);
            sample(2, day, 5.1, .967 + (day + 6) * -.01, 168 - day * 24);
            sample(2, day, 5.5, .962 + (day + 6) * -.01, 168 - day * 24);
            sample(2, day, 9.5, .948 + (day + 6) * -.01, 168 - day * 24);
            sample(2, day, 10.1, .943 + (day + 6) * -.01, 168 - day * 24);
            sample(2, day, 10.5, .94 + (day + 6) * -.01, 168 - day * 24);
            sample(2, day, 14, .925 + (day + 6) * -.01, 168 - day * 24);
            sample(2, day, 14.25, .918 + (day + 6) * -.01, 168 - day * 24);
        }
        JSONObject output = new JSONObject();
        for (boolean seven : new boolean[] {false, true}) {
            MainActivity a = new MainActivity();
            QuotaRecordsPage page = new QuotaRecordsPage(a, seven);
            QuotaHistory.Series series =
                    QuotaHistory.aggregate(
                            QuotaHistoryStore.samples,
                            LegacyQuotaMapper.id(1),
                            LegacyQuotaMapper.id(2),
                            now,
                            ZoneId.of("UTC"),
                            seven);
            Field fs = QuotaRecordsPage.class.getDeclaredField("series");
            fs.setAccessible(true);
            fs.set(page, series);
            Method select = QuotaRecordsPage.class.getDeclaredMethod("selection", int.class);
            select.setAccessible(true);
            JSONObject range = new JSONObject();
            for (String cardName : new String[] {"remaining", "consumption"}) {
                Object card = field(page, cardName);
                QuotaHistoryChart chart = (QuotaHistoryChart) field(card, "chart");
                chart.data(series, series.initialSelection);
                if (cardName.equals("consumption")) {
                    QuotaHistory.Bucket bucket = series.buckets.get(series.initialSelection);
                    double first = bucket.consumed[0], second = bucket.consumed[1];
                    bucket.consumed[0] = 3; bucket.consumed[1] = 7;
                    int colorA = chart.shade(0, bucket), colorB = chart.shade(1, bucket);
                    bucket.consumed[0] = 7; bucket.consumed[1] = 3;
                    check(colorA == chart.shade(0, bucket) && colorB == chart.shade(1, bucket),
                            "window colors stay stable when relative consumption reverses");
                    check(colorA != colorB, "independent windows use distinguishable chart shades");
                    bucket.consumed[0] = first; bucket.consumed[1] = second;
                }
                select.invoke(page, series.initialSelection);
                if (cardName.equals("consumption")) {
                    QuotaHistory.Bucket bucket = series.buckets.get(series.initialSelection);
                    double first = bucket.consumed[0], second = bucket.consumed[1];
                    bucket.consumed[0] = 3; bucket.consumed[1] = 7;
                    Canvas paired = new Canvas(); chart.draw(paired);
                    float left = (Float) field(chart, "plotLeft"), right = (Float) field(chart, "plotRight");
                    double cell = (right-left)/series.buckets.size();
                    double center = left + (series.initialSelection + .5) * cell;
                    int found = 0; double firstX = 0, secondX = 0;
                    for (int j = 0; j < paired.commands.length(); j++) {
                        JSONObject cmd = paired.commands.getJSONObject(j);
                        if (!cmd.getString("kind").equals("path") || !cmd.getString("style").equals("FILL")) continue;
                        JSONArray q = cmd.getJSONArray("args").getJSONArray(0).getJSONArray(0);
                        if (!q.getString(0).equals("round")) continue;
                        double x = (q.getDouble(1) + q.getDouble(3)) / 2;
                        if (Math.abs(x-center) < cell * .5) {
                            if (found++ == 0) firstX = x; else secondX = x;
                        }
                    }
                    check(found == 2 && firstX < center && secondX > center,
                            "two window bars occupy separate stable positions for the selected time");
                    boolean partial = bucket.partial[0]; bucket.partial[0] = false;
                    bucket.consumed[0] = 0; bucket.consumed[1] = Double.NaN;
                    Canvas states = new Canvas(); chart.draw(states);
                    int zero = 0, unknown = 0;
                    for (int j=0; j<states.commands.length(); j++) {
                        JSONObject cmd = states.commands.getJSONObject(j); JSONArray q=cmd.getJSONArray("args");
                        if (cmd.getString("kind").equals("circle") && Math.abs(q.getDouble(0)-center)<cell*.5) zero++;
                        if (cmd.getString("kind").equals("line") && Math.abs((q.getDouble(0)+q.getDouble(2))/2-center)<cell*.5 && Math.abs(q.getDouble(2)-q.getDouble(0))<cell*.5 && Math.abs(q.getDouble(3)-q.getDouble(1))<.01) unknown++;
                    }
                    check(zero == 1 && unknown == 1, "zero and missing windows have different symbols: " + zero + "/" + unknown + " at " + center);
                    bucket.partial[0] = true;
                    Canvas incomplete = new Canvas(); chart.draw(incomplete);
                    int preciseZero = 0;
                    for (int j=0; j<incomplete.commands.length(); j++) {
                        JSONObject cmd = incomplete.commands.getJSONObject(j); JSONArray q=cmd.getJSONArray("args");
                        if (cmd.getString("kind").equals("circle") && Math.abs(q.getDouble(0)-center)<cell*.5) preciseZero++;
                    }
                    check(preciseZero == 0, "partial lower bound zero is not drawn as an exact zero");
                    bucket.partial[0] = partial;
                    bucket.consumed[0] = first; bucket.consumed[1] = second;
                }
                if (cardName.equals("consumption")) {
                    QuotaHistory.Bucket bucket = series.buckets.get(series.initialSelection);
                    double oldA = bucket.consumed[0], oldB = bucket.consumed[1];boolean oldPartial = bucket.partial[1];
                    bucket.consumed[0] = Double.NaN; bucket.consumed[1] = 0; bucket.partial[1] = true;
                    select.invoke(page,series.initialSelection);
                    String accessible = chart.getStateDescription().toString();
                    check(accessible.contains("未知") && accessible.contains("至少") && accessible.contains("个百分点"),
                            "record chart explicitly describes unknown and lower bound with unit");
                    bucket.consumed[0] = oldA; bucket.consumed[1] = oldB; bucket.partial[1] = oldPartial;
                    select.invoke(page,series.initialSelection);
                }
                TextView[] values = (TextView[]) field(card, "values");
                for (TextView v : values)
                    check(
                            cardName.equals("consumption") ? !v.getText().toString().endsWith("%") : v.getText().toString().endsWith("%"),
                            "selected numeric readout uses percentage points for changes and percent for remaining");
                JSONObject plot = new JSONObject();
                Canvas canvas = new Canvas();
                chart.draw(canvas);
                plot.put("commands", canvas.commands);
                plot.put("when", ((TextView) field(card, "when")).getText().toString());
                plot.put("heading", ((TextView) field(card, "heading")).getText().toString());
                TextView[] names = (TextView[]) field(card, "names");
                JSONArray metrics = new JSONArray();
                for (int i = 0; i < 2; i++)
                    metrics.put(
                            new JSONObject()
                                    .put("name", names[i].getText().toString())
                                    .put("value", values[i].getText().toString())
                                    .put(
                                            "color",
                                            chart.shade(
                                                    i,
                                                    series.buckets.get(series.initialSelection))));
                if (seven && cardName.equals("remaining")) {
                    android.widget.LinearLayout[] columns = (android.widget.LinearLayout[]) field(card, "metrics");
                    check(((TextView) field(card, "heading")).getText().toString().contains("本周"),
                            "seven-day remaining chart identifies the displayed window");
                    QuotaHistory.Bucket week = series.buckets.get(series.initialSelection);
                    long oldDuration = week.duration[1], oldObserved = week.observed[1];
                    week.duration[1] = 7200; select.invoke(page, series.initialSelection);
                    check(((TextView) field(card, "heading")).getText().toString().contains("2H"), "chart title uses actual window duration");
                    week.duration[1] = 0; week.observed[1] = 0; select.invoke(page, series.initialSelection);
                    check(((TextView) field(card, "when")).getText().toString().contains("暂无记录"), "missing window does not claim a last observation");
                    week.duration[1] = oldDuration; week.observed[1] = oldObserved; select.invoke(page, series.initialSelection);
                    check(columns[0].getVisibility() == android.view.View.GONE, "seven-day short quota readout hidden");
                    check(columns[1].getVisibility() == android.view.View.VISIBLE, "weekly readout remains visible");
                    check(columns[1].getOrientation() == android.widget.LinearLayout.HORIZONTAL,
                            "weekly title and percentage share one horizontal row");
                    check(names[1].getText().toString().equals("本周"),
                            "weekly title contains no observation time");
                    check(!chart.getContentDescription().toString().contains("5H"), "accessibility omits hidden short quota");
                    metrics.remove(0);
                }
                plot.put("metrics", metrics);
                range.put(cardName, plot);
                JSONArray lastBar = null;
                int barCount = 0;
                for (int i = 0; i < canvas.commands.length(); i++) {
                    JSONObject cmd = canvas.commands.getJSONObject(i);
                    if (cmd.getString("kind").equals("text")) {
                        String text = cmd.getJSONArray("args").getString(0);
                        check(
                                text.contains("%")
                                        || text.contains(":")
                                        || text.contains("/")
                                        || text.equals("重置")
                                        || cardName.equals("consumption") && i < 12 && text.matches("[0-9.E+\\-]+"),
                                "only axes/time/reset text, no numeric bar labels");
                    }
                    if (cmd.getString("kind").equals("path")
                            && cmd.getString("style").equals("FILL")) {
                        JSONArray path = cmd.getJSONArray("args").getJSONArray(0).getJSONArray(0);
                        if (path.getString(0).equals("round")) {
                            barCount++;
                            if (lastBar != null
                                    && Math.abs(lastBar.getDouble(1) - path.getDouble(1)) < .001) {
                                check(
                                        Math.abs(lastBar.getDouble(3) - path.getDouble(3)) < .001,
                                        "overlap has identical width/center");
                                check(
                                        path.getDouble(2) >= lastBar.getDouble(2),
                                        "shorter dark foreground after taller light background");
                                check(
                                        path.getDouble(4) == lastBar.getDouble(4),
                                        "shared exact zero baseline");
                            }
                            lastBar = path;
                        }
                    }
                }
                check(barCount > 0, "actual chart paints data bars");
                if (!seven && cardName.equals("remaining"))
                    check(
                            canvas.commands.toString().contains("STROKE"),
                            "today weekly quota is a line");
                if (seven || cardName.equals("consumption"))
                    check(
                            !canvas.commands.toString().contains("STROKE"),
                            "other metrics use bars");
                if (seven && cardName.equals("remaining"))
                    check(barCount == 7, "one weekly bar per observed day; no short-quota series");
                int target = series.initialSelection - 1;
                chart.performAccessibilityAction(
                        android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,
                        null);
                check((Integer) field(chart, "selected") == target, "accessible time navigation");
                check(chart.getStateDescription().equals(chart.announcement) && chart.announcementCount == 1,
                        "accessibility navigation announces the current selection once");
                float touchX = (Float) field(chart, "plotRight") - 1;
                chart.onTouchEvent(new MotionEvent(0, touchX, 80));
                chart.onTouchEvent(new MotionEvent(1, touchX, 80));
                check(
                        (Integer) field(chart, "selected") == series.buckets.size() - 1,
                        "touch selection clamps last bucket");
                // Both charts share the same selection and a refresh keeps the remembered
                // timestamp.
                Object other =
                        field(page, cardName.equals("remaining") ? "consumption" : "remaining");
                check(
                        field(field(other, "chart"), "selected").equals(field(chart, "selected")),
                        "both plots synchronized");
                select.invoke(page, series.initialSelection);
            }
            check(page.getChildCount() == 4, "two chart cards plus status, retry and touch hint");
            check(
                    (seven ? a.recordsSevenAt : a.recordsTodayAt)
                            == series.buckets.get(series.initialSelection).start,
                    "selection stored outside recreated page");
            output.put(seven ? "seven" : "today", range);
            page.onAttachedToWindow();
            page.onDetachedFromWindow();
            View.drain();
            check(!page.isAttachedToWindow(), "late async UI update ignored after detach");
        }
        for (int seed :
                new int[] {
                    0xff007aff, 0xff267a65, 0xff8758d1, 0xffdf634c, 0xff000000, 0xffffffff
                }) {
            for (boolean dark : new boolean[] {false, true}) {
                MainActivity a = new MainActivity();
                QuotaHistory.Series s =
                        QuotaHistory.aggregate(
                                QuotaHistoryStore.samples,
                                LegacyQuotaMapper.id(1),
                                LegacyQuotaMapper.id(2),
                                now,
                                ZoneId.of("UTC"),
                                true);
                QuotaHistoryChart chart = new QuotaHistoryChart(a, true, i -> {});
                chart.data(s, s.initialSelection);
                chart.palette(new ThemeColors(seed, dark));
                int front = chart.shade(0, s.buckets.get(s.initialSelection)),
                        back = chart.shade(1, s.buckets.get(s.initialSelection));
                check(
                        ThemeColors.luminance(front) < ThemeColors.luminance(back),
                        "first window keeps its darker shade in both theme modes");
                a.getResources().getDisplayMetrics().scaledDensity = 2;
                chart.draw(new Canvas());
                check(
                        (Float) field(chart, "plotLeft") >= 40,
                        "large font expands percentage-axis gutter");
            }
        }
        List<QuotaHistory.Sample> resets =
                Arrays.asList(
                        new QuotaHistory.Sample(
                                LegacyQuotaMapper.id(2),
                                base + (long) (4.5 * 3600000),
                                base + 5 * 3600000,
                                604800,
                                .2,
                                QuotaSnapshot.Source.ACCOUNT_API),
                        new QuotaHistory.Sample(
                                LegacyQuotaMapper.id(2),
                                base + (long) (5.2 * 3600000),
                                base + 173 * 3600000,
                                604800,
                                .9,
                                QuotaSnapshot.Source.ACCOUNT_API));
        QuotaHistory.Series rs =
                QuotaHistory.aggregate(
                        resets,
                        LegacyQuotaMapper.id(1),
                        LegacyQuotaMapper.id(2),
                        now,
                        ZoneId.of("UTC"),
                        false);
        QuotaHistoryChart resetChart = new QuotaHistoryChart(new MainActivity(), false, i -> {});
        resetChart.data(rs, 5);
        Canvas rc = new Canvas();
        resetChart.draw(rc);
        check(rc.commands.toString().contains("重置"), "confirmed weekly reset is marked");
        boolean reachesTop = false;
        for (int i = 0; i < rc.commands.length(); i++) {
            JSONObject cmd = rc.commands.getJSONObject(i);
            if (cmd.getString("kind").equals("path") && cmd.getString("style").equals("STROKE")) {
                JSONArray commands = cmd.getJSONArray("args").getJSONArray(0);
                for (int j = 0; j < commands.length(); j++) {
                    JSONArray point = commands.getJSONArray(j);
                    if (point.getString(0).equals("line") && point.getDouble(2) == 12)
                        reachesTop = true;
                }
            }
        }
        check(reachesTop, "weekly reset line jumps to full quota");
        check(QuotaHistoryChart.axis(180) == 200, "daily consumed axis supports more than 100%");
        check(QuotaHistoryChart.format(12.5).equals("12.5"), "percent precision");
        Files.createDirectories(Paths.get("docs/v0403"));
        Files.write(
                Paths.get("docs/v0403/chart-host-commands.json"),
                output.toString(2).getBytes("UTF-8"));
        System.out.println(
                "PASS native chart/page "
                        + count
                        + " host assertions and production Canvas command capture; no Android/GPU execution");
    }
}
