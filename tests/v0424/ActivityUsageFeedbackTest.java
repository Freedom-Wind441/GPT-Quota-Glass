package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.view.View;
import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import com.shwan.quotaglass.data.ActivityUsageParser;
import java.time.*;

/** Real page with explicit framework and completion boundaries; no device/network claims. */
public final class ActivityUsageFeedbackTest {
    private static int checks;
    private static final LocalDate END = LocalDate.now(ZoneOffset.UTC);
    private static final long FIRST_READ = Instant.parse("2026-10-01T01:02:00Z").toEpochMilli();
    private static void check(boolean ok, String why) { checks++; if (!ok) throw new AssertionError(why); }
    private static String text(ActivityUsagePage page) { return PlanUsageUiTest.text(page); }
    private static Object field(Object owner, String name) throws Exception { return PlanUsageUiTest.field(owner, name); }
    private static void choose(ActivityUsagePage page, int index) throws Exception {
        ((View) field(page, "metricButton")).performClick();
        ((AlertDialog) field(page, "dialog")).select(index); View.drain();
    }
    private static ActivityUsage data(String rows, Metric metric, int days) throws Exception {
        return ActivityUsageParser.parse("{units:'credits',data_freshness_ts:'2026-10-01T00:00:00Z',data:"
                + rows + "}", metric, END.minusDays(days - 1), END);
    }
    private static void complete(ActivityUsagePage page, ActivityUsageClient.Status status, ActivityUsage data,
            Metric metric, int days, long at) {
        ActivityUsageClient.callbacks.remove(0).accept(new ActivityUsageClient.Outcome(status, data,
                Store.pref.getString(QuotaHistoryStore.ACCOUNT, ""), QueryState.generation(page.getContext()),
                metric, END.minusDays(days - 1), END, ActivityUsageClient.Phase.COMPLETE,
                status == ActivityUsageClient.Status.READY ? 200 : 503, 20, at)); View.drain();
    }
    public static void main(String[] args) throws Exception {
        MainActivity host = new MainActivity(); ActivityUsagePage page = new ActivityUsagePage(host, () -> true);
        page.onAttachedToWindow();
        check(text(page).contains("尚未读取此项统计"), "initial state is not success or zero");
        page.load();
        ((GlassSegmentedControl) field(page, "ranges")).getChildAt(1).performClick(); choose(page, 1);
        String pending = ((android.widget.TextView) field(page, "status")).getText().toString();
        check(pending.contains("正在读取 套餐日用量 · 7 天"), "loading keeps the actual original metric and range");
        check(pending.contains("当前选择：消息轮次 · 30 天"), "changed controls are distinguished from pending request");
        check(pending.contains("UTC " + END.minusDays(6) + " – " + END), "loading uses captured UTC dates");
        ActivityUsage usage = data("[{date:'" + END + "',models:[{model:'fixture-a',credits:0.001},"
                + "{model:'fixture-b',credits:0.099}]}]", Metric.USAGE, 7);
        complete(page, ActivityUsageClient.Status.READY, usage, Metric.USAGE, 7, FIRST_READ);
        check(text(page).contains("尚未读取此项统计") && !text(page).contains("fixture-a"), "completion cannot borrow result across metrics");
        choose(page, 0);
        check(text(page).contains("结果范围：7 天 · UTC"), "old seven-day result remains explicitly seven days");
        check(text(page).contains("上次读取范围"), "selected thirty-day range cannot relabel seven-day data");
        check(text(page).contains("读取完成，部分日期总量未知"), "partial success distinct from complete coverage");
        AnalysisUiTest.named(page, "查看分项").performClick();
        check(text(page).contains("0.001 套餐用量积分") && text(page).contains("0.099 套餐用量积分"), "detail preserves distinct small values");
        String oldBasis = ((android.widget.TextView) field(page, "basis")).getText().toString();
        check(oldBasis.contains("上次成功读取") && oldBasis.contains("数据截至"), "source freshness and local successful read both available");
        for (ActivityUsageClient.Status status : new ActivityUsageClient.Status[] {
                ActivityUsageClient.Status.AUTH, ActivityUsageClient.Status.UNSUPPORTED, ActivityUsageClient.Status.LIMITED,
                ActivityUsageClient.Status.NETWORK, ActivityUsageClient.Status.PAYLOAD, ActivityUsageClient.Status.BUSY,
                ActivityUsageClient.Status.CANCELLED }) {
            page.load(); complete(page, status, null, Metric.USAGE, 30, FIRST_READ + 86400000);
            String state = ((android.widget.TextView) field(page, "status")).getText().toString();
            check(state.contains("仍显示上次成功读取的数据") && state.contains("读取范围：UTC " + END.minusDays(29)), "failure identifies attempted thirty-day range: " + status);
            check(oldBasis.equals(((android.widget.TextView) field(page, "basis")).getText().toString()), "failure keeps old result freshness and successful time: " + status);
            check(text(page).contains("0.1 套餐用量积分"), "failure retains actual known sum: " + status);
        }
        page.load(); complete(page, ActivityUsageClient.Status.READY, data("[]", Metric.USAGE, 30), Metric.USAGE, 30, FIRST_READ);
        check(text(page).contains("读取完成，暂无已知总量") && !text(page).contains("0 套餐用量积分"), "empty response stays unknown");
        choose(page, 1); page.load();
        StringBuilder rows = new StringBuilder("[");
        for (int i = 0; i < 30; i++) { if (i > 0) rows.append(','); rows.append("{date:'").append(END.minusDays(i)).append("',totals:{turns:0}}"); }
        rows.append(']');
        complete(page, ActivityUsageClient.Status.READY, data(rows.toString(), Metric.MESSAGES, 30), Metric.MESSAGES, 30, FIRST_READ);
        check(text(page).contains("0 轮次") && !text(page).contains("0.0 轮次"), "explicit zero counts stay integers");
        check(((android.widget.TextView) field(page, "status")).getText().toString().equals("读取完成"), "fully known zero data is a successful result");
        page.load(); ActivityUsageClient.Outcome late = new ActivityUsageClient.Outcome(ActivityUsageClient.Status.READY,
                usage, Store.pref.getString(QuotaHistoryStore.ACCOUNT, ""), QueryState.generation(host), Metric.USAGE,
                usage.start, usage.end, ActivityUsageClient.Phase.COMPLETE, 200, 20, FIRST_READ);
        QueryState.revision++; ActivityUsageClient.callbacks.remove(0).accept(late); View.drain();
        check(((java.util.Map<?, ?>) field(page, "resultReadAt")).isEmpty(), "generation change clears successful read metadata with data");
        check(text(page).contains("尚未读取此项统计"), "stale account result does not restore success");
        page.onDetachedFromWindow();
        System.out.println("PASS V0.42.4 daily feedback " + checks + " framework/callback checks; no native or real-account assertion");
    }
}
