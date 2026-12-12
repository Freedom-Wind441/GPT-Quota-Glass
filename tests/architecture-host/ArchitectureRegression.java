package com.shwan.quotaglass;

import android.content.*;
import android.app.*;
import android.appwidget.*;
import android.os.*;
import java.net.*;
import java.io.*;
import java.util.*;
import org.json.JSONObject;
import java.util.concurrent.*;
import java.security.*;
import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.repository.QuotaRepository;

/** Production Repository, cache, HTTP adapter, publishers, Widget renderer and UI receipt guard.
 * Android framework/JCA key provider/Activity lifecycle are spies, not device evidence. */
public final class ArchitectureRegression {
    static int count;

    static void check(boolean ok, String name) {
        if (!ok)
            throw new AssertionError(name);
        count++;
        System.out.println("PASS " + name);
    }

    static void setup(MainActivity c) throws Exception {
        Store.p(c).edit().clear().commit();
        Vault.save(c, "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMtYWNjb3VudC1BLW5vdC1yZWFsLXRva2VuIiwiZXhwIjo0MTAyNDQ0ODAwfQ.synthetic-signature");
        Store.p(c)
                .edit()
                .putBoolean("notify", true)
                .putBoolean("flash", true)
                .putBoolean("low_enabled", true)
                .putInt("low_threshold", 20)
                .putInt("widget_mode", 2)
                .putInt("notification_mode", 2)
                .putInt("live_mode", 2)
                .apply();
        SafetyRegression.code = 200;
        SafetyRegression.body = SafetyRegression.VALID;
        SafetyRegression.entered = null;
        SafetyRegression.release = null;
        Handler.pending.clear();
        c.toasts = 0;
        c.renders = 0;
        UiQueryTask.attach(c);
        Surfaces.refresh(c);
    }

    static QuotaRepository.Receipt receipt(MainActivity c) throws Exception {
        List<QuotaSnapshot.Period> p =
                com.shwan.quotaglass.data.OpenAiUsageParser.periods(
                        SafetyRegression.VALID, System.currentTimeMillis());
        return new AndroidQuotaCache(c)
                .commit(
                        QueryState.generation(c),
                        new QuotaRepository.Batch("openai:codex:", p, Store.snapshot(c, System.currentTimeMillis()).account),
                        QuotaSnapshot.Error.NONE,
                        System.currentTimeMillis());
    }

    static int posts(MainActivity c) {
        return c.manager.posts + AppWidgetManager.instance.posts;
    }

