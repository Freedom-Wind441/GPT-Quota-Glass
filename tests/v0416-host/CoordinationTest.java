package com.shwan.quotaglass;

import java.net.*;
import java.security.*;
import com.shwan.quotaglass.core.*;
import com.shwan.quotaglass.repository.QuotaRepository;

/** Actual query/cache/monitor/notifier; only HTTP and Android are recording substitutes. */
public final class CoordinationTest {
    static int checks;
    static void check(boolean value, String why) {
        checks++;
        if (!value) throw new AssertionError(why);
    }
    public static void main(String[] args) throws Exception {
        Security.addProvider(new HostSafety.Provider());
        URL.setURLStreamHandlerFactory(protocol -> "https".equals(protocol) ? new URLStreamHandler() {
            protected URLConnection openConnection(URL url) { return new SafetyRegression.Connection(url); }
        } : null);
        MainActivity c = new MainActivity();
        N4PlatformTest.setup(c);
        Store.p(c).edit().putBoolean(MonitorRuntime.PERIODIC, true).apply();
        MonitorRuntime.periodicChanged(c);
        long deadline = MonitorRuntime.load(c).broadcastNext;
        long expected = Store.p(c).getLong("query_at", 0);
        SafetyRegression.paths.clear();
        QuotaRepository.Receipt manual = QueryClient.queryManual(c, false);
        check(manual != null && manual.snapshot.error == QuotaSnapshot.Error.NONE, "manual query commits actual fixture response");
        int requests = SafetyRegression.paths.size(), posts = c.manager.posts;
        QuotaRepository.Receipt redundant = QueryClient.queryIf(c, false,
                () -> ScheduleReceiver.enabled(c) && MonitorRuntime.scheduledQueryNeeded(c, expected));
        check(redundant == null && SafetyRegression.paths.size() == requests, "new manual receipt prevents queued old request through actual query admission");
        check(c.manager.posts == posts, "skipped queue request causes no duplicate publication");
        check(MonitorRuntime.load(c).broadcastNext == deadline, "manual completion and coalescing do not postpone report cadence");
        ConsumptionMonitor.State state = MonitorRuntime.load(c);
        state.active = true; state.waiting = false; state.lastValid = MonitorRuntime.now();
        MonitorRuntime.save(c, state);
        check(MonitorRuntime.effectiveInterval(c) == 5 && MonitorRuntime.load(c).broadcastNext == deadline,
                "active query cadence does not mutate report deadline");

        N4PlatformTest.setup(c);
        Store.p(c).edit().putBoolean("poll", false).putBoolean(MonitorRuntime.PERIODIC, true)
                .putBoolean("low_enabled", true).apply();
        SafetyRegression.body = SafetyRegression.VALID.replace("35", "95").replace("used_percent\":0", "used_percent\":90");
        check(!MonitorRuntime.periodicEnabled(c) && !MonitorRuntime.enabled(c), "auto-off gates both periodic requests and adaptive strategy");
        manual = QueryClient.queryManual(c, false);
        check(manual != null && manual.snapshot.error == QuotaSnapshot.Error.NONE, "auto-off still allows successful manual refresh");
        check(c.manager.active.containsKey(91) && c.manager.active.containsKey(92), "manual refresh retains per-window low quota reminders");
        check(!c.manager.active.containsKey(84), "manual refresh while auto-off cannot trigger consumption or periodic broadcast");
        check(Store.p(c).getBoolean(MonitorRuntime.ENABLED, false)
                && Store.p(c).getBoolean(MonitorRuntime.ALERTS, false)
                && Store.p(c).getBoolean(MonitorRuntime.PERIODIC, false), "runtime pause retains all independent user intentions");
        SafetyRegression.paths.clear();
        QueryClient.queryIf(c, false, () -> ScheduleReceiver.enabled(c)
                && MonitorRuntime.scheduledQueryNeeded(c, 0));
        check(SafetyRegression.paths.isEmpty(), "disabled scheduling predicate cannot issue HTTP");
        System.out.println("PASS actual query coordination " + checks + " checks; HTTP/framework substitutes, no OEM timing claim");
    }
}
