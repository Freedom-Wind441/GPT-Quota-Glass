package com.shwan.quotaglass;
import android.app.*;import android.view.*;import android.widget.*;import com.shwan.quotaglass.core.*;import org.json.*;import java.nio.file.*;import java.time.*;import java.util.*;
/** Approximate host rendering input only; not an Android screenshot. */
public final class DetailPreview {
 public static void main(String[] args)throws Exception {
  for(int lang:new int[]{0,1})for(float scale:new float[]{1,2}) {
   QueryState.revision++;Store.pref.fire("session");View.drain();Store.pref.edit().putInt("language",lang).apply();
   MainActivity a=new MainActivity();a.analysisMode=1;a.accountSection=1;a.getResources().getConfiguration().fontScale=scale;a.getResources().getDisplayMetrics().scaledDensity=scale;
   ActivityUsagePage p=new ActivityUsagePage(a,()->true);p.onAttachedToWindow();View.drain();
   ActivityUsage base=RewriteTest.sample(7);Map<String,Double> names=new LinkedHashMap<>();names.put("gpt-6.1-sol-with-long-model-name",64.69758674359667);names.put("gpt-5.6-sol",29.698590430731215);names.put("gpt-5.6-terra",3.517449328388103);names.put("gpt-6-luna",.02180197661632145);
   List<ActivityUsage.Day> days=new ArrayList<>();for(ActivityUsage.Day d:base.days)days.add(new ActivityUsage.Day(d.date,99.99999999999999,Collections.singletonMap("model",names)));
   SessionReadingTest.daily(new ActivityUsage(base.metric,base.start,base.end,"percent",null,days),ActivityUsageClient.Status.READY,7,System.currentTimeMillis());
   ((View)PlanUsageUiTest.field(p,"selectedDetails")).performClick();AlertDialog dialog=(AlertDialog)PlanUsageUiTest.field(p,"dialog");
   View body=((ViewGroup)((ViewGroup)dialog.view).getChildAt(1)).getChildAt(0);
   // The legacy FrameLayout fixture does not measure scroll children. Inspect content
   // independently at the real 280dp dialog width minus its two 16dp content insets.
   body.measure(View.MeasureSpec.makeMeasureSpec(248,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
   if(body.getMeasuredWidth()!=248 || body.getMeasuredHeight()<=0)throw new AssertionError("invalid content measurement");
   ThemeColors c=new ThemeColors(a);JSONObject out=new JSONObject().put("language",lang).put("scale",scale).put("palette",new JSONObject().put("background",c.background).put("card",c.card).put("fg",c.fg)).put("tree",PreviewTree.tree(body));
   Path target=Paths.get("docs/v0432/view-trees/detail-"+lang+"-"+scale+".json");Files.write(target,out.toString(2).getBytes("UTF-8"));p.onDetachedFromWindow();
  }
  System.out.println("PASS four independent date-detail content trees: 248dp content in a 280dp dialog, Chinese/English, default/double text size; scroll window/native measurement NOT validated");
 }
}
