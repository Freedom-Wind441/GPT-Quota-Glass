package com.shwan.quotaglass;
import android.view.*;import android.widget.*;import com.shwan.quotaglass.core.*;import org.json.*;import java.nio.file.*;import java.time.*;import java.util.*;
/** Production-tree host previews only; no Android/GPU claim. */
public final class RewritePreview {
 public static void main(String[]args)throws Exception {
  String mode=args[0];boolean local=mode.equals("local"),plan=mode.equals("plan"),large=mode.equals("large");
  Store.pref.edit().putInt("language",large?1:0).putInt("theme_mode",large?2:1).apply();
  MainActivity a=new MainActivity();a.analysisMode=local?0:1;a.accountSection=plan?0:1;
  a.getResources().getConfiguration().fontScale=large?1.5f:1;a.getResources().getDisplayMetrics().scaledDensity=large?1.5f:1;
  QuotaAnalysisPage page=new QuotaAnalysisPage(a);page.onAttachedToWindow();
  AccountUsagePage account=(AccountUsagePage)PlanUsageUiTest.field(page,"accountPage");
  ActivityUsagePage daily=(ActivityUsagePage)PlanUsageUiTest.field(account,"daily");
  PlanUsagePage periods=(PlanUsagePage)PlanUsageUiTest.field(account,"plan");
  if(!local) {
   if(plan){periods.onAttachedToWindow();View.drain();long n=System.currentTimeMillis();Map<String,Double> model=new LinkedHashMap<>();model.put("gpt-6.1-sol",6469.76);model.put("gpt-5.6-sol",2969.86);model.put("gpt-5.6-terra",351.745);model.put("gpt-5.6-luna",190.211);
    SessionReadingTest.plan(new PlanUsage(n,n-7200000,false,true,null,Arrays.asList(new PlanUsage.Period("preview","fixture",300,n-3600000,n+3600000,false,10015.123,Collections.singletonMap("model",model)))),PlanUsageClient.Status.READY);
   } else {daily.onAttachedToWindow();View.drain();ActivityUsage base=RewriteTest.sample(7);double[] values={14,20,18,0,84,100,14};List<ActivityUsage.Day> days=new ArrayList<>();for(int i=0;i<7;i++)days.add(new ActivityUsage.Day(base.start.plusDays(i),mode.equals("empty")?null:values[i],mode.equals("empty")?Collections.emptyMap():base.days.get(i).groups));
    SessionReadingTest.daily(new ActivityUsage(base.metric,base.start,base.end,base.units,null,days),ActivityUsageClient.Status.READY,7,System.currentTimeMillis());}
  }
  View.drain();LinearLayout full=new LinearLayout(a);full.setOrientation(LinearLayout.VERTICAL);TextView title=AnalysisUi.text(a,"分析",32,true,true);full.addView(title);full.addView(page);
  full.measure(View.MeasureSpec.makeMeasureSpec(312,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
  ThemeColors colors=new ThemeColors(a);JSONObject dump=new JSONObject().put("palette",new JSONObject().put("background",colors.background).put("card",colors.card).put("fg",colors.fg)).put("tree",PreviewTree.tree(full));
  Path out=Paths.get("docs/v0433/view-trees");Files.createDirectories(out);Files.write(out.resolve(mode+".json"),dump.toString(2).getBytes("UTF-8"));
  System.out.println("Wrote "+mode+" production view tree with approximate host measurements");
 }
}
