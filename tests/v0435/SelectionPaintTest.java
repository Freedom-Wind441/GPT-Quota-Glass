package com.shwan.quotaglass;
import android.graphics.*;import com.shwan.quotaglass.core.*;import java.time.*;import java.util.*;import org.json.*;
/** Production Canvas commands; this does not prove Android pixels. */
public final class SelectionPaintTest{
 static int checks;static void check(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 static ActivityUsage data(int count,ActivityUsage.Metric metric){LocalDate end=LocalDate.now(ZoneOffset.UTC);List<ActivityUsage.Day> days=new ArrayList<>();for(int i=0;i<count;i++)days.add(new ActivityUsage.Day(end.minusDays(count-1-i),i==0?null:i==1?0d:3d,Collections.emptyMap()));return new ActivityUsage(metric,end.minusDays(count-1),end,metric==ActivityUsage.Metric.USAGE?"percent":"count",null,days);}
 public static void main(String[]args)throws Exception{
  for(int theme:new int[]{1,2})for(int count:new int[]{7,30})for(int width:new int[]{180,300,480})for(ActivityUsage.Metric metric:ActivityUsage.Metric.values()){
   Store.pref.edit().putInt("theme_mode",theme).apply();MainActivity a=new MainActivity();ThemeColors colors=new ThemeColors(a);ActivityUsage data=data(count,metric);ActivityUsageChart c=new ActivityUsageChart(a,d->{},()->{});c.width=width;c.height=220;c.data(data,null);
   for(int index:new int[]{0,1,2,count-1}){
    c.select(data.start.plusDays(index));Canvas canvas=new Canvas();c.onDraw(canvas);int outlines=0,active=0,muted=0,zero=0,missing=0;
    for(int j=0;j<canvas.commands.length();j++){JSONObject cmd=canvas.commands.getJSONObject(j);String kind=cmd.getString("kind"),style=cmd.getString("style");if(kind.equals("selection")&&style.equals("STROKE"))outlines++;if(kind.equals("selection")&&style.equals("FILL")){if(cmd.getInt("color")==colors.dataFill())active++;else muted++;}if(kind.equals("circle"))zero++;if(kind.equals("line")&&cmd.getInt("color")==colors.muted)missing++;}
    check(outlines==0,"selected bar must not draw a rectangular selection outline");
    check(active==(index>=2?1:0),"only the selected positive bar uses full graphic color");check(muted==count-2-(index>=2?1:0),"other positive bars stay muted");check(zero==1&&missing>=1,"zero and missing marks remain after removing selection box");
    check(c.selectedDay().date.equals(data.start.plusDays(index)),"paint change preserves selected date");
   }
  }
  System.out.println("PASS selection paint: "+checks+" production Canvas command checks; no Android pixels");
 }
}
