"""Host checks for the actual new adapter and paint policy; does not emulate a motor or GPU."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import subprocess,json,re,zipfile,hashlib,os
root=Path(__file__).resolve().parents[1];out=root/'build/v0390-host';stub=out/'src';stub.mkdir(parents=True,exist_ok=True)
files={
'android/os/Build.java':'package android.os;public class Build {public static class VERSION {public static int SDK_INT=34;}}',
'android/os/SystemClock.java':'package android.os;public class SystemClock {public static long now;public static long uptimeMillis(){return now;}}',
'android/view/HapticFeedbackConstants.java':'package android.view;public class HapticFeedbackConstants {public static final int VIRTUAL_KEY=1,SEGMENT_TICK=26,CLOCK_TICK=4,CONFIRM=16,REJECT=17,TOGGLE_ON=21,TOGGLE_OFF=22,CONTEXT_CLICK=6,LONG_PRESS=0,SEGMENT_FREQUENT_TICK=27,TEXT_HANDLE_MOVE=9;}',
'android/view/View.java':'''package android.view;import java.util.*;public class View {public boolean enabled=true,systemHaptics=true;public int id;public Object tag;public List<Integer> requested=new ArrayList<>(),delivered=new ArrayList<>();public interface OnClickListener{void onClick(View v);}OnClickListener click;public boolean isEnabled(){return enabled;}public Object getTag(){return tag;}public int getId(){return id;}public void setOnClickListener(OnClickListener l){click=l;}public boolean performClick(){if(click!=null)click.onClick(this);return true;}public boolean performHapticFeedback(int e){requested.add(e);if(systemHaptics)delivered.add(e);return systemHaptics;}}''',
'android/widget/Button.java':'package android.widget;public class Button extends android.view.View {}',
'android/widget/RadioButton.java':'package android.widget;public class RadioButton extends android.widget.Button {}',
'com/shwan/quotaglass/UiStyle.java':'package com.shwan.quotaglass;final class UiStyle {static void touch(android.view.View v){}}',
'android/R.java':'package android;public class R {public static class id {public static final int button1=16908313;}}',
'com/shwan/quotaglass/V0390Test.java':'''package com.shwan.quotaglass;
import android.os.*;import android.view.*;import android.widget.*;
public class V0390Test {
 static int count,clicks;static void check(boolean b,String m){count++;if(!b)throw new AssertionError(m);}
 public static void main(String[] args){
  for(int api:new int[]{31,33,34,36}){
   Build.VERSION.SDK_INT=api;View v=new View();UiHaptics.bind(v,w->clicks++);int before=clicks;v.performClick();check(clicks==before+1&&v.requested.size()==1&&v.requested.get(0)==1,"one click and one motor request");View dock=new View();dock.tag="interaction:dock";UiHaptics.bind(dock,w->{});dock.performClick();check(dock.requested.size()==1&&dock.requested.get(0)==16,"Dock uses stronger confirmation profile, one request");UiHaptics.dock(dock);check(dock.requested.get(1)==16,"Dock scrub profile matches taps");
   v.enabled=false;v.performClick();check(clicks==before+1&&v.requested.size()==1,"disabled control silent");v.enabled=true;v.systemHaptics=false;v.performClick();check(v.delivered.size()==1&&clicks==before+2,"system can suppress without suppressing click");
   View primary=new View();primary.tag="theme:primary";UiHaptics.bind(primary,w->{});primary.performClick();check(primary.requested.size()==1&&primary.requested.get(0)==16,"custom primary matches positive dialog confirmation");
   RadioButton radio=new RadioButton();UiHaptics.bind(radio,w->{});radio.performClick();check(radio.requested.get(0)==(api>=34?26:4),"radio semantic effect");
   View sw=new View();UiHaptics.toggle(sw,true);UiHaptics.toggle(sw,false);check(sw.requested.get(0)==(api>=34?21:6)&&sw.requested.get(1)==(api>=34?22:6),"toggle compatibility");
   UiHaptics.Slider slider=new UiHaptics.Slider();View bar=new View();slider.start(50);SystemClock.now=100;slider.change(bar,50,0,100);check(bar.requested.isEmpty(),"same value silent");
   slider.change(bar,51,0,100);check(bar.requested.size()==1&&bar.requested.get(0)==(api>=34?27:9),"soft drag effect");
   SystemClock.now=110;slider.change(bar,52,0,100);check(bar.requested.size()==1,"fast drag limited");SystemClock.now=146;slider.change(bar,53,0,100);check(bar.requested.size()==2,"ticks resume after 45ms");
   SystemClock.now=147;slider.change(bar,100,0,100);check(bar.requested.size()==3&&bar.requested.get(2)==16,"endpoint not lost to tick limiter");slider.change(bar,100,0,100);check(bar.requested.size()==3,"same endpoint silent");
   slider.start(50);slider.change(bar,50,0,100);check(bar.requested.size()==3,"reset/programmatic change silent");
  }
  for(float base:new float[]{.1f,.16f,.22f,.24f,.58f,.62f,.82f})for(int n=0;n<=100;n++){
   boolean primary=base==.82f;float alpha=GlassTransparency.opacity(base,n,primary);
   check(Float.isFinite(alpha)&&alpha>=0&&alpha<=1,"bounded opacity");if(n<100)check(alpha>=GlassTransparency.opacity(base,n+1,primary),"increasing transparency decreases tint");if(n==50)check(alpha==base,"default paint preserved");if(primary)check(alpha>=.72f,"primary tint readability floor");
  }
  check(GlassTransparency.opacity(.1f,-20,false)==GlassTransparency.opacity(.1f,0,false),"low corrupted value clamped");check(GlassTransparency.opacity(.1f,200,false)==GlassTransparency.opacity(.1f,100,false),"high corrupted value clamped");
  double lowest=100;
  for(int seed:new int[]{0xff007aff,0xff267a65,0xff8758d1,0xffdf634c,0xff808080,0xff000000,0xffffffff})for(boolean dark:new boolean[]{false,true})for(int n=0;n<=100;n++){
   ThemeColors colors=new ThemeColors(seed,dark);float alpha=GlassTransparency.opacity(.1f,n,false);DockAppearance.Selection selected=DockAppearance.selection(colors,alpha);
   for(int base:new int[]{colors.background,colors.card,colors.tint}){int surface=ThemeColors.blend(base,selected.fill,alpha);double contrast=Math.min(ThemeColors.contrast(selected.foreground,surface),ThemeColors.contrast(selected.foreground,ThemeColors.blend(surface,0xffffffff,10/255f)));lowest=Math.min(lowest,contrast);check(contrast>=4.5,"Dock retains foreground contrast at adjusted alpha");}
  }
  System.out.println("PASS V0.39.0 haptics/opacity/Dock: "+count+" checks; lowest model contrast "+lowest+" (framework substitutes; no hardware/GPU proof)");
 }
}'''
}
for rel,text in files.items():p=stub/rel;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text, encoding="utf-8")
src=root/'src/com/shwan/quotaglass'
subprocess.run(['java','-jar',os.environ.get('ECJ_JAR',str(root.parent/'toolchain/ecj.jar')),'-source','8','-target','8','-proc:none','-classpath',str(root/'build/ui-host'),'-d',str(out/'classes'),*[str(p) for p in stub.rglob('*.java')],*[str(src/(n+'.java')) for n in ['UiHaptics','GlassTransparency','DockAppearance']]],check=True)
subprocess.run(['java','-cp',str(out/'classes')+':'+str(root/'build/ui-host'),'com.shwan.quotaglass.V0390Test'],check=True)
# Deliberately separate structural evidence from motor behavior.
main=source_text(src/'MainActivity.java');slider=(src/'LiquidSlider.java').read_text(encoding="utf-8");switch=(src/'LiquidSwitch.java').read_text(encoding="utf-8");adapter=(src/'UiHaptics.java').read_text(encoding="utf-8")
# V0.39.2 was token-preserving formatting; wiring checks ignore whitespace.
main,slider,switch,adapter=(re.sub(r'\s+','',s) for s in (main,slider,switch,adapter))
assert '.setOnClickListener(' not in main
assert 'if(user)haptics.change' in slider and 'elsehaptics.start(value)' in slider
assert 'ACTION_CANCEL)setProgress(initialProgress)' in slider
assert 'a!=MotionEvent.ACTION_CANCEL' in switch and 'changed&&userChanging' in switch
assert 'FLAG_IGNORE' not in adapter and 'Vibrator' not in adapter
assert 'glassOptions.setVisibility(n==0?View.VISIBLE:View.GONE)' in main
assert 'if(UiStyle.mode(this)!=0)return;' in main
assert 'body.setTextIsSelectable(true)' in main and 'section==11' in main
policy=(src/'PrivacyPolicy.java').read_text(encoding="utf-8");catalog=json.loads((root/'assets/ui-en.json').read_text(encoding="utf-8"))
for title,body in re.findall(r'\{"([^"\n]+)","([^"\n]+)"\}',policy):assert title in catalog and body in catalog
print('PASS structural interaction wiring, hidden material control, policy navigation and full bilingual copy')
