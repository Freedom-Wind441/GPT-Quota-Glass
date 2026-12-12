package com.shwan.quotaglass;

import android.app.NotificationChannel;
import android.appwidget.AppWidgetManager;
import android.os.Build;
import android.os.Handler;
import java.util.Map;
import com.shwan.quotaglass.repository.QuotaRepository;
import com.shwan.quotaglass.core.QuotaSnapshot;

/** Production publishers with controllable framework failures, not Android/OEM evidence. */
public final class PlatformCompatibilityRegression {
    private static int checks;

    private static void check(boolean value, String why) {
        checks++;
        if (!value) throw new AssertionError(why);
    }

    public static void main(String[] args) throws Exception {
        java.security.Security.addProvider(new HostSafety.Provider());
        MainActivity c = new MainActivity();
        Build.VERSION.SDK_INT = 36;
        check(Surfaces.permission(c), "app allowed");
        c.permission = -1;
        check(!Surfaces.permission(c), "runtime denied");
        Build.VERSION.SDK_INT = 31;
        check(Surfaces.permission(c), "pre-runtime permission path");
        c.manager.enabled = false;
        check(!Surfaces.permission(c), "pre33 total switch denied");
        Build.VERSION.SDK_INT = 36;
        c.permission = 0;
        c.manager.enabled = true;
        check(Surfaces.canPost(c, "not-created"), "absent channel may be created");
        NotificationChannel low = new NotificationChannel("low_quota", "low", 0);
        c.manager.channels.put("low_quota", low);
        check(!Surfaces.canPost(c, "low_quota"), "blocked channel distinct from app permission");
        c.manager.failAccess = true;
        check(!Surfaces.permission(c) && !Surfaces.canPost(c, "quota"), "unavailable capability fails closed");
        c.manager.failAccess = false;
        c.manager.failPromotion = true;
        check(Surfaces.liveStatus(c).contains("无法读取"), "diagnostic service failure reports unknown without crashing");
        c.manager.failPromotion = false;

        Store.p(c).edit().putString("session", "fixture-session").apply();
        Store.p(c).edit().putBoolean("low_enabled", true).putInt("low_threshold", 70)
                .putBoolean("notify", true).putBoolean("flash", true).apply();
        QuotaRepository.Receipt r = ArchitectureRegression.receipt(c);
        UiQueryTask.attach(c);
        LowAlerts.evaluate(c);
        check(!Store.p(c).getBoolean("low_latched_id_openai:codex:primary", false),
                "blocked channel does not consume reminder latch");
        low.importance = 3;
        LowAlerts.evaluate(c);
        check(Store.p(c).getBoolean("low_latched_id_openai:codex:primary", false)
                && c.manager.active.containsKey(91), "reenabled channel permits alert and latch");
        low.importance = 0;
        Store.save(c, 1, 90, "账户接口");
        LowAlerts.evaluate(c);
        check(!Store.p(c).getBoolean("low_latched_id_openai:codex:primary", false),
                "recovery above threshold unlocks even when channel is blocked");
        Store.save(c, 1, 65, "账户接口");
        LowAlerts.evaluate(c);
        check(!Store.p(c).getBoolean("low_latched_id_openai:codex:primary", false),
                "later low observation does not latch while channel blocked");
        low.importance = 3;
        LowAlerts.evaluate(c);
        check(Store.p(c).getBoolean("low_latched_id_openai:codex:primary", false),
                "reenabled channel can alert after blocked recovery cycle");
        r = ArchitectureRegression.receipt(c);
        Map<String, ?> before = Store.p(c).getAll();
        check(Store.p(c).getBoolean("flash", false) && Store.p(c).getBoolean("notify", false),
                "permission gating preserves requested features");

        c.manager.failNotify = Surfaces.RESULT;
        QueryClient.publish(c, r, true);
        Handler.drain();
        check(c.manager.active.containsKey(Surfaces.LIVE), "result publish failure does not block live");
        check(c.rendered != null && c.rendered.error == r.snapshot.error && c.rendered.periods.get(0).remaining.equals(r.snapshot.periods.get(0).remaining), "UI receives a coherent fresh frame after committed result");
        check(Store.snapshot(c, 1).error == QuotaSnapshot.Error.NONE, "publish failure keeps query success");
        check(before.get("query_success_at").equals(Store.p(c).getAll().get("query_success_at")),
                "publish failure does not fake a new success time");

        c.manager.failNotify = Surfaces.LIVE;
        int widgetPosts = AppWidgetManager.instance.posts;
        QueryClient.publish(c, r, true);
        check(AppWidgetManager.instance.posts > widgetPosts
                && c.manager.active.containsKey(Surfaces.RESULT), "live failure keeps widget and result");
        c.manager.failNotify = -1;
        AppWidgetManager.instance.failLookup = true;
        int posts = c.manager.posts;
        QueryClient.publish(c, r, true);
        check(c.manager.posts > posts, "widget host lookup failure keeps notifications");
        AppWidgetManager.instance.failLookup = false;

        c.manager.channels.put("query_results", new NotificationChannel("query_results", "result", 0));
        c.manager.active.remove(Surfaces.RESULT);
        Surfaces.queryResult(c, QuotaSnapshot.Error.NONE);
        check(!c.manager.active.containsKey(Surfaces.RESULT)
                && c.manager.active.containsKey(Surfaces.LIVE), "result channel blocked independently of live");
        c.manager.failCreate = true;
        QueryClient.publish(c, r, true);
        Handler.drain();
        check(c.rendered != null && c.rendered.error == r.snapshot.error && c.rendered.periods.get(0).remaining.equals(r.snapshot.periods.get(0).remaining), "channel creation failure still delivers UI");
        c.manager.failCreate = false;
        check(!Surfaces.attempt("failure", () -> { throw new IllegalStateException(); }),
                "recoverable publication returns failure");
        boolean fatal = false;
        try { Surfaces.attempt("fatal", () -> { throw new AssertionError(); }); }
        catch (AssertionError expected) { fatal = true; }
        check(fatal, "fatal error is not silently swallowed");
        MainActivity next = new MainActivity();
        ArchitectureRegression.setup(next);
        Store.p(next).edit()
                .putBoolean("notify", true).apply();
        next.manager.failCancel = Surfaces.RESULT;
        Surfaces.refresh(next);
        Surfaces.queryResult(next, QuotaSnapshot.Error.NONE);
        Object newResult = next.manager.active.get(Surfaces.RESULT);
        check(newResult != null, "new generation replaces uncleared old notification");
        Surfaces.refresh(next);
        check(next.manager.active.get(Surfaces.RESULT) == newResult,
                "old cancellation retry never deletes replacement from current generation");
        MainActivity held = new MainActivity();
        Store.p(held).edit().putBoolean("flash", true).apply();
        LiveCapsule.show(held);
        Object oldLive = held.manager.active.get(Surfaces.LIVE);
        Store.p(held).edit().putString("session", "synthetic-held-generation").apply();
        held.manager.failCancel = Surfaces.LIVE;
        LiveCapsule.querying(held);
        check(held.manager.active.get(Surfaces.LIVE) == oldLive,
                "uncleared previous generation live instance is never updated as current");
        held.manager.failCancel = -1;
        Surfaces.refresh(held);
        check(!held.manager.active.containsKey(Surfaces.LIVE), "cleanup retry removes previous live after service recovery");
        java.lang.reflect.Field generation = Surfaces.class.getDeclaredField("publishedGeneration");
        generation.setAccessible(true);
        generation.setLong(null, -1);
        MainActivity cold = new MainActivity();
        Store.p(cold).edit().putBoolean("flash", true).apply();
        Surfaces.result(cold, "系统未接受后台查询任务");
        check(cold.manager.active.containsKey(Surfaces.RESULT)
                && cold.manager.active.containsKey(Surfaces.LIVE),
                "cold direct scheduler result is not deleted by later live preparation");
        Object coldResult = cold.manager.active.get(Surfaces.RESULT);
        Surfaces.refresh(cold);
        check(cold.manager.active.get(Surfaces.RESULT) == coldResult,
                "cold direct result remains after subsequent ordinary refresh");
        System.out.println("PlatformCompatibilityRegression " + checks + " assertions passed");
    }
}
