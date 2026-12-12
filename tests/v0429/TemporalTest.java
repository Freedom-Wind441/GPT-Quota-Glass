import com.shwan.quotaglass.core.*;
import com.shwan.quotaglass.data.ActivityUsageParser;
import java.time.*;
import java.util.*;

public final class TemporalTest {
    static int checks;
    static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        LocalDate day = LocalDate.of(2026,10,24);
        long boundary = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        for (ActivityUsage.Metric metric : ActivityUsage.Metric.values()) {
            List<ActivityUsage.Day> rows = Arrays.asList(new ActivityUsage.Day(day, 0d, Collections.emptyMap()),
                    new ActivityUsage.Day(day.minusDays(1), null, Collections.emptyMap()));
            ActivityUsage partial = new ActivityUsage(metric, day.minusDays(6), day, "count", boundary-1, rows);
            check(partial.knownDays()==1 && partial.days.get(0).total==0 && partial.days.get(1).total==null, "availability never changes zero or missing");
            check(partial.completeness(rows.get(0))==ActivityUsage.Completeness.NOT_FULL_DAY, "last millisecond is not a complete UTC day");
            check(partial.completeness(rows.get(1))==ActivityUsage.Completeness.UNCONFIRMED, "missing value and elapsed date remain independent");
            ActivityUsage elapsed = new ActivityUsage(metric, partial.start, day, "count", boundary, rows);
            check(elapsed.unfinishedDays()==0 && elapsed.completeness(rows.get(0))==ActivityUsage.Completeness.UNCONFIRMED, "UTC boundary cannot certify final accounting");
            ActivityUsage unknown = new ActivityUsage(metric, partial.start, day, "count", null, rows);
            check(unknown.knownDays()==1 && unknown.completeness(rows.get(0))==ActivityUsage.Completeness.CUTOFF_UNKNOWN, "no timestamp never borrows device or read time");
        }
        TimeZone saved=TimeZone.getDefault();
        try {
            for (String zone : new String[]{"Asia/Shanghai","America/Los_Angeles","Pacific/Kiritimati"}) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone));
                ActivityUsage parsed = ActivityUsageParser.parse("{units:'credits',data_freshness_ts:'2026-10-24T23:59:59.999Z',data:[{date:'2026-10-24',models:[]}]}",ActivityUsage.Metric.USAGE,day.minusDays(6),day);
                check(parsed.days.get(0).date.equals(day) && parsed.days.get(0).total==0d && parsed.days.get(1).total==null,"parser keeps UTC dates, explicit empty and absent distinct in "+zone);
                check(parsed.unfinishedDays()==1,"device zone never shifts daily completeness in "+zone);
            }
        } finally { TimeZone.setDefault(saved); }
        PlanUsage.Period period=new PlanUsage.Period("fixture","plan",300,1000,2000,false,0d,null);
        check(period.stateAt(999)==PlanUsage.Period.TimeState.NOT_STARTED,"future period is not ongoing");
        check(period.stateAt(1000)==PlanUsage.Period.TimeState.IN_PROGRESS,"start inclusive");
        check(period.stateAt(1999)==PlanUsage.Period.TimeState.IN_PROGRESS,"before end");
        check(period.stateAt(2000)==PlanUsage.Period.TimeState.ENDED,"end exclusive");
        check(period.stateAt(3000)==PlanUsage.Period.TimeState.ENDED && !period.accountingComplete && period.usedBasisPoints==0,"time end does not rewrite value or completeness");
        System.out.println("PASS V0.42.9 temporal domain "+checks+" checks; synthetic inputs");
    }
}
