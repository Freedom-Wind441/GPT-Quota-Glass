package com.shwan.quotaglass.core;

/** Transient account-scoped display state; failures never replace the last observation. */
public final class ClaudeHomeState {

    public enum Error {
        NONE,
        NEED_LOGIN,
        EXPIRED,
        BLOCKED,
        RATE_LIMIT,
        NETWORK,
        PAYLOAD,
        SERVER,
        UNKNOWN
    }

    public final ClaudeReading reading;

    public final Error error;

    private ClaudeHomeState(ClaudeReading reading, Error error) {
        this.reading = reading;
        this.error = error;
    }

    public static ClaudeHomeState empty() {
        return new ClaudeHomeState(null, Error.NONE);
    }

    public ClaudeHomeState success(ClaudeReading value) {
        if (value == null) throw new IllegalArgumentException("reading required");
        return new ClaudeHomeState(value, Error.NONE);
    }

    public ClaudeHomeState failure(Error value) {
        if (value == null || value == Error.NONE)
            throw new IllegalArgumentException("error required");
        return new ClaudeHomeState(reading, value);
    }

    public ClaudeHomeState clear() {
        return empty();
    }

    public ClaudeHomeState apply(boolean clear, ClaudeReading next, Error failure) {
        ClaudeHomeState state = clear ? empty() : this;
        if (!clear && next != null) state = state.success(next);
        if (failure != null && failure != Error.NONE) state = state.failure(failure);
        return state;
    }

    public static Error fromHttp(int status) {
        return status == 401
                ? Error.EXPIRED
                : status == 403 ? Error.BLOCKED : status == 429 ? Error.RATE_LIMIT : Error.SERVER;
    }

    public static Error fromWire(String value) {
        try {
            Error e = Error.valueOf(value);
            return e == Error.NONE ? Error.UNKNOWN : e;
        } catch (Exception ignored) {
            return Error.UNKNOWN;
        }
    }
}
