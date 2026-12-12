import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.*;
import com.shwan.quotaglass.data.ActivityUsageParser;
import java.time.*;

import org.json.*;

/** All objects are explicitly synthetic contracts, not captured account responses. */
public class ActivityUsageTest {
    static int checks;
    static LocalDate end = LocalDate.of(2026,10,17), start = end.minusDays(6);
    static void check(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
    static ActivityUsage parse(JSONObject o,Metric m)throws Exception{return ActivityUsageParser.parse(o.toString(),m,start,end);}
    static JSONObject usage()throws Exception{return new JSONObject("{units:'relative_units',data_freshness_ts:'2026-10-17T03:00:00Z',data:[{date:'2026-10-17',models:[{model:'synthetic-model',credits:1.25},{model:'synthetic-model',credits:0.5}],attribution:[{thread_source:'subagent',surface:'work_desktop',turn_trigger:'user',value:0.25}]},{date:'2026-10-16',models:[]}]}");}
    static JSONObject messages()throws Exception{return new JSONObject("{data:[{date:'2026-10-17',totals:{turns:9},models:[{model:'synthetic-model',turns:3}],clients:[{client_id:'CODEX_WORK_MOBILE',turns:2}]},{date:'2026-10-16',models:[{model:'synthetic-model',turns:1}]}]}");}
    static void rejects(JSONObject o,Metric m,String why)throws Exception {boolean fail=false;try{parse(o,m);}catch(Exception expected){fail=true;}check(fail,why);}
    public static void main(String[]args)throws Exception{
        ActivityUsage u=parse(usage(),Metric.USAGE);
        check(u.days.size()==7&&u.days.get(0).date.equals(end),"full requested calendar newest first");
        check(u.days.get(0).total==1.75&&u.knownTotal()==null&&!u.canSumDays(),"same-day model sum retained; unknown unit not summed across days");
        check(u.days.get(1).total==0&&u.days.get(2).total==null,"explicit empty model list is zero; absent day unknown");
        check(u.knownDays()==2,"known dates count does not count absent dates");
        check(u.units.equals("relative_units")&&u.dataAsOf!=null,"server units and as-of retained");
        check(u.days.get(0).groups.get("thread_source").get("subagent")==.25,"independent attribution not normalized to daily total");
        check(!u.days.get(1).groups.containsKey("surface"),"missing attribution stays unknown");
        check(u.days.get(0).groups.get("model").size()==1,"duplicate model label aggregation explicit");
        ActivityUsage m=parse(messages(),Metric.MESSAGES);
        check(m.knownTotal()==9&&m.days.get(1).total==null,"partial model rows cannot substitute for missing message total");
        check(m.days.get(0).groups.get("model").get("synthetic-model")==3,"message model parts retain partiality");
        check(m.days.get(0).groups.get("surface").get("CODEX_WORK_MOBILE")==2,"client counts retain source identifier");
        check(m.dataAsOf==null,"missing freshness remains unknown");
        JSONObject tools=new JSONObject("{data:[{date:'2026-10-17',skill_usage_overviews:[{skill_name:'s1',display_name:'synthetic-tool',invocation_counts:2},{skill_name:'s2',display_name:'synthetic-tool',invocation_counts:1}]},{date:'2026-10-16',skill_usage_overviews:null}]}");
        ActivityUsage t=parse(tools,Metric.SKILLS);
        check(t.knownTotal()==3&&t.days.get(1).total==null,"returned top-tool total only, null not zero");
        check(t.days.get(0).groups.get("tool").size()==1,"same display-name invocation counts sum, names never imply full coverage");
        JSONObject plugins=new JSONObject(tools.toString().replace("skill_usage_overviews","plugin_usage_overviews"));
        check(parse(plugins,Metric.PLUGINS).knownTotal()==3,"plugin contract separate metric");
        boolean immutable=false;try{u.days.get(0).groups.get("model").put("bad",1d);}catch(UnsupportedOperationException expected){immutable=true;}check(immutable,"deep immutable groups");
        immutable=false;try{u.days.clear();}catch(UnsupportedOperationException expected){immutable=true;}check(immutable,"immutable day sequence");
        JSONObject o=usage();o.getJSONArray("data").getJSONObject(0).getJSONArray("models").getJSONObject(0).put("credits","1");rejects(o,Metric.USAGE,"numeric string rejected");
        o=usage();o.getJSONArray("data").getJSONObject(0).getJSONArray("models").getJSONObject(0).put("credits",-1);rejects(o,Metric.USAGE,"negative rejected");
        o=messages();o.getJSONArray("data").getJSONObject(0).getJSONObject("totals").put("turns",1.5);rejects(o,Metric.MESSAGES,"fractional counts rejected");
        o=usage();o.getJSONArray("data").getJSONObject(0).put("date","2026-10-18");rejects(o,Metric.USAGE,"out-of-range day rejected");
        o=usage();o.getJSONArray("data").put(o.getJSONArray("data").getJSONObject(0));rejects(o,Metric.USAGE,"duplicate day rejected atomically");
        o=usage();o.put("data_freshness_ts","2026-10-17T03:00:00");rejects(o,Metric.USAGE,"offsetless freshness rejected");
        o=usage();o.put("data_freshness_ts",1234567);rejects(o,Metric.USAGE,"unknown timestamp numeric unit not guessed");
        o=usage();o.remove("units");rejects(o,Metric.USAGE,"missing daily unit rejected");
        o=usage();o.put("units","bad\u202Eunit");rejects(o,Metric.USAGE,"format control characters rejected");
        o=usage();o.getJSONArray("data").getJSONObject(0).put("models",JSONObject.NULL);
        check(parse(o,Metric.USAGE).days.get(0).total==null,"null models do not use partial attribution as total");
        o=messages();o.getJSONArray("data").getJSONObject(0).getJSONObject("totals").put("turns",JSONObject.NULL);
        check(parse(o,Metric.MESSAGES).days.get(0).total==null,"explicit null total unknown");
        o=usage();o.put("extra_future_field",true);check(parse(o,Metric.USAGE).days.get(0).total==1.75,"unrelated future fields ignored");
        check(parse(new JSONObject("{units:'relative_units',data:[]}"),Metric.USAGE).knownTotal()==null,"empty response not zero-use claim");
        ActivityUsage thirty=ActivityUsageParser.parse(usage().toString(),Metric.USAGE,end.minusDays(29),end);
        check(thirty.days.size()==30&&thirty.knownDays()==2,"30-day coverage preserves 28 missing dates");
        boolean fail=false;try{ActivityUsageParser.parse("{}",Metric.USAGE,end.minusDays(13),end);}catch(Exception e){fail=true;}check(fail,"only supported 7/30-day ranges");
        o=tools;o.getJSONArray("data").getJSONObject(0).getJSONArray("skill_usage_overviews").getJSONObject(0).put("invocation_counts",1.5);rejects(o,Metric.SKILLS,"tool count integer constraint");
        o=usage();JSONArray rows=o.getJSONArray("data").getJSONObject(0).getJSONArray("models");for(int i=0;i<129;i++)rows.put(new JSONObject("{model:'extra',credits:0}"));rejects(o,Metric.USAGE,"bounded category cardinality");
        System.out.println("PASS ActivityUsage parser "+checks+" synthetic-contract checks; no real account response");
    }
}
