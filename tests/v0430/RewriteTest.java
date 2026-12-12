package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import com.shwan.quotaglass.core.*;
import java.time.*;
import java.util.*;

/** Observable reading/selection contracts, real production pages with explicit framework fixtures. */
public final class RewriteTest {
    static int checks;
    static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    static Object field(Object o,String n)throws Exception{return PlanUsageUiTest.field(o,n);}
    static View view(Object o,String n)throws Exception{return (View)field(o,n);}
    static boolean contains(View root,View target) { if(root==target)return true; if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++)if(contains(((ViewGroup)root).getChildAt(i),target))return true;return false; }
    static String text(View v){return PlanUsageUiTest.text(v);}
    static ActivityUsage sample(int n) {
        LocalDate end=LocalDate.now(ZoneOffset.UTC);List<ActivityUsage.Day> days=new ArrayList<>();
        for(int i=0;i<n;i++) {
            Map<String,Double> models=new LinkedHashMap<>();
            models.put("full-long-model-alpha",1d);models.put("full-long-model-beta",2d);
            models.put("full-long-model-gamma",3d);models.put("full-long-model-delta",4d);
            days.add(new ActivityUsage.Day(end.minusDays(n-1-i),i==0?null:10d,Collections.singletonMap("model",models)));
        }
        return new ActivityUsage(ActivityUsage.Metric.USAGE,end.minusDays(n-1),end,"percent",null,days);
    }
    static ActivityUsagePage daily(MainActivity a)throws Exception {
        a.analysisMode=1;a.accountSection=1;
        ActivityUsagePage p=new ActivityUsagePage(a,()->true);p.onAttachedToWindow();View.drain();
        SessionReadingTest.daily(sample(7),ActivityUsageClient.Status.READY,7,System.currentTimeMillis());return p;
    }
    public static void main(String[]args)throws Exception {
        MainActivity a=new MainActivity();
        switch(args[0]) {
        case "default": {
            // Match the production Activity's fresh-start state; Android itself is a host fixture.
            a.analysisMode=1;a.accountSection=1;a.activityMetric=0;
            QuotaAnalysisPage p=new QuotaAnalysisPage(a);p.onAttachedToWindow();View.drain();
            View choice=AnalysisUiTest.named(p,"账户 · 每日用量 ›");
            check(choice!=null,"fresh analysis page identifies account daily usage");
            check(view(p,"localBody").getVisibility()==View.GONE && view(p,"accountPage").getVisibility()==View.VISIBLE,"daily account view is the visible source");
            choice.performClick();AlertDialog d=(AlertDialog)field(p,"activeDialog");d.select(5);View.drain();
            check(a.analysisMode==0 && AnalysisUiTest.named(p,"本机 · 观测消耗 ›")!=null,"user may still switch to local analysis");
            view(p,"sources").performClick();d=(AlertDialog)field(p,"activeDialog");d.select(0);View.drain();
            check(a.analysisMode==1 && a.accountSection==1 && a.activityMetric==0,"user may return to daily usage");
            p.onDetachedFromWindow();break;
        }
        case "source": {
            QuotaAnalysisPage p=new QuotaAnalysisPage(a);p.onAttachedToWindow();View.drain();
            View choice=AnalysisUiTest.named(p,"本机 · 观测消耗 ›");check(choice!=null,"one visible analysis-object entry identifies the active source");
            choice.performClick();AlertDialog d=(AlertDialog)field(p,"activeDialog");
            check(d!=null&&d.items.length==7,"all existing account metrics and local views remain reachable");
            d.select(0);View.drain();check(a.analysisMode==1&&a.accountSection==1&&a.activityMetric==0,"choosing account daily usage commits source and metric together");
            p.onDetachedFromWindow();break;
        }
        case "cancel": {
            QuotaAnalysisPage p=new QuotaAnalysisPage(a);p.onAttachedToWindow();View.drain();
            view(p,"sources").performClick();AlertDialog d=(AlertDialog)field(p,"activeDialog");d.dismiss();d.select(0);View.drain();
            check(a.analysisMode==0,"dismissed analysis-object chooser cannot commit a queued stale selection");p.onDetachedFromWindow();break;
        }
        case "readout": {
            ActivityUsagePage p=daily(a);
            check(((TextView)view(p,"summary")).getText().toString().equals("10"),"main readout shows selected-day value even when cross-day total is forbidden");
            check(!text(p).contains("暂不合计"),"sum restriction is not presented as the headline result");
            java.lang.reflect.Method choose=p.getClass().getDeclaredMethod("selectDate",LocalDate.class);choose.setAccessible(true);choose.invoke(p,sample(7).start);
            check(((TextView)view(p,"summary")).getText().toString().equals("—"),"selecting an unknown day never retains previous numeric readout");
            p.onDetachedFromWindow();break;
        }
        case "concise": {
            ActivityUsagePage p=daily(a);String basis=text(view(p,"basis"));
            check(!basis.contains("完整性未确认"),"daily visible summary omits explanatory completeness text");
            java.lang.reflect.Method choose=p.getClass().getDeclaredMethod("selectDate",LocalDate.class);choose.setAccessible(true);choose.invoke(p,sample(7).start);
            check(((TextView)view(p,"summary")).getText().toString().equals("—"),"unknown daily value uses a dash, not zero or explanatory text");
            check(AnalysisUiTest.named(p,"数据说明")==null,"unnecessary explanation control is removed");
            p.onDetachedFromWindow();break;
        }
        case "activity-a11y": {
            LocalDate end=LocalDate.now(ZoneOffset.UTC);
            List<ActivityUsage.Day> days=Arrays.asList(
                new ActivityUsage.Day(end.minusDays(2),0d,Collections.emptyMap()),
                new ActivityUsage.Day(end.minusDays(1),null,Collections.emptyMap()),
                new ActivityUsage.Day(end,3d,Collections.emptyMap()));
            ActivityUsage data=new ActivityUsage(ActivityUsage.Metric.USAGE,end.minusDays(2),end,"credits",null,days);
            int[] details={0};ActivityUsageChart chart=new ActivityUsageChart(a,d->{},()->details[0]++);chart.data(data,null);
            chart.select(end.minusDays(1));check(chart.getStateDescription().toString().contains("当日总量未知"),"account unknown is explicitly spoken");
            chart.select(end.minusDays(2));check(chart.getStateDescription().toString().contains("0 套餐用量积分"),"account zero retains its unit");
            chart.performClick();check(details[0]==1,"account chart accessible action opens the chosen detail");break;
        }
        case "composition": {
            ActivityUsagePage p=daily(a);ViewGroup c=(ViewGroup)view(p,"composition");
            check(c.getChildCount()<=3,"overview limits model breakdown to three rows");
            view(p,"selectedDetails").performClick();AlertDialog d=(AlertDialog)field(p,"dialog");
            check(text(d.view).contains("full-long-model-alpha")&&text(d.view).contains("full-long-model-delta"),"complete detail keeps all model names and values");
            d.dismiss();p.onDetachedFromWindow();break;
        }
        case "local": {
            QuotaHistoryStore.samples.clear();QuotaAnalysisPage p=new QuotaAnalysisPage(a);p.onAttachedToWindow();View.drain();
            check(view(p,"localResults").getVisibility()==View.VISIBLE,"empty local analysis retains a stable result region");
            check(view(p,"chart").getVisibility()==View.GONE,"no valid differences means no fabricated full-size chart");
            check(text(p).contains("尚无可比较的消耗"),"empty state explains missing comparison rather than showing zero");
            p.onDetachedFromWindow();break;
        }
        case "local-a11y": {
            AnalysisUiTest.seed(System.currentTimeMillis());
            QuotaAnalysisPage p=new QuotaAnalysisPage(a);p.onAttachedToWindow();View.drain();
            QuotaAnalysis.Result result=(QuotaAnalysis.Result)field(p,"result");
            java.lang.reflect.Method choose=p.getClass().getDeclaredMethod("select",int.class);choose.setAccessible(true);
            int found=-1;for(int i=0;i<result.days.size();i++)if(!Double.isNaN(result.days.get(i).consumed)){found=i;break;}
            check(found>=0,"fixture has comparable local consumption");choose.invoke(p,found);
            View chart=view(p,"chart");String state=chart.getStateDescription().toString();
            String displayed=((TextView)view(p,"summary")).getText().toString();
            check(state.contains(displayed.replace("≥", "").trim()) && state.contains("至少"),"chart accessible state speaks the selected lower bound");
            check(state.contains("5H") && state.contains("个百分点") && state.contains("观测不完整"),"chart accessible state includes window, unit and partial status");
            QuotaAnalysis.Day day=result.days.get(found);
            java.lang.reflect.Field amount=QuotaAnalysis.Day.class.getDeclaredField("consumed"), partial=QuotaAnalysis.Day.class.getDeclaredField("partial");
            amount.setAccessible(true);partial.setAccessible(true);double old=day.consumed;boolean oldPartial=day.partial;
            amount.setDouble(day,0);partial.setBoolean(day,false);choose.invoke(p,found);
            check(chart.getStateDescription().toString().contains("0 个百分点") && !chart.getStateDescription().toString().contains("至少"),"exact zero has numeric unit and is not a lower bound");
            amount.setDouble(day,Double.NaN);choose.invoke(p,found);
            check(chart.getStateDescription().toString().contains("未知") && !chart.getStateDescription().toString().contains("0 个百分点"),"unknown is spoken explicitly and never replaced with zero");
            amount.setDouble(day,0.001);partial.setBoolean(day,true);choose.invoke(p,found);
            check(chart.getStateDescription().toString().contains("大于 0 个百分点"),"small positive lower bound is not falsely stated as an exact zero");
            java.lang.reflect.Field duration=QuotaAnalysis.Result.class.getDeclaredField("duration");duration.setAccessible(true);
            long oldDuration=result.duration;duration.setLong(result,90);choose.invoke(p,found);
            check(chart.getStateDescription().toString().contains("90秒"),"non-minute quota windows retain their true duration");
            duration.setLong(result,oldDuration);amount.setDouble(day,old);partial.setBoolean(day,oldPartial);
            choose.invoke(p,0);chart.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,null);
            check(chart.announcementCount == 1 && chart.getStateDescription().equals(chart.announcement), "selection action announces current day once");
            check(chart.announcement.toString().contains(((TextView)view(p,"selectedValue")).getText().toString()), "announcement follows the same selected day");
            p.onDetachedFromWindow();break;
        }
        case "local-review": {
            QuotaHistoryStore.samples.clear();QuotaAnalysisPage p=new QuotaAnalysisPage(a);p.onAttachedToWindow();View.drain();
            view(p,"sources").performClick();((AlertDialog)field(p,"activeDialog")).select(6);View.drain();
            check(text(p).contains("暂无周期记录"),"local period review explains an empty archive instead of leaving an empty body");p.onDetachedFromWindow();break;
        }
        case "percent": {
            a.analysisMode=1;PlanUsagePage p=new PlanUsagePage(a,()->true);p.onAttachedToWindow();View.drain();
            long now=System.currentTimeMillis();PlanUsage.Period cycle=new PlanUsage.Period("cycle","fixture",300,now-3600000,now+3600000,false,10015.123d,Collections.emptyMap());
            SessionReadingTest.plan(new PlanUsage(now,now-7200000,true,true,null,Arrays.asList(cycle)),PlanUsageClient.Status.READY);
            String v=((TextView)view(p,"summary")).getText().toString();
            check(!v.contains("约≈")&&!v.contains("≈≈"),"one approximation mark regardless of server approximation and display rounding");
            check(v.contains("100.2"),"values above 100 percent are retained");p.onDetachedFromWindow();break;
        }
        case "plot": {
            ActivityUsageChart p=new ActivityUsageChart(a,d->{},()->{});p.data(sample(7),null);
            check(!p.legend().toString().contains("full-long-model"),"default trend is total-only, without dense model legend");break;
        }
        case "archive": {
            ActivityUsagePage p=daily(a);ViewGroup rows=(ViewGroup)view(p,"days");View row=rows.getChildAt(0);
            view(p,"listToggle").performClick();
            check(!contains(p,view(p,"days")),"full date archive opens outside the long reading page");
            AlertDialog d=(AlertDialog)field(p,"dialog");check(d!=null&&text(d.view).contains(sample(7).start.toString()),"archive panel exposes unknown dates too");
            d.dismiss();check(rows.getChildAt(0)==row&&ActivityUsageClient.callbacks.isEmpty(),"opening/closing archive retains row identity and makes no request");p.onDetachedFromWindow();break;
        }
        default:throw new IllegalArgumentException(args[0]);
        }
        System.out.println("PASS V0.43.0 "+args[0]+": "+checks+" behavioral checks; explicit host fixtures");
    }
}
