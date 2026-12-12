"""Exercise production theme builders and listeners with explicit host Android adapters.
This is control-flow coverage, not Android layout/GPU/device verification.
"""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import subprocess, shutil
root=Path(__file__).resolve().parents[2]
base=root/'build/theme-host-src';out=root/'build/theme-host'
shutil.rmtree(base,ignore_errors=True)
source=source_text(root/'src/com/shwan/quotaglass/MainActivity.java')
def method(signature):
    start=source.index(signature);i=source.index('{',start);end=i+1;depth=1
    while depth:
        depth+=(source[end]=='{')-(source[end]=='}');end+=1
    return source[start:end]
methods='\n'.join(method(s) for s in ['void chooseInline(','void refreshMaterialSummary()',
    'void updateMaterialControls(','void chooseThemeMaterial(','void theme()', 'void glassTransparency('])
files={str(p.relative_to(root/'tests/appearance-host/src')):p.read_text(encoding="utf-8") for p in (root/'tests/appearance-host/src').rglob('*.java')}
files.update({
'android/R.java':'package android;public class R {public static class attr {public static final int state_checked=1;}}',
'android/content/res/Resources.java':'package android.content.res;public class Resources {final Configuration c=new Configuration();public Configuration getConfiguration(){return c;}public static class Configuration {public float fontScale=1;}}',
'android/content/res/ColorStateList.java':'package android.content.res;public class ColorStateList {public ColorStateList(int[][] s,int[] c){}}',
'android/content/Context.java':'package android.content;public class Context {final android.content.res.Resources r=new android.content.res.Resources();public android.content.res.Resources getResources(){return r;}}',
'android/graphics/Typeface.java':'package android.graphics;public class Typeface {}',
'android/view/Gravity.java':'package android.view;public class Gravity {public static final int CENTER_VERTICAL=1;}',
'android/view/View.java':'''package android.view;import android.content.*;public class View {
 public static final int VISIBLE=0,GONE=8;private static int nextId;final Context c;public View parent;int visibility=0,id;Object tag;public boolean enabled=true;public CharSequence content,state;OnClickListener click;
 public interface OnClickListener {void onClick(View v);}public View(Context c){this.c=c;}public Context getContext(){return c;}public static int generateViewId(){return ++nextId;}public void setId(int n){id=n;}public int getId(){return id;}
 public void setTag(Object t){tag=t;}public Object getTag(){return tag;}public void setVisibility(int n){visibility=n;}public int getVisibility(){return visibility;}public void setEnabled(boolean e){enabled=e;}public boolean isEnabled(){return enabled;}
 public void setPadding(int l,int t,int r,int b){}public void setBackground(Object b){}public void setContentDescription(CharSequence s){content=s;}public void setStateDescription(CharSequence s){state=s;}public void setOnClickListener(OnClickListener l){click=l;}public boolean performClick(){if(!enabled)return false;if(click!=null)click.onClick(this);return true;}public void post(Runnable r){r.run();}
}''',
'android/widget/LinearLayout.java':'''package android.widget;import android.content.*;import android.view.*;import java.util.*;public class LinearLayout extends View {
 public final List<View> children=new ArrayList<>();public LinearLayout(Context c){super(c);}public void setOrientation(int n){}public void addView(View v){children.add(v);v.parent=this;}public void addView(View v,LayoutParams p){addView(v);}public int getChildCount(){return children.size();}public View getChildAt(int n){return children.get(n);}public static class LayoutParams {public LayoutParams(int w,int h){}public LayoutParams(int w,int h,float weight){}}
}''',
'android/widget/TextView.java':'''package android.widget;import android.content.*;import android.view.*;public class TextView extends View {public String text="";public TextView(Context c){super(c);}public void setText(CharSequence s){text=s.toString();}public CharSequence getText(){return text;}public void setTextColor(int c){}public void setTextSize(float s){}public void setMinHeight(int h){}public void setGravity(int h){} }''',
'android/widget/RadioGroup.java':'''package android.widget;import android.content.*;import android.view.*;public class RadioGroup extends LinearLayout {public static final int VERTICAL=1;public RadioGroup(Context c){super(c);}public void check(int id){for(View v:children)((RadioButton)v).checked=v.getId()==id;}public void addView(View v,LinearLayout.LayoutParams p){super.addView(v,p);if(((RadioButton)v).checked)check(v.getId());}public int getCheckedRadioButtonId(){for(View v:children)if(((RadioButton)v).checked)return v.getId();return -1;}}''',
'android/widget/RadioButton.java':'''package android.widget;import android.content.*;public class RadioButton extends TextView {public boolean checked;public RadioButton(Context c){super(c);}public void setChecked(boolean b){checked=b;}public boolean isChecked(){return checked;}public void setButtonTintList(Object t){}public boolean performClick(){if(parent instanceof RadioGroup)((RadioGroup)parent).check(getId());return super.performClick();}}''',
'android/widget/SeekBar.java':'''package android.widget;import android.content.*;import android.view.*;public class SeekBar extends View {public interface OnSeekBarChangeListener {void onStartTrackingTouch(SeekBar s);void onStopTrackingTouch(SeekBar s);void onProgressChanged(SeekBar s,int n,boolean u);}public int value;public OnSeekBarChangeListener listener;public SeekBar(Context c){super(c);}public void setMax(int n){}public void setProgress(int n){value=n;if(listener!=null)listener.onProgressChanged(this,n,false);}public int getProgress(){return value;}public void setOnSeekBarChangeListener(OnSeekBarChangeListener l){listener=l;}public void userProgress(int n){value=n;listener.onProgressChanged(this,n,true);}}''',
'android/app/AlertDialog.java':'package android.app;public class AlertDialog {public Object getWindow(){return this;}public void dismiss(){}}',
'com/shwan/quotaglass/Store.java':'package com.shwan.quotaglass;class Store {static android.content.SharedPreferences p(android.content.Context c){return ((MainActivity)c).pref;}}',
'com/shwan/quotaglass/UiStrings.java':'package com.shwan.quotaglass;class UiStrings {static String t(android.content.Context c,String s){return s;}}',
'com/shwan/quotaglass/UiHaptics.java':'package com.shwan.quotaglass;class UiHaptics {static void bind(android.view.View v,android.view.View.OnClickListener l){v.setOnClickListener(l);}}',
'com/shwan/quotaglass/ThemeColors.java':'package com.shwan.quotaglass;class ThemeColors {int card=0xffeeeeee;}',
'com/shwan/quotaglass/GlassTransparency.java':'package com.shwan.quotaglass;class GlassTransparency {static final String KEY="glass_transparency";}',
'com/shwan/quotaglass/UiStyle.java':'''package com.shwan.quotaglass;import android.content.*;import android.widget.*;import android.app.*;class UiStyle {static final String[] NAMES={"液态玻璃","灵动光效","毛玻璃"};static int mode(Context c){return AppearanceState.from(c).config.material;}static int transparency(Context c){return Store.p(c).getInt(GlassTransparency.KEY,50);}static void font(TextView v){}static void dialogSurface(Object w,ThemeColors c){}static AlertDialog show(MainActivity.Builder b){((MainActivity)b.owner).shown=b;return new AlertDialog();}}''',
'com/shwan/quotaglass/ColorChoice.java':'''package com.shwan.quotaglass;import android.widget.*;import android.content.*;class ColorChoice extends TextView {boolean custom;int seed;ColorChoice(Context c,String s,int n,boolean selected,Runnable r){super(c);setText(s);seed=n;setOnClickListener(v->r.run());}void update(int n,ThemeColors c){}}''',
'com/shwan/quotaglass/LiquidSlider.java':'''package com.shwan.quotaglass;import android.content.*;import android.widget.*;class LiquidSlider extends SeekBar {boolean tracking;LiquidSlider(Context c){super(c);}void palette(ThemeColors c){}}''',
})
files['com/shwan/quotaglass/MainActivity.java']='''package com.shwan.quotaglass;import android.content.*;import android.widget.*;import android.view.*;import android.app.*;
class MainActivity extends Context implements AppearanceState.Owner {
final SharedPreferences pref;final AppearanceState appearance;final Object dock=new Object();LinearLayout page=new LinearLayout(this);ThemeColors colors=new ThemeColors();TextView materialSummary;int fg,muted,accent,publishes,themes,renders,colorDialogs,toasts;Builder shown;
MainActivity(SharedPreferences p){pref=p;AppearancePreferences.initialize(p);appearance=new AppearanceState(p,()->refreshMaterialSummary());theme();}
public AppearanceState appearanceState(){return appearance;}SharedPreferences prefs(){return pref;}int dp(int n){return n;}boolean inCurrent(View v){while(v!=null){if(v==page)return true;v=v.parent;}return false;}
Object bg(int c,int r){return new Object();}void refreshTheme(boolean a){themes++;}void publish(){publishes++;}void render(){renders++;}void toast(String s){toasts++;}void colorDialog(){colorDialogs++;}
TextView text(String s,int size,int c){TextView t=new TextView(this);t.setText(s);return t;}void group(String s,String h){page.addView(text(s,18,fg));}void settingsSeparator(){View v=new View(this);v.setTag("theme:settings-separator");page.addView(v);}LinearLayout block(){LinearLayout b=new LinearLayout(this);page.addView(b);return b;}
void row(LinearLayout b,String s,String value,Runnable action){LinearLayout r=new LinearLayout(this),copy=new LinearLayout(this);copy.addView(text(s,17,fg));copy.addView(text(value,14,muted));r.addView(copy);r.setOnClickListener(v->action.run());b.addView(r);}void button(LinearLayout b,String s,Runnable action){TextView t=text(s,16,fg);t.setOnClickListener(v->action.run());b.addView(t);}
Builder dialogBuilder(){return new Builder(this);}interface Click {void run(AlertDialog d,int n);}static class Builder {Context owner;String title;LinearLayout body;String[] choices;Click single,positive;Builder(Context c){owner=c;}Builder setTitle(String s){title=s;return this;}Builder setView(LinearLayout b){body=b;return this;}Builder setNegativeButton(String s,Click c){return this;}Builder setPositiveButton(String s,Click c){positive=c;return this;}Builder setSingleChoiceItems(String[] s,int n,Click c){choices=s;single=c;return this;}}
'''+methods+'\n}'
files['com/shwan/quotaglass/ThemeTest.java']='''package com.shwan.quotaglass;import java.util.*;import android.content.*;import android.widget.*;import android.view.*;import android.app.*;
public class ThemeTest {
static int checks;static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
static List<View> all(View v){List<View> l=new ArrayList<>();l.add(v);if(v instanceof LinearLayout)for(View c:((LinearLayout)v).children)l.addAll(all(c));return l;}
static View named(MainActivity p,String text){for(View v:all(p.page))if(v instanceof RadioButton&&text.equals(((TextView)v).text))return v;for(View v:all(p.page))if(v instanceof TextView&&text.equals(((TextView)v).text))return v;throw new AssertionError("missing "+text);}
static RadioGroup group(MainActivity p,String child){return (RadioGroup)named(p,child).parent;}
static boolean visible(View v){while(v!=null){if(v.getVisibility()==View.GONE)return false;v=v.parent;}return true;}
static View transparency(MainActivity p){return named(p,"液态玻璃透明度").parent.parent;}
static void adjust(MainActivity p,int value){transparency(p).performClick();check(p.shown!=null&&p.shown.body!=null,"transparency opens in current state");LiquidSlider slider=(LiquidSlider)p.shown.body.getChildAt(1);int before=p.pref.getInt(GlassTransparency.KEY,50);slider.setProgress(30);check(p.pref.getInt(GlassTransparency.KEY,50)==before,"programmatic progress does not persist");slider.userProgress(value);check(p.pref.getInt(GlassTransparency.KEY,50)==value,"user progress saved");LinearLayout copy=(LinearLayout)((LinearLayout)transparency(p)).getChildAt(0);check((value+"%").equals(((TextView)copy.getChildAt(1)).text),"actual row updated in place");check(p.shown.body.getChildCount()==2,"redundant slider explanation removed");}
public static void main(String[] args){
for(int api:new int[]{31,33,36})for(float scale:new float[]{1f,1.5f}){
 android.os.Build.VERSION.SDK_INT=api;SharedPreferences pref=new SharedPreferences();pref.edit().putBoolean("material_auto",true).putInt("material",2).putInt("theme_seed",12345).putInt("theme_mode",2).putString("session","protected").apply();MainActivity p=new MainActivity(pref);p.getResources().getConfiguration().fontScale=scale;p.page=new LinearLayout(p);p.theme();Object page=p.page,dock=p.dock;
 check(((RadioButton)named(p,"自动适配")).checked,"auto top selected");check(visible(p.materialSummary),"auto actual material visible");check(!visible(named(p,"毛玻璃")),"manual choices hidden in auto");check(visible(transparency(p)),"auto liquid transparency open");check(p.publishes==0,"construction does not save/publish");
 named(p,"青绿").performClick();check(pref.getInt("theme_seed",0)==0xff267a65&&AppearancePreferences.automatic(pref),"color usable in auto and no mode change");named(p,"自定义颜色").performClick();check(p.colorDialogs==1,"custom color entry usable in auto");adjust(p,75);
 named(p,"自定义").performClick();check(!AppearancePreferences.automatic(pref)&&AppearancePreferences.manual(pref)==2,"custom restores remembered material");check(!visible(p.materialSummary)&&visible(named(p,"毛玻璃")),"custom replaces read-only summary with choices");check(((RadioButton)named(p,"毛玻璃")).checked,"remembered manual radio selected");check(!visible(transparency(p)),"non-liquid hides transparency");
 named(p,"液态玻璃").performClick();check(AppearancePreferences.manual(pref)==0&&visible(transparency(p)),"manual liquid reveals transparency");adjust(p,25);named(p,"海蓝").performClick();check(pref.getInt("theme_seed",0)==0xff2678d6,"color usable in custom");
 named(p,"灵动光效").performClick();named(p,"自动适配").performClick();check(AppearancePreferences.manual(pref)==1&&AppearancePreferences.automatic(pref),"auto preserves last manual value");check(visible(transparency(p)),"auto reopens liquid transparency after non-liquid manual");check(pref.getInt(GlassTransparency.KEY,50)==25,"mode switch preserves transparency");named(p,"自定义").performClick();check(((RadioButton)named(p,"灵动光效")).checked,"custom restores dynamic material radio");
 int publishes=p.publishes;named(p,"自定义").performClick();named(p,"灵动光效").performClick();check(p.publishes==publishes,"same choice no write/refresh");check(p.page==page&&p.dock==dock&&p.renders==0,"material/color/transparency retain page and Dock");check(pref.getInt("theme_mode",0)==2&&"protected".equals(pref.getString("session","")),"unrelated preferences protected");
 MainActivity reload=new MainActivity(pref);check(((RadioButton)named(reload,"自定义")).checked&&((RadioButton)named(reload,"灵动光效")).checked,"page reopen reflects saved intent");check(group(p,"液态玻璃").getChildCount()==3,"only supported materials exposed");check(group(p,"自动适配").getChildCount()==2,"two adaptation states");
 named(p,"外观").parent.parent.performClick();p.shown.single.run(new AlertDialog(),0);check(pref.getInt("theme_mode",-1)==0,"system light/dark selection retained");
 named(p,"恢复默认主题").performClick();p.shown.positive.run(new AlertDialog(),0);check(AppearancePreferences.automatic(pref)&&!pref.contains("theme_seed")&&!pref.contains(GlassTransparency.KEY),"restore defaults retains auto baseline");check("protected".equals(pref.getString("session","")),"restore does not clear session");
 for(View v:all(p.page))if(v instanceof TextView){String s=((TextView)v).text;check(!s.contains("示例推荐")&&!s.contains("当前配置预览")&&!s.contains("交互方案"),"mockup/developer explanations absent");}
}
 SharedPreferences fresh=new SharedPreferences();MainActivity p=new MainActivity(fresh);check(AppearancePreferences.automatic(fresh)&&visible(transparency(p)),"fresh install default auto supports transparency");SharedPreferences old=new SharedPreferences();old.edit().putInt("material",2).apply();p=new MainActivity(old);check(!AppearancePreferences.automatic(old)&&((RadioButton)named(p,"毛玻璃")).checked,"legacy manual preserved");
 System.out.println("PASS production theme builder/listeners "+checks+" assertions (host adapters, not Android/device verification)");}}
'''
for name,content in files.items():
 p=base/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content, encoding="utf-8")
out.mkdir(parents=True,exist_ok=True)
sources=list(base.rglob('*.java'))+[root/'tests/safety-host/src/android/content/SharedPreferences.java']+[root/'src/com/shwan/quotaglass'/f'{n}.java' for n in ['AppearanceState','AppearancePreferences','AppearancePolicy']]
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(out),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(out),'com.shwan.quotaglass.ThemeTest'],check=True)
