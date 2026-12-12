package com.shwan.quotaglass;

import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.core.RefreshPolicy;

/** Presentation mapping only. Compatibility labels stay at the Android facade boundary. */
final class QuotaText {

    static String authentication(QuotaSnapshot.Authentication a) {
        switch (a) {
            case AUTHENTICATED:
                return "已连接，最近查询成功。";
            case EXPIRED:
                return "登录已过期，请重新连接。";
            case UNKNOWN:
                return "连接状态无法确认，请重新连接。";
            case UNSIGNED_IN:
                return "尚未连接 ChatGPT。";
            default:
                return "已保存连接凭据，有效性需通过查询确认。";
        }
    }

    static String connectionStatus(QuotaSnapshot.Authentication state) {
        switch (state) {
            case AUTHENTICATED:
                return "已连接";
            case CONNECTED_UNVERIFIED:
                return "待刷新";
            case EXPIRED:
                return "已过期";
            case UNKNOWN:
                return "—";
            default:
                return "未连接";
        }
    }

    static boolean known(QuotaSnapshot.Period p) {
        return p.state == QuotaSnapshot.State.KNOWN;
    }

    static double percent(QuotaSnapshot.Period p) {
        return p.remaining.orElse(0) * 100;
    }

    static String value(QuotaSnapshot.Period p) {
        return known(p) ? ActivityUsageFormat.percent(percent(p)) + "%" : "—";
    }

    static String title(QuotaSnapshot.Period p, int slot) {
        long seconds = p.durationSeconds.orElse(0);
        if (seconds <= 0) return Store.shortTitle(slot);
        if (seconds == 18000) return "5H限额";
        if (seconds == 604800) return "本周限额";
        return (seconds % 3600 == 0
                        ? seconds / 3600 + "H"
                        : seconds % 60 == 0 ? seconds / 60 + "分钟" : seconds + "秒")
                + "限额";
    }

    static String source(QuotaSnapshot.Period p) {
        switch (p.source) {
            case ACCOUNT_API:
                return "账户接口";
            case MANUAL:
                return "手动记录";
            case VISIBLE_PAGE:
                return "额度页读取";
            default:
                return "—";
        }
    }

    static String freshness(QuotaSnapshot.Period p, long now) {
        if (!p.observedAtMillis.isPresent()) return "尚未取得数据";
        long age = RefreshPolicy.ageMillis(p.observedAtMillis.getAsLong(), now);
        String elapsed =
                age < 60000 ? "刚更新" : age < 3600000 ? age / 60000 + " 分钟前" : age / 3600000 + " 小时前";
        return (p.freshness == QuotaSnapshot.Freshness.LAST_KNOWN_AFTER_FAILURE
                        ? "查询失败 · 上次记录 · "
                        : p.freshness == QuotaSnapshot.Freshness.STALE ? "数据较旧 · " : "")
                + elapsed;
    }

    static String reset(QuotaSnapshot.Period p, long now) {
        if (!p.resetAtMillis.isPresent()) return "重置 · —";
        long t = p.resetAtMillis.getAsLong();
        if (t <= now) return "重置时间已到";
        long minutes = Math.max(1, (t - now + 59999) / 60000);
        String remaining =
                minutes >= 1440
                        ? minutes / 1440 + "天 " + minutes % 1440 / 60 + "小时"
                        : minutes >= 60
                                ? minutes / 60 + "小时 " + minutes % 60 + "分钟"
                                : minutes + "分钟";
        return Store.time(t) + " 重置 · 约" + remaining + "后";
    }
}
