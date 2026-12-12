package com.shwan.quotaglass;

import android.content.Context;

import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.data.LegacyQuotaMapper;

import java.util.Map;

/**
 * Live-only presentation from one existing, immutable quota snapshot. No cache writes or queries.
 */
final class LiveContent {

    static final String STYLE_KEY = "live_style_mode";

    static final int BAR = 0, RING = 1;

    static final String LIMITS =
            "环形主要用于支持圆环组件的展开态。当前标准通知接入不支持圆环或双独立进度条：环形选择会保存，本机回退为系统长条；双额度展开为两行信息。胶囊只显示排序后的第一项，展开显示全部，不轮播。系统控制图标位置、字号、背景、轨道和深浅色；应用提供进度主题色。";

    final QuotaSnapshot snapshot;

    final int[] scopes;

    final int style, seed;
    final boolean querying, english;

    final long now;

    LiveContent(Context c, boolean querying) {
        Map<String, ?> prefs = Store.p(c).getAll();
        now = System.currentTimeMillis();
        snapshot = Store.snapshot(c, now);
        int primary = Math.max(0, Math.min(3, intPref(prefs, "scope", 1)));
        int secondary = intPref(prefs, "scope_second", 2);
        if (secondary < 0 || secondary > 3 || secondary == primary)
            secondary = primary == 2 ? 1 : 2;
        int mode = Math.max(0, Math.min(2, intPref(prefs, "live_mode", 0)));
        scopes =
                mode == 2
                        ? new int[] {primary, secondary}
                        : new int[] {mode == 1 ? secondary : primary};
        if (scopes.length == 2 && rank(scopes[0]) > rank(scopes[1])) {
            int swap = scopes[0];
            scopes[0] = scopes[1];
            scopes[1] = swap;
        }
        Object saved = prefs.get(STYLE_KEY);
        style = saved instanceof Integer && (Integer) saved == RING ? RING : BAR;
        seed = ThemeColors.seed(c);
        this.querying = querying;
        english = UiStrings.english(c);
    }

    static int intPref(Map<String, ?> prefs, String key, int fallback) {
        Object v = prefs.get(key);
        return v instanceof Integer ? (Integer) v : fallback;
    }

    int rank(int scope) {
        long d = period(scope).durationSeconds.orElse(0);
        return d == 18000
                ? 0
                : d == 604800 ? 1 : scope == 1 && d == 0 ? 0 : scope == 2 && d == 0 ? 1 : scope + 2;
    }

    QuotaSnapshot.Period period(int scope) {
        String id = LegacyQuotaMapper.id(scope);
        for (QuotaSnapshot.Period p : snapshot.periods) if (p.id.equals(id)) return p;
        throw new IllegalStateException("Missing selection");
    }

    boolean known(int scope) {
        return period(scope).state == QuotaSnapshot.State.KNOWN;
    }

    int percent(int scope) {
        return known(scope)
                ? Math.max(
                        0,
                        Math.min(
                                100, (int) Math.round(period(scope).remaining.getAsDouble() * 100)))
                : 0;
    }

    String value(int scope) {
        return known(scope)
                ? ActivityUsageFormat.percent(period(scope).remaining.getAsDouble() * 100) + "%"
                : "—";
    }

    String label(int scope) {
        long d = period(scope).durationSeconds.orElse(0);
        if (d == 18000 || d == 0 && scope == 1) return "5H";
        if (d == 604800 || d == 0 && scope == 2) return english ? "Wk" : "本周";
        if (d > 0)
            return d % 3600 == 0
                    ? d / 3600 + "H"
                    : d % 60 == 0 ? d / 60 + (english ? "m" : "分") : d + (english ? "s" : "秒");
        return scope == 0 ? (english ? "Chat" : "对话") : (english ? "Mo" : "每月");
    }

    String row(int scope) {
        return label(scope) + "  " + value(scope);
    }

    String compact() {
        StringBuilder b = new StringBuilder();
        for (int s : scopes) {
            if (b.length() > 0) b.append(" · ");
            b.append(row(s));
        }
        return b.toString();
    }

    String chip() {
        if (querying) return english ? "Sync" : "查询中";
        if (loginNeeded()) return english ? "Login" : "需登录";
        if (snapshot.error != QuotaSnapshot.Error.NONE)
            return anyKnown() ? (english ? "Old" : "旧数据") : (english ? "No data" : "未取得");
        int s = scopes[0];
        String l = label(s);
        String v =
                known(s)
                        ? ActivityUsageFormat.chip(period(s).remaining.getAsDouble() * 100) + "%"
                        : "—";
        return l.length() + v.length() <= 7 ? l + v : english ? "Quota" : "额度";
    }

    boolean loginNeeded() {
        return snapshot.error == QuotaSnapshot.Error.AUTHENTICATION;
    }

    boolean anyKnown() {
        for (int s : scopes) if (known(s)) return true;
        return false;
    }

    String status() {
        String suffix =
                anyKnown()
                        ? (english ? " · previous data" : " · 上次记录")
                        : (english ? " · no quota data" : " · 暂无额度");
        if (querying) return (english ? "Updating" : "查询中") + suffix;
        if (loginNeeded()) return (english ? "Reconnect" : "需重新连接") + suffix;
        if (snapshot.error != QuotaSnapshot.Error.NONE) {
            switch (snapshot.error) {
                case NETWORK:
                case TIMEOUT:
                    return (english ? "Network unavailable" : "网络不可用") + suffix;
                default:
                    return (english ? "Update failed" : "更新失败") + suffix;
            }
        }
        return english ? "Remaining quota" : "剩余额度";
    }

    String freshness(int scope) {
        QuotaSnapshot.Period p = period(scope);
        if (!p.observedAtMillis.isPresent()) return english ? "No data" : "尚无数据";
        long age = Math.max(0, now - p.observedAtMillis.getAsLong());
        String stamp =
                age < 60000
                        ? (english ? "Updated just now" : "刚更新")
                        : age < 3600000
                                ? age / 60000 + (english ? "m ago" : "分钟前")
                                : age / 3600000 + (english ? "h ago" : "小时前");
        boolean old =
                querying
                        || snapshot.error != QuotaSnapshot.Error.NONE
                        || p.freshness != QuotaSnapshot.Freshness.FRESH;
        return old
                ? (english ? "Previous record · " : "上次记录 · ")
                        + Store.time(p.observedAtMillis.getAsLong())
                : stamp;
    }

    String reset(int scope) {
        QuotaSnapshot.Period p = period(scope);
        if (!p.resetAtMillis.isPresent()) return english ? "Reset · —" : "重置 · —";
        long at = p.resetAtMillis.getAsLong();
        if (at <= now) return english ? "Reset due · awaiting query" : "已到重置时间 · 待查询确认";
        return (english ? "Resets " : "重置 ") + Store.time(at);
    }

    String detail(int scope) {
        return reset(scope) + " · " + freshness(scope);
    }

    String expanded() {
        StringBuilder b = new StringBuilder(status());
        for (int s : scopes) b.append("\n\n").append(row(s)).append("\n").append(detail(s));
        return b.toString();
    }
}
