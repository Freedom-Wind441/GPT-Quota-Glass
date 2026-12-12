package com.shwan.quotaglass;

import android.content.Context;
import android.content.SharedPreferences;

import com.shwan.quotaglass.core.QuotaMath;
import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.data.LegacyQuotaMapper;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

public final class Store {

    public static final String[] SCOPES = {
        "ChatGPT 对话 · 手动", "Work / Codex · 5H限额", "Work / Codex · 本周限额", "Work / Codex · 每月 · 手动"
    };

    public static SharedPreferences p(Context c) {
        return c.getSharedPreferences("quota", 0);
    }

    public static int scope(Context c) {
        return Math.max(0, Math.min(3, p(c).getInt("scope", 1)));
    }

    public static void save(Context c, int scope, double value, String source) {
        saveObservation(c, scope, value, source);
        Surfaces.refresh(c);
    }

    static void saveObservation(Context c, int scope, double value, String source) {
        QuotaMath.requirePercent(value);
        synchronized (Vault.class) {
            p(c).edit()
                    .putFloat("v" + scope, (float) value)
                    .putLong("t" + scope, System.currentTimeMillis())
                    .putString("s" + scope, source)
                    .remove("r" + scope)
                    .remove("d" + scope)
                    .apply();
            QueryState.changed(c);
            if (scope == 1 || scope == 2)
                QuotaHistoryStore.record(
                        c,
                        Collections.singletonList(period(c, scope)),
                        System.currentTimeMillis(),
                        false,
                        false);
        }
    }

    static void clearAccount(SharedPreferences.Editor e) {
        for (int i = 0; i < 4; i++)
            e.remove("v" + i).remove("t" + i).remove("s" + i).remove("r" + i).remove("d" + i);
        e.remove(QuotaHistoryStore.ACCOUNT)
                .remove(MonitorRuntime.STATE)
                .remove("monitor_storage_error")
                .remove("monitor_notification_error")
                .remove(MonitorDiagnostics.KEY)
                .remove("query_auth_state")
                .remove("query_success_at")
                .remove("query_at")
                .remove("query_status")
                .remove("query_error")
                .remove("low_latched_1")
                .remove("low_latched_2")
                .remove("low_cycle_1")
                .remove("low_cycle_2")
                .remove("low_duration_1")
                .remove("low_duration_2")
                .remove("low_latched_id_" + LegacyQuotaMapper.id(1))
                .remove("low_latched_id_" + LegacyQuotaMapper.id(2));
    }

    public static void clearAccount(Context c) {
        synchronized (Vault.class) {
            MiQuotaWidget.invalidate(c);
            SharedPreferences.Editor e = p(c).edit();
            clearAccount(e);
            e.apply();
            QueryState.changed(c);
            QuotaHistoryStore.accountChanged(c);
        }
        Surfaces.refresh(c);
    }

    public static String value(Context c) {
        return value(c, scope(c));
    }

    public static String value(Context c, int s) {
        return QuotaText.value(period(c, s));
    }

