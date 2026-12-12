package com.shwan.quotaglass;

import java.net.*;
import java.security.*;
import java.util.*;
import com.shwan.quotaglass.core.*;
import com.shwan.quotaglass.repository.QuotaRepository;

/** Real production cache/query/alert code. Android, keystore and HTTP are recording adapters. */
public class PlatformAudit {
    static int checks, failures;
    static final String A = "openai:codex:primary", B = "openai:codex:secondary";
    static void check(boolean ok, String why) {
        checks++;
        if (!ok) failures++;
        System.out.println((ok ? "PASS " : "FAIL ") + why);
    }
    static QuotaSnapshot.Period p(String id, double remaining, long at, long reset) {
        return new QuotaSnapshot.Period(id, OptionalLong.of(id.equals(A) ? 18000 : 604800),
                OptionalDouble.of(remaining), OptionalLong.of(reset), OptionalLong.of(at),
                QuotaSnapshot.State.KNOWN, QuotaSnapshot.Source.ACCOUNT_API, QuotaSnapshot.Freshness.FRESH);
    }
    static QuotaRepository.Receipt sample(MainActivity c, double value, long at, long reset) {
        List<QuotaSnapshot.Period> values = Arrays.asList(p(A, value, at, reset), p(B, .9, at, reset + 604800000L));
        QuotaRepository.Receipt r = new AndroidQuotaCache(c).commit(QueryState.generation(c),
                new QuotaRepository.Batch("openai:codex:", values), QuotaSnapshot.Error.NONE, at);
        return new QuotaRepository.Receipt(r.generation, r.version, r.snapshot, values, 0);
    }
    static void low(MainActivity c, double value, long at, long reset) {
        sample(c, value, at, reset);
        Surfaces.attempt("low quota reminder", () -> LowAlerts.evaluate(c));
    }
    static void managed(MainActivity c, double value, long at, long reset) {
        ConsumptionAlerts.publish(c, sample(c, value, at, reset), MonitorRuntime.load(c),
                Collections.emptyList(), false);
    }
    static void setup(MainActivity c) throws Exception {
        N4PlatformTest.setup(c);
        Store.p(c).edit().putBoolean("poll", false).apply();
        c.permission = 0; // Android PERMISSION_GRANTED; fixture exposes the integer contract.
    }
    public static void main(String[] args) throws Exception {
        Security.addProvider(new HostSafety.Provider());
        URL.setURLStreamHandlerFactory(protocol -> "https".equals(protocol) ? new URLStreamHandler() {
            protected URLConnection openConnection(URL url) { return new SafetyRegression.Connection(url); }
        } : null);
        MainActivity c = new MainActivity();
        long now = System.currentTimeMillis(), cycle = now + 18000000L;
        setup(c); low(c, .1, now, cycle); int posts = c.manager.posts;
        low(c, .09, now + 1000, cycle);
        check(c.manager.posts == posts, "same cycle remains latched");
        c.permission = -1; low(c, .8, now + 2000, cycle);
        c.permission = 0; low(c, .1, now + 3000, cycle);
        check(c.manager.posts == posts + 1, "permission-off recovery rearms next low observation");

        setup(c); low(c, .1, now, cycle); posts = c.manager.posts;
        Store.p(c).edit().putBoolean("low_enabled", false).apply();
        low(c, .8, now + 1000, cycle);
        Store.p(c).edit().putBoolean("low_enabled", true).apply();
        low(c, .1, now + 2000, cycle);
        check(c.manager.posts == posts + 1, "feature-off recovery rearms after re-enabling");

        setup(c); low(c, .1, now, cycle); posts = c.manager.posts;
        low(c, .1, cycle + 1000, cycle + 18000000L);
        check(c.manager.posts == posts + 1, "first low observation in a new cycle can notify");
        low(c, .08, cycle + 2000, cycle + 18000000L);
        check(c.manager.posts == posts + 1, "new-cycle reminder is still deduplicated");

        setup(c); low(c, .1, now, cycle); posts = c.manager.posts;
        low(c, .1, now + 1000, cycle + 60000);
        check(c.manager.posts == posts, "server reset correction before reset does not unlock latch");
        Store.p(c).edit().remove("low_cycle_1").remove("low_duration_1").apply();
        low(c, .1, now + 2000, cycle + 60000);
        check(c.manager.posts == posts, "upgrade without cycle metadata preserves prior reminder");

        setup(c); c.manager.failNotify = 91; low(c, .1, now, cycle);
        check(!Store.p(c).getBoolean("low_latched_1", false), "rejected notification does not consume latch");
        c.manager.failNotify = -1; low(c, .1, now + 1000, cycle);
        check(c.manager.active.containsKey(91), "delivery resumes after rejection");
        posts = c.manager.posts; managed(c, .09, now + 2000, cycle);
        check(c.manager.posts == posts, "manual and managed routes share reminder deduplication");

        setup(c); managed(c, .1, now, cycle); posts = c.manager.posts;
        managed(c, .1, cycle + 1000, cycle + 18000000L);
        check(c.manager.posts == posts + 1, "managed route also recognizes the new cycle");
        c.manager.enabled = false; managed(c, .9, cycle + 2000, cycle + 18000000L);
        c.manager.enabled = true; managed(c, .1, cycle + 3000, cycle + 18000000L);
        check(c.manager.posts == posts + 2, "managed route rearms while delivery is disabled");
        Vault.clear(c);
        check(!Store.p(c).contains("low_cycle_1") && !Store.p(c).contains("low_duration_1")
                && !Store.p(c).contains("low_cycle_2") && !Store.p(c).contains("low_duration_2"),
                "account removal clears both cycle identities");
        check(!BackupConfig.allowed("low_cycle_1") && !BackupConfig.allowed("low_duration_1"),
                "runtime reminder identities are not exportable settings");

        setup(c); SafetyRegression.paths.clear();
        AuditHooks.afterAdmission = () -> {
            try { Vault.save(c, "eyJhbGciOiAiUlMyNTYifQ.eyJzdWIiOiAic3ludGhldGljLWFjY291bnQtQi1ub3QtYS1yZWFsLXRva2VuIiwgImV4cCI6IDQxMDI0NDQ4MDB9.c3ludGhldGlj"); }
            catch (Exception e) { throw new RuntimeException(e); }
        };
        QuotaRepository.Receipt race = QueryClient.queryManual(c, false);
        check(race == null, "account replacement between admission and repository creates no receipt");
        check(SafetyRegression.paths.isEmpty(), "old flight cannot borrow new account credentials for HTTP");
        check(!Store.p(c).contains("v1") && !Store.p(c).contains("query_error"),
                "new account remains untouched by the old admitted flight");
        System.out.println("RESULT " + checks + " checks, " + failures + " failures");
        if (args.length == 0 && failures > 0) throw new AssertionError("audit regressions");
        if (args.length > 0 && failures < 5) throw new AssertionError("baseline did not expose expected defects");
    }
}
