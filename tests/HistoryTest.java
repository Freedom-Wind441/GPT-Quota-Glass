import com.shwan.quotaglass.core.*;
import java.time.*;
import java.util.*;

public class HistoryTest {
    static int checks;
    static final ZoneId UTC = ZoneId.of("UTC");
    static final long DAY = Instant.parse("2026-10-12T00:00:00Z").toEpochMilli();

    static long hour(double h) {
        return DAY + (long) (h * 3600000);
    }

    static void check(boolean value, String why) {
        checks++;
        if (!value) throw new AssertionError(why);
    }

    static void equal(double value, double expected, String why) {
        check(Math.abs(value - expected) < .00001, why + ": " + value);
    }

    static QuotaHistory.Sample sample(
            String id, double h, double remaining, double reset, long duration) {
        return new QuotaHistory.Sample(
                id, hour(h), hour(reset), duration, remaining, QuotaSnapshot.Source.ACCOUNT_API);
    }

    static QuotaHistory.Series graph(List<QuotaHistory.Sample> s, boolean seven) {
        return QuotaHistory.aggregate(s, "primary", "weekly", hour(18), UTC, seven);
    }

    public static void main(String[] args) {
        QuotaHistory.Series empty = graph(Collections.emptyList(), false);
        check(empty.buckets.size() == 24, "ordinary day has 24 hours");
        check(empty.initialSelection == 18, "current hour initially selected");
        for (QuotaHistory.Bucket b : empty.buckets) {
            check(Double.isNaN(b.remaining[0]), "empty not zero remaining");
            check(Double.isNaN(b.consumed[0]), "empty not zero consumption");
        }
        List<QuotaHistory.Sample> s =
                Arrays.asList(
                        sample("primary", 1, .8, 5, 18000),
                        sample("primary", 1.5, .6, 5, 18000),
                        sample("weekly", 1, .9, 120, 604800),
                        sample("weekly", 1.5, .88, 120, 604800));
        QuotaHistory.Bucket b = graph(s, false).buckets.get(1);
        equal(b.remaining[0], 60, "last observation per hour");
        equal(b.consumed[0], 20, "5H delta");
        equal(b.consumed[1], 2, "weekly denominator independent");
        check(b.partial[0], "partial hour explicitly marked");
        b = graph(s, true).buckets.get(6);
        equal(b.remaining[0], 60, "daily remaining not summed");
        equal(b.consumed[0], 20, "daily deltas sum");
        equal(b.consumed[1], 2, "no addition of quota denominators");
        s = Arrays.asList(sample("primary", 0, .8, 5, 18000), sample("primary", 1, .6, 5, 18000));
        b = graph(s, false).buckets.get(0);
        equal(b.consumed[0], 20, "interval ending on boundary belongs to previous hour");
        check(!b.partial[0], "fully covered interval can be exact");
        s =
                Arrays.asList(
                        sample("primary", .5, .8, 5, 18000), sample("primary", 1.5, .6, 5, 18000));
        check(
                Double.isNaN(graph(s, false).buckets.get(1).consumed[0]),
                "cross-hour delta not evenly invented");
        equal(
                graph(s, true).buckets.get(6).consumed[0],
                20,
                "same-day crossing-hour delta available in daily aggregate");
        s =
                Arrays.asList(
                        sample("primary", -.5, .8, 5, 18000), sample("primary", .5, .6, 5, 18000));
        check(
                Double.isNaN(graph(s, true).buckets.get(6).consumed[0]),
                "cross-midnight delta not assigned to wrong day");
        s =
                Arrays.asList(
                        sample("primary", 1, .8, 5, 18000),
                        new QuotaHistory.Sample(
                                "primary",
                                hour(1.2),
                                0,
                                0,
                                Double.NaN,
                                QuotaSnapshot.Source.UNKNOWN),
                        sample("primary", 1.5, .4, 5, 18000));
        check(
                Double.isNaN(graph(s, false).buckets.get(1).consumed[0]),
                "failure does not copy old quota or bridge gap");
        equal(graph(s, false).buckets.get(1).remaining[0], 40, "last valid value after error");
        s =
                Arrays.asList(
                        sample("primary", 1, .2, 5, 18000),
                        sample("primary", 1.3, .9, 5, 18000),
                        sample("primary", 1.5, .8, 5, 18000));
        b = graph(s, false).buckets.get(1);
        equal(b.consumed[0], 10, "increase never negative consumption");
        check(b.partial[0], "unexplained increase creates incomplete interval");
        s =
                Arrays.asList(
                        sample("primary", 4, .2, 5, 18000),
                        sample("primary", 5.2, .9, 10, 18000),
                        sample("primary", 5.5, .7, 10, 18000),
                        sample("primary", 9, .1, 10, 18000),
                        sample("primary", 10.2, .8, 15, 18000),
                        sample("primary", 14, .1, 15, 18000));
        b = graph(s, true).buckets.get(6);
        equal(b.consumed[0], 180, "multiple confirmed cycles may exceed 100% per day");
        check(b.partial[0], "unseen pre-reset tail remains partial");
        check(graph(s, false).buckets.get(5).reset[0] == hour(5), "confirmed reset marker");
        s =
                Arrays.asList(
                        sample("weekly", 4, .2, 5, 604800), sample("weekly", 5.2, .9, 173, 604800));
        check(
                graph(s, false).buckets.get(5).reset[1] == hour(5),
                "weekly reset confirmed, not assumed daily");
        equal(graph(s, false).buckets.get(5).consumed[1], 10, "known reset baseline");
        s =
                Arrays.asList(
                        sample("primary", 4, .2, 5, 18000), sample("primary", 15.2, .9, 20, 18000));
        check(
                Double.isNaN(graph(s, true).buckets.get(6).consumed[0]),
                "multiple unseen cycles cannot be guessed");
        s =
                Arrays.asList(
                        new QuotaHistory.Sample(
                                "primary", hour(1), 0, 0, .8, QuotaSnapshot.Source.MANUAL),
                        new QuotaHistory.Sample(
                                "primary", hour(1.5), 0, 0, .6, QuotaSnapshot.Source.MANUAL));
        equal(graph(s, false).buckets.get(1).remaining[0], 60, "manual remaining can be recorded");
        check(
                Double.isNaN(graph(s, false).buckets.get(1).consumed[0]),
                "unknown manual reset not fabricated");
        s =
                Arrays.asList(
                        sample("primary", 1, .8, 5, 18000),
                        new QuotaHistory.Sample(
                                "primary",
                                hour(1.5),
                                hour(5),
                                18000,
                                .6,
                                QuotaSnapshot.Source.VISIBLE_PAGE));
        check(
                Double.isNaN(graph(s, false).buckets.get(1).consumed[0]),
                "sources not silently mixed");
        s = Arrays.asList(sample("primary", 1, .8, 5, 18000), sample("primary", 1.5, .6, 5, 10800));
        check(Double.isNaN(graph(s, false).buckets.get(1).consumed[0]), "duration changed");
        check(
                graph(s, false).buckets.get(1).duration[0] == 10800,
                "historical duration retained for labels");
        s = Arrays.asList(sample("other", 1, .1, 5, 18000), sample("primary", 19, .1, 25, 18000));
        check(Double.isNaN(graph(s, false).buckets.get(1).remaining[0]), "foreign period ignored");
        check(Double.isNaN(graph(s, false).buckets.get(19).remaining[0]), "future data ignored");
        ZoneId ny = ZoneId.of("America/New_York");
        long spring = Instant.parse("2026-03-08T20:00:00Z").toEpochMilli();
        long autumn = Instant.parse("2026-11-01T20:00:00Z").toEpochMilli();
        check(
                QuotaHistory.aggregate(Collections.emptyList(), "a", "b", spring, ny, false)
                                .buckets
                                .size()
                        == 23,
                "DST 23-hour day");
        check(
                QuotaHistory.aggregate(Collections.emptyList(), "a", "b", autumn, ny, false)
                                .buckets
                                .size()
                        == 25,
                "DST 25-hour day");
        check(
                QuotaHistory.aggregate(Collections.emptyList(), "a", "b", spring, ny, true)
                                .buckets
                                .size()
                        == 7,
                "seven calendar days despite DST");
        long tokyo = Instant.parse("2026-10-12T16:00:00Z").toEpochMilli();
        check(
                QuotaHistory.aggregate(
                                        Collections.emptyList(),
                                        "a",
                                        "b",
                                        tokyo,
                                        ZoneId.of("Asia/Tokyo"),
                                        false)
                                .buckets
                                .get(0)
                                .start
                        == Instant.parse("2026-10-12T15:00:00Z").toEpochMilli(),
                "device time zone boundaries");
        boolean rejects = false;
        try {
            new QuotaHistory.Sample("a", 1, 0, 0, 1.1, QuotaSnapshot.Source.MANUAL);
        } catch (IllegalArgumentException e) {
            rejects = true;
        }
        check(rejects, "invalid ratios rejected");
        System.out.println("PASS History core " + checks + " assertions");
    }
}
