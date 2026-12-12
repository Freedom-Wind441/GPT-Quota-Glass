package com.shwan.quotaglass.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** One successful, account-bound observation of Gemini Apps usage. */
public final class GeminiReading {

    public final String account, tier;
    public final Double fiveUsed, weekUsed;
    public final long fiveReset, weekReset, observedAt;
    public final String fiveResetLabel, weekResetLabel;

    public GeminiReading(
            String account,
            String tier,
            Double fiveUsed,
            Double weekUsed,
            long fiveReset,
            long weekReset,
            long observedAt) {
        this(account, tier, fiveUsed, weekUsed, fiveReset, weekReset, observedAt, "", "");
    }

    public GeminiReading(
            String account,
            String tier,
            Double fiveUsed,
            Double weekUsed,
            long fiveReset,
            long weekReset,
            long observedAt,
            String fiveResetLabel,
            String weekResetLabel) {
        this.account = account;
        this.tier = tier;
        this.fiveUsed = fiveUsed;
        this.weekUsed = weekUsed;
        this.fiveReset = fiveReset;
        this.weekReset = weekReset;
        this.observedAt = observedAt;
        this.fiveResetLabel = fiveResetLabel;
        this.weekResetLabel = weekResetLabel;
    }

    public String accountKey() {
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(("gemini-apps\n" + account).getBytes(StandardCharsets.UTF_8));
            StringBuilder key = new StringBuilder();
            for (byte b : digest) key.append(String.format(Locale.ROOT, "%02x", b & 255));
            return key.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
