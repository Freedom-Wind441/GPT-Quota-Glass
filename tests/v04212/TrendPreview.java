package com.shwan.quotaglass;
import android.view.*;import com.shwan.quotaglass.core.ActivityUsage;import org.json.*;import java.nio.file.*;
/** Synthetic production View-tree captures; not Android screenshots. */
public final class TrendPreview {
 public static void main(String[] args)throws Exception {
  Path out=Paths.get("docs/v04212/trend-trees");Files.createDirectories(out);
  String[] cases={"stack7","stack30","dark30","english30","large30","fallback30"};
  for(String name:cases){
   while(!ActivityUsageClient.callbacks.isEmpty())SessionReadingTest.daily(null,ActivityUsageClient.Status.NETWORK,ActivityUsageClient.days,System.currentTimeMillis());
   while(!PlanUsageClient.callbacks.isEmpty())SessionReadingTest.plan(null,PlanUsageClient.Status.NETWORK);
   QueryState.revision++;Store.pref.fire("session");View.drain();
   int count=name.equals("stack7")?7:30,theme=name.equals("dark30")?2:1,language=name.equals("english30")?1:0;float scale=name.equals("large30")?2:1;
   Store.pref.edit().putInt("language",language).putInt("theme_mode",theme).apply();MainActivity a=new MainActivity();a.analysisMode=1;a.accountSection=1;a.activityDays=count;a.activityMetric=name.equals("fallback30")?1:0;
   a.getResources().getConfiguration().fontScale=scale;a.getResources().getDisplayMetrics().scaledDensity=scale;
   QuotaAnalysisPage root=new QuotaAnalysisPage(a);AccountUsagePage wrapper=(AccountUsagePage)PlanUsageUiTest.field(root,"accountPage");ActivityUsagePage page=(ActivityUsagePage)PlanUsageUiTest.field(wrapper,"daily");
   page.onAttachedToWindow();View.drain();ActivityUsage data=TrendTest.sample(count,a.activityMetric==0?ActivityUsage.Metric.USAGE:ActivityUsage.Metric.MESSAGES,8);
   SessionReadingTest.daily(data,ActivityUsageClient.Status.READY,count,System.currentTimeMillis());
   ActivityUsageChart chart=(ActivityUsageChart)PlanUsageUiTest.field(page,"chart");chart.select(data.end.minusDays(1));chart.width=280;chart.height=220;
   // Use the same event callback as a real plot tap, so readout/detail share the chosen unknown date.
   ChartLinkTest.tap(chart,count-2,count);
   root.measure(View.MeasureSpec.makeMeasureSpec(312,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
   JSONObject dump=new JSONObject().put("palette",new JSONObject().put("background",new ThemeColors(a).background).put("card",new ThemeColors(a).card)).put("tree",PreviewTree.tree(root));
   Files.write(out.resolve(name+".json"),dump.toString(2).getBytes("UTF-8"));page.onDetachedFromWindow();
  }
  System.out.println("Rendered six trend production trees with synthetic responses; approximate host metrics");
 }
}
