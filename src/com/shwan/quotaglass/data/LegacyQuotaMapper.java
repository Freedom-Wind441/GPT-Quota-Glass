package com.shwan.quotaglass.data;

import com.shwan.quotaglass.core.QuotaMath;
import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.core.QuotaSnapshot.Account;
import com.shwan.quotaglass.core.QuotaSnapshot.Authentication;
import com.shwan.quotaglass.core.QuotaSnapshot.Error;
import com.shwan.quotaglass.core.QuotaSnapshot.Freshness;
import com.shwan.quotaglass.core.QuotaSnapshot.Period;
import com.shwan.quotaglass.core.QuotaSnapshot.Source;
import com.shwan.quotaglass.core.QuotaSnapshot.State;
import com.shwan.quotaglass.core.RefreshPolicy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;

/**
 * Read-only adapter for quota preferences v/r/d/t/s. No schema writes, tokens or UI strings in
 * output.
 */
public final class LegacyQuotaMapper {

    private static final String[] IDS = {
        "openai:chat:manual",
        "openai:codex:primary",
        "openai:codex:secondary",
        "openai:monthly:manual"
    };

    public static String errorKey(QuotaSnapshot.Error e) {
        switch (e) {
            case NONE:
                return "";
            case NETWORK:
                return "network";
            case TIMEOUT:
                return "timeout";
            case AUTHENTICATION:
                return "expired";
            case ACCESS_BLOCKED:
                return "blocked";
            case RATE_LIMITED:
                return "limited";
            case SERVER:
                return "server";
            case PAYLOAD:
                return "payload";
            case UNSUPPORTED:
                return "unsupported";
            default:
                return "unknown";
        }
    }

    private LegacyQuotaMapper() {}

    public static String id(int slot) {
        return IDS[slot];
    }

    public static int slot(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i;
        return -1;
    }

    public static QuotaSnapshot map(Map<String, ?> values, boolean connected, long now) {
        Objects.requireNonNull(values);
        if (now < 0) throw new IllegalArgumentException("Negative clock");
        Error error = error(values.get("query_error"));
        long attempted = number(values.get("query_at"), 0);
        int interval = (int) number(values.get("interval"), 15);
        List<Period> periods = new ArrayList<>();
        long fetched = 0;
        for (int i = 0; i < IDS.length; i++) {
            Object raw = values.get("v" + i);
            State state = raw == null ? State.UNKNOWN : State.INVALID;
            OptionalDouble remaining = OptionalDouble.empty();
            if (raw instanceof Number) {
                try {
                    remaining = OptionalDouble.of(QuotaMath.ratio(((Number) raw).doubleValue()));
                    state = State.KNOWN;
                } catch (IllegalArgumentException ignored) {
                    /* corrupt cache remains distinguishable from zero */
                }
            }
            long observed = number(values.get("t" + i), 0);
            Source source = source(values.get("s" + i));
            Freshness freshness =
                    observed <= 0
                            ? Freshness.NO_DATA
                            : attempted > observed && error != Error.NONE
                                    ? Freshness.LAST_KNOWN_AFTER_FAILURE
                                    : RefreshPolicy.stale(observed, now, interval)
                                            ? Freshness.STALE
                                            : Freshness.FRESH;
            periods.add(
                    new Period(
                            IDS[i],
                            positive(number(values.get("d" + i), 0)),
                            remaining,
                            positive(number(values.get("r" + i), 0)),
                            positive(observed),
                            state,
                            source,
                            freshness));
            if (source == Source.ACCOUNT_API && state == State.KNOWN)
                fetched = Math.max(fetched, observed);
        }
        fetched = Math.max(fetched, number(values.get("query_success_at"), 0));
        Authentication authentication = authentication(values, connected, error);
        return new QuotaSnapshot(
                new Account("openai", Optional.empty(), authentication),
                periods,
                positive(fetched),
                positive(attempted),
                error);
    }

    private static Authentication authentication(
            Map<String, ?> values, boolean connected, Error error) {
        if (!connected) return Authentication.UNSIGNED_IN;
        if ("expired".equals(values.get("query_error"))) return Authentication.EXPIRED;
        if (error == Error.AUTHENTICATION || error == Error.UNKNOWN) return Authentication.UNKNOWN;
        Object saved = values.get("query_auth_state");
        if (saved instanceof String)
            try {
                Authentication a = Authentication.valueOf((String) saved);
                return a == Authentication.UNSIGNED_IN ? Authentication.UNKNOWN : a;
            } catch (IllegalArgumentException invalid) {
                return Authentication.UNKNOWN;
            }
        return number(values.get("query_success_at"), 0) > 0
                ? Authentication.AUTHENTICATED
                : Authentication.CONNECTED_UNVERIFIED;
    }

    private static OptionalLong positive(long value) {
        return value > 0 ? OptionalLong.of(value) : OptionalLong.empty();
    }

    private static long number(Object value, long fallback) {
        if (!(value instanceof Number)) return fallback;
        Number n = (Number) value;
        return Double.isFinite(n.doubleValue()) && n.doubleValue() == n.longValue()
                ? n.longValue()
                : fallback;
    }

    private static Source source(Object value) {
        return "账户接口".equals(value)
                ? Source.ACCOUNT_API
                : "手动记录".equals(value)
                        ? Source.MANUAL
                        : "额度页读取".equals(value) ? Source.VISIBLE_PAGE : Source.UNKNOWN;
    }

    private static Error error(Object value) {
        if (value == null || "".equals(value)) return Error.NONE;
        if ("network".equals(value)) return Error.NETWORK;
        if ("timeout".equals(value)) return Error.TIMEOUT;
        if ("auth".equals(value) || "missing".equals(value) || "expired".equals(value))
            return Error.AUTHENTICATION;
        if ("blocked".equals(value)) return Error.ACCESS_BLOCKED;
        if ("limited".equals(value)) return Error.RATE_LIMITED;
        if ("server".equals(value)) return Error.SERVER;
        if ("unsupported".equals(value)) return Error.UNSUPPORTED;
        if ("payload".equals(value)) return Error.PAYLOAD;
        return Error.UNKNOWN;
    }
}
