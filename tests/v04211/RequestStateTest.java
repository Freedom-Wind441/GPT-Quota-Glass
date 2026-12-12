package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.view.View;
import android.widget.*;
import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import com.shwan.quotaglass.core.PlanUsage;
import com.shwan.quotaglass.data.PlanUsageParser;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.nio.file.*;

/** Production session and pages. Only Android/HTTP boundaries are fixtures. */
public final class RequestStateTest {
    static int checks;
    static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    static Object field(Object value, String key) throws Exception { return PlanUsageUiTest.field(value, key); }
    static String text(View page) { return PlanUsageUiTest.text(page); }
    static void metric(ActivityUsagePage page, int index) throws Exception { ActivityUsageUiTest.metric(page, index); }
    static void range(ActivityUsagePage page, int days) throws Exception { SessionReadingTest.range(page, days); }
    static ActivityUsageClient.Outcome receipt(AnalysisSession session, ActivityUsageClient.Status status, ActivityUsage data) {
        ActivityUsageClient.Request r = session.pending;
        return new ActivityUsageClient.Outcome(status, data, Store.pref.getString(QuotaHistoryStore.ACCOUNT, ""),
                QueryState.revision, r.metric, r.start, r.end, ActivityUsageClient.Phase.COMPLETE,
                status == ActivityUsageClient.Status.READY ? 200 : 503, 20, System.currentTimeMillis());
    }
    static void complete(AnalysisSession session, ActivityUsageClient.Status status) throws Exception {
        ActivityUsageClient.Request r = session.pending;
        ActivityUsage data = status == ActivityUsageClient.Status.READY ? ActivityUsageUiTest.data(r.metric,
                (int) java.time.temporal.ChronoUnit.DAYS.between(r.start, r.end) + 1) : null;
        ActivityUsageClient.callbacks.remove(0).accept(receipt(session, status, data)); View.drain();
    }
    static void identity(String owner) {
        QueryState.revision++;
        Store.pref.edit().putString(QuotaHistoryStore.ACCOUNT, owner).putString("query_auth_state", "VALID").apply();
        Store.pref.fire("session"); View.drain();
    }
    static void plan(PlanUsage value, PlanUsageClient.Status status) {
        PlanUsageClient.callbacks.remove(0).accept(PlanUsageUiTest.outcome(status, value)); View.drain();
    }
    public static void main(String[] args) throws Exception {
        MainActivity host = new MainActivity(); AnalysisSession session = AnalysisSession.get(host);
        AtomicBoolean available = new AtomicBoolean(true);
        ActivityUsagePage page = new ActivityUsagePage(host, available::get); page.onAttachedToWindow(); View.drain();
        check(ActivityUsageClient.callbacks.size() == 1 && PlanUsageClient.callbacks.isEmpty(), "first entry reads only selected daily metric");
        check(session.pending.metric == Metric.USAGE && ActivityUsageClient.days == 7, "captured current metric and range");
        page.activate(); page.activate(); check(ActivityUsageClient.callbacks.size() == 1, "attach/resume overlap deduplicates physical request");
        complete(session, ActivityUsageClient.Status.READY);
        ActivityUsage initial = session.daily(Metric.USAGE, 7).data;
        page.activate(); page.refreshClock(); check(ActivityUsageClient.callbacks.isEmpty(), "fresh valid cache and clock refresh do not request");
        check(text(page).contains("<0.1"), "cached data displayed");

        // Cancel has no external state change and no network side effect.
        ((View) field(page, "metricButton")).performClick(); ((AlertDialog) field(page, "dialog")).dismiss(); View.drain();
        check(host.activityDays == 7 && ActivityUsageClient.callbacks.isEmpty(), "cancel keeps committed filter and result");
        AnalysisReadingState.Reading reading = host.analysisReading.daily[0];
        reading.scroll = 532; reading.selectedDate = initial.end.toString(); reading.visible = 21; reading.expanded = initial.end.toString();
        page.load(); check(session.daily(Metric.USAGE, 7).data == initial, "manual refresh retains old snapshot while loading");
        complete(session, ActivityUsageClient.Status.READY);
        check(session.daily(Metric.USAGE, 7).data != initial && reading.result.get() == session.daily(Metric.USAGE, 7).data,
                "new snapshot gets a new exact result binding");
        check(reading.scroll == 532 && reading.visible == 21 && initial.end.toString().equals(reading.selectedDate),
                "same date range keeps selection and reading position across snapshot replacement");
        ActivityUsage good = session.daily(Metric.USAGE, 7).data; long readAt = session.daily(Metric.USAGE, 7).readAt;
        page.load(); complete(session, ActivityUsageClient.Status.NETWORK);
        check(session.daily(Metric.USAGE, 7).data == good && session.daily(Metric.USAGE, 7).readAt == readAt,
                "network failure retains result and success time");
        check(text(page).contains("每日用量 · 7 天") && text(page).contains("旧数据"), "error identifies retry metric/range and retained result");
        check(!((TextView) field(page, "status")).singleLine, "daily error text may wrap");
        TextView retry = (TextView) field(page, "fetch");
        check(retry.getVisibility() == View.VISIBLE && retry.isEnabled(), "daily failure exposes an enabled retry next to the error");
        check(((TextView) field(page, "status")).getText().toString().contains("上次成功读取"), "daily failure includes last success timestamp");
        page.activate(); page.activate(); check(ActivityUsageClient.callbacks.isEmpty(), "failed selection does not create an automatic retry loop");
        retry.performClick(); retry.performClick();
        check(ActivityUsageClient.callbacks.size() == 1 && session.pending.metric == Metric.USAGE, "retry targets current selection once");
        complete(session, ActivityUsageClient.Status.READY);

        // One in flight, latest queued demand wins. Late result can only populate its own slot.
        range(page, 30); check(ActivityUsageClient.callbacks.size() == 1, "range submission starts only the new selected range");
        metric(page, 1); metric(page, 2); metric(page, 3);
        check(ActivityUsageClient.callbacks.size() == 1 && session.waitingDaily(Metric.PLUGINS, 30), "rapid switching coalesces queued selections");
        check(text(page).contains("等待读取 插件调用 · 30 天") && !text(page).contains("<0.1"), "new selection never pairs with old result");
        complete(session, ActivityUsageClient.Status.READY);
        check(session.pending.metric == Metric.PLUGINS && ActivityUsageClient.days == 30 && ActivityUsageClient.callbacks.size() == 1,
                "only final queued metric starts after previous flight");
        check(session.daily(Metric.MESSAGES, 30).data == null && session.daily(Metric.SKILLS, 30).data == null, "intermediate metrics are not prefetched");
        check(!text(page).contains("synthetic-model-a"), "late old result cannot overwrite new selected view");
        complete(session, ActivityUsageClient.Status.READY);
        check(session.daily(Metric.PLUGINS, 30).data != null, "queued result commits to exact metric/range");
        metric(page, 0); range(page, 7); check(ActivityUsageClient.callbacks.isEmpty() && page.readingPosition(-1) == 532, "range roundtrip restores cached result and its reading state");
        LinearLayout cards = (LinearLayout) field(page, "days"); View first = cards.getChildAt(0);
        for (int i = 0; i < 8; i++) page.activate();
        check(cards.getChildAt(0) == first && ActivityUsageClient.callbacks.isEmpty(), "repeat entry reuses cards and cached snapshot");

        // Expired cache stays visible, no polling; only activation refreshes it.
        session.daily(Metric.USAGE, 7).readAt = System.currentTimeMillis() - AnalysisSession.CACHE_MS - 1;
        page.refreshClock(); check(ActivityUsageClient.callbacks.isEmpty(), "stale cache is not polled by clock tick");
        page.activate(); check(ActivityUsageClient.callbacks.size() == 1 && session.daily(Metric.USAGE, 7).data != null, "activation refreshes stale cache without clearing it");
        complete(session, ActivityUsageClient.Status.READY);
        // A malformed/misbound outcome cannot poison the selected slot.
        good = session.daily(Metric.USAGE, 7).data; page.load();
        ActivityUsageClient.Outcome wrong = receipt(session, ActivityUsageClient.Status.READY, ActivityUsageUiTest.data(Metric.MESSAGES, 7));
        ActivityUsageClient.callbacks.remove(0).accept(wrong); View.drain();
        check(session.daily(Metric.USAGE, 7).data == good && session.daily(Metric.USAGE, 7).outcome.status == ActivityUsageClient.Status.PAYLOAD,
                "mismatched metric payload is rejected and old result retained");

        // Background/leaving cancels queued demand, not the bounded flight already started.
        page.load(); metric(page, 1); available.set(false); page.inactive();
        complete(session, ActivityUsageClient.Status.READY);
        check(ActivityUsageClient.callbacks.isEmpty() && session.daily(Metric.MESSAGES, 7).data == null, "inactive page never starts queued selection in background");
        available.set(true); page.activate(); complete(session, ActivityUsageClient.Status.READY);
        check(session.daily(Metric.MESSAGES, 7).data != null, "resume reads only the active uncached selection");

        // Account swap while old HTTP is running waits for transport release and rejects A's result.
        page.load(); ActivityUsageClient.Outcome fromA = receipt(session, ActivityUsageClient.Status.READY, ActivityUsageUiTest.data(Metric.MESSAGES, 7));
        Consumer<ActivityUsageClient.Outcome> late = ActivityUsageClient.callbacks.remove(0);
        identity("account-B");
        check(session.daily(Metric.MESSAGES, 7).data == null && session.waitingDaily(Metric.MESSAGES, 7), "account swap clears A and queues B behind physical old flight");
        check(ActivityUsageClient.callbacks.isEmpty(), "account change does not hit a busy transport");
        late.accept(fromA); View.drain();
        check(ActivityUsageClient.callbacks.size() == 1 && session.daily(Metric.MESSAGES, 7).data == null, "old callback releases transport but cannot commit to B");
        complete(session, ActivityUsageClient.Status.READY);
        check(session.daily(Metric.MESSAGES, 7).data != null && reading.scroll == 0, "B receives its own result and old reading state is cleared");
        page.load(); Consumer<ActivityUsageClient.Outcome> duplicate = ActivityUsageClient.callbacks.remove(0);
        ActivityUsageClient.Outcome once = receipt(session, ActivityUsageClient.Status.READY, ActivityUsageUiTest.data(Metric.MESSAGES, 7));
        duplicate.accept(once); View.drain(); ActivityUsage committed = session.daily(Metric.MESSAGES, 7).data;
        duplicate.accept(fromA); View.drain(); check(session.daily(Metric.MESSAGES, 7).data == committed, "duplicate stale callback has no effect");
        page.load(); complete(session, ActivityUsageClient.Status.AUTH);
        page.activate(); check(ActivityUsageClient.callbacks.isEmpty() && text(page).contains("请重新连接账户"), "AUTH clears data and blocks automatic recursion");
        TextView connect = (TextView) field(page, "fetch");
        check(connect.getVisibility() == View.VISIBLE && connect.getText().toString().equals("连接账户"), "auth failure offers account connection");
        connect.performClick(); check(host.openedSection == 0 && ActivityUsageClient.callbacks.isEmpty(), "auth action opens account settings without retrying");
        identity("account-B"); complete(session, ActivityUsageClient.Status.READY);
        check(session.daily(Metric.MESSAGES, 7).data != null, "same owner re-login with new generation reactivates demand");
        page.onDetachedFromWindow();
        page = new ActivityUsagePage(host, available::get); page.onAttachedToWindow(); View.drain();
        check(ActivityUsageClient.callbacks.isEmpty(), "navigation recreation reuses valid same-account result");
        page.onDetachedFromWindow();

        // Old UTC snapshot is preserved until the replacement for today's exact range is ready.
        AnalysisSession.Daily slot = session.daily(Metric.MESSAGES, 7);
        LocalDate yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        ActivityUsage old = new ActivityUsage(Metric.MESSAGES, yesterday.minusDays(6), yesterday, "count", null,
                Arrays.asList(new ActivityUsage.Day(yesterday, 0d, Collections.emptyMap())));
        slot.data = old; slot.readAt = System.currentTimeMillis();
        slot.outcome = new ActivityUsageClient.Outcome(ActivityUsageClient.Status.READY, old, "account-B", QueryState.revision,
                Metric.MESSAGES, old.start, old.end, ActivityUsageClient.Phase.COMPLETE, 200, 1, slot.readAt);
        page = new ActivityUsagePage(host, available::get); page.onAttachedToWindow(); View.drain();
        check(session.pending.end.equals(LocalDate.now(ZoneOffset.UTC)) && slot.data == old && text(page).contains("旧范围"),
                "UTC date rollover triggers exact new range while old bounds stay truthful");
        complete(session, ActivityUsageClient.Status.READY); check(host.analysisReading.daily[2].scroll == 0, "new dates do not inherit stale reading location");
        page.onDetachedFromWindow();

        // Plan source has the same cache/failure/identity contract, one endpoint for both display windows.
        identity("plan-account");
        PlanUsagePage plans = new PlanUsagePage(host, () -> true); plans.onAttachedToWindow(); View.drain();
        check(PlanUsageClient.callbacks.size() == 1 && ActivityUsageClient.callbacks.isEmpty(), "plan entry reads only plan endpoint");
        PlanUsage snapshot = PlanUsageParser.parse(new String(Files.readAllBytes(Paths.get("tests/v0422/plan-history.synthetic.json")), "UTF-8"));
        plan(snapshot, PlanUsageClient.Status.READY); plans.activate(); check(PlanUsageClient.callbacks.isEmpty(), "valid plan cache avoids repeat reads");
        plans.load(); long planTime = session.planReadAt; plan(null, PlanUsageClient.Status.NETWORK);
        check(session.plan == snapshot && session.planReadAt == planTime && text(plans).contains("旧数据"), "plan failure retains snapshot and success time");
        check(!((TextView) field(plans, "status")).singleLine, "plan error text may wrap");
        TextView planRetry = (TextView) field(plans, "fetch");
        check(planRetry.getVisibility() == View.VISIBLE && ((TextView) field(plans, "status")).getText().toString().contains("上次成功读取"), "plan failure exposes retry and original success time");
        plans.activate(); check(PlanUsageClient.callbacks.isEmpty(), "plan network failure requires explicit retry");
        planRetry.performClick(); planRetry.performClick();
        check(PlanUsageClient.callbacks.size() == 1, "plan retry issues only one request");
        Consumer<PlanUsageClient.Outcome> oldPlan = PlanUsageClient.callbacks.remove(0);
        PlanUsageClient.Outcome planA = PlanUsageUiTest.outcome(PlanUsageClient.Status.READY, snapshot);
        identity("plan-B"); check(PlanUsageClient.callbacks.isEmpty() && session.waitingPlan(), "plan identity swap waits for old flight");
        oldPlan.accept(planA); View.drain(); check(session.plan == null && PlanUsageClient.callbacks.size() == 1, "old plan cannot commit and current plan starts");
        plan(snapshot, PlanUsageClient.Status.READY);
        plans.load(); planTime = session.planReadAt; plan(null, PlanUsageClient.Status.READY);
        check(session.plan == snapshot && session.planReadAt == planTime && session.planOutcome.status == PlanUsageClient.Status.PAYLOAD,
                "invalid plan READY cannot erase usable result");
        plans.load(); oldPlan.accept(planA); View.drain();
        check(session.planLoading && PlanUsageClient.callbacks.size() == 1, "duplicate old plan callback cannot release new flight");
        plan(snapshot, PlanUsageClient.Status.READY);
        host.analysisReading.plan[0].scroll = 620;
        plans.load(); plan(new PlanUsage(snapshot.dataAsOf, snapshot.coverageStart, snapshot.coverageComplete,
                snapshot.approximate, snapshot.boundaryToleranceSeconds, snapshot.periods), PlanUsageClient.Status.READY);
        check(host.analysisReading.plan[0].scroll == 620, "same ordered period identities preserve reading across new plan snapshot");
        plans.load(); plan(null, PlanUsageClient.Status.UNSUPPORTED);
        check(((View) field(plans, "fetch")).getVisibility() == View.GONE, "unsupported plan does not encourage retry");
        plans.load(); plan(null, PlanUsageClient.Status.AUTH);
        TextView planConnect = (TextView) field(plans, "fetch");
        check(planConnect.getVisibility() == View.VISIBLE && planConnect.getText().toString().equals("连接账户"), "plan auth offers account settings");
        host.openedSection = -1; planConnect.performClick();
        check(host.openedSection == 0 && PlanUsageClient.callbacks.isEmpty(), "plan auth opens settings without a network retry");
        plans.onDetachedFromWindow(); View.drain();
        check(((Set<?>) field(session, "observers")).isEmpty(), "all view observers released");
        System.out.println("PASS V0.42.10 request state " + checks + " checks; production session/pages with Android and HTTP fixtures");
    }
}
