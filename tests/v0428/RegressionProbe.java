import com.shwan.quotaglass.core.*;
import com.shwan.quotaglass.data.ActivityUsageParser;
import java.time.*;
import java.util.*;

/** Compiles unchanged against both versions. Deliberately synthetic evidence. */
public class RegressionProbe {
    static final LocalDate END=LocalDate.of(2026,10,24);
    static final long NOW=END.atTime(12,0).toInstant(ZoneOffset.UTC).toEpochMilli();
    static final long FROM=QuotaAnalysis.start(NOW,ZoneOffset.UTC,7), HOUR=3600000;
    static QuotaHistory.Sample sample(int h,double r,int end){return new QuotaHistory.Sample("primary",FROM+h*HOUR,FROM+end*HOUR,604800,r,QuotaSnapshot.Source.ACCOUNT_API);}
    public static void main(String[]args)throws Exception{
        ActivityUsage u=ActivityUsageParser.parse("{units:'percent',data:[{date:'2026-10-24',models:[{model:'synthetic',credits:235.996}]}]}",ActivityUsage.Metric.USAGE,END.minusDays(6),END);
        boolean unsafeSum=u.knownTotal()!=null;
        QuotaAnalysis.Result r=QuotaAnalysis.aggregate(Arrays.asList(sample(1,.9,160),sample(2,.8,160),sample(3,.9,161),sample(4,.8,161),sample(5,.7,160),sample(6,.6,160)),"primary",NOW,ZoneOffset.UTC,7);
        boolean collapsed=r.cycles.size()!=3, duplicateRisk=!Double.isNaN(r.consumed);
        System.out.println("Synthetic percent without denominator produces range sum: "+unsafeSum);
        System.out.println("Synthetic A-B-A candidates collapsed by reset key: "+collapsed+"; accumulated despite uncertain identity: "+duplicateRisk);
        if(args[0].equals("before")?!(unsafeSum&&collapsed&&duplicateRisk):(unsafeSum||collapsed||duplicateRisk))throw new AssertionError("regression expectation");
        System.out.println("PASS "+args[0]+" regression probe; not real account evidence");
    }
}