    public static void main(String[] args) throws Exception {
        Security.addProvider(new HostSafety.Provider());
        URL.setURLStreamHandlerFactory(
                protocol ->
                        "https".equals(protocol)
                                ? new URLStreamHandler() {
                                    protected URLConnection openConnection(URL url)
                                            throws IOException {
                                        return new SafetyRegression.Connection(url);
                                    }
                                }
                                : null);
        MainActivity c = new MainActivity();
        setup(c);
        QuotaRepository.Receipt r = QueryClient.query(c, true);
        Handler.drain();
        check(
                r != null && r.snapshot.error == QuotaSnapshot.Error.NONE,
                "production query receipt committed");
        check(c.rendered != null && c.rendered.error == r.snapshot.error && c.rendered.periods.get(0).remaining.equals(r.snapshot.periods.get(0).remaining), "UI callback consumes a fresh coherent stored frame");
        Notification n = c.manager.active.get(Surfaces.RESULT);
        check(
                n != null && n.title.contains("65") && n.text.contains("100"),
                "actual result notification contains both same-snapshot values");
        Notification live = c.manager.active.get(Surfaces.LIVE);
        check(
                live != null && live.title.contains("65") && live.title.contains("100"),
                "actual live publisher same-snapshot values");
        android.widget.RemoteViews widget = AppWidgetManager.instance.last;
        boolean both = false;
        for (android.widget.RemoteViews v : widget.variants)
            if (v.text.values().contains("65%") && v.text.values().contains("100%"))
                both = true;
        check(both, "actual responsive Widget renderer contains both values");
        final QuotaRepository.Receipt initial = r;
        Store.withSnapshot(
                initial.snapshot,
                () -> {
                    check(
                            Store.value(c, 1).equals("65%")
                                    && Store.shortTitle(c, 2).equals("本周限额"),
                            "main text projection shares committed periods");
                    check(
                            new LiveContent(c, false).snapshot == initial.snapshot,
                            "live model inherits publication snapshot");
                });
        // A correctly labelled second provider must never write into the legacy Codex slots.
        float codexBefore = Store.p(c).getFloat("v1", -1);
        QuotaSnapshot.Period other = new QuotaSnapshot.Period("other:fixture:primary",
                OptionalLong.of(18000), OptionalDouble.of(.25), OptionalLong.empty(),
                OptionalLong.of(100), QuotaSnapshot.State.KNOWN, QuotaSnapshot.Source.ACCOUNT_API,
                QuotaSnapshot.Freshness.FRESH);
        boolean foreignRejected = false;
        try {
            new AndroidQuotaCache(c).commit(QueryState.generation(c),
                    new QuotaRepository.Batch("other:fixture:", Arrays.asList(other), Store.snapshot(c, System.currentTimeMillis()).account),
                    QuotaSnapshot.Error.NONE, System.currentTimeMillis());
        } catch (IllegalArgumentException expected) { foreignRejected = true; }
        check(foreignRejected && Store.p(c).getFloat("v1", -1) == codexBefore,
                "foreign provider rejected by actual legacy cache before write");
        long success = r.snapshot.fetchedAtMillis.getAsLong();
        SafetyRegression.code = -2;
        r = QueryClient.query(c, true);
        Handler.drain();
        check(
                r.snapshot.fetchedAtMillis.getAsLong() == success,
                "network failure retains original success time");
        check(
                r.snapshot.periods.get(1).remaining.getAsDouble() == .65,
                "network failure retains value");
        check(
                c.manager.active.get(Surfaces.RESULT).title.equals("网络连接失败"),
                "actual notification structured failure title");
        setup(c);
        r = receipt(c);
        Vault.save(c, "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMtYWNjb3VudC1CLW5vdC1yZWFsLXRva2VuIiwiZXhwIjo0MTAyNDQ0ODAwfQ.synthetic-signature");
        Surfaces.refresh(c);
        int posts = posts(c);
        QueryClient.publish(c, r, true);
        check(
                posts(c) == posts,
                "post-commit pre-publication account switch blocks Widget/notification/live/alert output");
        check(!Store.p(c).contains("v1"), "post-commit account switch removes A cache");
        setup(c);
        r = receipt(c);
        UiQueryTask.updated(c, r);
        UiQueryTask.pendingResult = r;
        Vault.clear(c);
        int renders = c.renders, toasts = c.toasts;
        Handler.drain();
        UiQueryTask.attach(c);
        check(
                c.renders == renders && c.toasts == toasts,
                "queued old UI render and retained toast suppressed after logout");
        setup(c);
        r = receipt(c);
        Store.save(c, 1, 9, "手动记录");
        posts = posts(c);
        QueryClient.publish(c, r, true);
        QueryClient.feedback(c, r);
        check(
                posts(c) == posts && Store.value(c, 1).equals("9%"),
                "older same-account commit cannot overwrite newer manual snapshot or delayed job feedback");
        for (int code : new int[] {200, 401}) {
            setup(c);
            SafetyRegression.code = code;
            SafetyRegression.entered = new CountDownLatch(1);
            SafetyRegression.release = new CountDownLatch(1);
            QuotaRepository.Receipt[] old = {null};
            Thread t = new Thread(() -> old[0] = QueryClient.query(c, true));
            t.start();
            check(SafetyRegression.entered.await(5, TimeUnit.SECONDS), "old request gated " + code);
            BackupRestore.apply(
                    c,
                    new org.json.JSONObject()
                            .put("format", 1)
                            .put("config", new org.json.JSONObject())
                            .put("token", "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMtYWNjb3VudC1CLW5vdC1yZWFsLXRva2VuIiwiZXhwIjo0MTAyNDQ0ODAwfQ.synthetic-signature"));
            Surfaces.refresh(c);
            posts = posts(c);
            renders = c.renders;
            SafetyRegression.release.countDown();
            t.join(6000);
            Handler.drain();
            check(!t.isAlive() && old[0] == null, "old account response rejected " + code);
            check(
                    posts(c) == posts
                            && c.renders == renders
                            && !Store.p(c).contains("query_error")
                            && !Store.p(c).contains("v1"),
                    "old success/failure cannot publish or alert after restore " + code);
        }
        setup(c);
        SafetyRegression.body =
                "{\"rate_limit\":{\"primary_window\":{\"used_percent\":95,\"limit_window_seconds\":18000}}}";
        Store.p(c).edit().putBoolean("low_latched_1", true).apply();
        QueryClient.query(c, true);
        check(
                !c.manager.active.containsKey(91),
                "legacy latch suppresses duplicate reminder on upgrade");
        Store.p(c).edit().putBoolean("low_latched_1", false).apply();
        QueryClient.query(c, true);
        check(
                c.manager.active.containsKey(91)
                        && Store.p(c).getBoolean("low_latched_id_openai:codex:primary", false),
                "production alert migrates stable period id and dual-writes old latch");
        Vault.clear(c);
        Surfaces.refresh(c);
        check(
                !c.manager.active.containsKey(91)
                        && !c.manager.active.containsKey(Surfaces.RESULT)
                        && !c.manager.active.containsKey(Surfaces.LIVE),
                "account boundary cancels old transient result/live/low notifications");
        check(
                !Store.p(c).contains("low_latched_id_openai:codex:primary"),
                "logout clears new stable latch");
        setup(c);
        r = receipt(c);
        Store.withSnapshot(
                r.snapshot,
                () -> {
                    Store.p(c).edit().putFloat("v1", 12).apply();
                    check(
                            Store.value(c, 1).equals("65%"),
                            "active publication immutable despite underlying cache mutation");
                    check(
                            NotificationContent.line(c, 1).contains("65%")
                                    && QuotaWidget.percent(c, 1).equals("65%")
                                    && new LiveContent(c, false).value(1).equals("65%"),
                            "actual main/widget/notification/live mappings share fixture semantics");
                });

        for (int status : new int[] {401, 403, 429, 500, -1}) {
            setup(c);
            receipt(c);
            SafetyRegression.code = status;
            QuotaRepository.Receipt failed = QueryClient.query(c, true);
            check(
                    failed.snapshot.error
                            == QueryClient.classify(
                                    status < 0
                                            ? new java.net.SocketTimeoutException()
                                            : new QueryClient.HttpError(status)),
                    "structured production error " + status);
            check(
                    c.manager
                            .active
                            .get(Surfaces.RESULT)
                            .title
                            .equals(FailureAdvice.message(failed.snapshot.error)),
                    "structured result title " + status);
            check(
                    status != 401
                            || failed.snapshot.account.authentication
                                    == QuotaSnapshot.Authentication.EXPIRED,
                    "only server401 confirms expiration " + status);
        }
        setup(c);
        Store.p(c).edit().putString("session", "invalid-local-cipher").apply();
        QuotaRepository.Receipt local = QueryClient.query(c, true);
        check(
                local.snapshot.error == QuotaSnapshot.Error.UNKNOWN
                        && local.snapshot.account.authentication
                                == QuotaSnapshot.Authentication.UNKNOWN,
                "local decryption failure does not fabricate expired authentication");
        setup(c);
        Store.p(c).edit().putString("query_error", "auth").apply();
        check(
                Store.snapshot(c, System.currentTimeMillis()).account.authentication
                        == QuotaSnapshot.Authentication.UNKNOWN,
                "old ambiguous auth cache stays unknown");
        setup(c);
        r = receipt(c);
        BackupRestore.apply(
                c,
                new org.json.JSONObject()
                        .put("format", 1)
                        .put("config", new org.json.JSONObject().put("interval", 30)));
        check(
                QueryState.current(c, r) && Store.p(c).contains("v1"),
                "configuration-only restore retains generation, version and quota");
        setup(c);
        r = receipt(c);
        long at = r.snapshot.fetchedAtMillis.getAsLong();
        SafetyRegression.body =
                "{\"rate_limit\":{\"primary_window\":{\"used_percent\":100,\"limit_window_seconds\":7200,\"reset_at\":1},\"secondary_window\":{\"used_percent\":101,\"limit_window_seconds\":604800}}}";
        QuotaRepository.Receipt bad = QueryClient.query(c, true);
        check(
                bad.snapshot.error == QuotaSnapshot.Error.PAYLOAD
                        && bad.snapshot.fetchedAtMillis.getAsLong() == at
                        && Store.value(c, 1).equals("65%"),
                "illegal existing second window rejects whole update before cache write");
        SafetyRegression.body =
                "{\"rate_limit\":{\"primary_window\":{\"used_percent\":100,\"limit_window_seconds\":7200,\"reset_at\":1}}}";
        QuotaRepository.Receipt zero = QueryClient.query(c, true);
        Store.withSnapshot(
                zero.snapshot,
                () -> {
                    check(
                            Store.value(c, 1).equals("0%")
                                    && QuotaWidget.percent(c, 1).equals("0%")
                                    && new LiveContent(c, false).value(1).equals("0%"),
                            "reset-expired known zero remains zero on every projection");
                    check(
                            !Store.period(c, 2).remaining.isPresent()
                                    && Store.value(c, 2).equals("—")
                                    && new LiveContent(c, false).value(2).equals("—"),
                            "missing API window is unknown rather than zero across surfaces");
                });

        setup(c);
        QuotaRepository.Receipt original = receipt(c);
        Store.p(c).failCommit = true;
        boolean failedWrite = false;
        try {
            Vault.save(c, "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMtYWNjb3VudC1CLW5vdC1yZWFsLXRva2VuIiwiZXhwIjo0MTAyNDQ0ODAwfQ.synthetic-signature");
        } catch (java.io.IOException failure) {
            failedWrite = true;
        }
        check(
                failedWrite && !QueryState.current(c, original) && !Store.p(c).contains("v1"),
                "commit=false models memory mutation and invalidates old receipt, no rollback claim");
        Store.p(c).failCommit = false;

        setup(c);
        QueryClient.query(c, false);
        SafetyRegression.code = 401;
        QueryClient.query(c, false);
        SafetyRegression.code = -2;
        QuotaRepository.Receipt authRetained = QueryClient.query(c, false);
        check(
                authRetained.snapshot.account.authentication
                        == QuotaSnapshot.Authentication.EXPIRED,
                "401 followed by network failure keeps confirmed expiration");
        check(
                Store.snapshot(c, System.currentTimeMillis()).account.authentication
                        == QuotaSnapshot.Authentication.EXPIRED,
                "persisted auth bridge matches pure Repository after consecutive failures");
        SafetyRegression.code = 200;
        QueryClient.query(c, false);
        check(
                Store.snapshot(c, System.currentTimeMillis()).account.authentication
                        == QuotaSnapshot.Authentication.AUTHENTICATED,
                "subsequent success restores authenticated state");
        Store.p(c).edit().putInt(BackupConfig.COLOR_SOURCE, 1).putInt(BackupConfig.MOTION, 2)
                .putInt(BackupConfig.CUSTOM_COLOR, 0xffaabbcc).apply();
        JSONObject oldAppearance = new JSONObject().put("format", 1).put("config",
                new JSONObject().put("theme_seed", 0xff2678d6));
        BackupRestore.apply(c, oldAppearance);
        check(Store.p(c).getInt(BackupConfig.COLOR_SOURCE, -1) == 0
                && Store.p(c).getInt(BackupConfig.MOTION, -1) == 0
                && !Store.p(c).contains(BackupConfig.CUSTOM_COLOR), "legacy backup restores manual color and system motion");
        JSONObject newAppearance = new JSONObject().put("format", 1).put("config",
                new JSONObject().put(BackupConfig.COLOR_SOURCE, 1).put(BackupConfig.MOTION, 2)
                        .put(BackupConfig.CUSTOM_COLOR, 0xffaabbcc));
        BackupRestore.apply(c, newAppearance);
        check(Store.p(c).getInt(BackupConfig.COLOR_SOURCE, -1) == 1
                && Store.p(c).getInt(BackupConfig.MOTION, -1) == 2
                && Store.p(c).getInt(BackupConfig.CUSTOM_COLOR, 0) == 0xffaabbcc,
                "new backup restores independent color and motion intent");
        setup(c);
        String claim = "{\"sub\":\"fixture-user\",\"exp\":4102444800,\"https://api.openai.com/auth\":{\"chatgpt_account_id\":\"fixture-account\"}}";
        String jwt = "eyJhbGciOiJSUzI1NiJ9." + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                claim.getBytes(java.nio.charset.StandardCharsets.UTF_8)) + ".synthetic-signature";
        Vault.save(c, jwt); SafetyRegression.code = 200; SafetyRegression.body = SafetyRegression.VALID;
        QuotaRepository.Receipt firstAuth = QueryClient.query(c, false);
        check(firstAuth != null, "synthetic authenticated query accepted");
        String identityA = QuotaHistoryStore.currentAccount(c);
        Vault.save(c, jwt);
        String pendingIdentity = QuotaHistoryStore.currentAccount(c);
        check(!identityA.equals(pendingIdentity), "relogin starts with isolated provisional identity");
        SafetyRegression.paths.clear();
        QuotaRepository.Receipt rebound = QueryClient.query(c, false);
        check(rebound != null && identityA.equals(QuotaHistoryStore.currentAccount(c))
                && rebound.snapshot.account.id.get().equals(identityA), "verified reauthentication restores owner and valid receipt");
        check(SafetyRegression.paths.size() == 2, "owner transition drops old response and repeats query once");
        Vault.save(c, jwt); String blockedIdentity = QuotaHistoryStore.currentAccount(c);
        SafetyRegression.code = 401;
        QueryClient.query(c, false);
        check(blockedIdentity.equals(QuotaHistoryStore.currentAccount(c)), "rejected login never reconnects prior owner");
        SafetyRegression.code = 200;
        setup(c);
        Vault.save(c, jwt); SafetyRegression.code=200; SafetyRegression.body=SafetyRegression.VALID;
        java.util.concurrent.atomic.AtomicBoolean allowed=new java.util.concurrent.atomic.AtomicBoolean(true);
        SafetyRegression.entered=new CountDownLatch(1); SafetyRegression.release=new CountDownLatch(1);
        final QuotaRepository.Receipt[] cancelled={null};
        Thread stopped=new Thread(() -> cancelled[0]=QueryClient.queryIf(c,false,allowed::get));
        stopped.start(); check(SafetyRegression.entered.await(5,TimeUnit.SECONDS), "cancellation test entered HTTP");
        allowed.set(false); SafetyRegression.release.countDown(); stopped.join(5000);
        check(!stopped.isAlive() && cancelled[0]==null && !Store.p(c).contains("query_at")
                && !Store.p(c).contains("v1"), "cancelled request cannot commit result or failure");
        boolean hasBinding=false;
        for(String k:Store.p(c).getAll().keySet()) if(k.startsWith("codex_owner_v1_")) hasBinding=true;
        check(!hasBinding, "cancelled request cannot establish verified account binding");
        SafetyRegression.entered=null; SafetyRegression.release=null;
        System.out.println(
                "PASS "
                        + count
                        + " production architecture host assertions; no Android/SystemUI or real account execution");
    }
}
