package com.shwan.quotaglass;

import android.graphics.Canvas;
import android.view.*;
import android.widget.*;
import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import com.shwan.quotaglass.data.ActivityUsageParser;
import java.time.*;
import java.util.*;
import java.nio.file.*;
import org.json.*;

/** Real production chart/page/root, explicit host event and Canvas models. */
public final class TrendTest {
    static int checks;
    static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    static Object field(Object owner,String name)throws Exception{return PlanUsageUiTest.field(owner,name);}
    static ActivityUsage sample(int count,Metric metric,int models) {
        LocalDate end=LocalDate.now(ZoneOffset.UTC);List<ActivityUsage.Day> days=new ArrayList<>();
        for(int i=0;i<count;i++) {
            Map<String,Double> values=new LinkedHashMap<>();double total=0;
            for(int m=0;m<models;m++){double v=i==2?0:metric==Metric.USAGE?(m+1)*.001*(i+1):(m+1)*(i+1);values.put("model-"+m,v);total+=v;}
            days.add(new ActivityUsage.Day(end.minusDays(i),i==1?null:total,Collections.singletonMap("model",values)));
        }
        return new ActivityUsage(metric,end.minusDays(count-1),end,metric==Metric.USAGE?"credits":"count",end.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),days);
    }
    static void projection()throws Exception {
        for(int n:new int[]{7,30}) {
            ActivityUsage d=sample(n,Metric.USAGE,8);ActivityUsageChartData p=new ActivityUsageChartData(d);
            check(p.stacked&&p.bands()==6&&p.other(5),"additive usage has five named bands plus explicit other");
            for(int i=0;i<n;i++) {
                ActivityUsage.Day day=p.days.get(i);check(day.date.equals(d.start.plusDays(i)),"all dates preserve chronological UTC order");
                if(day.total!=null){double sum=0;for(int j=0;j<p.bands();j++)sum+=p.value(day,j);check(Math.abs(sum-day.total)<1e-12,"stack conserves day total without padding");}
            }
            check(d.days.get(0).date.equals(d.end)&&d.days.get(1).total==null,"projection never mutates original order/missingness");
            List<ActivityUsage.Day> shuffled=new ArrayList<>(d.days);Collections.rotate(shuffled,3);
            ActivityUsageChartData reordered=new ActivityUsageChartData(new ActivityUsage(d.metric,d.start,d.end,d.units,d.dataAsOf,shuffled));
            check(reordered.days.get(0).date.equals(d.start)&&reordered.models.equals(p.models),"response order does not change date/model mapping");
            check(!new ActivityUsageChartData(sample(n,Metric.MESSAGES,2)).stacked,"independent message total remains a total chart even when models numerically match");
            check(!new ActivityUsageChartData(sample(n,Metric.SKILLS,2)).stacked,"tools are not mislabeled as model stacks");
            List<ActivityUsage.Day> broken=new ArrayList<>(d.days);ActivityUsage.Day old=broken.get(0);
            broken.set(0,new ActivityUsage.Day(old.date,old.total+1,old.groups));
            check(!new ActivityUsageChartData(new ActivityUsage(d.metric,d.start,d.end,d.units,d.dataAsOf,broken)).stacked,"one inconsistent day rejects stacking for the range");
            broken.set(0,new ActivityUsage.Day(old.date,old.total,Collections.emptyMap()));
            check(!new ActivityUsageChartData(new ActivityUsage(d.metric,d.start,d.end,d.units,d.dataAsOf,broken)).stacked,"missing model breakdown never becomes a fabricated band");
        }
        LocalDate end=LocalDate.now(ZoneOffset.UTC);
        ActivityUsage parsed=ActivityUsageParser.parse("{units:'percent',data:[{date:'"+end+"',models:[{model:'a',credits:0.1},{model:'b',credits:0.2}]}]}",Metric.USAGE,end.minusDays(6),end);
        check(new ActivityUsageChartData(parsed).stacked&&!parsed.canSumDays(),"same-day same-unit model addition does not authorize cross-day percentage sums");
        check(!new ActivityUsageChartData(null).stacked,"empty projection has no composition");
    }
    static void gestures()throws Exception {
        MainActivity a=new MainActivity();int[] drag={0},release={0};
        SwipeRoot root=new SwipeRoot(a,new SwipeRoot.Listener(){public boolean enabled(){return true;}public void drag(float x){drag[0]++;}public void release(float x,float v,boolean c){release[0]++;}});
        root.width=500;root.height=500;FrameLayout frame=new FrameLayout(a);frame.addView(root);
        List<LocalDate> choices=new ArrayList<>();ActivityUsageChart c=new ActivityUsageChart(a,choices::add,()->{});
        c.width=300;c.height=200;c.originX=100;c.originY=80;root.addView(c);c.data(sample(30,Metric.USAGE,3),null);
        // Starts include plot, axes, top/bottom padding; root must make one DOWN-time exclusion.
        for(float startX:new float[]{101,120,200,398})for(float startY:new float[]{81,130,278}) {
            int previous=drag[0];root.onInterceptTouchEvent(new MotionEvent(0,startX,startY));
            for(float[] delta:new float[][]{{55,2},{55,20},{2,55},{-90,30},{150,0}})
                check(!root.onInterceptTouchEvent(new MotionEvent(2,startX+delta[0],startY+delta[1])),"chart origin cannot intercept into a page even after leaving chart bounds");
            root.onInterceptTouchEvent(new MotionEvent(1,startX+100,startY));
            check(drag[0]==previous&&release[0]==0,"chart stream triggers no page preview/release");
        }
        root.onInterceptTouchEvent(new MotionEvent(0,250,340));
        check(root.onInterceptTouchEvent(new MotionEvent(2,310,342))&&drag[0]>0,"ordinary blank page still supports horizontal navigation");
        root.onTouchEvent(new MotionEvent(3,310,342));check(release[0]==1,"ordinary page cancel releases exactly once");
        root.onInterceptTouchEvent(new MotionEvent(0,2,140));
        check(!root.onInterceptTouchEvent(new MotionEvent(2,80,140)),"system edge remains excluded");
        root.onInterceptTouchEvent(new MotionEvent(3,80,140));
        // Framework resets disallow flags at the next DOWN; this explicit fixture does not.
        frame.requestDisallowInterceptTouchEvent(false);root.requestDisallowInterceptTouchEvent(false);
        // Chart intentionally does not disallow ScrollView interception. Its CANCEL is terminal.
        float x=ChartLinkTest.x(c,10,30);int before=choices.size();
        c.onTouchEvent(new MotionEvent(0,x,50));check(!root.disallow&&!frame.disallow,"vertical parent remains free to intercept");
        c.onTouchEvent(new MotionEvent(3,x,90));c.onTouchEvent(new MotionEvent(1,x,50));
        check(choices.size()==before,"parent scroll cancellation never commits a date");
        // Below-slop jitter across a narrow cell keeps the touched date, not its neighbor.
        c.onDraw(new Canvas());float left=(Float)field(c,"left"),right=(Float)field(c,"right"),cell=(right-left)/30;
        x=left+cell*11-.2f;c.onTouchEvent(new MotionEvent(0,x,50));c.onTouchEvent(new MotionEvent(1,x+1,51));
        check(c.selectedDay().date.equals(sample(30,Metric.USAGE,3).start.plusDays(10)),"narrow bar selection is anchored to DOWN cell");
        for(int width:new int[]{180,240,360}) {
            c.width=width;ActivityUsage d=sample(30,Metric.USAGE,3);c.data(d,null);
            for(int i=0;i<30;i++){ChartLinkTest.tap(c,i,30);check(c.selectedDay().date.equals(d.start.plusDays(i)),"every 30-day cell maps to exact displayed date");}
        }
        int n=choices.size();x=ChartLinkTest.x(c,5,30);c.onTouchEvent(new MotionEvent(0,x,50));c.onTouchEvent(new MotionEvent(5,x,50));c.onTouchEvent(new MotionEvent(1,x,50));
        check(choices.size()==n,"multi-pointer input does not select");
        c.onTouchEvent(new MotionEvent(0,x,50));c.onTouchEvent(new MotionEvent(2,x+30,51));c.onTouchEvent(new MotionEvent(2,x,50));c.onTouchEvent(new MotionEvent(1,x,50));
        check(choices.size()==n,"drag-return cannot become a tap");
        ChartLinkTest.tap(c,5,30);check(choices.size()==n+1,"next tap after cancellation commits exactly once");
    }
    static void page()throws Exception {
        MainActivity a=new MainActivity();a.analysisMode=1;a.accountSection=1;a.activityDays=30;
        ActivityUsagePage p=new ActivityUsagePage(a,()->true);p.onAttachedToWindow();View.drain();
        ActivityUsage d=sample(30,Metric.USAGE,3);SessionReadingTest.daily(d,ActivityUsageClient.Status.READY,30,System.currentTimeMillis());
        ActivityUsageChart c=(ActivityUsageChart)field(p,"chart");c.width=300;c.height=200;
        View previous=(View)field(p,"previousDate"),next=(View)field(p,"nextDate");
        check(!next.isEnabled()&&previous.isEnabled(),"latest selected day disables forward step");
        for(int i=1;i<30;i++) {
            previous.performClick();LocalDate date=d.end.minusDays(i);
            String read=((TextView)field(p,"selectedValue")).getText().toString();
            check(c.selectedDay().date.equals(date)&&read.contains(date.toString())&&a.analysisReading.daily[1].selectedDate.equals(date.toString()),"48dp day steps share chart/readout/canonical date");
            ((View)field(p,"selectedDetails")).performClick();android.app.AlertDialog dialog=(android.app.AlertDialog)field(p,"dialog");
            check(dialog.title.equals("UTC "+date),"detail consumes canonical date");dialog.dismiss();
        }
        check(!previous.isEnabled()&&next.isEnabled(),"oldest boundary disables previous step");
        next.performClick();check(c.selectedDay().date.equals(d.start.plusDays(1)),"reverse step after boundary is available");
        check(ActivityUsageClient.callbacks.isEmpty(),"date selection/details adds no requests");
        String legend=((TextView)field(p,"chartLegend")).getText().toString();check(legend.contains("按模型")&&legend.contains("model-0")&&legend.contains("| > 0 · 0 · —"),"model legend names bands and noncolor zero/unknown marks");
        check(((View)field(p,"selectedValue")).liveRegion==View.ACCESSIBILITY_LIVE_REGION_POLITE,"changed date readout is an accessible polite live region");
        p.onDetachedFromWindow();
    }
    static void stackedDrawing()throws Exception {
        for(int count:new int[]{7,30})for(int width:new int[]{180,240,360})for(float scale:new float[]{1,2}) {
            MainActivity a=new MainActivity();a.getResources().getDisplayMetrics().scaledDensity=scale;
            ActivityUsage d=sample(count,Metric.USAGE,8);ActivityUsageChart c=new ActivityUsageChart(a,date->{},()->{});c.width=width;c.height=220;c.data(d,d.start.toString());
            Canvas canvas=new Canvas();c.onDraw(canvas);float left=(Float)field(c,"left"),right=(Float)field(c,"right"),top=(Float)field(c,"top"),bottom=(Float)field(c,"bottom");
            for(int day=0;day<count;day++) {
                ActivityUsage.Day value=d.days.get(count-1-day);if(value.total==null||value.total==0)continue;
                float center=left+(right-left)*(day+.5f)/count;double height=0;int bands=0;
                for(int i=0;i<canvas.commands.length();i++) {
                    JSONObject cmd=canvas.commands.getJSONObject(i);if(!cmd.getString("kind").equals("selection")||!cmd.getString("style").equals("FILL"))continue;
                    JSONArray box=cmd.getJSONArray("args");if(Math.abs((box.getDouble(0)+box.getDouble(2))/2-center)>.01)continue;
                    check(box.getDouble(1)>=top-.01&&box.getDouble(3)<=bottom+.01&&box.getDouble(3)>=box.getDouble(1),"stack segment stays in plot and has nonnegative height");height+=box.getDouble(3)-box.getDouble(1);bands++;
                }
                double expected=Math.max(1.5,value.total/ActivityUsageChart.axisMaximum(d)*(bottom-top));
                check(bands==6&&Math.abs(height-expected)<.01,"stacked rendering preserves total bar height without normalization or filling unknown days");
            }
            android.text.SpannableStringBuilder legend=(android.text.SpannableStringBuilder)c.legend();
            check(legend.colors.size()==6,"each legend band has its own retained color span");
        }
    }
    static void captures()throws Exception {
        Path out=Paths.get("docs/v04212/chart-commands");Files.createDirectories(out);
        for(int n:new int[]{7,30})for(int width:new int[]{240,360})for(int theme:new int[]{1,2}) {
            Store.pref.edit().putInt("theme_mode",theme).apply();MainActivity a=new MainActivity();ActivityUsage d=sample(n,Metric.USAGE,8);
            ActivityUsageChart c=new ActivityUsageChart(a,date->{},()->{});c.width=width;c.height=220;c.data(d,d.end.minusDays(1).toString());Canvas canvas=new Canvas();c.onDraw(canvas);
            Files.write(out.resolve("stack-"+n+"-"+width+"-"+theme+".json"),canvas.commands.toString(2).getBytes("UTF-8"));
        }
        Store.pref.edit().putInt("theme_mode",1).apply();
    }
    public static void main(String[] args)throws Exception {
        if(args.length>0&&args[0].equals("gestures")){gestures();return;}
        projection();gestures();page();stackedDrawing();captures();
        System.out.println("PASS V0.42.12 trend "+checks+" assertions; synthetic inputs/framework event models, not native dispatch");
    }
}
