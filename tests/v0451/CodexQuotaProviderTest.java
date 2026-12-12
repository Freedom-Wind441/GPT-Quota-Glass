package com.shwan.quotaglass;

import com.shwan.quotaglass.repository.QuotaRepository;
import com.shwan.quotaglass.core.QuotaSnapshot.Error;

public final class CodexQuotaProviderTest {
    public static void main(String[] args) throws Exception {
        String raw="{\"rate_limit\":{\"primary_window\":{\"used_percent\":0,\"limit_window_seconds\":18000}}}";
        int[] calls={0};
        com.shwan.quotaglass.core.QuotaSnapshot.Account owner = new com.shwan.quotaglass.core.QuotaSnapshot.Account("openai", java.util.Optional.of("owner-a"), com.shwan.quotaglass.core.QuotaSnapshot.Authentication.AUTHENTICATED);
        CodexQuotaProvider source = new CodexQuotaProvider(() -> { calls[0]++; return raw; },
                e -> new QuotaRepository.Failure(Error.NETWORK), () -> 321L, owner, () -> {});
        QuotaRepository.Batch batch=source.fetch(100);
        if(calls[0]!=1 || !batch.namespace.equals("openai:codex:") || batch.periods.size()!=1
                || batch.periods.get(0).remaining.getAsDouble()!=1
                || batch.periods.get(0).observedAtMillis.getAsLong()!=321 || !batch.account.id.get().equals("owner-a")) throw new AssertionError("successful source");
        CodexQuotaProvider failure = new CodexQuotaProvider(() -> { throw new Exception("offline"); },
                e -> new QuotaRepository.Failure(Error.NETWORK, 5000), () -> 321L, owner, () -> {});
        try { failure.fetch(100); throw new AssertionError("expected error"); }
        catch (QuotaRepository.Failure e) { if(e.error!=Error.NETWORK || e.retryAfterMillis!=5000) throw new AssertionError("mapped error"); }
        System.out.println("PASS Codex provider: production adapter success and failure");
    }
}
