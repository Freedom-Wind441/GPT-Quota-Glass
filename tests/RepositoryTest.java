import java.util.*;
import com.shwan.quotaglass.core.*;
import com.shwan.quotaglass.core.QuotaSnapshot.*;
import com.shwan.quotaglass.core.QuotaSnapshot.Error;
import com.shwan.quotaglass.repository.QuotaRepository;
import com.shwan.quotaglass.data.LegacyQuotaMapper;

public final class RepositoryTest {
    static int count;

    static void check(boolean value) {
        count++;
        if (!value)
            throw new AssertionError("repository case " + count);
    }

    static Period period(String id, double value, Source source, long at) {
        return new Period(
                id,
                OptionalLong.of(18000),
                OptionalDouble.of(value),
                OptionalLong.empty(),
                OptionalLong.of(at),
                State.KNOWN,
                source,
                Freshness.FRESH);
    }

    static final class Cache implements QuotaRepository.Cache {
        long epoch = 1, version;
        int commits;
        QuotaSnapshot value = LegacyQuotaMapper.map(Collections.emptyMap(), true, 100);

        public long generation() {
            return epoch;
        }

        public QuotaRepository.Receipt commit(
                long e, QuotaRepository.Batch b, Error error, long attempted) {
            if (e != epoch)
                return null;
            value = QuotaRepository.merge(value, b, error, attempted);
            commits++;
            return new QuotaRepository.Receipt(epoch, ++version, value);
        }
    }

