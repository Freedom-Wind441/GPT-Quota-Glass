package com.shwan.quotaglass;

import android.content.*;
import android.app.*;
import android.os.*;

public class LiveRegression {
    static int checks;

    static void check(boolean v, String s) {
        checks++;
        if (!v)
            throw new AssertionError(s);
    }

    static Context fixture() {
        Context c = new Context();
        long now = System.currentTimeMillis();
        Store.p(c)
                .edit()
                .putInt("scope", 1)
                .putInt("scope_second", 2)
                .putBoolean("flash", true)
                .putFloat("v1", 65)
                .putFloat("v2", 87)
                .putLong("t1", now)
                .putLong("t2", now)
                .putLong("r1", now + 7200000)
                .putLong("r2", now + 604800000)
                .apply();
        return c;
    }

    public static void main(String[] args) {
        Context empty = new Context();
        Store.p(empty).edit().putString("query_error", "network").apply();
        check(
                new LiveContent(empty, false).chip().equals("未取得")
                        && !new LiveContent(empty, false).status().contains("上次记录"),
                "first failure never claims cached data");
        Context c = fixture();
        check(new LiveContent(c, false).style == 0, "first-use default bar");
        for (int lang : new int[] {0, 1})
            for (int v : new int[] {0, 9, 65, 100})
                for (int seed : new int[] {0xff000000, 0xff007aff, 0xffffffff})
                    for (int mode : new int[] {0, 1, 2})
                        for (int style : new int[] {0, 1}) {
                            Store.p(c)
                                    .edit()
                                    .putInt("language", lang)
                                    .putFloat("v1", v)
                                    .putFloat("v2", 100 - v)
                                    .putInt("theme_seed", seed)
                                    .putInt("live_mode", mode)
                                    .putInt(LiveContent.STYLE_KEY, style)
                                    .apply();
                            LiveContent content = new LiveContent(c, false);
                            Notification n = LiveCapsule.build(c, 108000, false);
                            check(content.style == style, "preference retained");
                            check(n.color == seed, "raw theme brightness retained");
                            check(n.chip.length() <= 7, "compact budget");
                            check(n.ongoing && n.once && !n.showWhen, "system characteristics");
                            check(n.large == null, "one left icon, no duplicate large tile");
                            check(
                                    content.expanded().contains(content.row(content.scopes[0])),
                                    "period/value correspondence");
                            if (mode == 2) {
                                check(
                                        content.scopes[0] == 1 && content.scopes[1] == 2,
                                        "dual fixed order");
                                check(
                                        n.style instanceof Notification.BigTextStyle,
                                        "two text rows, not a misleading single bar");
                                check(
                                        ((Notification.BigTextStyle) n.style)
                                                .text.contains(content.row(2)),
                                        "second quota preserved");
                            } else {
                                int scope = mode == 0 ? 1 : 2;
                                Notification.ProgressStyle p = (Notification.ProgressStyle) n.style;
                                check(
                                        p.progress == content.percent(scope)
                                                && n.progress == p.progress,
                                        "progress equals rounded remaining");
                                check(p.styled, "remaining portion styled");
                                check(
                                        p.segments.size() == 1
                                                && p.segments.get(0).length == 100
                                                && p.segments.get(0).color == seed,
                                        "theme segment 100 units");
                                if (style == 1)
                                    check(
                                            n.sub == null,
                                            "native fallback retains concise notification text");
                            }
                        }
        c = fixture();
        Store.p(c)
                .edit()
                .putInt("scope", 2)
                .putInt("scope_second", 1)
                .putInt("live_mode", 2)
                .apply();
        check(
                new LiveContent(c, false).scopes[0] == 1,
                "inverted configuration sorted for live only");
        check(
                Store.scope(c) == 2 && Store.selection(c, "widget")[0] == 2,
                "other surfaces unchanged");
        Store.p(c).edit().putLong("d1", 604800).putLong("d2", 18000).apply();
        check(
                new LiveContent(c, false).scopes[0] == 2,
                "actual returned periods override primary-slot assumptions");
        Store.p(c).edit().putLong("d1", 21600).apply();
        check(
                new LiveContent(c, false).label(1).equals("6H"),
                "nonstandard period never relabeled 5H");
        c = fixture();
        for (String error :
                new String[] {"network", "timeout", "auth", "blocked", "limited", "payload"}) {
            long t = Store.p(c).getLong("t1", 0);
            Store.p(c).edit().putString("query_error", error).putLong("query_at", t + 1).apply();
            LiveContent data = new LiveContent(c, false);
            Notification n = LiveCapsule.build(c, 108000, false);
            check(data.percent(1) == 65, "failure retains quota");
            check(!data.freshness(1).contains("刚更新"), "old not newly updated");
            check(!data.freshness(1).contains("just now"), "old timestamp retained");
            check(
                    n.intent.intent.target
                            == (error.equals("auth") ? LoginActivity.class : MainActivity.class),
                    "auth click routing");
        }
        Store.p(c).edit().remove("query_error").putLong("r1", 1).apply();
        check(
                new LiveContent(c, false).percent(1) == 65
                        && new LiveContent(c, false).reset(1).contains("待查询确认"),
                "reset does not refill");
        Store.p(c).edit().remove("v1").remove("t1").apply();
        Notification unknown = LiveCapsule.build(c, 108000, false);
        check(
                unknown.title.contains("—") && unknown.style instanceof Notification.BigTextStyle,
                "unknown is not zero or fabricated progress");
        Store.p(c).edit().putFloat("v1", Float.NaN).apply();
        check(!new LiveContent(c, false).known(1), "corrupt cache rejected");
        c = fixture();
        SystemClock.now = 100000;
        LiveCapsule.show(c);
        Notification initial = c.manager.active.get(83);
        long until = initial.extras.getLong(LiveCapsule.UNTIL, 0);
        check(until == 108000, "short window 8 seconds");
        SystemClock.now = 102000;
        Store.p(c).edit().putInt(LiveContent.STYLE_KEY, 1).putInt("theme_seed", 0xff123456).apply();
        LiveCapsule.refresh(c);
        check(
                c.manager.active.size() == 1 && c.manager.active.get(83).timeout == 6000,
                "style update same id/deadline");
        check(c.manager.active.get(83).color == 0xff123456, "active theme refresh");
        check(new LiveContent(c, false).style == 1, "new model/restart keeps choice");
        LiveCapsule.querying(c);
        check(c.manager.active.get(83).chip.equals("查询中"), "query feedback");
        check(c.manager.active.get(83).progress == 65, "query preserves data");
        LiveCapsule.completed(c);
        check(
                !c.manager.active.get(83).extras.getBoolean(LiveCapsule.QUERYING, true),
                "completion clears transient status");
        int unchangedPosts = c.manager.posts;
        for (int i = 0; i < 30; i++) LiveCapsule.refresh(c);
        check(c.manager.posts == unchangedPosts, "identical content not redundantly republished");
        check(
                c.manager.active.size() == 1 && c.manager.active.get(83).timeout == 6000,
                "no duplicates or lifetime extension");
        c.manager.cancel(83);
        int posts = c.manager.posts;
        LiveCapsule.refresh(c);
        check(c.manager.posts == posts, "dismissed instance not resurrected");
        LiveCapsule.show(c);
        Store.p(c).edit().putBoolean("flash", false).apply();
        LiveCapsule.refresh(c);
        check(c.manager.active.isEmpty(), "disable removes active");
        Store.p(c).edit().putBoolean("flash", true).apply();
        LiveCapsule.show(c);
        SystemClock.now = 111000;
        LiveCapsule.refresh(c);
        check(c.manager.active.isEmpty(), "expired instance not revived");
        LiveCapsule.show(c, "系统未接受后台查询任务");
        check(
                c.manager.active.get(83).chip.equals("未更新")
                        && c.manager.active.get(83).text.contains("系统未接受"),
                "scheduling failure is not presented as success");
        c.manager.cancel(83);
        Build.VERSION.SDK_INT = 35;
        LiveCapsule.show(c);
        check(c.manager.active.isEmpty(), "API guard");
        System.out.println(
                "PASS live production model/publisher host-spy checks: "
                        + checks
                        + " (not Android/SystemUI rendering)");
    }
}
