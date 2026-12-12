package com.shwan.quotaglass;

import com.shwan.quotaglass.core.GeminiQuota;
import com.shwan.quotaglass.core.GeminiReading;
import com.shwan.quotaglass.core.QuotaSnapshot;

public final class GeminiQuotaTest {
    private static int checks;

    private static GeminiReading row(String name, String tier, long at, Double five, long reset) {
        return new GeminiReading(name + "@example.test", tier, five, null, reset, 0, at);
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        checks++;
    }

    public static void main(String[] args) {
        GeminiQuota five = GeminiQuota.FIVE;
        GeminiReading first = row("alpha", "Pro", 10, 0d, 100);
        GeminiReading second = row("alpha", "Pro", 20, 12.5d, 100);
        check(five.remaining(first).getAsDouble() == 1, "zero used is all remaining");
        check(
                five.display(row("alpha", "Pro", 10, 100d, 100), 99).remaining.getAsDouble() == 0,
                "all used is real zero remaining");
        check(
                GeminiQuota.WEEK.display(first, 50).state == QuotaSnapshot.State.UNKNOWN,
                "partial reading does not invent weekly scope");
        check(five.display(first, 99).remaining.isPresent(), "current period before reset");
        check(!five.display(first, 100).remaining.isPresent(), "expired data unknown");
        check(five.consumed(first, second).getAsDouble() == 12.5, "direct consumption in pp");
        check(
                five.consumed(first, row("alpha", "Pro", 20, 0d, 100)).orElse(-1) == 0,
                "unchanged readings establish zero consumption");
        check(!five.consumed(second, first).isPresent(), "out-of-order observations skipped");
        check(
                !five.consumed(second, row("alpha", "Pro", 30, 10d, 100)).isPresent(),
                "in-period decrease is not measurable");
        check(
                !five.consumed(first, row("beta", "Pro", 20, 13d, 100)).isPresent(),
                "different account never compared");
        check(
                !five.consumed(first, row("alpha", "Ultra", 20, 13d, 100)).isPresent(),
                "different product tier never compared");
        check(
                !five.consumed(first, row("alpha", "Pro", 20, 13d, 0)).isPresent(),
                "text-only or absent reset cannot establish cycle identity");
        check(
                !five.consumed(first, row("alpha", "Pro", 20, 13d, 200)).isPresent(),
                "changed reset never counted as consumption");
        check(
                !five.consumed(first, row("alpha", "Pro", 100, 13d, 100)).isPresent(),
                "elapsed cycle is not a valid interval");
        GeminiReading exhausted = row("alpha", "Pro", 30, 100d, 100);
        check(
                five.recovered(exhausted, row("alpha", "Pro", 100, 13d, 200)),
                "new same-account period confirms restoration");
        check(
                !five.recovered(exhausted, row("alpha", "Pro", 100, 0d, 0)),
                "new known window required for restoration");
        check(
                !five.recovered(exhausted, row("beta", "Pro", 100, 0d, 200)),
                "different account does not restore prior cycle");
        check(
                !five.recovered(exhausted, row("alpha", "Pro", 99, 0d, 200)),
                "early change does not mean scheduled reset");
        check(
                !GeminiQuota.WEEK.consumed(first, second).isPresent(),
                "unknown scope cannot produce delta");
        System.out.println("PASS Gemini quota contract: " + checks + " checks");
    }
}
