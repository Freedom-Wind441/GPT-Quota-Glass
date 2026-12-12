package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import java.time.*;
import java.util.*;
import java.nio.file.*;
import org.json.*;

/** Production drawing, input and page state with explicit framework/HTTP fixtures. */
public final class ChartLinkTest {
    static int checks;
    static void check(boolean yes, String why) { checks++; if (!yes) throw new AssertionError(why); }
    static Object field(Object o,String name) throws Exception { return PlanUsageUiTest.field(o,name); }
    static ActivityUsage sample(int count, Metric metric, double max) {
        LocalDate end=LocalDate.now(ZoneOffset.UTC);
        List<ActivityUsage.Day> days=new ArrayList<>();
        for(int i=0;i<count;i++) {
            Double total=i==1?null:i==2?0d:i==3?metric==Metric.USAGE?.001:1d:i==4?metric==Metric.USAGE?.099:2d:max;
            Map<String,Map<String,Double>> groups=new LinkedHashMap<>();
            groups.put(metric==Metric.SKILLS||metric==Metric.PLUGINS?"tool":"model",Collections.singletonMap("synthetic-day-"+i,1d));
            days.add(new ActivityUsage.Day(end.minusDays(i),total,groups));
        }
        return new ActivityUsage(metric,end.minusDays(count-1),end,"credits",null,days);
    }
    static float x(ActivityUsageChart c,int index,int count)throws Exception {
        c.onDraw(new Canvas()); float l=(Float)field(c,"left"),r=(Float)field(c,"right");return l+(r-l)*(index+.5f)/count;
    }
    static void event(ActivityUsageChart c,int action,float x,float y) { c.onTouchEvent(new MotionEvent(action,x,y)); }
    static void tap(ActivityUsageChart c,int index,int count)throws Exception {
        float x=x(c,index,count); event(c,0,x,50);event(c,1,x,50);
    }
    static void input() throws Exception {
        MainActivity a=new MainActivity(); List<LocalDate> selected=new ArrayList<>(); int[] details={0};
        ActivityUsageChart c=new ActivityUsageChart(a,selected::add,()->details[0]++);c.width=300;c.height=200;
        ActivityUsage data=sample(7,Metric.USAGE,100);c.data(data,null);ViewGroup parent=new LinearLayout(a);parent.addView(c);
        for(int i=0;i<7;i++) {tap(c,i,7);check(selected.get(i).equals(data.start.plusDays(i)),"touch chronological date maps to newest-first result");}
        check(details[0]==0&&!parent.disallow,"touch selects without opening dialog or reserving ancestors");
        float x=x(c,0,7);
        for(int direction=0;direction<2;direction++) {
            int n=selected.size();event(c,0,x,50);event(c,2,x+(direction==0?40:0),50+(direction==1?40:0));event(c,1,x,50);
            check(selected.size()==n&&!parent.disallow,"horizontal/vertical drag never commits selection, even after returning to origin");
        }
        for(String exit:new String[]{"cancel","pointer","focus","visibility","window","disable","detach","data","explicit"}) {
            int n=selected.size();event(c,0,x,50);
            switch(exit) {
                case "cancel":event(c,3,x,50);break;
                case "pointer":event(c,5,x,50);break;
                case "focus":c.onWindowFocusChanged(false);break;
                case "visibility":c.onVisibilityChanged(c,View.GONE);break;
                case "window":c.onWindowVisibilityChanged(View.GONE);break;
                case "disable":c.setEnabled(false);c.setEnabled(true);break;
                case "detach":c.onDetachedFromWindow();c.attached=true;break;
                case "data":c.data(data,null);break;
                default:c.cancelInput();
            }
            event(c,1,x,50);check(selected.size()==n&&!parent.disallow,"input release: "+exit);
        }
        int n=selected.size();event(c,0,x,50);event(c,1,x+30,50);check(selected.size()==n,"UP displacement rejected without MOVE");
        c.select(data.start);check(!c.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,null),"accessibility first bound");
        for(int i=1;i<7;i++) {check(c.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,null),"accessible forward");check(c.selectedDay().date.equals(data.start.plusDays(i)),"accessible date matches chart");}
        check(!c.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,null),"accessible last bound");
        c.onKeyDown(KeyEvent.KEYCODE_MOVE_HOME,new KeyEvent());check(c.selectedDay().date.equals(data.start),"keyboard home chronological");
        c.onKeyDown(KeyEvent.KEYCODE_MOVE_END,new KeyEvent());check(c.selectedDay().date.equals(data.end),"keyboard end chronological");
        c.select(data.end.minusDays(1));check(c.getStateDescription().toString().contains("当日总量未知"),"unknown is spoken as unknown");
        c.select(data.end.minusDays(2));check(c.getStateDescription().toString().contains("0 套餐用量积分"),"real zero is spoken with unit");
        AccessibilityNodeInfo node=new AccessibilityNodeInfo();c.onInitializeAccessibilityNodeInfo(node);
        check(node.className.equals("android.widget.SeekBar")&&node.range.min==0&&node.range.max==6&&node.range.value==4,"accessible range and current date index");
        c.performClick();check(details[0]==1,"accessible click opens selected details once");
        c.setEnabled(false);c.performClick();check(details[0]==1,"disabled click rejected");
        c.setEnabled(true);c.data(null,null);check(!c.performClick(),"cleared result cannot open old details");
    }
    static void page() throws Exception {
        MainActivity a=new MainActivity();a.analysisMode=1;a.accountSection=1;
        ActivityUsagePage p=new ActivityUsagePage(a,()->true);ScrollView scroll=new ScrollView(a);scroll.addView(p);p.onAttachedToWindow();View.drain();
        p.load();ActivityUsage data=sample(7,Metric.USAGE,2);SessionReadingTest.daily(data,ActivityUsageClient.Status.READY,7,System.currentTimeMillis());
        ActivityUsageChart c=(ActivityUsageChart)field(p,"chart");c.width=300;c.height=200;
        scroll.scrollTo(0,321);p.getViewTreeObserver().fire();
        for(int i=0;i<7;i++) {
            tap(c,i,7);ActivityUsage.Day day=data.days.get(6-i);
            String read=((TextView)field(p,"selectedValue")).getText().toString();
            check(read.contains(day.date.toString())&&read.contains(day.total==null?"当日总量未知":ActivityUsageFormat.value(day.total,false)),"readout selects same day/value");
            ((View)field(p,"selectedDetails")).performClick();AlertDialog d=(AlertDialog)field(p,"dialog");
            check(d.title.equals("UTC "+day.date)&&PlanUsageUiTest.text(d.view).contains("synthetic-day-"+(6-i)),"dialog uses exact selected day/group");
            d.dismiss();View.drain();check(field(p,"dialog")==null&&scroll.getScrollY()==321,"dismiss releases dialog without scrolling page");
        }
        tap(c,0,7);AnalysisReadingState.Reading saved=a.analysisReading.daily[0];
        check(saved.selectedDate.equals(data.start.toString()),"reading owns UTC date");
        View first=((ViewGroup)field(p,"days")).getChildAt(0);((ViewGroup)first).getChildAt(0).performClick();
        check(c.selectedDay().date.equals(data.end),"inline day detail also updates chart selection");
        tap(c,0,7);p.onDetachedFromWindow();
        p=new ActivityUsagePage(a,()->true);scroll.children.clear();scroll.addView(p);p.onAttachedToWindow();View.drain();
        c=(ActivityUsageChart)field(p,"chart");c.width=300;c.height=200;
        check(c.selectedDay().date.equals(data.start)&&scroll.getScrollY()==321,"recreation preserves date and reading position");
        SessionReadingTest.range(p,30);p.load();ActivityUsage thirty=sample(30,Metric.USAGE,2);SessionReadingTest.daily(thirty,ActivityUsageClient.Status.READY,30,System.currentTimeMillis());tap(c,2,30);
        SessionReadingTest.range(p,7);check(c.selectedDay().date.equals(data.start),"7-day selection isolated");
        SessionReadingTest.range(p,30);check(c.selectedDay().date.equals(thirty.start.plusDays(2)),"30-day selection isolated");
        check(ActivityUsageClient.callbacks.isEmpty(),"selection/details/navigation never issue network requests");
        ((View)field(p,"selectedDetails")).performClick();AlertDialog active=(AlertDialog)field(p,"dialog");p.inactive();
        check(active.dismissed&&field(p,"dialog")==null,"page exit releases detail");
        tap(c,0,30);((View)field(p,"selectedDetails")).performClick();AlertDialog stale=(AlertDialog)field(p,"dialog");
        p.load();SessionReadingTest.daily(sample(30,Metric.USAGE,3),ActivityUsageClient.Status.READY,30,System.currentTimeMillis());
        check(stale.dismissed&&field(p,"dialog")==null&&c.selectedDay().date.equals(thirty.start),"new same-range snapshot closes stale dialog and preserves selected date");
        QueryState.revision++;Store.pref.fire("session");View.drain();
        check(a.analysisReading.daily[1].selectedDate==null&&((View)field(p,"selectedValue")).getVisibility()==View.GONE,"identity clears selected private result");p.onDetachedFromWindow();
    }
    static void plots() throws Exception {
        JSONArray captures=new JSONArray();int matrix=0;
        for(int count:new int[]{7,30}) for(int width:new int[]{180,240,360,480}) for(float scale:new float[]{1,1.5f,2,3})
            for(Metric metric:Metric.values()) for(double max:new double[]{0,1,.00001,123456789,1e308,Double.MIN_VALUE}) {
                if(metric!=Metric.USAGE&&(max==.00001||max==Double.MIN_VALUE))continue;
                MainActivity a=new MainActivity();a.getResources().getDisplayMetrics().scaledDensity=scale;
                ActivityUsageChart c=new ActivityUsageChart(a,d->{},()->{});c.width=width;c.height=180+(int)Math.max(0,(scale-1)*45);
                ActivityUsage data=sample(count,metric,max);c.data(data,data.start.toString());Canvas canvas=new Canvas();c.onDraw(canvas);
                check((Float)field(c,"right")>(Float)field(c,"left")&&(Float)field(c,"bottom")>(Float)field(c,"top"),"plot retains positive area");
                check(Double.isFinite(ActivityUsageChart.axisMaximum(data))&&ActivityUsageChart.axisMaximum(data)>0,"axis finite nonzero");
                Paint measure=new Paint(1);double previousRight=-1;int outlines=0;
                for(int i=0;i<canvas.commands.length();i++) {
                    JSONObject cmd=canvas.commands.getJSONObject(i);JSONArray args=cmd.getJSONArray("args");String kind=cmd.getString("kind");
                    if(kind.equals("text")) {
                        String text=args.getString(0);measure.setTextSize((float)cmd.getDouble("size"));double w=measure.measureText(text),x=args.getDouble(1);
                        String align=cmd.getString("align");double l=align.equals("RIGHT")?x-w:align.equals("CENTER")?x-w/2:x;
                        check(l>=-.01&&l+w<=width+.01,"axis/date labels fit measured width");
                        check(args.getDouble(2)>=0&&args.getDouble(2)<=c.height,"label baseline stays in chart");
                        if(text.matches("[0-9]{2}/[0-9]{2}")){check(l>=previousRight,"date labels do not overlap");previousRight=l+w;}
                    } else for(int j=0;j<args.length();j++) if(args.get(j) instanceof Number)check(Double.isFinite(args.getDouble(j)),"finite draw coordinate");
                    if(kind.equals("selection")&&cmd.getString("style").equals("STROKE"))outlines++;
                }
                check(outlines==1,"selected day has a noncolor outline");matrix++;
                if(width==240&&scale==2&&metric==Metric.USAGE&&max==123456789)captures.put(new JSONObject().put("days",count).put("width",width).put("scale",scale).put("commands",canvas.commands));
            }
        Files.write(Paths.get("docs/v04210/chart-captures.json"),captures.toString(2).getBytes("UTF-8"));
        System.out.println("PASS "+matrix+" chart draw matrices; recording Canvas/font models, not native pixels");
    }
    public static void main(String[] args) throws Exception { input();page();plots();System.out.println("PASS V0.42.7 chart/link "+checks+" assertions; framework, HTTP and font fixtures; no native gesture/visual/performance claim"); }
}
