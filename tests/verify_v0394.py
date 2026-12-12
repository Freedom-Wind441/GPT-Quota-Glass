"""Execute production cache/state methods with recording substitutes; no Android/GC claim."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import subprocess

r = Path(__file__).resolve().parents[1]
src = r / 'src/com/shwan/quotaglass'
scope = {'__file__': str(r / 'tests/verify_v0393.py')}
exec((r / 'tests/verify_v0393.py').read_text(encoding="utf-8").split('for name, text in files.items():')[0], scope)
files = scope['files']
extract = scope['extract']
main = source_text(src / 'MainActivity.java')
oldmain = (r / 'tests/fixtures/v0393-navigation.txt').read_text(encoding="utf-8")
out = r / 'build/v0394-host'
stubs = out / 'src'

files['android/graphics/RectF.java'] = '''package android.graphics;
public class RectF {public static int creates;public float left,top,right,bottom;
public RectF(){creates++;}public RectF(float l,float t,float r,float b){this();set(l,t,r,b);}
public void set(float l,float t,float r,float b){left=l;top=t;right=r;bottom=b;}}
'''
files['android/graphics/Color.java'] = '''package android.graphics;
public class Color {public static final int BLACK=0xff000000,WHITE=0xffffffff,TRANSPARENT=0;
public static int argb(int a,int r,int g,int b){return a<<24|r<<16|g<<8|b;}
public static int HSVToColor(float[] v){return 0xff000000|java.awt.Color.HSBtoRGB(v[0]/360,v[1],v[2]);}
public static void colorToHSV(int c,float[] v){java.awt.Color.RGBtoHSB(c>>16&255,c>>8&255,c&255,v);v[0]*=360;}}
'''
files['android/graphics/LinearGradient.java'] = '''package android.graphics;
public class LinearGradient extends Shader {public static int creates;public float x,y,ex,ey;public int[] colors;public float[] stops;
public LinearGradient(float x,float y,float ex,float ey,int[] c,float[] s,TileMode m){creates++;this.x=x;this.y=y;this.ex=ex;this.ey=ey;colors=c.clone();stops=s==null?null:s.clone();}
public LinearGradient(float x,float y,float ex,float ey,int a,int b,TileMode m){this(x,y,ex,ey,new int[]{a,b},null,m);}}
'''
files['android/graphics/RadialGradient.java'] = '''package android.graphics;
public class RadialGradient extends Shader {public static int creates;public float x,y,r;public int alpha;public int[] colors;
public RadialGradient(float x,float y,float r,int[] c,float[] stops,TileMode m){creates++;this.x=x;this.y=y;this.r=r;colors=c.clone();alpha=c[0]>>>24;}
public RadialGradient(float x,float y,float r,int a,int b,TileMode m){this(x,y,r,new int[]{a,b},null,m);}}
'''
files['android/graphics/SweepGradient.java'] = '''package android.graphics;public class SweepGradient extends Shader {
public static int creates;public float x,y;public int[] colors;public SweepGradient(float x,float y,int[] c,float[] p){creates++;this.x=x;this.y=y;colors=c.clone();}}
'''
files['android/graphics/PorterDuff.java'] = 'package android.graphics;public class PorterDuff {public enum Mode {SRC_OVER}}'
files['android/graphics/ComposeShader.java'] = '''package android.graphics;public class ComposeShader extends Shader {
public static int creates;public Shader sweep,radial;public ComposeShader(Shader s,Shader r,PorterDuff.Mode m){creates++;sweep=s;radial=r;}}
'''

# Production caches with every stored dependency exposed to the test.
material = (src / 'GlassMaterial.java').read_text(encoding="utf-8")
files['com/shwan/quotaglass/CacheProbe.java'] = '''package com.shwan.quotaglass;import android.graphics.*;
class CacheProbe {
RectF shape=new RectF();LinearGradient fallbackEdge;float edgeLeft,edgeTop,edgeRight,edgeBottom;
RadialGradient pressLight;float lightX,lightY,lightRadius,touchX,touchY,press;int lightColor;
LinearGradient edge(){return fallbackEdge();}RadialGradient light(float h){return pressLight(h);}
''' + extract(material, 'private LinearGradient fallbackEdge()') + extract(material, 'private RadialGradient pressLight(float height)') + '\n}'
chrome = (src / 'ChromeScrollView.java').read_text(encoding="utf-8")
files['com/shwan/quotaglass/FadeProbe.java'] = '''package com.shwan.quotaglass;import android.graphics.*;
class FadeProbe {float band=80,core=60,fadeBand,fadeCore;int fadeAlpha;LinearGradient fadeGradient;
LinearGradient apply(float a){return fadeGradient(a);}
''' + extract(chrome, 'private LinearGradient fadeGradient(float amount)') + '\n}'
wheel = (src / 'ColorWheel.java').read_text(encoding="utf-8")
files['com/shwan/quotaglass/WheelProbe.java'] = '''package com.shwan.quotaglass;import android.graphics.*;
class WheelProbe {float hue,saturation,value=1,cx=100,cy=110,r=80;
float[] hsv=new float[3];int[] wheelColors=new int[13],radialColors=new int[2];Shader wheelShader;
float shaderX,shaderY,shaderRadius,shaderValue;Shader apply(){return wheelShader();}
''' + extract(wheel, 'private Shader wheelShader()') + extract(wheel, 'int color()') + '\n}'
slider = (src / 'LiquidSlider.java').read_text(encoding="utf-8")
files['com/shwan/quotaglass/RailProbe.java'] = '''package com.shwan.quotaglass;import android.graphics.*;
class RailProbe {float[] railHsv=new float[3];LinearGradient brightnessGradient;
float gradientLeft,gradientRight,gradientY;int gradientColor;ThemeColors colors=new ThemeColors();
LinearGradient apply(float l,float r,float y){return brightnessGradient(l,r,y);}
''' + extract(slider, 'private LinearGradient brightnessGradient(float left') + '\n}'

files['android/view/View.java'] = files['android/view/View.java'].replace('public boolean enabled=true;', '''public float alpha=1;
public void setTranslationX(float x){tx=x;}public float getTranslationX(){return tx;}
public void setAlpha(float a){alpha=a;}public void removeCallbacks(Runnable r){removed=r;}public Runnable removed;
public boolean enabled=true;''')
files['com/shwan/quotaglass/ChromeScrollView.java'] = files['com/shwan/quotaglass/ChromeScrollView.java'].replace('LinearLayout content;', 'boolean blocked;void blockTransitionInput(boolean b){blocked=b;}LinearLayout content;')
files['com/shwan/quotaglass/GlassDock.java'] = files['com/shwan/quotaglass/GlassDock.java'].replace('public GlassDock(', 'int selected;void select(int t){selected=t;}public GlassDock(')
files['com/shwan/quotaglass/SwipeRoot.java'] = '''package com.shwan.quotaglass;import android.content.*;import android.view.*;
class SwipeRoot extends ViewGroup {SwipeRoot(Context c){super(c);}}
'''
# Execute the real pre-build state save/restore block, rather than a duplicate position model.
prelude = extract(main, 'void renderFrame()').split('        colors = new ThemeColors(uiContext());')[0]
prelude = prelude.replace('void renderFrame()', 'int renderPosition()') + '\nreturn y;\n}'
oldprelude = extract(oldmain, 'void renderFrame()').split('        colors = new ThemeColors(uiContext());')[0]
oldprelude = oldprelude.replace('void renderFrame()', 'int oldRenderPosition()') + '\nreturn y;\n}'
files['com/shwan/quotaglass/NavProbe.java'] = '''package com.shwan.quotaglass;import android.content.*;import android.view.*;import android.widget.*;import java.util.*;
class NavProbe extends Context {
int navigationToken,renderGeneration,tab,prunes;boolean paging,wizard,renderedWizard;
View previewScroll;ChromeScrollView currentScroll;BackdropContent contentHost;GlassDock navigationDock;
SwipeRoot wizardExitOverlay;Runnable wizardExitStart;String contentKey="old",targetKey="old";Map<String,Integer> scrollPositions=new HashMap<>();
Object wizardFooter,wizardDots,wizardNext,wizardBack,wizardRing,wizardPercent,themeAnimatorDummy;
Map<Object,Object> freshTexts=new HashMap<>(),resetTexts=new HashMap<>();List<Object> queryButtons=new ArrayList<>();
long displayedVersion;Handler h=new Handler();Runnable deferredWizardRefresh=()->{};
Dummy themeAnimator;static class Dummy {void cancel(){}}
String navigationKey(){return targetKey;}void pruneTracked(){prunes++;}
void clearPreview(){if(previewScroll!=null){previewScroll.animate().cancel();contentHost.removeView(previewScroll);previewScroll=null;}}
''' + extract(main, 'void settleNavigation()') + extract(main, 'void clearWizardExit()') + prelude + extract(oldmain, 'void settleNavigation()').replace('void settleNavigation()', 'void oldSettleNavigation()') + oldprelude + '\n}'

files['com/shwan/quotaglass/V0394Test.java'] = '''package com.shwan.quotaglass;
import android.view.*;import android.widget.*;import android.graphics.*;import android.content.*;import java.util.*;
public class V0394Test {
static int checks;static void check(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
static MotionEvent e(int a){return new MotionEvent(a,20,30);}
static void eq(LinearGradient g,float x,float y,float ex,float ey,int[] c,float[] stops){
 check(g.x==x&&g.y==y&&g.ex==ex&&g.ey==ey&&Arrays.equals(g.colors,c)&&Arrays.equals(g.stops,stops),"exact linear parameters");}
public static void main(String[] args){
 V0393Test.main(args);
 Context c=new Context();ViewGroup root=new ViewGroup(c),group=new ViewGroup(c);root.addView(group);
 View a=new View(c),b=new View(c);group.addView(a);group.addView(b);
 PressMotion.event(a,e(0));PressMotion.event(b,e(0));PressMotion.resetTree(root);
 check(a.sx==1&&b.sx==1&&group.getClipChildren()&&root.getClipChildren(),"pause clears simultaneous presses and shared clipping");
 android.animation.ValueAnimator.all.get(android.animation.ValueAnimator.all.size()-1).advance(1);check(group.getClipChildren(),"old completions cannot reborrow clipping");
 for(int i=0;i<100;i++){PressMotion.event(a,e(0));PressMotion.event(a,e(1));PressMotion.event(a,e(0));PressMotion.resetTree(root);check(a.sx==1&&group.getClipChildren(),"repeated interruption neutral");}
 PressMotion.event(a,e(0));PressMotion.event(a,e(1));PressMotion.resetTree(root);check(a.sx==1&&root.getClipChildren(),"mid-release pause restores scale");
 PressMotion.resetTree(null);GlassTouch.cancelRoot(null);
 GlassTouch light=new GlassTouch(a);light.observe();GlassTouch.trackRoot(root,e(0));GlassTouch.cancelRoot(root);
 Canvas draw=new Canvas();light.draw(draw,new RectF(0,0,100,100),20);check(draw.lights==0,"pause while held clears light without up event");
 GlassTouch.trackRoot(root,e(0));draw=new Canvas();light.draw(draw,new RectF(0,0,100,100),20);check(draw.lights==1,"fresh input works after pause");
 GlassTouch.trackRoot(root,e(1));android.animation.ValueAnimator fade=android.animation.ValueAnimator.all.get(android.animation.ValueAnimator.all.size()-1);
 GlassTouch.cancelRoot(root);check(fade.cancelled,"pause cancels in-flight fade");light.release();
 CacheProbe p=new CacheProbe();p.shape.set(1,2,101,52);LinearGradient edge=p.edge();int linear=LinearGradient.creates;
 for(int i=0;i<1000;i++)check(p.edge()==edge,"stationary fallback edge reused");check(LinearGradient.creates==linear,"no new fallback edge gradients");
 eq(edge,1,2,101,52,new int[]{0x70ffffff,0x04ffffff,0x22000000},new float[]{0,.55f,1});
 for(int axis=0;axis<4;axis++){if(axis==0)p.shape.left++;if(axis==1)p.shape.top++;if(axis==2)p.shape.right++;if(axis==3)p.shape.bottom++;LinearGradient next=p.edge();check(next!=edge,"every edge coordinate invalidates");edge=next;}
 p.press=1;p.touchX=10;p.touchY=20;RadialGradient g=p.light(50);int radial=RadialGradient.creates;
 for(int i=0;i<1000;i++)check(p.light(50)==g,"stationary nonliquid light reused");check(RadialGradient.creates==radial,"no new stationary press gradients");
 check(g.x==10&&g.y==20&&g.r==50&&g.colors[0]==0x0affffff&&g.colors[1]==0,"original light parameters");
 p.press=.96f;check(p.light(50)==g,"same quantized alpha reuses exact original colors");
 p.press=.8f;check(p.light(50)!=g&&p.light(50).alpha==8,"alpha change invalidates");g=p.light(50);
 p.touchX++;check(p.light(50)!=g,"light x invalidates");g=p.light(50);p.touchY++;check(p.light(50)!=g,"light y invalidates");g=p.light(50);check(p.light(51)!=g,"height invalidates");
 FadeProbe f=new FadeProbe();LinearGradient mask=f.apply(1);linear=LinearGradient.creates;
 for(int i=0;i<1000;i++)check(f.apply(1)==mask,"fade mask reused");check(LinearGradient.creates==linear,"no stationary fade allocations");
 eq(mask,0,0,0,80,new int[]{0xff000000,0xff000000,0},new float[]{0,.75f,1});
 f.band=100;check(f.apply(1)!=mask,"fade band invalidates");mask=f.apply(1);f.core=70;check(f.apply(1)!=mask,"fade core invalidates");mask=f.apply(1);check(f.apply(.5f)!=mask&&f.apply(.5f).colors[0]==0x80000000,"fade alpha exact");
 RailProbe rail=new RailProbe();rail.colors.fill=0xff336699;LinearGradient rg=rail.apply(40,280,25);linear=LinearGradient.creates;
 for(int i=0;i<1000;i++)check(rail.apply(40,280,25)==rg,"rail reused");check(LinearGradient.creates==linear,"no stationary rail allocations");
 float[] hsv=new float[3];Color.colorToHSV(rail.colors.fill,hsv);hsv[2]=1;
 eq(rg,40,25,280,25,new int[]{Color.BLACK,Color.HSVToColor(hsv)},null);
 for(int color:new int[]{0xff112233,0xffaaaaaa,0xff00cc77}){rail.colors.fill=color;LinearGradient next=rail.apply(40,280,25);check(next!=rg,"theme color invalidates rail");Color.colorToHSV(color,hsv);hsv[2]=1;eq(next,40,25,280,25,new int[]{Color.BLACK,Color.HSVToColor(hsv)},null);rg=next;}
 check(rail.apply(41,280,25)!=rg,"left invalidates");rg=rail.apply(41,280,25);check(rail.apply(41,281,25)!=rg,"right invalidates");rg=rail.apply(41,281,25);check(rail.apply(41,281,26)!=rg,"height center invalidates");
 WheelProbe w=new WheelProbe();Shader shader=w.apply();int sweep=SweepGradient.creates,compose=ComposeShader.creates;radial=RadialGradient.creates;
 for(int i=0;i<1000;i++){w.hue=i%360;w.saturation=(i%100)/100f;check(w.apply()==shader,"hue/saturation do not change wheel background");check(w.color()==Color.HSVToColor(new float[]{w.hue,w.saturation,w.value}),"selected color exact after cached array reuse");}
 check(SweepGradient.creates==sweep&&ComposeShader.creates==compose&&RadialGradient.creates==radial,"no stationary wheel shader allocation");
 for(float value:new float[]{0,.2f,.7f,1}){w.value=value;ComposeShader composed=(ComposeShader)w.apply();SweepGradient s=(SweepGradient)composed.sweep;RadialGradient ra=(RadialGradient)composed.radial;
 for(int i=0;i<13;i++)check(s.colors[i]==Color.HSVToColor(new float[]{i*30f,1,value}),"all wheel colors match original");check(ra.colors[0]==Color.HSVToColor(new float[]{0,0,value})&&ra.colors[1]==0,"radial colors exact");}
 shader=w.apply();w.cx++;check(w.apply()!=shader,"wheel x invalidates");shader=w.apply();w.cy++;check(w.apply()!=shader,"wheel y invalidates");shader=w.apply();w.r++;check(w.apply()!=shader,"density/size radius invalidates");
 QuotaRing ring=new QuotaRing(c,1,new ThemeColors());draw=new Canvas();int rects=RectF.creates;for(int i=0;i<1000;i++)ring.onDraw(draw);check(RectF.creates==rects,"ring draws allocate no rectangles");
 NavProbe nav=new NavProbe();nav.contentHost=new BackdropContent(nav);nav.currentScroll=new ChromeScrollView(nav);nav.contentHost.addView(nav.currentScroll);View preview=new View(nav);nav.contentHost.addView(preview);nav.previewScroll=preview;nav.currentScroll.tx=40;
 nav.oldSettleNavigation();check(nav.previewScroll==preview&&nav.contentHost.getChildCount()==2&&nav.currentScroll.tx==40,"baseline counterexample: dragging preview survives old settle");
 nav.settleNavigation();check(nav.previewScroll==null&&nav.contentHost.getChildCount()==1&&nav.currentScroll.tx==0&&!nav.paging,"drag without paging settles before navigation/pause");
 nav.currentScroll.tx=-8;nav.settleNavigation();check(nav.currentScroll.tx==0,"boundary drag without preview settles");
 nav.paging=true;nav.currentScroll.blocked=true;View obsolete=new View(nav);nav.contentHost.addView(obsolete);int generation=nav.renderGeneration;
 nav.settleNavigation();check(!nav.currentScroll.blocked&&!nav.paging&&nav.contentHost.getChildCount()==1&&nav.renderGeneration==generation+1,"interrupted committed page keeps current and invalidates completion");
 ViewGroup overlayHost=new ViewGroup(nav);SwipeRoot overlay=new SwipeRoot(nav);overlayHost.addView(overlay);nav.wizardExitOverlay=overlay;Runnable start=()->{};nav.wizardExitStart=start;nav.paging=true;
 nav.settleNavigation();check(overlayHost.getChildCount()==0&&overlay.removed==start&&nav.wizardExitStart==null&&nav.wizardExitOverlay==null&&!nav.paging,"wizard overlay and pending start released on interruption");
 nav.currentScroll.y=90;nav.contentKey="old";nav.targetKey="new";nav.scrollPositions.put("new",25);
 check(nav.oldRenderPosition()==90,"baseline counterexample: old root render uses source scroll for new target");nav.contentKey="old";
 check(nav.renderPosition()==25&&nav.scrollPositions.get("old")==90,"new intent restores destination position, not source");
 nav.currentScroll.y=37;nav.contentKey=nav.targetKey="new";check(nav.renderPosition()==37,"same-page resume keeps live position");
 nav.currentScroll.y=70;nav.targetKey="unvisited";check(nav.renderPosition()==0,"new page starts at top");nav.wizard=true;check(nav.renderPosition()==0,"wizard starts at top");
 System.out.println("PASS V0.39.4: "+checks+" cache parameter/state assertions; unchanged 1000-call cache probes create zero extra gradients/shaders, ring zero rectangles. Recording substitutes; no device GC/frame timing.");
}}
'''
for name, text in files.items():
    p = stubs / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(text, encoding="utf-8")
subprocess.run(['java', '-jar', str(r.parent / 'toolchain/ecj.jar'), '-source', '8', '-target', '8',
                '-proc:none', '-d', str(out / 'classes'), *map(str, stubs.rglob('*.java')),
                *[str(src / (n + '.java')) for n in ['GlassTouch','PressMotion','QuotaRing','RingPolicy']]], check=True)
subprocess.run(['java', '-cp', str(out / 'classes'), 'com.shwan.quotaglass.V0394Test'], check=True)

# Wiring checks are explicitly separate from executed methods.
pause = extract(main, 'protected void onPause()')
assert all(s in pause for s in ['settleNavigation();','PressMotion.resetTree(screenRoot);','GlassTouch.cancelRoot(screenRoot);'])
exit_motion = extract(main, 'void finishWizard()')
assert 'generation != renderGeneration || token != navigationToken' in exit_motion
assert 'wizardExitOverlay != outgoing' in exit_motion
assert 'clearWizardExit();' in extract(main, 'void renderFrame()')
assert 'material.clipBounds' in (src / 'GlassDock.java').read_text(encoding="utf-8")
assert 'new RectF(' not in extract((src / 'GlassDock.java').read_text(encoding="utf-8"), 'protected void dispatchDraw(Canvas canvas)')
print('PASS static pause, wizard generation guards, and Dock reusable clipping wiring; not Android execution')
