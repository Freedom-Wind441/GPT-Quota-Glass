package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import java.time.*;
import java.util.*;
import java.nio.file.*;
import org.json.*;

/** Production page and rows; explicit framework/HTTP/position fixtures, not native Android. */
public final class DateDetailTest {
    static int checks;
    static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    static Object field(Object o,String key)throws Exception{return PlanUsageUiTest.field(o,key);}
    static View view(Object o,String key)throws Exception{return (View)field(o,key);}
    static AlertDialog dialog(ActivityUsagePage p)throws Exception{return (AlertDialog)field(p,"dialog");}
    static void measure(View v,int width){v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));}
    static ActivityUsage data(int count,boolean unknown) {
        LocalDate end=LocalDate.now(ZoneOffset.UTC);List<ActivityUsage.Day> days=new ArrayList<>();
        for(int i=0;i<count;i++){
            Map<String,Double> models=new LinkedHashMap<>();
            for(int n=0;!unknown&&n<(i==0?40:2);n++)models.put("full_model_name_with_a_long_suffix_"+n, i==2?0d:.0123456789012345*(n+1));
            Double total=unknown||i==1?null:i==2?0d:.123456789012345;
            days.add(new ActivityUsage.Day(end.minusDays(i),total,unknown?Collections.emptyMap():Collections.singletonMap("model",models)));
        }
        return new ActivityUsage(Metric.USAGE,end.minusDays(count-1),end,"credits",end.atTime(12,0).toInstant(ZoneOffset.UTC).toEpochMilli(),days);
    }
    static void fresh(){QueryState.revision++;Store.pref.fire("session");View.drain();}
    static void flows()throws Exception{
        fresh();MainActivity a=new MainActivity();a.analysisMode=1;a.accountSection=1;a.activityDays=30;
        boolean[] active={true};ActivityUsagePage p=new ActivityUsagePage(a,()->active[0]);ScrollView parent=new ScrollView(a);parent.addView(p);p.onAttachedToWindow();View.drain();
        ActivityUsage data=data(30,false);SessionReadingTest.daily(data,ActivityUsageClient.Status.READY,30,System.currentTimeMillis());
        view(p,"listToggle").performClick();for(int i=0;i<4;i++)view(p,"more").performClick();
        ViewGroup rows=(ViewGroup)field(p,"days");check(rows.getChildCount()==30,"every queryable date remains reachable, including unknown and zero");
        ActivityUsageDateRow first=(ActivityUsageDateRow)rows.getChildAt(0),unknown=(ActivityUsageDateRow)rows.getChildAt(1),zero=(ActivityUsageDateRow)rows.getChildAt(2);
        check(unknown.amount.getText().toString().equals("未知")&&zero.amount.getText().toString().equals("0"),"unknown cannot become zero");
        check(PlanUsageUiTest.text(view(p,"listCaption")).contains("UTC")&&PlanUsageUiTest.text(view(p,"listCaption")).contains("积分"),"shared caption preserves units and UTC");
        check(first.getContentDescription().toString().contains("套餐用量积分")&&unknown.getStateDescription().toString().contains("未确认"),"row accessibility retains value, unit, state and action");
        measure(rows,312);int listHeight=rows.getMeasuredHeight();View[] original=new View[30];for(int i=0;i<30;i++)original[i]=rows.getChildAt(i);
        parent.scrollTo(0,650);p.getViewTreeObserver().fire();first.originY=140;first.performClick();
        AlertDialog d=dialog(p);check(d!=null&&d.title.equals("UTC "+data.end),"date row opens the shared panel for exact date");
        check(PlanUsageUiTest.text(d.view).contains("full_model_name_with_a_long_suffix_39")&&PlanUsageUiTest.text(d.view).contains("0.123456789012345"),"detail preserves all names and returned decimal precision");
        check(!PlanUsageUiTest.text(rows).contains("full_model_name"),"no model detail is inserted into the archive");
        View previous=AnalysisUiTest.named(d.view,"‹ 前一天"),next=AnalysisUiTest.named(d.view,"后一天 ›");
        measure(d.view,280);int panelHeight=d.view.getMeasuredHeight();
        for(int i=1;i<30;i++){
            previous.performClick();check(dialog(p)==d&&d.title.equals("UTC "+data.end.minusDays(i)),"continuous browsing keeps one panel");
            check(a.analysisReading.daily[1].selectedDate.equals(data.end.minusDays(i).toString())&&((ActivityUsageChart)field(p,"chart")).selectedDay().date.equals(data.end.minusDays(i)),"panel, chart and reading consume the same selected date");
            measure(d.view,280);check(d.view.getMeasuredHeight()==panelHeight&&AnalysisUiTest.named(d.view,"‹ 前一天")==previous&&AnalysisUiTest.named(d.view,"后一天 ›")==next,"panel size and navigation identities stay stable across different model counts");
        }
        check(!previous.isEnabled()&&next.isEnabled(),"oldest boundary disables previous");
        next.performClick();check(d.title.equals("UTC "+data.start.plusDays(1)),"reverse traversal remains available");
        measure(rows,312);check(rows.getMeasuredHeight()==listHeight,"browsing never expands/collapses the list");
        for(int i=0;i<30;i++)check(rows.getChildAt(i)==original[i],"existing row identity remains stable");
        // Model native focus scroll and main-summary reflow independently from the layout fixture.
        parent.scrollTo(0,600);first.originY=270;d.dismiss();p.getViewTreeObserver().draw();
        check(parent.getScrollY()==730&&a.analysisReading.daily[1].scroll==730,"pre-draw restoration compensates +80 content reflow and -50 focus scroll");
        check(p.getViewTreeObserver().preDraw.isEmpty(),"restoration listener releases after one draw");
        check(a.analysisReading.daily[1].selectedDate.equals(data.start.plusDays(1).toString()),"dismiss preserves the last viewed date");
        String selected=a.analysisReading.daily[1].selectedDate;previous.performClick();check(a.analysisReading.daily[1].selectedDate.equals(selected),"dismissed panel callback cannot change selection");
        view(p,"selectedDetails").performClick();check(dialog(p).title.equals("UTC "+selected)&&PlanUsageUiTest.text(dialog(p).view).contains("full_model_name"),"chart entry and list entry use the same detail renderer");
        AlertDialog stale=dialog(p);View staleButton=AnalysisUiTest.named(stale.view,"后一天 ›");
        p.load();ActivityUsage replacement=data(30,false);SessionReadingTest.daily(replacement,ActivityUsageClient.Status.READY,30,System.currentTimeMillis());
        check(stale.dismissed&&dialog(p)==null,"new snapshot closes stale detail");String after=a.analysisReading.daily[1].selectedDate;staleButton.performClick();check(a.analysisReading.daily[1].selectedDate.equals(after),"old snapshot callback is inert");
        first=(ActivityUsageDateRow)((ViewGroup)field(p,"days")).getChildAt(0);first.performClick();d=dialog(p);d.dismiss();check(!p.getViewTreeObserver().preDraw.isEmpty(),"normal close schedules restoration");
        check(ActivityUsageClient.callbacks.isEmpty(),"date browsing itself adds no requests");
        QueryState.revision++;Store.pref.fire("session");View.drain();p.getViewTreeObserver().draw();check(dialog(p)==null&&p.getViewTreeObserver().preDraw.isEmpty(),"identity replacement cancels stale restoration");
        p.onDetachedFromWindow();while(!ActivityUsageClient.callbacks.isEmpty())SessionReadingTest.daily(null,ActivityUsageClient.Status.NETWORK,30,System.currentTimeMillis());
        fresh();a=new MainActivity();a.analysisMode=1;a.accountSection=1;p=new ActivityUsagePage(a,()->true);p.onAttachedToWindow();View.drain();
        SessionReadingTest.daily(data(7,true),ActivityUsageClient.Status.READY,7,System.currentTimeMillis());
        check(view(p,"listToggle").getVisibility()==View.VISIBLE&&view(p,"summary").getVisibility()==View.GONE,"wholly unknown responses expose dates without fabricating a total");
        view(p,"listToggle").performClick();rows=(ViewGroup)field(p,"days");check(rows.getChildCount()==7,"all unknown dates are queryable");rows.getChildAt(4).performClick();
        check(PlanUsageUiTest.text(dialog(p).view).contains("当日总量未知")&&PlanUsageUiTest.text(dialog(p).view).contains("当日暂未提供此分项"),"unknown detail explicitly identifies missing total and breakdown");
        AlertDialog attached=dialog(p);p.onDetachedFromWindow();check(attached.dismissed&&p.getViewTreeObserver().preDraw.isEmpty(),"detach releases panel and listeners");
    }
    static void layouts()throws Exception {
        Path output=Paths.get("docs/v04213/date-trees");Files.createDirectories(output);
        for(int language:new int[]{0,1})for(int theme:new int[]{1,2})for(float scale:new float[]{1,1.5f,2})for(int width:new int[]{192,280,312,420}) {
            Store.pref.edit().putInt("language",language).putInt("theme_mode",theme).apply();MainActivity a=new MainActivity();a.getResources().getConfiguration().fontScale=scale;
            LinearLayout group=new LinearLayout(a);group.setOrientation(LinearLayout.VERTICAL);
            String[] states={"截至时未完整","完整性未确认","完整性未确认"};String[] values={"0.123457",UiStrings.t(a,"未知"),"0"};
            int[] heights=new int[3];
            for(int i=0;i<3;i++){
                ActivityUsageDateRow row=new ActivityUsageDateRow(a,"2026-10-"+(25-i),values[i],UiStrings.t(a,states[i]),"date amount status action",()->{});group.addView(row);
                measure(row,width);heights[i]=row.getMeasuredHeight();check(row.getMeasuredWidth()==width&&heights[i]>=56,"summary row respects width and target height");
                check(row.date.getMeasuredWidth()<=width&&row.amount.getMeasuredWidth()<=width,"columns reflow within narrow large-type bounds");
                check(row.date.getText().toString().equals("2026-10-"+(25-i))&&row.amount.getText().toString().equals(values[i]),"no hidden date or shortened-to-zero amount");
                row.performClick();measure(row,width);check(row.getMeasuredHeight()==heights[i],"row height never changes on detail action");
            }
            measure(group,width);
            if(scale==1&&width==312&&language==0)check(heights[0]<=64,"ordinary date row is compact without removing 48dp interaction space");
            if(width==312||width==192)Files.write(output.resolve("rows-"+language+"-"+theme+"-"+scale+"-"+width+".json"),new JSONObject().put("language",language).put("scale",scale).put("theme",theme).put("palette",new JSONObject().put("background",new ThemeColors(a).background).put("card",new ThemeColors(a).card)).put("tree",PreviewTree.tree(group)).toString(2).getBytes("UTF-8"));
        }
        Store.pref.edit().putInt("language",0).apply();
        check(ActivityUsageFormat.detail(.123456789012345,false).equals("0.123456789012345"),"detail keeps supplied precision");
        check(ActivityUsageFormat.detail(null,false).equals("—")&&ActivityUsageFormat.detail(0d,false).equals("0"),"detail zero and unknown stay distinct");
        check(ActivityUsageFormat.compact(123456789012d,true).equals("1.23457E+11")&&ActivityUsageFormat.detail(123456789012d,true).equals("123456789012"),"compact large count retains full integer in detail");
    }
    public static void main(String[] args)throws Exception{flows();layouts();System.out.println("PASS V0.42.13 dates/details "+checks+" host checks; native layout, focus, touch and TalkBack await device validation");}
}
