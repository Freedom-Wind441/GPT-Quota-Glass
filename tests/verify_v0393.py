"""Production lifecycle/cache regression with recording substitutes; no Android/GPU claims."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import subprocess

r = Path(__file__).resolve().parents[1]
scope = {'__file__': str(r / 'tests/verify_v0391.py')}
prior = (r / 'tests/verify_v0391.py').read_text(encoding="utf-8")
exec(prior.split('for name,text in files.items():')[0], scope)
files = scope['files']
src = r / 'src/com/shwan/quotaglass'
out = r / 'build/v0393-host'
stubs = out / 'src'
view = files['android/view/View.java']
view = view.replace('public boolean enabled=true;', '''public static final int VISIBLE=0;
public boolean shown=true,windowAttached=true;public int windowVisibility;
public boolean isAttachedToWindow(){return windowAttached;}
public boolean isShown(){return shown && (!(parent instanceof View)||((View)parent).isShown());}
public int getWindowVisibility(){return windowVisibility;}
protected void onWindowVisibilityChanged(int v){}protected void onVisibilityChanged(View v,int visibility){}
public boolean enabled=true;''')
files['android/view/View.java'] = view

files['com/shwan/quotaglass/MainActivity.java'] = files['com/shwan/quotaglass/MainActivity.java'].replace('boolean paging,', 'boolean presentationActive=true;boolean paging,')

# Execute the actual pruning method, with observable collections and a view tree.
files['com/shwan/quotaglass/RetentionProbe.java'] = '''package com.shwan.quotaglass;
import java.util.*;import android.view.*;import android.widget.*;
class RetentionProbe {
Map<TextView,Integer> freshTexts=new HashMap<>(),resetTexts=new HashMap<>();
ArrayList<TextView> queryButtons=new ArrayList<>();View currentScroll;
QuotaRing wizardRing;TextView wizardPercent;boolean wizard;int step;
void bindWizardRing(View v){}
''' + scope['method']('boolean inCurrent(') + scope['method']('void pruneTracked()') + '\n}'

chrome = (src / 'ChromeScrollView.java').read_text(encoding="utf-8")
def extract(text, signature):
    start = text.index(signature); i = text.index('{', start); depth = 1; j = i + 1
    while depth:
        if text[j] == '{': depth += 1
        elif text[j] == '}': depth -= 1
        j += 1
    return text[start:j]

files['com/shwan/quotaglass/EffectProbe.java'] = '''package com.shwan.quotaglass;
import java.util.*;
class EffectProbe {
float band=80,core=60,density=1,effectBand,effectCore,effectAmount,effectRadius;
RenderEffect edgeEffect;RuntimeShader shader=new RuntimeShader();
int dp(float x){return Math.round(x*density);}
static class RuntimeShader {Map<String,Float> values=new HashMap<>();void setFloatUniform(String n,float v){values.put(n,v);}}
static class RenderEffect {static int creates;final Map<String,Float> values;
RenderEffect(RuntimeShader s){values=new HashMap<>(s.values);creates++;}
static RenderEffect createRuntimeShaderEffect(RuntimeShader s,String name){return new RenderEffect(s);}}
''' + extract(chrome, 'private RenderEffect edgeEffect(float amount)') + '''
RenderEffect apply(float a){return edgeEffect(a);}
}'''

files['android/graphics/Matrix.java'] = files['android/graphics/Matrix.java'].replace('public void reset()', 'public void setConcat(Matrix a,Matrix b){tx=a.tx+b.tx;ty=a.ty+b.ty;}public void getValues(float[] p){java.util.Arrays.fill(p,0);p[0]=p[4]=p[8]=1;p[2]=tx;p[5]=ty;}public void reset()')
files['android/view/View.java'] = files['android/view/View.java'].replace('public int invalidations;', 'public int invalidations,transforms;').replace('m.tx=tx;m.ty=ty;', 'transforms++;m.tx=tx;m.ty=ty;')
material=(src/'GlassMaterial.java').read_text(encoding="utf-8")
files['com/shwan/quotaglass/MaterialProbe.java'] = 'package com.shwan.quotaglass;import android.view.*;import android.graphics.*;class MaterialProbe {View owner;BackdropContent reference;Matrix ownerGlobal=new Matrix(),sourceGlobal=new Matrix(),inverse=new Matrix(),mapping=new Matrix();float[] transform=new float[9],previous=new float[9];int observedWidth=-1,observedHeight;BackdropContent source(){return null;}'+extract(material,'public boolean onPreDraw()')+'}'

files['com/shwan/quotaglass/V0393Test.java'] = '''package com.shwan.quotaglass;
import android.view.*;import android.widget.*;import android.graphics.*;import android.content.*;import android.animation.*;
import com.shwan.quotaglass.core.QuotaSnapshot.Period;
public class V0393Test {
static int checks;static void check(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
static ValueAnimator last(){return ValueAnimator.all.get(ValueAnimator.all.size()-1);}
static MotionEvent e(int action){return new MotionEvent(action,20,30);}
public static void main(String[] args){
 V0391Test.main(args);
 Context c=new Context();MaterialProbe pre=new MaterialProbe();pre.owner=new View(c);pre.onPreDraw();int invalidations=pre.owner.invalidations;
 for(int i=0;i<1000;i++)pre.onPreDraw();check(pre.owner.invalidations==invalidations,"stationary observer never requests another frame");
 pre.owner.shown=false;int transforms=pre.owner.transforms;pre.owner.tx=20;pre.onPreDraw();check(pre.owner.transforms==transforms,"hidden owner skips matrix work");
 pre.owner.shown=true;pre.onPreDraw();check(pre.owner.invalidations==invalidations+1,"visible movement refreshes sampling alignment");
 pre.owner.windowVisibility=8;transforms=pre.owner.transforms;pre.onPreDraw();check(pre.owner.transforms==transforms,"background window skips matrix work");
 ViewGroup root=new ViewGroup(c);View visible=new View(c),hidden=new View(c);
 root.addView(visible);root.addView(hidden);hidden.shown=false;
 GlassTouch one=new GlassTouch(visible),two=new GlassTouch(visible),off=new GlassTouch(hidden);
 one.observe();one.observe();two.observe();off.observe();
 GlassTouch.trackRoot(root,e(0));check(visible.invalidations==1&&hidden.invalidations==0,"hidden glass receives no invalidation; shared owner once");
 Canvas first=new Canvas();one.draw(first,new RectF(0,0,100,100),20);
 Canvas repeat=new Canvas();one.draw(repeat,new RectF(0,0,100,100),20);
 check(first.last==repeat.last,"identical gradient reused");
 visible.tx=1;Canvas moved=new Canvas();one.draw(moved,new RectF(0,0,100,100),20);
 check(moved.last!=repeat.last&&moved.last.x==19,"transform change refreshes gradient");
 one.release();GlassTouch.trackRoot(root,e(2));Canvas shared=new Canvas();two.draw(shared,new RectF(0,0,100,100),20);
 check(shared.lights==1,"releasing one of two materials does not remove owner");
 GlassTouch.trackRoot(root,e(1));ValueAnimator fade=last();visible.windowVisibility=8;
 int count=visible.invalidations;fade.advance(.5f);
 check(fade.cancelled&&visible.invalidations==count,"background fade stops without redrawing");
 visible.windowVisibility=0;Canvas returned=new Canvas();two.draw(returned,new RectF(0,0,100,100),20);
 check(returned.lights==0,"no stale touch after background");
 GlassTouch.trackRoot(root,e(0));returned=new Canvas();two.draw(returned,new RectF(0,0,100,100),20);
 check(returned.lights==1,"fresh visible touch still works");
 two.release();two.release();off.release();
 int animators=ValueAnimator.all.size();GlassTouch.trackRoot(root,e(1));
 check(ValueAnimator.all.size()==animators,"zero-strength release creates no animator");
 for(int i=0;i<100;i++){GlassTouch t=new GlassTouch(visible);t.observe();t.observe();GlassTouch.trackRoot(root,e(0));t.release();
 Canvas empty=new Canvas();t.draw(empty,new RectF(0,0,100,100),20);check(empty.lights==0,"last owner release resets window state");t.release();}
 Store.period=new Period(true,70);QuotaRing early=new QuotaRing(c,1,new ThemeColors());((View)early).windowAttached=false;((View)early).shown=false;early.update(new Period(true,30));last().advance(.5f);check(early.visual().value==50,"ring created before attachment keeps its transition");early.detach();
 Store.period=new Period(true,70);QuotaRing ring=new QuotaRing(c,1,new ThemeColors());TextView label=new TextView(c);ring.bindLabel(label);
 ring.update(new Period(true,30));ValueAnimator ringMotion=last();ring.onWindowVisibilityChanged(8);
 check(ringMotion.cancelled&&ring.visual().value==30&&label.text.equals("30%"),"hidden ring settles to real target");
 ring.update(new Period(true,80));ringMotion=last();((View)ring).shown=false;ring.onVisibilityChanged(ring,8);
 check(ringMotion.cancelled&&ring.visual().value==80,"ancestor visibility stops ring");
 ((View)ring).shown=true;ring.update(new Period(true,40));last().advance(.5f);
 check(ring.visual().value==60,"visible ring still interpolates");ring.detach();
 RetentionProbe tracked=new RetentionProbe();
 for(int i=0;i<100;i++){ViewGroup page=new ViewGroup(c);TextView button=new TextView(c);page.addView(button);
 tracked.currentScroll=page;tracked.queryButtons.add(button);tracked.freshTexts.put(button,1);tracked.resetTexts.put(button,1);
 tracked.wizardRing=new QuotaRing(c,1,new ThemeColors());tracked.wizardPercent=new TextView(c);tracked.pruneTracked();
 check(tracked.queryButtons.size()==1&&tracked.queryButtons.get(0)==button&&tracked.freshTexts.size()==1&&tracked.resetTexts.size()==1,"old page collections bounded");
 check(tracked.wizardRing==null&&tracked.wizardPercent==null,"old wizard tree references cleared");}
 EffectProbe probe=new EffectProbe();Object effect=probe.apply(1);
 for(int i=0;i<200;i++)check(probe.apply(1)==effect,"stable uniforms reuse effect");
 check(EffectProbe.RenderEffect.creates==1,"one allocation for 201 identical effect requests");
 probe.band=81;Object b=probe.apply(1);check(b!=effect,"band invalidates");
 probe.core=61;Object d=probe.apply(1);check(d!=b,"core invalidates");
 Object f=probe.apply(.5f);check(f!=d,"fade amount invalidates");probe.density=2;
 EffectProbe.RenderEffect g=probe.apply(.5f);check(g!=f&&g.values.get("radius")==12,"density changes radius");
 probe.edgeEffect=null;check(probe.apply(.5f)!=g,"detach cache reset rebuilds effect");
 System.out.println("PASS V0.39.3: "+checks+" visibility, shared registration, retention, gradient and effect-cache assertions; framework substitutes, not device frames/heap");
}}
'''

for name, text in files.items():
    p = stubs / name; p.parent.mkdir(parents=True, exist_ok=True); p.write_text(text, encoding="utf-8")
subprocess.run(['java', '-jar', str(r.parent / 'toolchain/ecj.jar'), '-source', '8', '-target', '8',
                '-proc:none', '-d', str(out / 'classes'), *map(str, stubs.rglob('*.java')),
                *[str(src / (n + '.java')) for n in ['GlassTouch','PressMotion','QuotaRing','RingPolicy']]], check=True)
subprocess.run(['java', '-cp', str(out / 'classes'), 'com.shwan.quotaglass.V0393Test'], check=True)
main = source_text(src / 'MainActivity.java')
update = extract(main, 'void updateWizardQuota()')
assert 'h.removeCallbacks(deferredWizardRefresh)' in update
assert 'h.postDelayed(deferredWizardRefresh, 100)' in update
assert 'h.removeCallbacks(deferredWizardRefresh)' in extract(main, 'protected void onPause()')
assert 'h.removeCallbacksAndMessages(null)' in extract(main, 'protected void onDestroy()')
assert 'viewport.discardDisplayList()' in chrome
assert 'super.dispatchDraw(recording)' in chrome  # live content not cached as a bitmap
print('PASS static callback cancellation and live viewport recording wiring (not runtime Android evidence)')
