package com.shwan.quotaglass;
import android.view.*;
import android.widget.*;
import android.app.AlertDialog;
import android.graphics.Canvas;
import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import com.shwan.quotaglass.data.ActivityUsageParser;
import java.time.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class ActivityUsageUiTest {
    static int checks;
    static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    static Object field(Object target,String name)throws Exception{return PlanUsageUiTest.field(target,name);}
    static View named(View view,String text){return AnalysisUiTest.named(view,text);}
    static String text(View view){return PlanUsageUiTest.text(view);}
    static ActivityUsageClient.Outcome outcome(ActivityUsageClient.Status status,ActivityUsage data,Metric metric){
        LocalDate end=LocalDate.now(ZoneOffset.UTC);
        return new ActivityUsageClient.Outcome(status,data,Store.pref.getString(QuotaHistoryStore.ACCOUNT,""),QueryState.revision,
                metric,end.minusDays(6),end,ActivityUsageClient.Phase.COMPLETE,status==ActivityUsageClient.Status.READY?200:503,40,System.currentTimeMillis());
    }
    static void complete(ActivityUsageClient.Outcome outcome){ActivityUsageClient.callbacks.remove(0).accept(outcome);View.drain();}
    static ActivityUsage data(Metric metric,int days)throws Exception{
        LocalDate end=LocalDate.now(ZoneOffset.UTC);
        String row=metric==Metric.USAGE?"models:[{model:'synthetic-model-a',credits:0.01}],attribution:[{thread_source:'subagent',surface:'work_desktop',turn_trigger:'user',value:0.005}]"
                :metric==Metric.MESSAGES?"models:[{model:'synthetic-message-model',turns:3}],totals:{turns:9}":"skill_usage_overviews:[{display_name:'synthetic-tool',invocation_counts:2}]";
        String raw="{units:'relative_units',data:[{date:'"+end+"',"+row+"}]}";
        return ActivityUsageParser.parse(raw,metric,end.minusDays(days-1),end);
    }
    static void metric(ActivityUsagePage page,int index)throws Exception{
        ((View)field(page,"metricButton")).performClick();((AlertDialog)field(page,"dialog")).select(index);View.drain();
    }
    public static void main(String[]args)throws Exception{
        MainActivity activity=new MainActivity();AtomicBoolean active=new AtomicBoolean(true);
        ActivityUsagePage page=new ActivityUsagePage(activity,active::get);page.onAttachedToWindow();
        check(ActivityUsageClient.callbacks.isEmpty(),"construction and attach never auto-fetch");
        page.load();page.load();check(ActivityUsageClient.callbacks.size()==1,"tap de-duplicated");
        check(!((TextView)field(page,"fetch")).isEnabled(),"read disabled while loading");
        ActivityUsage usage=data(Metric.USAGE,7);complete(outcome(ActivityUsageClient.Status.READY,usage,Metric.USAGE));
        check(text(page).contains("UTC "+usage.start)&&text(page).contains("1/7"),"actual returned range and partial known dates");
        check(text(page).contains("0.01")&&!text(page).contains("0.0%"),"small positive daily usage retains useful precision without quota percent");
        check(text(page).contains("服务端未提供更新时间")&&text(page).contains("relative_units"),"unknown freshness and source unit explicit");
        check(text(page).contains("当日总量未知"),"missing dates have unknown text alternatives");
        named(page,"查看分项").performClick();check(text(page).contains("synthetic-model-a"),"day model expanded on demand");
        ((View)field(page,"grouping")).performClick();((AlertDialog)field(page,"dialog")).select(1);View.drain();
        check(text(page).contains("子智能体")&&text(page).contains("不补齐到总量"),"feature values retain partial denominator");
        ((GlassSegmentedControl)field(page,"ranges")).getChildAt(1).performClick();
        check(text(page).contains("上次读取范围")&&text(page).contains("1/7"),"selecting 30 days never relabels old seven-day result");
        check(ActivityUsageClient.callbacks.isEmpty(),"range and dimension switches have no network side effects");
        page.load();complete(outcome(ActivityUsageClient.Status.NETWORK,null,Metric.USAGE));
        check(text(page).contains("仍显示上次成功")&&text(page).contains("relative_units"),"failure preserves old data and range");
        named(page,"读取状态").performClick();
        check(activity.infoBody.contains("HTTP 503")&&!activity.infoBody.contains("synthetic-model-a")&&!activity.infoBody.contains(Store.pref.getString(QuotaHistoryStore.ACCOUNT,"empty-fixture-owner")),"diagnostic fixed metadata excludes model and owner");
        metric(page,1);check(!text(page).contains("synthetic-model-a")&&text(page).contains("尚未读取此项"),"metric switch cannot borrow other result");
        page.load();metric(page,2);complete(outcome(ActivityUsageClient.Status.READY,data(Metric.MESSAGES,30),Metric.MESSAGES));
        check(!text(page).contains("synthetic-message-model")&&text(page).contains("技能使用"),"in-flight message result cannot render as skill result");
        metric(page,1);check(text(page).contains("9 轮次")&&text(page).contains("不代表普通聊天消息"),"cached message result resumes with correct units");
        metric(page,2);page.load();complete(outcome(ActivityUsageClient.Status.READY,data(Metric.SKILLS,30),Metric.SKILLS));
        check(text(page).contains("前10项")&&((View)field(page,"grouping")).getVisibility()==View.GONE,"tool list limited coverage and no irrelevant grouping");
        named(page,"查看分项").performClick();check(text(page).contains("synthetic-tool"),"skill tool display-name breakdown");
        ((View)field(page,"more")).performClick();
        check(((LinearLayout)field(page,"days")).getChildCount()==14,"daily cards page in batches of seven");
        page.load();ActivityUsageClient.Outcome late=outcome(ActivityUsageClient.Status.READY,data(Metric.SKILLS,30),Metric.SKILLS);
        Store.pref.edit().putString(QuotaHistoryStore.ACCOUNT,"changed-account").apply();QueryState.revision++;Store.pref.fire(QuotaHistoryStore.ACCOUNT);complete(late);
        check(!text(page).contains("synthetic-tool")&&((java.util.Map<?,?>)field(page,"results")).isEmpty(),"account change clears all metric caches and rejects callback");
        page.load();complete(outcome(ActivityUsageClient.Status.UNSUPPORTED,null,Metric.SKILLS));
        check(text(page).contains("暂不能读取")&&!text(page).contains("0 次"),"unsupported does not fabricate zero");
        active.set(false);page.load();check(ActivityUsageClient.callbacks.isEmpty(),"hidden owner cannot fetch");active.set(true);
        page.load();page.onDetachedFromWindow();complete(outcome(ActivityUsageClient.Status.READY,usage,Metric.USAGE));
        check(((java.util.Map<?,?>)field(page,"results")).isEmpty(),"detach rejects late receipt and releases data");
        MainActivity host=new MainActivity();AccountUsagePage wrapper=new AccountUsagePage(host,()->true);
        Object plan=field(wrapper,"plan");((GlassSegmentedControl)field(wrapper,"sections")).getChildAt(1).performClick();
        check(host.accountSection==1&&((View)plan).getVisibility()==View.GONE,"account subsection navigation");
        ((GlassSegmentedControl)field(wrapper,"sections")).getChildAt(0).performClick();
        check(field(wrapper,"plan")==plan&&ActivityUsageClient.callbacks.isEmpty(),"return preserves period owner without fetch");
        ActivityUsageChart chart=(ActivityUsageChart)field(page,"chart");chart.data(usage);chart.width=360;chart.height=200;Canvas canvas=new Canvas();chart.onDraw(canvas);
        int bars=0,lines=0;for(int i=0;i<canvas.commands.length();i++) {String kind=canvas.commands.getJSONObject(i).getString("kind");if(kind.equals("selection"))bars++;if(kind.equals("line"))lines++;}
        check(bars==1&&lines==9,"one positive bar, six unknown marks and three grid lines");
        check(!chart.onTouchEvent(new MotionEvent(0,60,50)),"overview chart leaves gestures to page");
        check(ActivityUsageChart.format(.005).equals("0.005")&&!ActivityUsageChart.format(.0000001).equals("0"),"small-unit axes never round positive scales to zero");
        java.nio.file.Path captures=java.nio.file.Paths.get("docs/v0423/chart-commands");java.nio.file.Files.createDirectories(captures);
        for(int count:new int[]{7,30})for(int width:new int[]{240,360})for(float scale:new float[]{1,2}){
            java.util.List<ActivityUsage.Day> dayRows=new java.util.ArrayList<>();LocalDate end=LocalDate.now(ZoneOffset.UTC);
            for(int i=0;i<count;i++)dayRows.add(new ActivityUsage.Day(end.minusDays(i),i%5==0?null:i%4==0?0d:(count-i)/1000d,java.util.Collections.emptyMap()));
            ActivityUsage sample=new ActivityUsage(Metric.USAGE,end.minusDays(count-1),end,"synthetic_relative_units",null,dayRows);
            chart.getResources().getDisplayMetrics().scaledDensity=scale;chart.width=width;chart.height=scale==1?180:225;chart.data(sample);Canvas commands=new Canvas();chart.onDraw(commands);
            float lastRight=-1;int drawn=0;
            for(int i=0;i<commands.commands.length();i++){
                org.json.JSONObject command=commands.commands.getJSONObject(i);org.json.JSONArray a=command.getJSONArray("args");
                if(command.getString("kind").equals("text")&&a.getString(0).contains("/")){
                    float x=(float)a.getDouble(1),size=(float)command.getDouble("size"),half=a.getString(0).length()*size*.55f/2;
                    check(x-half>=lastRight&&x+half<=width,"date tick labels ordered and inside chart");lastRight=x+half;
                }
                if(command.getString("kind").equals("selection"))drawn++;
            }
            check(drawn>0,"7/30-day bars render in narrow/wide and large-type fixtures");
            java.nio.file.Files.write(captures.resolve("daily-"+count+"-"+width+"-"+scale+".json"),commands.commands.toString().getBytes("UTF-8"));
        }
        System.out.println("PASS ActivityUsage UI "+checks+" explicit framework/callback checks; no native rendering claim");
    }
}
