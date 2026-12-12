import com.shwan.quotaglass.core.*;
import java.time.*;
import java.util.*;

public class AnalysisTest {
    static int checks;
    static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    static final long NOW = Instant.parse("2026-10-17T04:00:00Z").toEpochMilli();
    static final long FROM = QuotaAnalysis.start(NOW, ZONE, 7);
    static long at(double hours) { return FROM + (long) (hours * 3600000); }
    static QuotaHistory.Sample s(double hours, double remaining, double reset, long duration) {
        return new QuotaHistory.Sample("primary", at(hours), at(reset), duration,
                remaining, QuotaSnapshot.Source.ACCOUNT_API);
    }
    static void check(boolean yes, String why) { checks++; if (!yes) throw new AssertionError(why); }
    static void equal(double actual, double expected, String why) {
        check(Math.abs(actual - expected) < .000001, why + ": " + actual);
    }
    static QuotaAnalysis.Result analyze(QuotaHistory.Sample... samples) {
        return QuotaAnalysis.aggregate(Arrays.asList(samples), "primary", NOW, ZONE, 7);
    }
    public static void main(String[] args) {
        QuotaAnalysis.Result r = analyze();
        check(r.days.size() == 7 && r.cycles.isEmpty(), "empty structure");
        check(Double.isNaN(r.consumed) && r.recordedDays == 0, "unknown is not zero");
        r = analyze(s(1, .8, 5, 18000), s(1.5, .6, 5, 18000));
        equal(r.consumed, 20, "same cycle measured drop");
        equal(r.days.get(0).consumed, 20, "day measurement");
        check(r.partial && r.days.get(0).partial && r.cycles.get(0).partial, "partial coverage");
        check(r.recordedDays == 1, "recorded days are not sample count");
        equal(r.cycles.get(0).remaining, 60, "last known remaining");
        r = analyze(s(1.5, .6, 5, 18000), s(1, .8, 5, 18000));
        equal(r.consumed, 20, "input sorted");
        r = analyze(s(1, .8, 5, 18000), s(1.5, .5, 5, 18000), s(1.5, .6, 5, 18000));
        equal(r.consumed, 20, "storage duplicate replacement semantics");
        r = analyze(s(23.5, .8, 168, 604800), s(24.5, .6, 168, 604800));
        equal(r.consumed, 20, "range preserves cross-midnight interval");
        equal(r.unallocated, 20, "not invented per day");
        check(Double.isNaN(r.days.get(0).consumed) && Double.isNaN(r.days.get(1).consumed), "daily gaps remain unknown");
        r = analyze(s(-.5, .8, 168, 604800), s(.5, .6, 168, 604800), s(1, .5, 168, 604800));
        equal(r.consumed, 10, "cross-range drop not charged to range");
        r = analyze(s(4, .2, 5, 18000), s(5.2, .9, 10, 18000),
                s(5.5, .7, 10, 18000), s(9, .1, 10, 18000),
                s(10.2, .8, 15, 18000), s(14, .1, 15, 18000));
        equal(r.consumed, 180, "multiple cycles exceed 100 points");
        check(r.cycles.size() == 3 && r.cycles.get(0).reset == at(15), "cycles newest first");
        equal(r.cycles.get(0).consumed, 90, "new-cycle baseline belongs to new cycle");
        r = analyze(s(4, .2, 5, 18000), s(15.2, .9, 20, 18000));
        check(Double.isNaN(r.consumed), "unseen cycles not guessed");
        r = analyze(s(1, .2, 5, 18000), s(1.5, .9, 5, 18000), s(2, .8, 5, 18000));
        equal(r.consumed, 10, "unexplained increase not negative consumption");
        r = analyze(s(1, .8, 5, 18000), new QuotaHistory.Sample("primary", at(1.2), 0, 0,
                Double.NaN, QuotaSnapshot.Source.UNKNOWN), s(1.5, .4, 5, 18000));
        check(Double.isNaN(r.consumed), "failed observation breaks comparison");
        r = analyze(s(1, .8, 5, 18000), new QuotaHistory.Sample("primary", at(1.2), at(5),
                18000, .7, QuotaSnapshot.Source.MANUAL), s(1.5, .4, 5, 18000));
        check(Double.isNaN(r.consumed), "non-account observation not bridged");
        r = analyze(s(1, .8, 5, 18000), s(1.5, .6, 5, 18000),
                s(2, .9, 5, 10800), s(2.5, .8, 5, 10800));
        equal(r.consumed, 10, "only latest comparable duration counted");
        check(r.duration == 10800, "actual duration retained");
        r = analyze(s(1, .8, 5, 18000), s(1.5, .8, 5, 18000));
        equal(r.consumed, 0, "measured zero is valid");
        r = analyze(s(0, 1, 168, 604800),
                new QuotaHistory.Sample("primary", NOW, at(168), 604800, .8, QuotaSnapshot.Source.ACCOUNT_API));
        equal(r.consumed, 20, "range independent of daily bins");
        check(!r.partial && r.cycles.get(0).ongoing && !r.cycles.get(0).partial, "covered range and current cycle");
        QuotaHistory.Sample foreign = new QuotaHistory.Sample("secondary", at(1.2), at(168),
                604800, .1, QuotaSnapshot.Source.ACCOUNT_API);
        r = analyze(s(1, .8, 5, 18000), foreign, s(1.5, .6, 5, 18000));
        equal(r.consumed, 20, "other denominator ignored");
        r = analyze(new QuotaHistory.Sample("primary", NOW + 1, NOW + 18000000, 18000,
                .5, QuotaSnapshot.Source.ACCOUNT_API));
        check(r.duration == 0 && r.recordedDays == 0, "future sample ignored");
        check(QuotaAnalysis.aggregate(Collections.emptyList(), "primary", NOW, ZONE, 30).days.size() == 30, "30 calendar days");
        long spring = Instant.parse("2026-03-09T04:00:00Z").toEpochMilli();
        r = QuotaAnalysis.aggregate(Collections.emptyList(), "primary", spring,
                ZoneId.of("America/New_York"), 7);
        check(r.days.stream().anyMatch(d -> d.end - d.start == 23 * 3600000L), "DST day boundary");
        boolean rejects = false;
        try { QuotaAnalysis.start(NOW, ZONE, 14); } catch (IllegalArgumentException e) { rejects = true; }
        check(rejects, "unsupported range rejected");
        try { r.days.clear(); throw new AssertionError("mutable result"); }
        catch (UnsupportedOperationException expected) { checks++; }
        long today = Instant.ofEpochMilli(NOW).atZone(ZONE).toLocalDate().toEpochDay();
        QuotaAnalysis.Range latest = QuotaAnalysis.range(NOW, ZONE, 7, QuotaAnalysis.LATEST);
        check(latest.latest && !latest.canNext() && latest.canPrevious(), "latest navigation boundaries");
        QuotaAnalysis.Range prior = QuotaAnalysis.range(NOW, ZONE, 7, latest.previous());
        check(prior.last.toEpochDay() == today - 7 && prior.next() == QuotaAnalysis.LATEST, "nonoverlapping windows and latest sentinel");
        check(prior.until == latest.from, "adjacent historical range has exclusive midnight end");
        QuotaAnalysis.Range oldest = QuotaAnalysis.range(NOW, ZONE, 7, -999999);
        check(oldest.first.toEpochDay() == today - 89 && !oldest.canPrevious(), "90-day retention bound");
        check(QuotaAnalysis.range(NOW, ZONE, 30, oldest.last.toEpochDay()).first.toEpochDay() == today - 89,
                "range size change clamps oldest anchor");
        check(QuotaAnalysis.range(NOW, ZONE, 30, Long.MAX_VALUE).latest, "future restored anchor clamps to today");
        long oldStart = prior.from;
        List<QuotaHistory.Sample> history = Arrays.asList(
                new QuotaHistory.Sample("primary", oldStart + 3600000, oldStart + 18000000, 18000, .9, QuotaSnapshot.Source.ACCOUNT_API),
                new QuotaHistory.Sample("primary", oldStart + 5400000, oldStart + 18000000, 18000, .7, QuotaSnapshot.Source.ACCOUNT_API),
                new QuotaHistory.Sample("primary", prior.until, prior.until + 10800000, 10800, .2, QuotaSnapshot.Source.ACCOUNT_API),
                new QuotaHistory.Sample("primary", NOW, NOW + 10800000, 10800, .1, QuotaSnapshot.Source.ACCOUNT_API));
        r = QuotaAnalysis.aggregate(history, "primary", NOW, ZONE, 7, prior.last.toEpochDay());
        equal(r.consumed, 20, "historical range excludes all subsequent observations");
        check(r.duration == 18000 && r.recordedDays == 1, "future duration changes cannot rewrite history");
        check(r.days.get(0).observations.size() == 2 && r.days.get(6).observations.isEmpty(), "observations bounded to selected dates");
        equal(r.days.get(0).observations.get(1).consumed, 20, "detail interval agrees with reducer");
        check(r.days.get(0).observations.get(1).start == oldStart + 3600000, "detail retains actual interval start");
        check(!r.cycles.get(0).ongoing, "historical cycle status uses actual present");
        try { r.days.get(0).observations.clear(); throw new AssertionError("mutable observations"); }
        catch (UnsupportedOperationException expected) { checks++; }
        r = analyze(s(1,.8,5,18000), new QuotaHistory.Sample("primary",at(1.2),0,0,Double.NaN,QuotaSnapshot.Source.UNKNOWN), s(1.5,.4,5,18000));
        check(r.days.get(0).observations.size() == 3 && !r.days.get(0).observations.get(1).included,
                "failed record visible as excluded gap in detail");
        check(Double.isNaN(r.days.get(0).observations.get(2).consumed), "detail cannot bridge a failed observation");
        r = analyze(s(23.5,.8,168,604800), s(24.5,.6,168,604800));
        equal(r.days.get(1).observations.get(0).consumed,20,"detail retains cross-day interval without allocating to a day");
        check(Double.isNaN(r.days.get(1).consumed),"cross-day detail does not falsify daily aggregate");
        for (int count : new int[] {7,30}) {
            long anchor = QuotaAnalysis.LATEST;
            int steps = 0;
            while (true) {
                QuotaAnalysis.Range range = QuotaAnalysis.range(NOW,ZONE,count,anchor);
                check(range.first.toEpochDay() >= today - 89 && range.last.toEpochDay() <= today,"navigation stays within retention");
                if (!range.canPrevious()) break;
                long next = range.previous(); check(next < range.last.toEpochDay(),"previous navigation makes progress");
                anchor = next; check(++steps < 20,"bounded navigation terminates");
            }
        }
        long autumn = Instant.parse("2026-11-05T12:00:00Z").toEpochMilli();
        r = QuotaAnalysis.aggregate(Collections.emptyList(),"primary",autumn,ZoneId.of("America/New_York"),7,
                LocalDate.of(2026,11,2).toEpochDay());
        check(r.days.stream().anyMatch(d -> d.end-d.start==25*3600000L),"historical DST day has 25 actual hours");
        System.out.println("PASS Analysis core " + checks + " assertions");
    }
}
