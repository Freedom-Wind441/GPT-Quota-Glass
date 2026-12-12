package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import com.shwan.quotaglass.core.*;
import java.time.*;
import java.util.*;

public final class ContinuityTest {
    static int checks;
    static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    static Object field(Object o,String n)throws Exception{return PlanUsageUiTest.field(o,n);}
    static View view(Object o,String n)throws Exception{return (View)field(o,n);}
    static String text(View v){return PlanUsageUiTest.text(v);}
    static void choose(ActivityUsagePage p,LocalDate d)throws Exception{
        java.lang.reflect.Method m=p.getClass().getDeclaredMethod("selectDate",LocalDate.class);m.setAccessible(true);m.invoke(p,d);
    }
    static void measure(View v,int w){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));}
    public static void main(String[]args)throws Exception {
        MainActivity a=new MainActivity();a.analysisMode=1;a.accountSection=1;
        ActivityUsagePage p=new ActivityUsagePage(a,()->true);p.onAttachedToWindow();View.drain();
        check(ActivityUsageClient.callbacks.size()==1,"entry reads only one selected metric");
        ActivityUsage seven=RewriteTest.sample(7);SessionReadingTest.daily(seven,ActivityUsageClient.Status.READY,7,System.currentTimeMillis());
        View first=((ViewGroup)view(p,"composition")).getChildAt(0);View summary=view(p,"summary");
        AnalysisSession session=AnalysisSession.get(a);long before=session.daily(ActivityUsage.Metric.USAGE,7).readAt;
        for(int i=0;i<30;i++){p.refreshClock();p.activate();}
        check(((ViewGroup)view(p,"composition")).getChildAt(0)==first&&view(p,"summary")==summary,"clock and valid cache preserve readout/composition views");
        check(ActivityUsageClient.callbacks.isEmpty(),"clock and repeated activation reuse fresh cache");
        p.load();p.load();check(ActivityUsageClient.callbacks.size()==1,"manual refresh joins an identical flight");
        check(((TextView)summary).getText().toString().equals("10"),"refresh keeps the previous readout visible");
        SessionReadingTest.daily(null,ActivityUsageClient.Status.NETWORK,7,System.currentTimeMillis());
        check(session.daily(ActivityUsage.Metric.USAGE,7).data==seven&&session.daily(ActivityUsage.Metric.USAGE,7).readAt==before,"refresh failure preserves exact result and success time");
        check(((TextView)summary).getText().toString().equals("10"),"failure keeps usable reading");
        List<ActivityUsage.Day> rows=new ArrayList<>(seven.days);
        rows.set(1,new ActivityUsage.Day(rows.get(1).date,0d,Collections.emptyMap()));
        rows.set(2,new ActivityUsage.Day(rows.get(2).date,.000000001d,Collections.emptyMap()));
        ActivityUsage precise=new ActivityUsage(seven.metric,seven.start,seven.end,seven.units,null,rows);
        p.load();SessionReadingTest.daily(precise,ActivityUsageClient.Status.READY,7,System.currentTimeMillis());
        choose(p,precise.start.plusDays(1));check(((TextView)summary).getText().toString().equals("0"),"real zero remains numeric zero");
        choose(p,precise.start.plusDays(2));String tiny=((TextView)summary).getText().toString();
        check(!tiny.equals("0")&&!tiny.equals("—"),"small positive remains distinguishable");
        choose(p,precise.start);check(((TextView)summary).getText().toString().equals("—"),"unknown is not zero");
        choose(p,precise.end);view(p,"selectedDetails").performClick();AlertDialog old=(AlertDialog)field(p,"dialog");
        View staleNext=AnalysisUiTest.named(old.view,"后一天 ›");p.load();SessionReadingTest.daily(RewriteTest.sample(7),ActivityUsageClient.Status.READY,7,System.currentTimeMillis());
        check(old.dismissed&&(AlertDialog)field(p,"dialog")==null,"new snapshot closes stale detail");
        String selected=a.analysisReading.daily[0].selectedDate;staleNext.performClick();check(selected.equals(a.analysisReading.daily[0].selectedDate),"dismissed detail callbacks cannot change current selection");
        SessionReadingTest.range(p,30);View.drain();check(ActivityUsageClient.callbacks.size()==1&&!((TextView)summary).getText().toString().equals("10"),"uncached range never displays old range values under new filter");
        SessionReadingTest.daily(RewriteTest.sample(30),ActivityUsageClient.Status.READY,30,System.currentTimeMillis());
        SessionReadingTest.range(p,7);View.drain();check(ActivityUsageClient.callbacks.isEmpty(),"range round trip reuses its own fresh snapshot");
        for(int lang:new int[]{0,1})for(float scale:new float[]{1,1.5f,2})for(int width:new int[]{240,312,420}) {
            Store.pref.edit().putInt("language",lang).apply();a.getResources().getConfiguration().fontScale=scale;
            a.getResources().getDisplayMetrics().scaledDensity=scale;measure(p,width);
            check(summary.getMeasuredWidth()<=width&&view(p,"ranges").getMeasuredWidth()<=width,"readout/range stay within measured width under language and scale variation");
        }
        Store.pref.edit().putInt("language",0).apply();p.onDetachedFromWindow();
        check(((Set<?>)field(session,"observers")).isEmpty(),"detach releases session observers");
        a.getResources().getConfiguration().fontScale=1;
        a.planWindow=0;PlanUsagePage plans=new PlanUsagePage(a,()->true);plans.onAttachedToWindow();View.drain();
        long now=System.currentTimeMillis();List<PlanUsage.Period> cycles=Arrays.asList(
                new PlanUsage.Period("old","fixture",300,now-7200000,now-3600000,true,1250d,Collections.emptyMap()),
                new PlanUsage.Period("new","fixture",300,now-1800000,now+1800000,false,2500d,Collections.emptyMap()));
        SessionReadingTest.plan(new PlanUsage(now,null,true,false,null,cycles),PlanUsageClient.Status.READY);
        check(((TextView)view(plans,"summary")).getText().toString().equals("25%"),"period view initially selects latest matching window");
        view(plans,"listToggle").performClick();ViewGroup periods=(ViewGroup)view(plans,"periods");
        Object firstRow=((Map<?,?>)field(plans,"rows")).get("old");view(firstRow,"header").performClick();
        check(((TextView)view(plans,"summary")).getText().toString().equals("12.5%"),"choosing historical period changes main readout without mixing cycles");
        check(text(view(plans,"basis")).contains("周期已结束")&&PlanUsageClient.callbacks.isEmpty(),"historical state is current-time aware and selection makes no request");
        plans.onDetachedFromWindow();
        System.out.println("PASS V0.43.0 continuity "+checks+" behavior/layout-model checks; no native/GPU claim");
    }
}
