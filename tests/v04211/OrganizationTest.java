package com.shwan.quotaglass;
import android.view.*;
import android.widget.*;
import com.shwan.quotaglass.core.*;
import java.time.*;
import java.util.*;

/** User paths affected by reorganizing analysis; real UI classes, explicit host fixtures. */
public final class OrganizationTest {
    static int checks;
    static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    static Object field(Object owner,String key)throws Exception{return PlanUsageUiTest.field(owner,key);}
    static View view(Object owner,String key)throws Exception{return (View)field(owner,key);}
    static void measure(View view,int width){view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));}
    static boolean action(View view,String label){if(view instanceof TextView&&((TextView)view).getText().toString().equals(label)){view.performClick();return true;}if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)if(action(((ViewGroup)view).getChildAt(i),label))return true;return false;}
    public static void main(String[]args)throws Exception{
        Store.pref.edit().putInt("language",0).apply();
        MainActivity a=new MainActivity();a.activityMetric=1;
        ActivityUsagePage daily=new ActivityUsagePage(a,()->true);daily.onAttachedToWindow();View.drain();
        SessionReadingTest.daily(ActivityUsageUiTest.data(ActivityUsage.Metric.MESSAGES,7),ActivityUsageClient.Status.READY,7,System.currentTimeMillis());
        check(view(daily,"days").getVisibility()==View.GONE&&view(daily,"listToggle").getVisibility()==View.VISIBLE,"full date archive is available without occupying the initial result");
        check(PlanUsageUiTest.text(view(daily,"composition")).contains("synthetic-message-model"),"selected date composition is visible directly after the chart");
        View first=((ViewGroup)view(daily,"composition")).getChildAt(0);daily.refreshClock();
        check(((ViewGroup)view(daily,"composition")).getChildAt(0)==first,"clock preserves existing selected composition views");
        view(daily,"listToggle").performClick();
        check(view(daily,"days").getVisibility()==View.VISIBLE&&((ViewGroup)view(daily,"days")).getChildCount()>0,"date archive opens with original detail rows");
        view(daily,"listToggle").performClick();check(view(daily,"days").getVisibility()==View.GONE&&ActivityUsageClient.callbacks.isEmpty(),"archive collapse does not request network");
        SessionReadingTest.call(daily,"explain");check(a.infoBody.contains("上次成功读取")&&a.infoBody.contains("00:00"),"secondary explanation retains exact read time and UTC boundaries");
        GlassSegmentedControl ranges=(GlassSegmentedControl)field(daily,"ranges");ranges.getChildAt(1).performClick();View.drain();
        check(a.activityDays==30&&ActivityUsageClient.callbacks.size()==1,"existing range slider commits selected range and requests only that metric");
        SessionReadingTest.daily(ActivityUsageUiTest.data(ActivityUsage.Metric.MESSAGES,30),ActivityUsageClient.Status.READY,30,System.currentTimeMillis());
        check(view(daily,"days").getVisibility()==View.GONE,"new range starts with its own archive state");
        ranges.getChildAt(0).performClick();View.drain();check(ActivityUsageClient.callbacks.isEmpty(),"switching back reuses valid cache");
        for(float scale:new float[]{1,1.5f,2})for(int width:new int[]{240,312,420}){
            a.getResources().getConfiguration().fontScale=scale;measure(daily,width);
            LinearLayout filters=(LinearLayout)ranges.getParent();
            check(filters.getOrientation()==(width<280*scale?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL),"filter reflows at narrow width and large type");
            check(ranges.getMeasuredWidth()<=width&&view(daily,"metricButton").getMeasuredWidth()<=width,"filter keeps both controls within available width");
        }
        daily.onDetachedFromWindow();
        a.getResources().getConfiguration().fontScale=1;
        PlanUsagePage plan=new PlanUsagePage(a,()->true);plan.onAttachedToWindow();View.drain();
        long now=System.currentTimeMillis();Map<String,Map<String,Double>> groups=new LinkedHashMap<>();groups.put("model",Collections.singletonMap("composition-model",12000d));
        PlanUsage.Period period=new PlanUsage.Period("period","fixture",300,now-180000,now+180000,false,15000d,groups);
        PlanUsage snapshot=new PlanUsage(now,now-300000,true,false,null,Arrays.asList(period));
        SessionReadingTest.plan(snapshot,PlanUsageClient.Status.READY);
        check(view(plan,"periods").getVisibility()==View.GONE&&PlanUsageUiTest.text(view(plan,"composition")).contains("120%"),"period composition retains original denominator and values above 100%");
        check(PlanUsageUiTest.text(view(plan,"summary")).contains("150%"),"latest period total is not normalized or mixed with other periods");
        view(plan,"listToggle").performClick();check(view(plan,"periods").getVisibility()==View.VISIBLE,"full period archive remains reachable");
        SessionReadingTest.call(plan,"explain");check(a.infoBody.contains("覆盖起点")&&a.infoBody.contains("上次成功读取"),"period coverage origin and read time move to the secondary explanation");
        first=((ViewGroup)view(plan,"composition")).getChildAt(0);plan.refreshClock();check(((ViewGroup)view(plan,"composition")).getChildAt(0)==first,"period clock preserves composition views");plan.onDetachedFromWindow();
        QuotaHistoryStore.samples.clear();for(int i=0;i<3;i++)QuotaHistoryStore.samples.add(new QuotaHistory.Sample(com.shwan.quotaglass.data.LegacyQuotaMapper.id(1),now-(3-i)*60000,now+3600000,18000,.9-i*.1,QuotaSnapshot.Source.ACCOUNT_API));
        a.analysisMode=0;QuotaAnalysisPage local=new QuotaAnalysisPage(a);local.onAttachedToWindow();View.drain();
        check(view(local,"cycleBody").getVisibility()==View.GONE,"local cycle review defaults to a secondary section");
        view(local,"cycleToggle").performClick();check(view(local,"cycleBody").getVisibility()==View.VISIBLE&&((ViewGroup)view(local,"cycles")).getChildCount()>0,"cycle and observation drill-down remain reachable");
        check(action(local,"查看原始记录")&&a.switchedTab==1,"raw-record entry routes to existing Records tab");
        local.onDetachedFromWindow();
        System.out.println("PASS V0.42.11 organization "+checks+" user-path checks; host fixtures, no native rendering claim");
    }
}
