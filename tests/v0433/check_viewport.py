"""Execute the unchanged production viewport method against geometry-only Android substitutes."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import subprocess,sys
root=Path(__file__).resolve().parents[2]
s=source_text(root/'src/com/shwan/quotaglass/MainActivity.java')
a=s.index('    void reserveWidgetViewport(ScrollView scroll)');b=s.index('\n    ScrollView createContent()',a)
method=s[a:b]
source='''public final class ViewportTest {
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static class Params {int height,width,bottomMargin;Params(int w,int h){width=w;height=h;}}
 static class FrameLayout {static class LayoutParams extends Params {LayoutParams(int w,int h){super(w,h);}}}
 static class Configuration {float fontScale=1;}
 static class Metrics {float density=1;}
 static class Resources {Configuration config=new Configuration();Metrics metrics=new Metrics();Configuration getConfiguration(){return config;}Metrics getDisplayMetrics(){return metrics;}}
 static class Dock {int height;int getHeight(){return height;}}
 static class ScrollView {Object tag;Params params;boolean clip;Object getTag(){return tag;}void setLayoutParams(Params p){params=p;}void setClipToPadding(boolean b){clip=b;}}
 static class ChromeScrollView extends ScrollView {int bottom;boolean edge;void enableEdge(boolean b){edge=b;}void contentInsets(int l,int t,int r,int b){bottom=b;}}
 boolean wizard;Dock navigationDock;Resources res=new Resources();Resources getResources(){return res;}int dp(int n){return Math.round(n*res.metrics.density);}
 METHOD
 public static void main(String[]args){
  for(boolean analysis:new boolean[]{true,false})for(float scale:new float[]{1,1.5f,2})for(float density:new float[]{1,3})for(int height:new int[]{68,140}){
   ViewportTest host=new ViewportTest();host.res.config.fontScale=scale;host.res.metrics.density=density;host.navigationDock=new Dock();host.navigationDock.height=host.dp(height);
   ChromeScrollView scroll=new ChromeScrollView();if(analysis)scroll.tag="analysis:viewport";
   host.reserveWidgetViewport(scroll);
   check(scroll.params.bottomMargin==0,"analysis must keep drawable content behind the Dock instead of clipping at its top");
   check(scroll.params.height==-1,"viewport fills its parent");
   int expected=Math.max(scale>1.3f?80:68,height);
   check(scroll.bottom>=host.dp(expected+24),"last content can scroll to a readable position above the Dock");
   check(1200-scroll.bottom<=1200-host.dp(expected+12),"end scroll geometry clears the actual Dock");
  }
  ViewportTest h=new ViewportTest();h.wizard=true;ChromeScrollView s=new ChromeScrollView();h.reserveWidgetViewport(s);check(s.params==null,"wizard layout stays untouched");
  System.out.println("PASS full-height viewport/end-inset: "+checks+" geometry checks; not Android measurement or GPU proof");
 }
}'''.replace('METHOD',method)
out=root/'build/v0433-viewport';out.mkdir(parents=True,exist_ok=True);(out/'ViewportTest.java').write_text(source, encoding="utf-8")
p=subprocess.run(['java','com.sun.tools.javac.Main','--release','8','-d',str(out),str(out/'ViewportTest.java')],capture_output=True,text=True);print(p.stdout+p.stderr,end='');p.check_returncode()
p=subprocess.run(['java','-cp',str(out),'ViewportTest'],capture_output=True,text=True);print(p.stdout+p.stderr,end='');sys.exit(p.returncode)
