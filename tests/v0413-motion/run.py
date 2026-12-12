"""Exercise actual SettingsReveal and extracted production tint methods.
Framework/animator adapters advance explicit fractions; no Android/GPU claim.
"""
from pathlib import Path
import subprocess

root = Path(__file__).resolve().parents[2]
subprocess.run(['python3', str(root/'tests/personalization-host/run.py')], check=True)
base = root/'build/v0413-motion-src/com/shwan/quotaglass'
out = root/'build/v0413-motion'
base.mkdir(parents=True, exist_ok=True)
out.mkdir(parents=True, exist_ok=True)
source = (root/'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8")

def method(signature):
    start = source.index(signature)
    opening = source.index('{', start)
    depth = 1
    end = opening + 1
    while depth:
        depth += (source[end] == '{') - (source[end] == '}')
        end += 1
    return source[start:end]

methods = '\n'.join(method(s) for s in [
    'static float opacity(', 'private float rawOpacity(', 'private float paintOpacity(',
    'private void updateSelectionTint(', 'void finishTint(',
    'DockAppearance.Selection selectionAppearance(', 'void palette(ThemeColors value)'])
(base/'TintProbe.java').write_text('''package com.shwan.quotaglass;
import android.view.View;import android.graphics.Color;import android.animation.ValueAnimator;
final class TintProbe {
 enum Role {CARD,THUMB,FLOATING,BUTTON,DESTRUCTIVE,SELECTION}
 final View owner;final Role role;ThemeColors colors,selectionColors;
 ValueAnimator tintAnimation;int tintMode,selectionMode;float tintValue,tintTarget,selectionOpacity;
 DockAppearance.Selection selectionPaint;Runnable selectionTintChanged;
 TintProbe(View owner,Role role){this.owner=owner;this.role=role;colors=new ThemeColors(owner.getContext());tintMode=UiStyle.mode(owner.getContext());tintValue=tintTarget=rawOpacity();}
 float alpha(){return paintOpacity();}
''' + methods + '\n}', encoding="utf-8")
(base/'MotionTest.java').write_text(r'''package com.shwan.quotaglass;
import android.view.View;import android.animation.ValueAnimator;
public final class MotionTest {
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static boolean near(float a,float b){return Math.abs(a-b)<.00001;}
 static ValueAnimator last(){return ValueAnimator.all.get(ValueAnimator.all.size()-1);}
 public static void main(String[] args){
  MainActivity a=new MainActivity();a.settings.material(1);a.settings.motion(0);
  BaselineReveal oldReveal=new BaselineReveal(a);oldReveal.expanded(true,true);last().advance(.5f);oldReveal.onMeasure(300,60);
  check(oldReveal.getMeasuredHeight()==60&&oldReveal.getAlpha()==1,"V0.41.2 counterexample: partial reveal has full-opacity text");
  BaselineTint oldTint=new BaselineTint(new View(a));check(near(oldTint.alpha(),.1f),"V0.41.2 initial liquid selection");
  a.settings.material(2);check(near(oldTint.alpha(),.48f),"V0.41.2 counterexample: material selection opacity jumps instantly");a.settings.material(1);
  SettingsReveal r=new SettingsReveal(a);check(r.getVisibility()==View.GONE&&r.getAlpha()==0,"initial collapsed subtree is hidden");
  r.expanded(true,true);ValueAnimator opening=last();opening.advance(.5f);r.onMeasure(300,60);
  check(r.getMeasuredHeight()==60&&near(r.getAlpha(),.25f),"half-height content fades rather than presenting a full-opacity cut line");
  r.onMeasure(300,20);check(r.getMeasuredHeight()==60,"parent partial constraint cannot compound shrinkage");
  r.expanded(false,true);ValueAnimator closing=last();check(opening.canceled&&near(r.getAlpha(),.25f),"reverse begins at visible current value");
  opening.canceled=false;opening.advance(1);check(near(r.getAlpha(),.25f),"queued older opening cannot overwrite reversal");
  closing.advance(.5f);check(near(r.getAlpha(),.0625f),"closing fades with geometry");
  r.expanded(true,true);ValueAnimator reopening=last();closing.canceled=false;closing.advance(1);
  check(r.getVisibility()==View.VISIBLE&&near(r.getAlpha(),.0625f),"queued closing cannot hide reopened content");
  reopening.advance(1);r.onMeasure(300,0);check(r.getMeasuredHeight()==120&&r.getAlpha()==1,"open endpoint is natural full height");
  r.expanded(false,true);r.onWindowFocusChanged(false);check(r.getVisibility()==View.GONE&&r.getAlpha()==0,"focus loss settles exact closed target");
  r.expanded(true,true);r.onDetachedFromWindow();check(r.getVisibility()==View.VISIBLE&&r.getAlpha()==1,"detach settles open target");
  a.settings.motion(2);r.expanded(false,true);check(r.getVisibility()==View.GONE&&r.getAlpha()==0,"disabled motion applies immediately");
  a.settings.motion(0);r.attached=false;r.expanded(true,true);check(r.getAlpha()==1,"detached reveal has no pending animation");
  a.settings.motion(1);check(InteractionMotion.duration(InteractionMotion.PAGE)==140,"reduced mode retains existing bounded duration");a.settings.motion(0);
  View owner=new View(a);TintProbe p=new TintProbe(owner,TintProbe.Role.SELECTION);int[] notifications={0};p.selectionTintChanged=()->notifications[0]++;
  check(near(p.alpha(),.1f),"liquid final opacity preserved");
  a.settings.material(2);p.palette(new ThemeColors(a));ValueAnimator first=p.tintAnimation;
  check(first!=null&&near(p.alpha(),.1f),"material change starts at old appearance instead of instant .48 jump");
  first.advance(.5f);float mid=p.alpha();check(mid>.1f&&mid<.48f&&notifications[0]==1&&owner.invalidations>0,"fill and label callback update together");
  DockAppearance.Selection shared=p.selectionAppearance(),expected=DockAppearance.selection(p.colors,mid);
  check(shared.fill==expected.fill&&shared.foreground==expected.foreground,"foreground uses animated fill opacity");
  p.palette(new ThemeColors(a));check(p.tintAnimation==first&&near(p.alpha(),mid),"palette frames do not restart unchanged tint target");
  a.settings.material(1);p.palette(new ThemeColors(a));ValueAnimator reverse=p.tintAnimation;
  check(first.canceled&&near(p.alpha(),mid),"tint reversal starts from current value");first.canceled=false;first.advance(1);
  check(p.tintAnimation==reverse&&near(p.alpha(),mid),"queued old tint cannot jump to stale endpoint");
  reverse.advance(1);check(p.tintAnimation==null&&near(p.alpha(),.1f),"reverse reaches exact liquid endpoint");
  a.settings.material(3);p.palette(new ThemeColors(a));p.tintAnimation.advance(.2f);p.finishTint();
  check(p.tintAnimation==null&&near(p.alpha(),.86f),"lifecycle cleanup reaches original solid opacity");
  a.settings.motion(2);a.settings.material(2);p.palette(new ThemeColors(a));check(p.tintAnimation==null&&near(p.alpha(),.48f),"motion off never leaves tint pending");
  a.settings.motion(0);owner.attached=false;a.settings.material(1);p.palette(new ThemeColors(a));check(p.tintAnimation==null&&near(p.alpha(),.1f),"detached material applies immediately");
  owner.attached=true;a.pref.edit().putInt(GlassTransparency.KEY,100).apply();p.palette(new ThemeColors(a));
  check(p.tintAnimation==null&&near(p.alpha(),GlassTransparency.opacity(.1f,100,false)),"transparency slider retains immediate updates");
  ValueAnimator.enabled=false;a.settings.material(3);p.palette(new ThemeColors(a));check(p.tintAnimation==null&&near(p.alpha(),.86f),"system animation disabled honored");ValueAnimator.enabled=true;
  TintProbe card=new TintProbe(owner,TintProbe.Role.CARD);a.settings.material(1);card.palette(new ThemeColors(a));check(card.tintAnimation==null,"only selection tint participates");
  for(int mode=1;mode<=3;mode++){a.settings.material(mode);p.palette(new ThemeColors(a));p.finishTint();float original=mode==1?GlassTransparency.opacity(.1f,100,false):mode==2?.48f:.86f;check(near(p.alpha(),original),"all original endpoints retained");}
  System.out.println("V0.41.3 motion: "+checks+" assertions passed (host adapters / extracted tint methods; no device or GPU claim)");
 }
}
''', encoding="utf-8")
cp = str(root/'build/personalization-host')
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8',
                '-proc:none','-classpath',cp,'-d',str(out),
                str(root/'src/com/shwan/quotaglass/DockAppearance.java'),
                *map(str,(root/'tests/v0413-motion/baseline').glob('*.java')),
                *map(str,base.glob('*.java'))], check=True)
subprocess.run(['java','-cp',str(out)+':'+cp,'com.shwan.quotaglass.MotionTest'], check=True)