    public static void main(String[] args) {
        Cache cache = new Cache();
        int[] calls = {0};
        QuotaRepository.Source source =
                at -> {
                    calls[0]++;
                    return new QuotaRepository.Batch(
                            "openai:codex:",
                            Arrays.asList(
                                    period("openai:codex:primary", 0, Source.ACCOUNT_API, at),
                                    period("openai:codex:secondary", 1, Source.ACCOUNT_API, at)));
                };
        QuotaRepository.Receipt r = new QuotaRepository(source, cache, () -> 100).query();
        check(calls[0] == 1 && cache.commits == 1);
        check(r.snapshot.account.authentication == Authentication.AUTHENTICATED);
        check(r.snapshot.fetchedAtMillis.getAsLong() == 100);
        check(r.snapshot.periods.get(1).remaining.getAsDouble() == 0);
        check(r.snapshot.periods.get(2).remaining.getAsDouble() == 1);
        check(!r.snapshot.periods.get(0).remaining.isPresent());
        for (Error error : Error.values())
            if (error != Error.NONE) {
                QuotaSnapshot before = cache.value;
                r =
                        new QuotaRepository(
                                        at -> {
                                            throw new QuotaRepository.Failure(error);
                                        },
                                        cache,
                                        () -> 200)
                                .query();
                check(r.snapshot.error == error);
                check(r.snapshot.fetchedAtMillis.equals(before.fetchedAtMillis));
                check(r.snapshot.periods.get(1).remaining.getAsDouble() == 0);
                check(r.snapshot.attemptedAtMillis.getAsLong() == 200);
                if (error == Error.UNKNOWN)
                    check(r.snapshot.account.authentication == Authentication.UNKNOWN);
            }
        r =
                new QuotaRepository(
                                at ->
                                        new QuotaRepository.Batch(
                                                "openai:codex:",
                                                Arrays.asList(
                                                        period(
                                                                "openai:codex:primary",
                                                                .65,
                                                                Source.ACCOUNT_API,
                                                                at))),
                                cache,
                                () -> 300)
                        .query();
        check(!r.snapshot.periods.get(2).remaining.isPresent());
        check(r.snapshot.periods.get(1).remaining.getAsDouble() == .65);
        List<Period> values = new ArrayList<>(cache.value.periods);
        values.set(2, period("openai:codex:secondary", .09, Source.MANUAL, 300));
        values.add(period("other:tokens:weekly", .12, Source.ACCOUNT_API, 300));
        cache.value =
                new QuotaSnapshot(
                        cache.value.account,
                        values,
                        cache.value.fetchedAtMillis,
                        cache.value.attemptedAtMillis,
                        Error.NONE);
        r = new QuotaRepository(source, cache, () -> 400).query();
        check(r.snapshot.periods.size() == 5);
        check(r.snapshot.periods.get(4).remaining.getAsDouble() == .12);
        values = new ArrayList<>(cache.value.periods);
        values.set(2, period("openai:codex:secondary", .09, Source.VISIBLE_PAGE, 300));
        cache.value =
                new QuotaSnapshot(
                        cache.value.account,
                        values,
                        cache.value.fetchedAtMillis,
                        cache.value.attemptedAtMillis,
                        Error.NONE);
        r =
                new QuotaRepository(
                                at ->
                                        new QuotaRepository.Batch(
                                                "openai:codex:",
                                                Arrays.asList(
                                                        period(
                                                                "openai:codex:primary",
                                                                .1,
                                                                Source.ACCOUNT_API,
                                                                at))),
                                cache,
                                () -> 500)
                        .query();
        check(r.snapshot.periods.get(2).source == Source.VISIBLE_PAGE);
        check(r.snapshot.periods.get(2).remaining.getAsDouble() == .09);
        int commits = cache.commits;
        check(
                new QuotaRepository(
                                        at -> {
                                            cache.epoch++;
                                            return source.fetch(at);
                                        },
                                        cache,
                                        () -> 600)
                                .query()
                        == null);
        check(cache.commits == commits);
        check(
                new QuotaRepository(
                                        at -> {
                                            cache.epoch++;
                                            throw new QuotaRepository.Failure(Error.AUTHENTICATION);
                                        },
                                        cache,
                                        () -> 700)
                                .query()
                        == null);
        check(cache.commits == commits);
        r =
                new QuotaRepository(
                                at ->
                                        new QuotaRepository.Batch(
                                                "openai:codex:", Collections.emptyList()),
                                cache,
                                () -> 800)
                        .query();
        check(r.snapshot.error == Error.PAYLOAD);
        check(r.snapshot.fetchedAtMillis.getAsLong() == 500);
        Account alice = new Account("openai", Optional.of("alice"), Authentication.AUTHENTICATED);
        Account bob = new Account("openai", Optional.of("bob"), Authentication.AUTHENTICATED);
        QuotaSnapshot aliceSnapshot = new QuotaSnapshot(alice, Collections.emptyList(),
                OptionalLong.empty(), OptionalLong.empty(), Error.NONE);
        QuotaRepository.Batch aliceBatch = new QuotaRepository.Batch("openai:codex:",
                Arrays.asList(period("openai:codex:primary", .5, Source.ACCOUNT_API, 900)), alice);
        check(QuotaRepository.merge(aliceSnapshot, aliceBatch, Error.NONE, 900).periods.size() == 1);
        QuotaRepository.Batch bobBatch = new QuotaRepository.Batch("openai:codex:",
                Arrays.asList(period("openai:codex:primary", .8, Source.ACCOUNT_API, 900)), bob);
        boolean rejected = false;
        try { QuotaRepository.merge(aliceSnapshot, bobBatch, Error.NONE, 900); }
        catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected);
        Account unknown = new Account("openai", Optional.empty(), Authentication.AUTHENTICATED);
        QuotaSnapshot unknownSnapshot = new QuotaSnapshot(unknown, Collections.emptyList(),
                OptionalLong.empty(), OptionalLong.empty(), Error.NONE);
        rejected = false;
        try { QuotaRepository.merge(unknownSnapshot, aliceBatch, Error.NONE, 900); }
        catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected);
        Account otherProvider = new Account("other", Optional.of("alice"), Authentication.AUTHENTICATED);
        QuotaSnapshot otherSnapshot = new QuotaSnapshot(otherProvider, Collections.emptyList(),
                OptionalLong.empty(), OptionalLong.empty(), Error.NONE);
        rejected = false;
        try { QuotaRepository.merge(otherSnapshot, aliceBatch, Error.NONE, 900); }
        catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected);
        check(AlertRule.shouldAlert(0, .2, false));
        check(!AlertRule.shouldAlert(Double.NaN, .2, false));
        check(!AlertRule.shouldAlert(.1, .2, true));
        System.out.println(
                "PASS pure production Repository: "
                        + count
                        + " assertions; boundary Cache/Source/Clock fixtures, no Android");
    }
}
