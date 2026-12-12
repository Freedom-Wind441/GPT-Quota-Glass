package com.shwan.quotaglass;
import android.view.*;import android.widget.*;import com.shwan.quotaglass.core.*;import com.shwan.quotaglass.data.*;import org.json.*;import java.nio.file.*;import java.time.*;import java.util.*;
/** Dump production View trees with explicit host measurement. Synthetic inputs stay in tests. */
public final class PreviewTree {
 static JSONObject tree(View v)throws Exception {
  JSONObject o=new JSONObject();o.put("type",v.getClass().getSimpleName());o.put("width",v.getMeasuredWidth());o.put("height",v.getMeasuredHeight());o.put("visible",v.getVisibility()==View.VISIBLE);o.put("tag",String.valueOf(v.getTag()));o.put("pad",new int[]{v.getPaddingLeft(),v.getPaddingTop(),v.getPaddingRight(),v.getPaddingBottom()});
  if(v.getLayoutParams() instanceof LinearLayout.LayoutParams){LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)v.getLayoutParams();o.put("top",p.topMargin);o.put("bottom",p.bottomMargin);}
  if(v instanceof TextView){TextView t=(TextView)v;o.put("text",t.getText().toString());o.put("size",t.getTextSize());o.put("bold",t.bold);o.put("color",t.color);o.put("gravity",t.gravity);if(t.getText() instanceof android.text.SpannableStringBuilder)o.put("spans",((android.text.SpannableStringBuilder)t.getText()).colors);}
  if(v instanceof ActivityUsageChart){ActivityUsageChart c=(ActivityUsageChart)v;c.width=v.getMeasuredWidth();c.height=v.getMeasuredHeight();android.graphics.Canvas capture=new android.graphics.Canvas();c.onDraw(capture);o.put("plot",capture.commands);}
  if(v instanceof LinearLayout)o.put("orientation",((LinearLayout)v).getOrientation());
  if(v instanceof ViewGroup){JSONArray a=new JSONArray();for(int i=0;i<((ViewGroup)v).getChildCount();i++)a.put(tree(((ViewGroup)v).getChildAt(i)));o.put("children",a);}return o;
 }
 public static void main(String[]args)throws Exception{
  Path out=Paths.get("docs/v04212/view-trees");Files.createDirectories(out);int checked=0;
  for(int lang:new int[]{0,1})for(int theme:new int[]{1,2})for(int material:new int[]{0,1,2})for(float scale:new float[]{1,2}){
   while(!ActivityUsageClient.callbacks.isEmpty())SessionReadingTest.daily(null,ActivityUsageClient.Status.NETWORK,ActivityUsageClient.days,System.currentTimeMillis());
   while(!PlanUsageClient.callbacks.isEmpty())SessionReadingTest.plan(null,PlanUsageClient.Status.NETWORK);
   QueryState.revision++;Store.pref.fire("session");View.drain();Store.pref.edit().putInt("language",lang).putInt("theme_mode",theme).putInt("material",material).apply();
   MainActivity a=new MainActivity();a.analysisMode=1;a.accountSection=1;a.activityMetric=1;a.getResources().getConfiguration().fontScale=scale;a.getResources().getDisplayMetrics().scaledDensity=scale;
   QuotaAnalysisPage root=new QuotaAnalysisPage(a);AccountUsagePage wrapper=(AccountUsagePage)PlanUsageUiTest.field(root,"accountPage");ActivityUsagePage page=(ActivityUsagePage)PlanUsageUiTest.field(wrapper,"daily");page.onAttachedToWindow();
   page.load();ActivityUsage sample=ActivityUsageUiTest.data(ActivityUsage.Metric.MESSAGES,7);SessionReadingTest.daily(sample,ActivityUsageClient.Status.READY,7,System.currentTimeMillis());root.refreshClock();
   ((ViewGroup)((ViewGroup)PlanUsageUiTest.field(page,"days")).getChildAt(0)).getChildAt(0).performClick();
   root.measure(View.MeasureSpec.makeMeasureSpec(312,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
   JSONObject dump=new JSONObject().put("language",lang).put("theme",theme).put("material",material).put("scale",scale).put("palette",new JSONObject().put("background",new ThemeColors(a).background).put("card",new ThemeColors(a).card).put("fg",new ThemeColors(a).fg)).put("tree",tree(root));
   Files.write(out.resolve("daily-"+lang+"-"+theme+"-"+material+"-"+scale+".json"),dump.toString(2).getBytes("UTF-8"));
   if(root.getMeasuredWidth()!=312||root.getMeasuredHeight()<400)throw new AssertionError("measured tree bounds");checked++;page.onDetachedFromWindow();
  }
  // Inspect empty/failed states and a plan result with the same production presentation classes.
  for(String state:new String[]{"unread","empty","failure","plan"}){
   while(!ActivityUsageClient.callbacks.isEmpty())SessionReadingTest.daily(null,ActivityUsageClient.Status.NETWORK,ActivityUsageClient.days,System.currentTimeMillis());
   while(!PlanUsageClient.callbacks.isEmpty())SessionReadingTest.plan(null,PlanUsageClient.Status.NETWORK);
   QueryState.revision++;Store.pref.fire("session");View.drain();Store.pref.edit().putInt("language",0).putInt("theme_mode",1).apply();MainActivity a=new MainActivity();a.analysisMode=1;a.accountSection=state.equals("plan")?0:1;
   QuotaAnalysisPage root=new QuotaAnalysisPage(a);AccountUsagePage wrapper=(AccountUsagePage)PlanUsageUiTest.field(root,"accountPage");ActivityUsagePage page=(ActivityUsagePage)PlanUsageUiTest.field(wrapper,"daily");PlanUsagePage plan=(PlanUsagePage)PlanUsageUiTest.field(wrapper,"plan");page.onAttachedToWindow();plan.onAttachedToWindow();
   if(state.equals("empty")){page.load();LocalDate end=LocalDate.now(ZoneOffset.UTC);SessionReadingTest.daily(ActivityUsageParser.parse("{units:'credits',data:[]}",ActivityUsage.Metric.USAGE,end.minusDays(6),end),ActivityUsageClient.Status.READY,7,System.currentTimeMillis());}
   if(state.equals("failure")){page.load();SessionReadingTest.daily(null,ActivityUsageClient.Status.NETWORK,7,System.currentTimeMillis());}
   if(state.equals("plan")){plan.load();SessionReadingTest.plan(PlanUsageParser.parse(new String(Files.readAllBytes(Paths.get("tests/v0422/plan-history.synthetic.json")),"UTF-8")),PlanUsageClient.Status.READY);}
   root.refreshClock();root.measure(View.MeasureSpec.makeMeasureSpec(312,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
   JSONObject dump=new JSONObject().put("language",0).put("theme",1).put("material",0).put("scale",1).put("palette",new JSONObject().put("background",new ThemeColors(a).background).put("card",new ThemeColors(a).card).put("fg",new ThemeColors(a).fg)).put("tree",tree(root));Files.write(out.resolve(state+".json"),dump.toString(2).getBytes("UTF-8"));page.onDetachedFromWindow();plan.onDetachedFromWindow();checked++;
  }
  Store.pref.edit().putInt("language",0).apply();System.out.println("PASS "+checked+" production-tree host layouts: 2 languages x 2 themes x 3 material preferences x 2 scales, plus 4 states; synthetic inputs, approximate metrics, no Android/GPU claim");
 }
}
