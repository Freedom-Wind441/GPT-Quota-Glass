package com.shwan.quotaglass;
import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import com.shwan.quotaglass.core.*;
import java.time.*;
import java.util.*;
public final class MeaningTest {
 static int checks; static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static Object field(Object o,String n)throws Exception{return PlanUsageUiTest.field(o,n);}
 static View view(Object o,String n)throws Exception{return (View)field(o,n);}
 static String text(View v){return PlanUsageUiTest.text(v);}
 public static void main(String[] args)throws Exception {
  MainActivity a=new MainActivity();a.analysisMode=1;a.accountSection=1;a.activityMetric=2;
  ActivityUsagePage p=new ActivityUsagePage(a,()->true);p.onAttachedToWindow();View.drain();
  LocalDate end=LocalDate.now(ZoneOffset.UTC);List<ActivityUsage.Day> days=new ArrayList<>();
  for(int i=0;i<7;i++)days.add(new ActivityUsage.Day(end.minusDays(i),3d,Collections.singletonMap("tool",Collections.singletonMap("fixture-tool",3d))));
  SessionReadingTest.daily(new ActivityUsage(ActivityUsage.Metric.SKILLS,end.minusDays(6),end,"count",null,days),ActivityUsageClient.Status.READY,7,System.currentTimeMillis());
  check(text(p).contains("已返回项目合计")&&!text(p).contains("每日总量"),"top-10 endpoint must not present a complete daily total");
  check(text(p).contains("前10项"),"partial top-10 scope must be visible without opening help");
  check(!text(view(p,"basis")).contains("完整性未确认"),"successful fetch must not certify complete accounting");
  check(!text(view(p,"days")).contains("完整性未确认"),"source-wide limitation is not repeated on every date");
  p.onDetachedFromWindow();
  a=new MainActivity();a.analysisMode=1;a.accountSection=1;
  p=new ActivityUsagePage(a,()->true);p.onAttachedToWindow();View.drain();
  Map<String,Double> models=new LinkedHashMap<>();models.put("gpt-model-with-full-long-name-abcdefghijklmnopqrstuvwxyz",64.69758674359667);models.put("small",.02180197661632145);
  Map<String,Map<String,Double>> groups=new LinkedHashMap<>();groups.put("model",models);groups.put("surface",Collections.singletonMap("CODEX_WORK_DESKTOP",64.69758674359667));
  days=new ArrayList<>();for(int i=0;i<7;i++)days.add(new ActivityUsage.Day(end.minusDays(i),99.99999999999999,groups));
  ActivityUsage data=new ActivityUsage(ActivityUsage.Metric.USAGE,end.minusDays(6),end,"percent",null,days);
  SessionReadingTest.daily(data,ActivityUsageClient.Status.READY,7,System.currentTimeMillis());
  check(!text(p).contains("64.6976")&&!text(p).contains("≈"),"overview shows comparison precision without per-row approximation clutter");
  check(text(p).contains("查看全部 2 项"),"all returned entries does not imply complete accounting");
  view(p,"selectedDetails").performClick();AlertDialog d=(AlertDialog)field(p,"dialog");
  check(text(d.view).contains("模型合计（%）"),"detail retains the interpretation limit even when opened from the date archive");
  check(!text(d.view).contains("99.99999999999999")&&!text(d.view).contains("64.69758674359667"),"ordinary detail excludes floating tails");
  check(text(d.view).contains("gpt-model-with-full-long-name-abcdefghijklmnopqrstuvwxyz"),"detail retains the full model identity");
  View raw=AnalysisUiTest.named(d.view,"查看未舍入数值");check(raw!=null,"unrounded values remain deliberately reachable");raw.performClick();
  check(a.infoBody.contains("64.69758674359667"),"unrounded inspection preserves parsed numeric values");
  d.dismiss();
  for(float scale:new float[]{1,1.5f,2})for(int width:new int[]{192,280,360}){
   a.getResources().getConfiguration().fontScale=scale;
   AnalysisUi.ValueRow row=new AnalysisUi.ValueRow(a,"full-model-name-with-a-long-suffix-abcdefghijklmnopqrstuvwxyz","64.7",false);
   DateDetailTest.measure(row,width);
   check(row.value.getMeasuredWidth()<=width&&row.getMeasuredHeight()>=40,"long name and number fit narrow/large-type layout model");
  }
  p.onDetachedFromWindow();
  System.out.println("PASS V0.43.2 meaning and layout: "+checks+" host checks; native layout still requires device validation");
 }
}
