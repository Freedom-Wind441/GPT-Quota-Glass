package com.shwan.quotaglass;
import android.view.*;import android.widget.*;import com.shwan.quotaglass.core.*;import java.util.*;
/** Production pages with drawable/attachment recording substitutes, not Android/GPU evidence. */
public final class GlassAnalysisTest {
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static Object field(Object o,String n)throws Exception{return PlanUsageUiTest.field(o,n);}
 static View view(Object o,String n)throws Exception{return (View)field(o,n);}
 static Object surface(View v){check(v.getBackground() instanceof GlassMaterial.Surface,"analysis surface must use the selected material instead of an opaque page color");GlassMaterial.Surface s=(GlassMaterial.Surface)v.getBackground();check(s.role==GlassMaterial.Role.CARD,"analysis restores the existing card material role");check("theme:card".equals(v.getTag()),"theme refresh must recognize the material surface");check(v.getPaddingLeft()>=16&&v.getPaddingRight()>=16,"clear foreground stays inside rounded material edges");return s;}
 public static void main(String[] args)throws Exception {
  for(int mode:new int[]{0,1,2})for(int theme:new int[]{1,2}){
   QueryState.revision++;Store.pref.fire("session");View.drain();Store.pref.edit().putInt("material",mode).putInt("theme_mode",theme).apply();
   MainActivity a=new MainActivity();a.analysisMode=1;a.accountSection=1;
   ActivityUsagePage daily=new ActivityUsagePage(a,()->true);daily.onAttachedToWindow();View.drain();
   SessionReadingTest.daily(RewriteTest.sample(7),ActivityUsageClient.Status.READY,7,System.currentTimeMillis());
   View card=view(daily,"overview");Object material=surface(card);ThemeColors colors=new ThemeColors(a);daily.palette(colors);
   check(card.getBackground()==material,"daily palette refresh retains the material drawable");
   check(((GlassMaterial.Surface)material).colors==colors,"daily palette reaches the existing drawable");daily.onDetachedFromWindow();
   a=new MainActivity();a.analysisMode=1;a.accountSection=0;PlanUsagePage plan=new PlanUsagePage(a,()->true);plan.onAttachedToWindow();View.drain();
   long n=System.currentTimeMillis();PlanUsage.Period period=new PlanUsage.Period("fixture-period","fixture",300,n-3600000,n+3600000,false,3200d,Collections.emptyMap());
   SessionReadingTest.plan(new PlanUsage(n,null,true,false,null,Collections.singletonList(period)),PlanUsageClient.Status.READY);
   card=view(plan,"overview");material=surface(card);plan.palette(colors);check(card.getBackground()==material,"period overview survives palette updates");
   Object row=((Map<?,?>)field(plan,"rows")).get("fixture-period");View rowCard=view(row,"card");Object rowSurface=surface(rowCard);plan.palette(colors);check(rowCard.getBackground()==rowSurface,"period archive keeps its material surface");plan.onDetachedFromWindow();
   a=new MainActivity();a.analysisMode=0;QuotaAnalysisPage local=new QuotaAnalysisPage(a);card=view(local,"localTrend");material=surface(card);local.palette(colors);check(card.getBackground()==material,"local analysis keeps material during palette refresh");
  }
  System.out.println("PASS analysis material wiring: "+checks+" host assertions across light/dark and three saved material modes; no GPU claim");
 }
}
