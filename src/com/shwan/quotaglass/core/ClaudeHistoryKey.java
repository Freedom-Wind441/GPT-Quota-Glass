package com.shwan.quotaglass.core;

import java.util.Locale;

/** Scoped to one local web session and organization; not a stable person identity. */
public final class ClaudeHistoryKey {

    public static String of(byte[] salt, String cookie, String org) {
        if (org == null
                || !org.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))
            throw new IllegalArgumentException("invalid organization");
        return ClaudeSessionFence.fingerprint(
                salt, cookie + "\u0000" + org.toLowerCase(Locale.ROOT));
    }

    private ClaudeHistoryKey() {}
}
