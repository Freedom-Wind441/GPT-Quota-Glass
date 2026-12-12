package com.shwan.quotaglass;

import android.view.*;
import android.widget.*;
import android.app.AlertDialog;
import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import com.shwan.quotaglass.core.PlanUsage;
import com.shwan.quotaglass.data.PlanUsageParser;
import java.time.*;
import java.util.*;
import java.nio.file.*;

/** Production owner and pages; controlled callback, preference and framework boundaries. */
public final class SessionReadingTest {
    static int checks;
    static void check(boolean yes, String why) { checks++; if (!yes) throw new AssertionError(why); }
    static Object field(Object o, String key) throws Exception { return PlanUsageUiTest.field(o, key); }
    static String text(View v) { return PlanUsageUiTest.text(v); }
    static View named(View v, String s) { if (s.equals("查看分项") || s.equals("收起分项")) return disclosure(v);
        return AnalysisUiTest.named(v, s); }
    static View disclosure(View v) {
        if (v instanceof AnalysisUi.ValueRow) return v;
        if (v instanceof ViewGroup) for (int i=0;i<((ViewGroup)v).getChildCount();i++) {
            View found = disclosure(((ViewGroup)v).getChildAt(i)); if(found != null) return found;
        }
        return null;
    }
    static void call(Object target,String name)throws Exception{java.lang.reflect.Method m=target.getClass().getDeclaredMethod(name);m.setAccessible(true);m.invoke(target);}
    static void range(ActivityUsagePage p, int days) throws Exception {
        GlassSegmentedControl ranges=(GlassSegmentedControl)field(p,"ranges");
        ranges.getChildAt(days == 30 ? 1 : 0).performClick(); View.drain();
    }
    static void metric(ActivityUsagePage p, int index) throws Exception { ActivityUsageUiTest.metric(p, index); }
    static void daily(ActivityUsage data, ActivityUsageClient.Status status, int days, long at) {
        Metric metric = data == null ? ActivityUsageClient.requested : data.metric;
        LocalDate end = data == null ? LocalDate.now(ZoneOffset.UTC) : data.end;
        ActivityUsageClient.callbacks.remove(0).accept(new ActivityUsageClient.Outcome(status, data,
                Store.pref.getString(QuotaHistoryStore.ACCOUNT, ""), QueryState.revision, metric,
                end.minusDays(days - 1), end, ActivityUsageClient.Phase.COMPLETE, status == ActivityUsageClient.Status.READY ? 200 : 503, 42, at));
        View.drain();
    }
    static void plan(PlanUsage data, PlanUsageClient.Status status) {
        PlanUsageUiTest.complete(PlanUsageUiTest.outcome(status, data));
    }
    public static void main(String[] args) throws Exception {
        MainActivity host = new MainActivity(); AnalysisSession session = AnalysisSession.get(host);
        ActivityUsagePage page = new ActivityUsagePage(host, () -> true); page.onAttachedToWindow(); View.drain();
        check(ActivityUsageClient.callbacks.isEmpty(), "attach does not fetch");
        ActivityUsage seven = ActivityUsageUiTest.data(Metric.USAGE, 7);
        page.load(); page.load(); check(ActivityUsageClient.callbacks.size() == 1, "one daily flight");
        range(page, 30); metric(page, 1);
        check(text(page).contains("正在读取 套餐日用量 · 7 天") && text(page).contains("当前选择：消息轮次 · 30 天"), "inflight request keeps captured identity and range");
        daily(seven, ActivityUsageClient.Status.READY, 7, 1000);
        check(text(page).contains("尚未读取此项") && !text(page).contains("relative_units"), "completion cannot populate selected unrelated slot");
        metric(page, 0); check(text(page).contains("尚未读取此项"), "30-day slot cannot borrow seven-day result");
        range(page, 7); check(text(page).contains("0.01") && text(page).contains("1/7"), "seven-day result restored");
        LinearLayout cards = (LinearLayout) field(page, "days"); View first = cards.getChildAt(0), second = cards.getChildAt(1);
        named(first, "查看分项").performClick();
        check(text(first).contains("synthetic-model-a"), "real parser detail preserves source values");
        for (int i = 0; i < 60; i++) {
            named(first, i % 2 == 0 ? "收起分项" : "查看分项").performClick();
            check(cards.getChildAt(0) == first && cards.getChildAt(1) == second, "rapid expansion preserves all card identities");
        }
        AnalysisReadingState.Reading read = host.analysisReading.daily[0]; read.scroll = 560;
        page.onDetachedFromWindow();
        check(((Set<?>) field(session, "observers")).isEmpty(), "detach releases view observer");
        ActivityUsagePage returned = new ActivityUsagePage(host, () -> true); returned.onAttachedToWindow(); View.drain();
        check(text(returned).contains("synthetic-model-a") && returned.readingPosition(-1) == 560, "navigation rebuild restores matching result, expansion and position");
        check(ActivityUsageClient.callbacks.isEmpty(), "return never rereads automatically");
        page = returned;
        range(page, 30); ActivityUsage thirty = ActivityUsageUiTest.data(Metric.USAGE, 30);
        page.load(); daily(thirty, ActivityUsageClient.Status.READY, 30, 2000);
        cards = (LinearLayout) field(page, "days"); first = cards.getChildAt(0); second = cards.getChildAt(1);
        ((View) field(page, "more")).performClick();
        check(cards.getChildCount() == 14 && cards.getChildAt(0) == first && cards.getChildAt(1) == second, "more appends without replacing cards");
        check(session.daily(Metric.USAGE, 7).data == seven && session.daily(Metric.USAGE, 30).data == thirty, "both range results coexist");
        range(page, 7); check(text(page).contains("synthetic-model-a") && page.readingPosition(-1) == 560, "range roundtrip restores its own reading");
        for (ActivityUsageClient.Status status : new ActivityUsageClient.Status[] {ActivityUsageClient.Status.NETWORK,
                ActivityUsageClient.Status.PAYLOAD, ActivityUsageClient.Status.UNSUPPORTED, ActivityUsageClient.Status.LIMITED, ActivityUsageClient.Status.BUSY}) {
            page.load(); daily(null, status, 7, 9000);
            check(session.daily(Metric.USAGE, 7).data == seven && session.daily(Metric.USAGE, 7).readAt == 1000,
                    "nonidentity failure preserves exact prior result/freshness " + status);
        }
        LocalDate oldEnd = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        ActivityUsage old = new ActivityUsage(Metric.USAGE, oldEnd.minusDays(6), oldEnd, seven.units, null,
                Arrays.asList(new ActivityUsage.Day(oldEnd, .001, Collections.emptyMap())));
        page.load(); daily(old, ActivityUsageClient.Status.READY, 7, 3000);
        page.refreshClock();
        check(text(page).contains("UTC " + old.start + " 00:00 – " + old.end.plusDays(1) + " 00:00") && text(page).contains("上次读取范围"), "UTC rollover preserves original range and stale warning");
        page.onDetachedFromWindow();
        ActivityUsagePage pendingPage = new ActivityUsagePage(host, () -> true); pendingPage.onAttachedToWindow(); pendingPage.load();
        pendingPage.onDetachedFromWindow(); daily(seven, ActivityUsageClient.Status.READY, 7, 4000);
        ActivityUsagePage reentered = new ActivityUsagePage(host, () -> true); reentered.onAttachedToWindow();
        check(session.daily(Metric.USAGE, 7).data == seven && text(reentered).contains("0.01"), "request completion while no page attached belongs to session");
        PlanUsage periods = PlanUsageParser.parse(new String(Files.readAllBytes(Paths.get("tests/v0422/plan-history.synthetic.json")), "UTF-8"));
        PlanUsagePage plans = new PlanUsagePage(host, () -> true); plans.onAttachedToWindow(); plans.load(); plan(periods, PlanUsageClient.Status.READY);
        LinearLayout periodCards = (LinearLayout) field(plans, "periods"); View period = periodCards.getChildAt(0);
        named(period, "查看分项").performClick();
        check(text(plans).contains("100.8%") && text(plans).contains("synthetic-model-a"), "plan accounting and details preserved");
        ((View) field(plans, "more")).performClick(); check(periodCards.getChildAt(0) == period, "plan append retains cards");
        for (int i = 0; i < 40; i++) named(period, i % 2 == 0 ? "收起分项" : "查看分项").performClick();
        check(periodCards.getChildAt(0) == period, "plan fast expansion is local");
        host.analysisReading.plan[0].scroll = 820;
        plans.onDetachedFromWindow(); plans = new PlanUsagePage(host, () -> true); plans.onAttachedToWindow();
        check(text(plans).contains("synthetic-model-a") && plans.readingPosition(-1) == 820, "plan reentry restores exact reading");
        plans.load(); plan(null, PlanUsageClient.Status.NETWORK);
        check(text(plans).contains("仍显示旧数据，截至"), "plan failure remains honest after recreation");
        // Exercise the real ancestor lookup and restoration gate in the production pages.
        ScrollView scroll = new ScrollView(host);
        reentered.onDetachedFromWindow(); scroll.addView(reentered); reentered.onAttachedToWindow(); View.drain();
        scroll.scrollTo(0, 456); reentered.getViewTreeObserver().fire();
        check(reentered.readingPosition(-1) == 456, "scroll observer records current result position");
        range(reentered, 30);
        scroll.scrollTo(0, 456); reentered.getViewTreeObserver().fire(); View.drain();
        check(scroll.getScrollY() == host.analysisReading.daily[1].scroll,
                "layout movement during range change cannot overwrite restoration target");
        range(reentered, 7); View.drain(); check(scroll.getScrollY() == 456, "range restoration uses matching seven-day position");
        check(AnalysisReadingState.position(scroll, 123) == 456, "host navigation chooses analysis result position");
        // The local cycle list also appends instead of replacing existing rows.
        AnalysisUiTest.seed(System.currentTimeMillis());
        QuotaAnalysisPage local = new QuotaAnalysisPage(new MainActivity()); local.onAttachedToWindow(); View.drain();
        LinearLayout localCycles = (LinearLayout) field(local, "cycles"); View localFirst = localCycles.getChildAt(0);
        named(local, "显示更多周期").performClick();
        check(localCycles.getChildAt(0) == localFirst, "local analysis more preserves existing cycle row identity");
        local.onDetachedFromWindow();
        // Same-owner session generation changes must invalidate just as account replacement does.
        reentered.load(); java.util.function.Consumer<ActivityUsageClient.Outcome> late = ActivityUsageClient.callbacks.remove(0);
        ActivityUsageClient.Outcome oldReceipt = ActivityUsageUiTest.outcome(ActivityUsageClient.Status.READY, thirty, Metric.USAGE);
        QueryState.revision++; Store.pref.fire("session"); View.drain(); late.accept(oldReceipt); View.drain();
        check(session.daily(Metric.USAGE, 7).data == null && session.plan == null, "session replacement clears both result domains and rejects late callback");
        // Fill all eight slots; they remain bounded even when the UTC end changes.
        for (Metric m : Metric.values()) for (int days : new int[] {7, 30}) {
            session.loadDaily(m, days); daily(ActivityUsageUiTest.data(m, days), ActivityUsageClient.Status.READY, days, 5000);
        }
        check(((Object[]) field(session, "daily")).length == 8, "exactly eight bounded daily slots");
        reentered.load(); daily(null, ActivityUsageClient.Status.AUTH, 7, 6000);
        for (Metric m : Metric.values()) for (int days : new int[] {7, 30}) check(session.daily(m, days).data == null, "AUTH clears every metric and range");
        check(text(reentered).contains("登录已失效"), "auth error still explained after cleanup");
        session.loadDaily(Metric.USAGE, 7); daily(seven, ActivityUsageClient.Status.READY, 7, 7000);
        Store.pref.edit().putString("query_auth_state", "EXPIRED").apply(); Store.pref.fire("query_auth_state"); View.drain();
        check(session.daily(Metric.USAGE, 7).data == null, "quota-query expiry clears cached analysis");
        session.loadPlan(); java.util.function.Consumer<PlanUsageClient.Outcome> latePlan = PlanUsageClient.callbacks.remove(0);
        PlanUsageClient.Outcome previousPlan = PlanUsageUiTest.outcome(PlanUsageClient.Status.READY, periods);
        Store.pref.edit().putString(QuotaHistoryStore.ACCOUNT, "different-owner").apply(); Store.pref.fire(QuotaHistoryStore.ACCOUNT); View.drain();
        latePlan.accept(previousPlan); View.drain();
        check(session.plan == null && session.daily(Metric.USAGE, 30).data == null, "account change rejects period callback and clears daily data");
        reentered.onDetachedFromWindow(); plans.onDetachedFromWindow(); View.drain();
        check(reentered.getViewTreeObserver().listeners.isEmpty() && plans.getViewTreeObserver().listeners.isEmpty(),
                "scroll observers released after detach");
        check(((Set<?>) field(session, "observers")).isEmpty(), "all detached listeners released");
        System.out.println("PASS V0.42.6 session/read-state " + checks + " controlled production-path checks; no live-account or Android performance claim");
    }
}
