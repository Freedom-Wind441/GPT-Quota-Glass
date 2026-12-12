package com.shwan.quotaglass;

import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.data.OpenAiUsageParser;
import com.shwan.quotaglass.repository.QuotaRepository;

import java.util.Objects;
import java.util.function.LongSupplier;

/** Codex-specific transport and parsing boundary. Credential ownership stays in the caller. */
final class CodexQuotaProvider implements QuotaRepository.Source {

    interface Transport {

        String read() throws Exception;
    }

    interface ErrorMapper {

        QuotaRepository.Failure map(Exception error);
    }

    interface Validated {

        void run();
    }

    private final Transport transport;

    private final ErrorMapper errors;

    private final LongSupplier clock;

    private final QuotaSnapshot.Account owner;

    private final Validated validated;

    CodexQuotaProvider(
            Transport transport,
            ErrorMapper errors,
            LongSupplier clock,
            QuotaSnapshot.Account owner,
            Validated validated) {
        this.transport = Objects.requireNonNull(transport);
        this.errors = Objects.requireNonNull(errors);
        this.clock = Objects.requireNonNull(clock);
        this.owner = Objects.requireNonNull(owner);
        this.validated = Objects.requireNonNull(validated);
        if (!"openai".equals(owner.provider) || !owner.id.isPresent())
            throw new IllegalArgumentException("Codex owner required");
    }

    public QuotaRepository.Batch fetch(long ignored) throws QuotaRepository.Failure {
        try {
            String raw = transport.read();
            QuotaRepository.Batch result =
                    new QuotaRepository.Batch(
                            "openai:codex:",
                            OpenAiUsageParser.periods(raw, clock.getAsLong()),
                            owner);
            validated.run();
            return result;
        } catch (Exception e) {
            throw errors.map(e);
        }
    }
}
