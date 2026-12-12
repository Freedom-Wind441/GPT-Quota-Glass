package com.shwan.quotaglass;
import android.view.*;
import android.widget.*;
import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import java.util.*;

public final class HierarchyTest {
 static int checks;
 static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
 static Object field(Object o,String key)throws Exception{return PlanUsageUiTest.field(o,key);}
 static View view(Object o,String key)throws Exception{return (View)field(o,key);}
 static int visibleText(View v,String text){if(v.getVisibility()==View.GONE)return 0;int n=v instanceof TextView&&((TextView)v).getText().toString().equals(text)?1:0;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)n+=visibleText(((ViewGroup)v).getChildAt(i),text);return n;}
 static void measure(View v,int width){v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));}
 public static void main(String[]args)throws Exception{
  MainActivity a=new MainActivity();ActivityUsagePage p=new ActivityUsagePage(a,()->true);p.onAttachedToWindow();View.drain();
  check(view(p,"overview").getVisibility()==View.GONE&&view(p,"grouping").getVisibility()==View.GONE,"unread hides meaningless totals/chart/grouping");
  check(view(p,"fetch").getVisibility()==View.VISIBLE&&"theme:primary".equals(view(p,"fetch").getTag()),"clear first primary operation");
  check(view(p,"diagnostics").getVisibility()==View.GONE,"diagnostics only after a read attempt");
  p.load();SessionReadingTest.daily(ActivityUsageUiTest.data(Metric.USAGE,7),ActivityUsageClient.Status.READY,7,1234);
  check(view(p,"fetch").getVisibility()==View.GONE&&view(p,"refresh").getVisibility()==View.VISIBLE,"loaded result uses lighter manual refresh");
  check(((TextView)view(p,"overviewTitle")).getText().toString().contains("套餐日用量")&&((TextView)view(p,"basis")).getText().toString().contains("有数值日期"),"overview joins metric range and coverage");
  check(visibleText(p,"查看分项")==0,"no repeated full-width breakdown buttons");
  LinearLayout cards=(LinearLayout)field(p,"days");View first=cards.getChildAt(0);View header=first;
  check(header instanceof ActivityUsageDateRow&&header.isClickable(),"whole day header opens details");header.performClick();
  check(PlanUsageUiTest.text(((android.app.AlertDialog)field(p,"dialog")).view).contains("synthetic-model-a"),"row click retains the existing breakdown action");
  p.load();SessionReadingTest.daily(null,ActivityUsageClient.Status.NETWORK,7,2345);
  check(view(p,"overview").getVisibility()==View.VISIBLE&&PlanUsageUiTest.text(p).contains("仍显示上次成功"),"failed refresh keeps useful result and nearby error");
  QueryState.revision++;Store.pref.fire("session");View.drain();p.refreshClock();
  p.load();SessionReadingTest.daily(null,ActivityUsageClient.Status.NETWORK,7,3456);
  check(view(p,"overview").getVisibility()==View.GONE&&view(p,"fetch").getVisibility()==View.VISIBLE,"first failure has a retry action without empty totals");
  p.load();java.time.LocalDate end=java.time.LocalDate.now(java.time.ZoneOffset.UTC);
  SessionReadingTest.daily(com.shwan.quotaglass.data.ActivityUsageParser.parse("{units:'credits',data:[]}",Metric.USAGE,end.minusDays(6),end),ActivityUsageClient.Status.READY,7,4567);
  check(view(p,"summary").getVisibility()==View.GONE&&((ViewGroup)field(p,"days")).getChildCount()==7&&view(p,"grouping").getVisibility()==View.GONE,"fully empty response has no fake zero, padded cards or grouping");
  check(view(p,"composition").getVisibility()==View.GONE,"fully empty response hides selected-date composition");
  ActivityUsageUiTest.metric(p,1);p.load();
  SessionReadingTest.daily(com.shwan.quotaglass.data.ActivityUsageParser.parse("{data:[{date:'"+end+"',totals:{turns:0}}]}",Metric.MESSAGES,end.minusDays(6),end),ActivityUsageClient.Status.READY,7,5678);
  check(((TextView)view(p,"summary")).getText().toString().equals("0")&&view(p,"summary").getVisibility()==View.VISIBLE,"known zero remains an actual zero result");
  AnalysisUi.ValueRow row=new AnalysisUi.ValueRow(a,"A very long model or skill name without losing any detail — synthetic fixture", "123456.789 credits",false);
  for(float scale:new float[]{1,1.5f,2})for(int width:new int[]{192,240,312,420}){
   a.getResources().getConfiguration().fontScale=scale;measure(row,width);
   check(row.getMeasuredWidth()==width&&row.getMeasuredHeight()>=56,"row measured within available width with a minimum touch height");
   check(row.name.getText().toString().contains("without losing any detail")&&row.value.getText().toString().equals("123456.789 credits"),"long names and precise values never truncated or shortened");
   check(row.name.getMeasuredWidth()<=width&&row.value.getMeasuredWidth()<=width,"columns constrained in narrow/large-type fixture");
  }
  for(int width=180;width<=500;width++){
   measure(row,width);int firstOrientation=row.getOrientation();
   for(int i=0;i<4;i++){measure(row,width);check(row.getOrientation()==firstOrientation,"repeated measurement cannot oscillate between rows and columns");}
  }
  measure(row,192);check(row.getOrientation()==LinearLayout.VERTICAL,"large value stacks at narrow width");
  a.getResources().getConfiguration().fontScale=1;
  AnalysisUi.ValueRow normal=new AnalysisUi.ValueRow(a,"2026-10-23","12 次",true);measure(normal,312);check(normal.getOrientation()==LinearLayout.HORIZONTAL,"normal date/value scans left to right");
  AccountUsagePage wrapper=new AccountUsagePage(a,()->true);check(field(wrapper,"sections") instanceof AnalysisUi.Tabs,"secondary account navigation has no glass segmented layer");
  p.onDetachedFromWindow();
  System.out.println("PASS V0.42.6 hierarchy "+checks+" production UI paths and approximate host measurement checks; no native rendering assertion");
 }
}
