import com.shwan.quotaglass.core.PlanUsage;
import com.shwan.quotaglass.data.PlanUsageParser;
import org.json.*;
import java.nio.file.*;

public class PlanUsageTest {
    static int checks;
    static void check(boolean yes,String why) { checks++; if(!yes)throw new AssertionError(why); }
    static String raw;
    static JSONObject fixture() throws Exception { return new JSONObject(raw); }
    static JSONObject period(JSONObject root) throws Exception { return root.getJSONArray("periods").getJSONObject(0); }
    static void rejects(JSONObject root,String why) throws Exception {
        try { PlanUsageParser.parse(root.toString());throw new AssertionError(why); }
        catch (AssertionError failure) {throw failure;}catch(Exception expected){checks++;}
    }
    public static void main(String[] args) throws Exception {
        raw=new String(Files.readAllBytes(Paths.get("tests/v0422/plan-history.synthetic.json")),"UTF-8");
        PlanUsage result=PlanUsageParser.parse(raw);
        check(result.periods.size()==2&&!result.coverageComplete&&result.approximate,"server metadata retained");
        PlanUsage.Period shortPeriod=result.periods.get(1);
        check(shortPeriod.minutes==300&&shortPeriod.usedBasisPoints==10080,"usage over 100 percent retained");
        check(shortPeriod.breakdowns.size()==4,"four independent attribution dimensions");
        check(shortPeriod.breakdowns.get("model").get("synthetic-model-b")==3,"sub-0.1 percent positive amount retained");
        check(result.periods.get(0).usedBasisPoints==null&&result.periods.get(0).breakdowns==null,"unknown total and attribution remain unknown");
        try{result.periods.clear();throw new AssertionError("mutable periods");}catch(UnsupportedOperationException e){checks++;}
        try{shortPeriod.breakdowns.get("model").clear();throw new AssertionError("mutable attribution");}catch(UnsupportedOperationException e){checks++;}
        JSONObject json=fixture();json.remove("approximate");check(PlanUsageParser.parse(json.toString()).approximate,"approximate defaults true as client contract");
        json=fixture();json.put("data_as_of",JSONObject.NULL);check(PlanUsageParser.parse(json.toString()).dataAsOf==null,"not-ready as-of retained");
        json=fixture();period(json).put("used_basis_points",0);check(PlanUsageParser.parse(json.toString()).periods.get(1).usedBasisPoints==0,"measured zero preserved");
        json=fixture();period(json).put("used_basis_points","10080");rejects(json,"numeric string rejected");
        json=fixture();period(json).remove("used_basis_points");rejects(json,"missing field not coerced to zero");
        json=fixture();period(json).put("used_basis_points",-1);rejects(json,"negative usage rejected");
        json=fixture();period(json).put("window_minutes",300.1);rejects(json,"fractional duration rejected");
        json=fixture();period(json).put("window_minutes",60);rejects(json,"unsupported duration rejected");
        json=fixture();period(json).put("starts_at","2026-10-18T05:00:00Z");rejects(json,"inverted period rejected");
        json=fixture();json.put("data_as_of","2026-10-17T04:00:00");rejects(json,"timezone required");
        json=fixture();json.put("coverage_complete","false");rejects(json,"boolean string rejected");
        json=fixture();json.getJSONArray("periods").put(period(json));rejects(json,"duplicate periods rejected");
        json=fixture();JSONArray groups=period(json).getJSONArray("breakdowns");groups.put(groups.getJSONObject(0));rejects(json,"duplicate dimensions rejected");
        json=fixture();JSONObject group=period(json).getJSONArray("breakdowns").getJSONObject(0);group.put("dimension","future-unknown");rejects(json,"unknown contract not guessed");
        json=fixture();group=period(json).getJSONArray("breakdowns").getJSONObject(0);group.getJSONArray("rows").put(group.getJSONArray("rows").getJSONObject(0));rejects(json,"duplicate rows rejected");
        json=fixture();period(json).put("id","bad\nname");rejects(json,"control text rejected");
        json=fixture();json.put("future_field",42);check(PlanUsageParser.parse(json.toString()).periods.size()==2,"unknown extra fields tolerated");
        System.out.println("PASS PlanUsage parser "+checks+" synthetic contract checks; no live account claim");
    }
}
