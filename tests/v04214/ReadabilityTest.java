package com.shwan.quotaglass;
import android.view.*;import android.widget.*;import java.math.*;import java.lang.reflect.*;
public final class ReadabilityTest {
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static void exact(double v,boolean count,String expected){check(ActivityUsageFormat.compact(v,count).equals(expected),"list "+v);}
 public static void main(String[] args)throws Exception{
  exact(0,false,"0");exact(.001,false,"0.001");exact(.099,false,"0.099");exact(1.23456789,false,"≈1.23457");exact(123456789012d,true,"123456789012");
  check(ActivityUsageFormat.overview(235.996,false).equals("≈236"),"overview explicit approximation");
  check(ActivityUsageFormat.detail(235.996,false).equals("235.996"),"detail supplied precision");
  check(ActivityUsageFormat.compact(null,false).equals("—"),"null is not zero");
  for(int e=-323;e<309;e++){
   double v=Math.pow(10,e)*1.23456789;if(!Double.isFinite(v)||v==0)continue;
   String list=ActivityUsageFormat.compact(v,false),summary=ActivityUsageFormat.overview(v,false);
   check(new BigDecimal(list.replace("≈","")).signum()>0,"list small positive survives");
   check(new BigDecimal(summary.replace("≈","")).signum()>0,"summary small positive survives");
   check(Double.parseDouble(ActivityUsageFormat.detail(v,false))==v,"detail roundtrips original double");
  }
  check(ActivityUsageFormat.overview(Double.MIN_VALUE,false).equals("4.9E-324"),"minimum positive double survives");
  for(double v:new double[]{0,1,1000000001d,123456789012d,1e100}){
   String n=BigDecimal.valueOf(v).toBigIntegerExact().toString();
   check(ActivityUsageFormat.overview(v,true).equals(n)&&ActivityUsageFormat.compact(v,true).equals(n)&&ActivityUsageFormat.detail(v,true).equals(n),"integer counts across all roles");
  }
  for(int lang:new int[]{0,1})for(float scale:new float[]{1,1.5f,2,3})for(int width:new int[]{192,280,312,420}){
   Store.pref.edit().putInt("language",lang).apply();MainActivity a=new MainActivity();a.getResources().getConfiguration().fontScale=scale;
   ActivityUsageDateRow row=new ActivityUsageDateRow(a,"2026-10-25","123456789012345678901234567890",UiStrings.t(a,"完整性未确认"),"date",()->{});
   DateDetailTest.measure(row,width);check(row.amount.getMeasuredWidth()<=width&&row.date.getMeasuredWidth()<=width,"long integer and date fit bounds");
   check(row.amount.getText().length()==30,"large count is never shortened");
   AnalysisUi.ValueRow model=new AnalysisUi.ValueRow(a,"full_model_name_with_long_suffix_abcdefghijklmnopqrstuvwxyz0123456789","≈0.123457",false);
   DateDetailTest.measure(model,width);check(model.name.getText().length()>50&&model.getMeasuredHeight()>=56,"model name remains complete and wraps");
  }
  for(int font=0;font<5;font++){
   Store.pref.edit().putInt("font_mode",font).apply();MainActivity face=new MainActivity();UiStyle.numericMode=-1;
   AnalysisUi.ValueRow number=new AnalysisUi.ValueRow(face,"long_model_name","0.123457",true);
   check((UiStyle.numericMode==0)==(font==3),"only serif numeric fields use the tabular fallback");
  }
  Store.pref.edit().putInt("font_mode",0).putInt("language",0).apply();MainActivity a=new MainActivity();PlanUsagePage plan=new PlanUsagePage(a,()->true);
  Method percent=PlanUsagePage.class.getDeclaredMethod("percent",Double.class);percent.setAccessible(true);
  check(percent.invoke(plan,.1d).equals("0.001%"),"basis points preserve small positive percent");
  QuotaAnalysisPage local=new QuotaAnalysisPage(a);Method value=QuotaAnalysisPage.class.getDeclaredMethod("value",double.class,boolean.class);value.setAccessible(true);
  check(value.invoke(local,.00001,false).toString().startsWith("0.00001 "),"local small positive never rounds to zero");
  System.out.println("PASS V0.42.14 readability "+checks+" numeric/measurement checks; no Android rendering claim");
 }
}
