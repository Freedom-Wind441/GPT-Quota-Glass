package com.shwan.quotaglass.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Ephemeral, salted equality check. Never persisted and never exposes the web cookie. */
public final class ClaudeSessionFence {

    public static String fingerprint(byte[] salt, String cookie) {
        if (salt == null || salt.length != 32 || cookie == null || cookie.isEmpty())
            throw new IllegalArgumentException("missing session");
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            d.update(salt);
            byte[] hash = d.digest(cookie.getBytes(StandardCharsets.UTF_8));
            char[] digits = "0123456789abcdef".toCharArray(), out = new char[hash.length * 2];
            for (int i = 0; i < hash.length; i++) {
                out[2 * i] = digits[(hash[i] & 255) >>> 4];
                out[2 * i + 1] = digits[hash[i] & 15];
            }
            return new String(out);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public static boolean accepts(long result, long current) {
        return result > 0 && result == current;
    }

    private ClaudeSessionFence() {}
}
