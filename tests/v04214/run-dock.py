from pathlib import Path
import subprocess,os
root=Path(__file__).resolve().parents[2];os.chdir(root)
scope={'__file__':str(root/'tests/dock-host/generate.py')}
exec((root/'tests/dock-host/generate.py').read_text(encoding="utf-8").split('for name,data in files.items():')[0],scope)
f=scope['files']
f['com/shwan/quotaglass/R.java']=f['com/shwan/quotaglass/R.java'].replace('nav_quota,','nav_analysis,nav_quota,')
f['android/content/Context.java']=f['android/content/Context.java'].replace('public float density=1;', 'public float density=1;public android.content.res.Resources resources=new android.content.res.Resources();public android.content.res.Resources getResources(){return resources;}')
f['android/content/res/Resources.java']='package android.content.res;public class Resources {public Configuration conf=new Configuration();public Configuration getConfiguration(){return conf;}}'
f['android/content/res/Configuration.java']='package android.content.res;public class Configuration {public float fontScale=1;}'
v=f['android/view/View.java'].replace('public void invalidate(){}','public boolean invalid=true;java.util.List<String> cache;public void invalidate(){invalid=true;}')
v=v.replace('public void setSelected(boolean b){}','public boolean selected;public void setSelected(boolean b){selected=b;}')
v=v.replace('public void draw(Canvas c){onDraw(c);}', '''public void draw(Canvas c){boolean cached=getClass().getSimpleName().equals("Material");if(cached&&!invalid&&cache!=null){c.trace.addAll(cache);return;}int start=c.trace.size();onDraw(c);if(cached){cache=new java.util.ArrayList<>(c.trace.subList(start,c.trace.size()));invalid=false;}}''')
v=v.replace('public Context getContext()', '''public android.content.res.Resources getResources(){return context.getResources();}
 public static class MeasureSpec {public static final int UNSPECIFIED=0,EXACTLY=1,AT_MOST=2;public static int makeMeasureSpec(int s,int m){return (s<<2)|m;}public static int getMode(int s){return s&3;}public static int getSize(int s){return s>>>2;}}
 public static int resolveSize(int wanted,int spec){return MeasureSpec.getMode(spec)==MeasureSpec.EXACTLY?MeasureSpec.getSize(spec):MeasureSpec.getMode(spec)==MeasureSpec.AT_MOST?Math.min(wanted,MeasureSpec.getSize(spec)):wanted;}
 int mw,mh;public int getMeasuredHeight(){return mh;}public void measure(int w,int h){onMeasure(w,h);}protected void onMeasure(int w,int h){mw=resolveSize(width,w);mh=resolveSize(height,h);}public Context getContext()''')
f['android/view/View.java']=v
f['android/widget/TextView.java']=f['android/widget/TextView.java'].replace('public void setTextSize(int i){}','public int size=12;public void setTextSize(int i){size=i;}public void setIncludeFontPadding(boolean b){}').replace('protected void onDraw(Canvas c)', '''protected void onMeasure(int w,int h){float sizePx=size*getResources().getConfiguration().fontScale;int bound=android.view.View.MeasureSpec.getSize(w);float natural=text.length()*sizePx*.65f;int lines=Math.max(1,(int)Math.ceil(natural/Math.max(1,bound)));super.onMeasure(w,android.view.View.MeasureSpec.makeMeasureSpec((int)Math.ceil(lines*sizePx*1.5),android.view.View.MeasureSpec.EXACTLY));}protected void onDraw(Canvas c)''')
t=f['com/shwan/quotaglass/DockHostTest.java'].replace('selected<3','selected<NavigationTabs.COUNT')
extra='''
  for(int tab=0;tab<NavigationTabs.COUNT;tab++)for(int mode:new int[]{0,1,2})for(boolean motion:new boolean[]{true,false}) {
   UiStyle.material=mode;InteractionMotion.enabled=motion;GlassMaterial.available=true;Context initial=new Context();
   GlassDock cold=new GlassDock(initial,new BackdropContent(initial),tab,tab,n->{});cold.setSize(328,68);
   check(field(field(cold,"selection"),"animator")==null,"cold start must not replay page animation");
   LinearLayout row=(LinearLayout)field(cold,"items");for(int i=0;i<4;i++)check(row.getChildAt(i).selected==(i==tab),"cold label state matches current page");
   Canvas first=new Canvas();cold.draw(first);check(first.trace.stream().filter(s->s.equals("glass:SELECTION")).count()==1,"first frame has one selected capsule");
   GlassMaterial.available=false;Canvas fallback=new Canvas();cold.draw(fallback);check(fallback.trace.stream().filter(s->s.equals("glass:SELECTION")).count()==1,"cached composed child rebuilt on fallback");
   GlassMaterial.available=true;Canvas ready=new Canvas();cold.draw(ready);check(ready.trace.stream().filter(s->s.equals("glass:SELECTION")).count()==1,"cached fallback rebuilt before composition");
   cold.finishMotion();cold.palette(new ThemeColors(initial));check((Float)field(cold,"position")==tab&&field(field(cold,"selection"),"animator")==null,"resume and palette keep target without replay");
  }
  for(float scale:new float[]{1,1.5f,2,3})for(int width:new int[]{192,280,328}) {
   Context sized=new Context();sized.resources.conf.fontScale=scale;GlassDock layout=new GlassDock(sized,new BackdropContent(sized),0,0,n->{});
   layout.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(500,View.MeasureSpec.AT_MOST));
   TextView[] names=(TextView[])field(layout,"labels");for(TextView name:names)check(layout.getMeasuredHeight()>=name.getMeasuredHeight()+36,"scaled labels fit above reserved Dock padding");
  }
  UiStyle.material=0;GlassMaterial.available=true;InteractionMotion.enabled=true;
'''
t=t.replace('  InteractionMotion.enabled=false;',extra+'  InteractionMotion.enabled=false;',1)
f['com/shwan/quotaglass/DockHostTest.java']=t
out=root/'build/v04214-dock-src'
for n,s in f.items():
 p=out/n;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(s, encoding="utf-8")
classes=root/'build/v04214-dock';classes.mkdir(exist_ok=True)
sources=list(out.rglob('*.java'))+[(Path(os.environ['DOCK_BASELINE']) if n=='GlassDock' and os.environ.get('DOCK_BASELINE') else root/'src/com/shwan/quotaglass'/f'{n}.java') for n in ('GlassDock','DockSpring','SpringMotion','NavigationTabs')]
result=subprocess.run(['java','com.sun.tools.javac.Main','--release','8','-encoding','UTF-8','-d',str(classes),*map(str,sources)],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True);print(result.stdout);result.check_returncode()
result=subprocess.run(['java','-cp',str(classes),'com.shwan.quotaglass.DockHostTest'],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True);print(result.stdout);result.check_returncode()
