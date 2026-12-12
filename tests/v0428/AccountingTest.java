import com.shwan.quotaglass.core.*;
import com.shwan.quotaglass.data.ActivityUsageParser;
import java.time.*;
import java.util.*;

/** Synthetic responses/observations only, never captured private account data. */
public class AccountingTest {
    static int checks;
    static final LocalDate END = LocalDate.of(2026, 10, 24);
    static final long NOW = END.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli();
    static final long HOUR = 3600000;
    static final long FROM = QuotaAnalysis.start(NOW, ZoneOffset.UTC, 7);
    static void check(boolean b, String s) { checks++; if (!b) throw new AssertionError(s); }
    static void near(double a, double b, String s) { check(Math.abs(a-b) < 1e-8, s + ": " + a); }
    static ActivityUsage parse(String unit, String value, int days, String stamp) throws Exception {
        return ActivityUsageParser.parse("{units:'" + unit + "'," + (stamp == null ? "" : "data_freshness_ts:'"+stamp+"',")
                + "data:[{date:'"+END+"',models:[{model:'synthetic',credits:"+value+"}]}]}",
                ActivityUsage.Metric.USAGE, END.minusDays(days-1), END);
    }
    static QuotaHistory.Sample s(double h, double remaining, double reset) {
        return new QuotaHistory.Sample("primary", FROM+(long)(h*HOUR), FROM+(long)(reset*HOUR),
                604800, remaining, QuotaSnapshot.Source.ACCOUNT_API);
    }
    public static void main(String[] args) throws Exception {
        String stamp = "2026-10-24T12:00:00Z";
        ActivityUsage seven = parse("credits", "235.996", 7, stamp);
        ActivityUsage thirty = parse("credits", "100.683", 30, stamp);
        ActivityUsage.Overlap overlap = seven.compareOverlap(thirty);
        check(overlap.comparison == ActivityUsage.Comparison.CONFLICT && overlap.differingDays == 1
                && overlap.firstDifference.equals(END), "reported numeric pair detects conflict; synthetic placement only");
        near(seven.knownTotal(),235.996,"7-day original never replaced");
        near(thirty.knownTotal(),100.683,"30-day original never replaced");
        ActivityUsage same = parse("credits", "235.996", 30, stamp);
        check(seven.compareOverlap(same).comparison == ActivityUsage.Comparison.MATCH,"same snapshot overlap including unknown dates");
        check(seven.compareOverlap(parse("credits","235.996",30,null)).comparison == ActivityUsage.Comparison.UPDATE_UNKNOWN,"absent freshness not same snapshot");
        check(seven.compareOverlap(parse("credits","235.996",30,"2026-10-24T11:00:00Z")).comparison == ActivityUsage.Comparison.DIFFERENT_UPDATE,"different freshness isolated");
        check(seven.compareOverlap(parse("percent","235.996",30,stamp)).comparison == ActivityUsage.Comparison.UNIT_MISMATCH,"different denominators never compared as same quantity");
        for (String unit : new String[] {"percent", "%", "unknown_units", "relative_units"}) {
            ActivityUsage data = parse(unit,"235.996",7,stamp);
            check(!data.canSumDays() && data.knownTotal() == null,"nonadditive range " + unit);
            near(data.days.get(0).total,235.996,"raw daily value preserved " + unit);
        }
        check(parse("percent","0",7,stamp).days.get(0).total == 0,"explicit zero retained for percent");
        ActivityUsage unknown = ActivityUsageParser.parse("{units:'credits',data:[]}", ActivityUsage.Metric.USAGE, END.minusDays(29), END);
        check(seven.compareOverlap(unknown).differingDays == 1,"known versus missing differs, never fill unknown with zero");
        ActivityUsage sameTotalDifferentGroup = ActivityUsageParser.parse("{units:'credits',data_freshness_ts:'"+stamp+"',data:[{date:'"+END+"',models:[{model:'other',credits:235.996}]}]}", ActivityUsage.Metric.USAGE,END.minusDays(29),END);
        check(seven.compareOverlap(sameTotalDifferentGroup).comparison == ActivityUsage.Comparison.CONFLICT,"equal totals cannot hide different breakdowns");
        for (int count : new int[] {7,30}) {
            ActivityUsage u = ActivityUsageParser.parse("{units:'credits',data:[{date:'2026-10-24',models:[{model:'a',credits:0.001},{model:'b',credits:0.099}]},{date:'2026-10-23',models:[]}]}",ActivityUsage.Metric.USAGE,END.minusDays(count-1),END);
            double days=0; for(ActivityUsage.Day d:u.days) if(d.total!=null)days+=d.total;
            near(u.knownTotal(),days,"overview traceable to known days");
            near(u.days.get(0).total,u.days.get(0).groups.get("model").values().stream().mapToDouble(Double::doubleValue).sum(),"daily model dimension traces total");
        }
        List<QuotaHistory.Sample> samples = Arrays.asList(s(1,.9,160),s(2,.8,160),s(3,.9,161),s(4,.8,161),s(5,.7,160),s(6,.6,160));
        QuotaAnalysis.Result r = QuotaAnalysis.aggregate(samples,"primary",NOW,ZoneOffset.UTC,7);
        check(r.cycles.size()==3,"A-B-A preserves three candidates instead of reset-key collapse");
        check(r.cycles.stream().allMatch(c->c.identityUncertain&&!c.ongoing&&Double.isNaN(c.consumed)),"all revised candidates excluded, no false ongoing cycle");
        check(Double.isNaN(r.consumed),"no duplicate consumption accumulated across correction");
        check(r.cycles.stream().mapToInt(c->c.observations.size()).sum()==6,"every original observation retained once");
        check(r.days.get(0).observations.stream().allMatch(o->o.identityUncertain&&o.included&&Double.isNaN(o.consumed)),"readings stay visible but unconfirmed accounting stays unknown");
        QuotaAnalysis.Result longRange = QuotaAnalysis.aggregate(samples,"primary",NOW,ZoneOffset.UTC,30);
        for(int i=0;i<7;i++)check(Double.isNaN(r.days.get(i).consumed)==Double.isNaN(longRange.days.get(i+23).consumed),"same retained context gives same overlapping day");
        List<QuotaHistory.Sample> stable = Arrays.asList(s(1,.9,160),s(2,.8,160));
        r=QuotaAnalysis.aggregate(stable,"primary",NOW,ZoneOffset.UTC,7);
        near(r.consumed,10,"confirmed segment still accounts drops");
        check(r.cycles.get(0).ongoing&&!r.cycles.get(0).identityUncertain,"stable candidate remains ongoing");
        List<QuotaHistory.Sample> corrected = Arrays.asList(s(1,.9,160),s(2,.8,160),s(3,.7,161));
        r=QuotaAnalysis.aggregate(corrected,"primary",NOW,ZoneOffset.UTC,7);
        check(Double.isNaN(r.consumed),"later correction retracts earlier candidate accumulation, without deleting records");
        // Same reset observed twice with an invalid observation in between must not bridge.
        r=QuotaAnalysis.aggregate(Arrays.asList(s(1,.9,160),new QuotaHistory.Sample("primary",FROM+2*HOUR,0,0,Double.NaN,QuotaSnapshot.Source.UNKNOWN),s(3,.7,160)),"primary",NOW,ZoneOffset.UTC,7);
        check(Double.isNaN(r.consumed),"failed observation still breaks delta chain");
        List<QuotaHistory.Sample> earlierCorrection=Arrays.asList(s(-3,.9,160),s(-2,.8,161),s(1,.7,161),s(2,.6,161));
        r=QuotaAnalysis.aggregate(earlierCorrection,"primary",NOW,ZoneOffset.UTC,7);
        longRange=QuotaAnalysis.aggregate(earlierCorrection,"primary",NOW,ZoneOffset.UTC,30);
        check(r.cycles.get(0).identityUncertain&&Double.isNaN(r.consumed),"identity context before displayed range is retained");
        check(longRange.cycles.get(0).identityUncertain&&Double.isNaN(longRange.consumed),"7/30 use the same earlier correction evidence");
        r=QuotaAnalysis.aggregate(Arrays.asList(s(1,.9,161),s(2,.8,160),s(3,.7,160)),"primary",NOW,ZoneOffset.UTC,7);
        check(r.cycles.size()==2&&r.cycles.stream().allMatch(c->c.identityUncertain),"backward reset revision not merged");
        ActivityUsage tiny=parse("credits","0.00000000000000000001",7,stamp);
        check(tiny.compareOverlap(parse("credits","0",30,stamp)).comparison==ActivityUsage.Comparison.CONFLICT,"comparison never treats tiny positive as zero");
        ActivityUsage empty=ActivityUsageParser.parse("{units:'credits',data:[]}",ActivityUsage.Metric.USAGE,END.minusDays(6),END);
        check(empty.compareOverlap(unknown).comparison==ActivityUsage.Comparison.UNAVAILABLE,"two unknown ranges cannot establish equal measured dates");
        System.out.println("PASS V0.42.8 accounting " + checks + " synthetic checks");
    }
}
