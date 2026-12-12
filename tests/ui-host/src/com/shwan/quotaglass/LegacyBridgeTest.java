package com.shwan.quotaglass;

import android.content.Context;
import com.shwan.quotaglass.core.QuotaSnapshot;

public class LegacyBridgeTest {
    public static void main(String[] args) {
        Context c = new Context();
        long now = System.currentTimeMillis();
        Store.save(c, 1, 74, "手动记录");
        Store.p(c)
                .edit()
                .putFloat("v2", 31)
                .putLong("t2", now)
                .putLong("r2", 2000000000000L)
                .putLong("d2", 604800)
                .putString("s2", "账户接口")
                .putString("session", "fake-encrypted-session")
                .apply();
        QuotaSnapshot s = Store.snapshot(c, now);
        if (Math.abs(s.periods.get(1).remaining.getAsDouble() - .74) > 1e-7
                || Math.abs(s.periods.get(2).remaining.getAsDouble() - .31) > 1e-7
                || !s.account.id.isPresent() || !s.account.id.get().equals(QuotaHistoryStore.currentAccount(c))
                || s.account.authentication != QuotaSnapshot.Authentication.CONNECTED_UNVERIFIED)
            throw new AssertionError();
        if (s.periods.get(2).resetAtMillis.getAsLong() != 2000000000000L)
            throw new AssertionError();
        Store.p(c)
                .edit()
                .putString("query_error", "network")
                .putLong("query_at", now + 1000)
                .apply();
        if (Store.snapshot(c, now + 1000).periods.get(2).freshness
                != QuotaSnapshot.Freshness.LAST_KNOWN_AFTER_FAILURE) throw new AssertionError();
        if (!Store.value(c, 1).equals("74%"))
            throw new AssertionError();
        System.out.println(
                "PASS Android Store bridge on host stubs: values, reset, mixed sources, auth uncertainty, retained cache; not a device test");
    }
}