    static String time(long t) {
        return new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(t));
    }

    public static String title(Context c) {
        return title(c, scope(c));
    }

    public static String title(Context c, int s) {
        return s == 1 || s == 2 ? "Work / Codex · " + shortTitle(c, s) : SCOPES[s];
    }

    public static String shortTitle(Context c, int s) {
        return QuotaText.title(period(c, s), s);
    }

    public static String reset(Context c) {
        return reset(c, scope(c));
    }

    public static String reset(Context c, int s) {
        return QuotaText.reset(period(c, s), System.currentTimeMillis());
    }

    public static String detail(Context c) {
        return detail(c, scope(c));
    }

    public static String detail(Context c, int s) {
        QuotaSnapshot.Period p = period(c, s);
        return !p.observedAtMillis.isPresent()
                ? "尚未取得额度 · 请连接账号或手动录入"
                : QuotaText.source(p)
                        + " · "
                        + freshness(c, s)
                        + "（"
                        + time(p.observedAtMillis.getAsLong())
                        + "）\n"
                        + reset(c, s);
    }

    public static String freshness(Context c, int scope) {
        return QuotaText.freshness(period(c, scope), System.currentTimeMillis());
    }

    public static int second(Context c) {
        int n = p(c).getInt("scope_second", 2);
        return n < 0 || n > 3 || n == scope(c) ? (scope(c) == 2 ? 1 : 2) : n;
    }

    public static int mode(Context c, String surface) {
        return Math.max(0, Math.min(2, p(c).getInt(surface + "_mode", 0)));
    }

    public static int[] selection(Context c, String surface) {
        int mode = mode(c, surface);
        return mode == 2
                ? new int[] {scope(c), second(c)}
                : new int[] {mode == 1 ? second(c) : scope(c)};
    }

    public static String shortTitle(int s) {
        return new String[] {"对话·手动", "5H限额", "本周限额", "每月·手动"}[s];
    }

    public static String summary(Context c, String surface) {
        StringBuilder b = new StringBuilder();
        for (int s : selection(c, surface)) {
            if (b.length() > 0) b.append("  ·  ");
            b.append(shortTitle(c, s)).append(" ").append(value(c, s));
        }
        return b.toString();
    }

    public static String details(Context c, String surface) {
        StringBuilder b = new StringBuilder();
        for (int s : selection(c, surface)) {
            if (b.length() > 0) b.append("\n\n");
            b.append(title(c, s))
                    .append(" · ")
                    .append(value(c, s))
                    .append("\n")
                    .append(detail(c, s));
        }
        return b.toString();
    }

    public static String status(Context c) {
        return title(c) + "\n" + detail(c);
    }

    // A render/publication owns one immutable snapshot. Nested renderers inherit it.
    private static final ThreadLocal<QuotaSnapshot> FRAME = new ThreadLocal<>();

    static void withSnapshot(QuotaSnapshot snapshot, Runnable body) {
        QuotaSnapshot old = FRAME.get();
        Long previousVersion = FRAME_VERSION.get(), previousGeneration = FRAME_GENERATION.get();
        FRAME.set(snapshot);
        FRAME_VERSION.remove();
        FRAME_GENERATION.remove();
        try {
            body.run();
        } finally {
            if (old == null) FRAME.remove();
            else FRAME.set(old);
            if (previousVersion == null) FRAME_VERSION.remove();
            else FRAME_VERSION.set(previousVersion);
            if (previousGeneration == null) FRAME_GENERATION.remove();
            else FRAME_GENERATION.set(previousGeneration);
        }
    }

    private static final ThreadLocal<Long> FRAME_VERSION = new ThreadLocal<>();

    private static final ThreadLocal<Long> FRAME_GENERATION = new ThreadLocal<>();

    static long frameGeneration(Context c) {
        Long value = FRAME_GENERATION.get();
        return value == null ? QueryState.generation(c) : value;
    }

    static long frameVersion(Context c) {
        Long value = FRAME_VERSION.get();
        return value == null ? QueryState.version(c) : value;
    }

    static <T> T readFrame(Context c, Supplier<T> body) {
        if (FRAME.get() != null) return body.get();
        final QuotaSnapshot snap;
        final long version, generation;
        synchronized (Vault.class) {
            snap = snapshot(c, System.currentTimeMillis());
            version = QueryState.version(c);
            generation = QueryState.generation(c);
        }
        FRAME.set(snap);
        FRAME_VERSION.set(version);
        FRAME_GENERATION.set(generation);
        try {
            return body.get();
        } finally {
            FRAME.remove();
            FRAME_VERSION.remove();
            FRAME_GENERATION.remove();
        }
    }

    static void frame(Context c, Runnable body) {
        readFrame(
                c,
                () -> {
                    body.run();
                    return null;
                });
    }

    static QuotaSnapshot.Period period(Context c, int slot) {
        QuotaSnapshot snap = snapshot(c, System.currentTimeMillis());
        String id = LegacyQuotaMapper.id(slot);
        for (QuotaSnapshot.Period p : snap.periods) if (p.id.equals(id)) return p;
        throw new IllegalStateException("Missing configured period");
    }

    public static QuotaSnapshot snapshot(Context c, long now) {
        QuotaSnapshot active = FRAME.get();
        if (active != null) return active;
        synchronized (Vault.class) {
            Map<String, ?> all = p(c).getAll();
            QuotaSnapshot old =
                    LegacyQuotaMapper.map(all, all.containsKey(PreferenceKeys.SESSION), now);
            if (!all.containsKey(PreferenceKeys.SESSION)) return old;
            String owner = QuotaHistoryStore.currentAccount(c);
            return new QuotaSnapshot(
                    new QuotaSnapshot.Account(
                            old.account.provider, Optional.of(owner), old.account.authentication),
                    old.periods,
                    old.fetchedAtMillis,
                    old.attemptedAtMillis,
                    old.error);
        }
    }

    public static String next(Context c) {
        return p(c).getBoolean("poll", false)
                ? "预计下次 " + time(p(c).getLong("next", System.currentTimeMillis()))
                : "定时查询已暂停";
    }
}
