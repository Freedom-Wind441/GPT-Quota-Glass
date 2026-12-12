"""Actual row measure/layout and exact MainActivity builders with narrow Android adapters."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import shutil,json
from PIL import ImageFont
root=Path('build/settings-host-src');shutil.rmtree(root,ignore_errors=True)
scope={}
source=Path('tests/history-chart-host/generate.py').read_text(encoding="utf-8").split('for name,text in files.items():')[0]
source=source.replace("root=Path('build/history-chart-host-src')","root=Path('build/settings-host-src')")
exec(source,scope)
files=scope['files']
def extract(text,signature):
    start=text.index(signature);pos=text.index('{',start);depth=1;i=pos+1
    while depth:
        if text[i]=='{':depth+=1
        elif text[i]=='}':depth-=1
        i+=1
    return text[start:i]
main=source_text(Path('src/com/shwan/quotaglass/MainActivity.java'))
before=Path('tests/fixtures/v0406-settings.txt').read_text(encoding="utf-8")
methods='\n'.join(extract(main,s) for s in ['void row(LinearLayout b, String label, String value, Runnable task)',
'void settingsRow(','Drawable rowBackground(','void row(LinearLayout b, String label, String value, Runnable task, String stateKey)',
'String settingsAppearance()','String appVersion()','String settingState(','void refreshSettingsStates(','void settingsGroup(','void settingsSeparator()','void settingsPage()'])
methods=methods.replace('Drawable rowBackground(', 'android.graphics.drawable.Drawable rowBackground(')
methods+= '\n'+extract(before,'void settingsPage()').replace('void settingsPage()','void settingsPageBefore()')
files['android/os/SystemClock.java']='package android.os;public class SystemClock {public static long now=1000;public static long uptimeMillis(){return now;}}'
files['android/content/pm/PackageManager.java']='package android.content.pm;public class PackageManager {public String version="0.40.3";public PackageInfo getPackageInfo(String n,int flags)throws NameNotFoundException{PackageInfo p=new PackageInfo();p.versionName=version;return p;}public static class NameNotFoundException extends Exception {private static final long serialVersionUID=1;}}'
files['android/content/pm/PackageInfo.java']='package android.content.pm;public class PackageInfo {public String versionName;}'
files['android/content/Context.java']='''package android.content;public class Context {public boolean english;public int mode,fontMode;public final android.content.pm.PackageManager pm=new android.content.pm.PackageManager();final android.content.res.Resources res=new android.content.res.Resources();public android.content.res.Resources getResources(){return res;}public Context getApplicationContext(){return this;}public android.content.pm.PackageManager getPackageManager(){return pm;}public String getPackageName(){return "com.shwan.quotaglass";}}'''
files['android/util/TypedValue.java']='package android.util;public class TypedValue {public static final int COMPLEX_UNIT_PX=0,COMPLEX_UNIT_SP=2;public static float applyDimension(int unit,float value,DisplayMetrics dm){return unit==0?value:value*dm.scaledDensity;}}'
files['android/content/res/ColorStateList.java']='package android.content.res;public class ColorStateList {public static ColorStateList valueOf(int x){return new ColorStateList();}}'
files['android/graphics/drawable/Drawable.java']='package android.graphics.drawable;public class Drawable {}'
files['android/graphics/drawable/InsetDrawable.java']='package android.graphics.drawable;public class InsetDrawable extends Drawable {public InsetDrawable(Drawable d,float l,float t,float r,float b){}}'
files['android/graphics/drawable/RippleDrawable.java']='package android.graphics.drawable;public class RippleDrawable extends Drawable {public RippleDrawable(Object c,Object d,Object m){}}'
files['android/graphics/drawable/GradientDrawable.java']='package android.graphics.drawable;public class GradientDrawable extends Drawable {}'
files['android/graphics/Typeface.java']='package android.graphics;public class Typeface {public boolean bold;public Typeface(boolean b){bold=b;}public boolean isBold(){return bold;}}'
files['android/view/Gravity.java']='package android.view;public class Gravity {public static final int CENTER=1,CENTER_VERTICAL=2,END=4;}'
files['android/view/View.java']='''package android.view;
import android.content.*;import java.util.*;
public class View implements ViewParent {
 public static final int IMPORTANT_FOR_ACCESSIBILITY_NO=2,IMPORTANT_FOR_ACCESSIBILITY_YES=1;public interface OnClickListener{void onClick(View v);}
 public static class MeasureSpec{public static final int UNSPECIFIED=0,EXACTLY=0x40000000,AT_MOST=0x80000000;public static int makeMeasureSpec(int size,int mode){return (size&0x3fffffff)|mode;}public static int getSize(int spec){return spec&0x3fffffff;}public static int getMode(int spec){return spec&0xc0000000;}}
 protected final Context c;public ViewParent parent;public int left,top,right,bottom,mw,mh,pl,pt,pr,pb,minHeight;public boolean focusable;Object tag,layout,background;CharSequence description;OnClickListener click;
 public View(Context c){this.c=c;}public Context getContext(){return c;}public android.content.res.Resources getResources(){return c.getResources();}
 public ViewParent getParent(){return parent;}public void requestDisallowInterceptTouchEvent(boolean b){}public void setContentDescription(CharSequence s){description=s;}public CharSequence getContentDescription(){return description;}
 public void setTag(Object s){tag=s;}public Object getTag(){return tag;}public void setPadding(int a,int b,int x,int d){pl=a;pt=b;pr=x;pb=d;}public int getPaddingLeft(){return pl;}public int getPaddingTop(){return pt;}public int getPaddingRight(){return pr;}public int getPaddingBottom(){return pb;}
 public void setMinimumHeight(int h){minHeight=h;}public void setFocusable(boolean b){focusable=b;}public void setImportantForAccessibility(int x){}public void setLayoutParams(Object p){layout=p;}public Object getLayoutParams(){return layout;}public void setBackgroundColor(int c){}public void setBackground(Object b){background=b;}
 public void setOnClickListener(OnClickListener l){click=l;}public boolean performClick(){if(click!=null)click.onClick(this);return true;}
 public int getWidth(){return right-left;}public int getHeight(){return bottom-top;}public int getMeasuredWidth(){return mw;}public int getMeasuredHeight(){return mh;}
 public static int resolveSize(int ideal,int spec){int mode=MeasureSpec.getMode(spec),size=MeasureSpec.getSize(spec);return mode==MeasureSpec.EXACTLY?size:mode==MeasureSpec.AT_MOST?Math.min(size,ideal):ideal;}
 public final void measure(int w,int h){onMeasure(w,h);}protected void onMeasure(int w,int h){setMeasuredDimension(resolveSize(0,w),resolveSize(minHeight,h));}protected final void setMeasuredDimension(int w,int h){mw=w;mh=h;}
 public final void layout(int l,int t,int r,int b){left=l;top=t;right=r;bottom=b;onLayout(true,l,t,r,b);}protected void onLayout(boolean changed,int l,int t,int r,int b){}
}'''
files['android/view/ViewGroup.java']='''package android.view;import android.content.*;import java.util.*;public class ViewGroup extends View {public final List<View> children=new ArrayList<>();public ViewGroup(Context c){super(c);}public void addView(View v){children.add(v);v.parent=this;}public int getChildCount(){return children.size();}public View getChildAt(int i){return children.get(i);}}'''
files['android/widget/LinearLayout.java']='''package android.widget;import android.content.*;import android.view.*;public class LinearLayout extends ViewGroup {public static final int VERTICAL=1;public int orientation;public LinearLayout(Context c){super(c);}public void setOrientation(int x){orientation=x;}public void addView(View v){if(v.getLayoutParams()==null)v.setLayoutParams(new LayoutParams(orientation==1?-1:-2,-2));super.addView(v);}public void setGravity(int x){}public void addView(View v,LayoutParams p){v.setLayoutParams(p);addView(v);}public static class LayoutParams {public int width,height,topMargin,bottomMargin;public float weight;public LayoutParams(int w,int h){width=w;height=h;}public LayoutParams(int w,int h,float f){this(w,h);weight=f;}}
protected void onMeasure(int ws,int hs){int avail=MeasureSpec.getMode(ws)==MeasureSpec.UNSPECIFIED?100000:Math.max(1,MeasureSpec.getSize(ws)-pl-pr);int w=0,h=0;
if(orientation==0){int fixed=0;float weights=0;for(View v:children){LayoutParams p=(LayoutParams)v.getLayoutParams();if(p.weight>0)weights+=p.weight;else{v.measure(p.width>=0?MeasureSpec.makeMeasureSpec(p.width,MeasureSpec.EXACTLY):0,0);fixed+=v.getMeasuredWidth();}}for(View v:children){LayoutParams p=(LayoutParams)v.getLayoutParams();if(p.weight>0)v.measure(MeasureSpec.makeMeasureSpec(Math.max(1,(int)((avail-fixed)*p.weight/weights)),MeasureSpec.EXACTLY),0);h=Math.max(h,v.getMeasuredHeight());}setMeasuredDimension(resolveSize(avail+pl+pr,ws),resolveSize(Math.max(minHeight,h+pt+pb),hs));return;}
for(View v:children){LayoutParams p=v.getLayoutParams() instanceof LayoutParams?(LayoutParams)v.getLayoutParams():new LayoutParams(-2,-2);int cw=p.width>=0&&p.weight==0?MeasureSpec.makeMeasureSpec(p.width,MeasureSpec.EXACTLY):MeasureSpec.getMode(ws)==MeasureSpec.UNSPECIFIED?0:MeasureSpec.makeMeasureSpec(avail,p.width==-1?MeasureSpec.EXACTLY:MeasureSpec.AT_MOST);v.measure(cw,p.height>=0?MeasureSpec.makeMeasureSpec(p.height,MeasureSpec.EXACTLY):0);if(orientation==1){w=Math.max(w,v.getMeasuredWidth());h+=v.getMeasuredHeight()+p.topMargin+p.bottomMargin;}else{w+=v.getMeasuredWidth();h=Math.max(h,v.getMeasuredHeight());}}
setMeasuredDimension(resolveSize(w+pl+pr,ws),resolveSize(Math.max(minHeight,h+pt+pb),hs));}
protected void onLayout(boolean change,int l,int t,int r,int b){int x=pl,y=pt;for(View v:children){LayoutParams p=v.getLayoutParams() instanceof LayoutParams?(LayoutParams)v.getLayoutParams():new LayoutParams(-2,-2);if(orientation==1){y+=p.topMargin;v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight());y+=v.getMeasuredHeight()+p.bottomMargin;}else{int cy=(b-t-v.getMeasuredHeight())/2;v.layout(x,cy,x+v.getMeasuredWidth(),cy+v.getMeasuredHeight());x+=v.getMeasuredWidth();}}}}'''
files['android/widget/TextView.java']='''package android.widget;import android.content.*;import android.graphics.*;import android.view.*;import java.util.*;
public class TextView extends View {public static org.json.JSONObject glyphs;public String text="";public float size=14;public int color,gravity;public Typeface typeface=new Typeface(false);public List<String> lines=new ArrayList<>();public TextView(Context c){super(c);}public void setText(CharSequence s){text=s.toString();}public CharSequence getText(){return text;}public void setTextSize(float s){size=s;}public void setTextSize(int unit,float s){size=unit==0?s/c.getResources().getDisplayMetrics().scaledDensity:s;}public void setTextColor(int x){color=x;}public void setTypeface(Typeface t){typeface=t;}public Typeface getTypeface(){return typeface;}public void setGravity(int g){gravity=g;}public void setIncludeFontPadding(boolean b){}
double advance(char ch){return glyphs.optJSONObject(c.fontMode==3?"serif":"interface").optDouble(""+ch,.6)*size*c.getResources().getDisplayMetrics().scaledDensity;}
protected void onMeasure(int ws,int hs){double natural=0;for(char ch:text.toCharArray())natural+=advance(ch);int width=resolveSize((int)Math.ceil(natural)+pl+pr,ws);int available=Math.max(1,width-pl-pr);lines.clear();StringBuilder line=new StringBuilder();double used=0;for(char ch:text.toCharArray()){double next=advance(ch);if(used+next>available&&line.length()>0){lines.add(line.toString());line.setLength(0);used=0;}line.append(ch);used+=next;}if(line.length()>0||lines.isEmpty())lines.add(line.toString());setMeasuredDimension(width,resolveSize((int)Math.ceil(lines.size()*size*c.getResources().getDisplayMetrics().scaledDensity*1.2)+pt+pb,hs));}}
'''
files['com/shwan/quotaglass/UiStyle.java']='''package com.shwan.quotaglass;class UiStyle {static final String[] NAMES={"液态玻璃","灵动光效","毛玻璃"},FONT_NAMES={"思源黑体","跟随系统","Roboto","思源宋体","Inter"};static int dp(android.content.Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}static int mode(android.content.Context c){return c.mode;}static int fontMode(android.content.Context c){return c.fontMode;}static int transparency(android.content.Context c){return 50;}static void font(android.widget.TextView v){}static android.graphics.Typeface typeface(android.content.Context c,boolean b){return new android.graphics.Typeface(b);}static void touch(android.view.View v){}static void show(MainActivity.DialogBuilder b){MainActivity.dialog=b;}}'''
files['com/shwan/quotaglass/UiStrings.java']='''package com.shwan.quotaglass;import org.json.*;class UiStrings {static JSONObject english;static boolean english(android.content.Context c){return c.english;}static String t(android.content.Context c,CharSequence s){return !c.english?s.toString():english.optString(s.toString(),s.toString()).replace("，",", ");}}'''
files['com/shwan/quotaglass/PressMotion.java']='''package com.shwan.quotaglass;import java.util.*;class PressMotion {static final Map<android.view.View,Float> settings=new HashMap<>();static void install(android.view.View v,float f){settings.put(v,f);}}'''
files['com/shwan/quotaglass/Store.java']='''package com.shwan.quotaglass;import java.util.*;import com.shwan.quotaglass.core.*;class Store {static QuotaSnapshot.Authentication auth=QuotaSnapshot.Authentication.AUTHENTICATED;static Pref p(android.content.Context c){return new Pref();}static class Pref {int getInt(String k,int d){return d;}}static QuotaSnapshot snapshot(android.content.Context c,long now){return new QuotaSnapshot(new QuotaSnapshot.Account("openai",Optional.empty(),auth),Collections.emptyList(),OptionalLong.empty(),OptionalLong.empty(),QuotaSnapshot.Error.NONE);}static String shortTitle(int x){return "5H";}static String time(long n){return "—";}}'''
files['com/shwan/quotaglass/Vault.java']='''package com.shwan.quotaglass;class Vault {static boolean connected(android.content.Context c){return Store.auth!=com.shwan.quotaglass.core.QuotaSnapshot.Authentication.UNSIGNED_IN;}}'''
files['com/shwan/quotaglass/Backup.java']='''package com.shwan.quotaglass;class Backup {boolean restore;Backup(android.content.Context c){}void start(boolean value){restore=value;}}'''
files['com/shwan/quotaglass/MainActivity.java']='''package com.shwan.quotaglass;
import android.content.*;import android.widget.*;import android.view.*;import java.util.*;import android.graphics.drawable.*;import android.content.res.ColorStateList;import android.util.TypedValue;import android.content.pm.PackageManager;
class MainActivity extends Context {
 int fg=0xff191919,muted=0xff595959,accent=0xff007aff;ThemeColors colors=new ThemeColors(this);LinearLayout page=new LinearLayout(this);boolean paging,wizard,notification=true;View previewScroll;int section=-1,step,tab=2,lastTarget=-1,fontClicks,languageClicks,navigations,geminiClicks;boolean claude;String wizardQueriedSession,settingsAppearanceKey;ArrayList<Integer> sectionHistory=new ArrayList<>();Backup backup;
 MainActivity(){page.setOrientation(1);}int dp(int n){return UiStyle.dp(this,n);}Store.Pref prefs(){return Store.p(this);}boolean notificationAllowed(){return notification;}boolean inCurrent(View v){for(android.view.ViewParent p=v.getParent();p!=null;p=((View)p).getParent())if(p==page)return true;return false;}
 TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(UiStrings.t(this,s));t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(4),0,dp(4));return t;}
 android.graphics.drawable.GradientDrawable bg(int color,int radius){return new android.graphics.drawable.GradientDrawable();}
 void divider(LinearLayout b){View v=new View(this);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.topMargin=dp(10);b.addView(v,p);}
 void group(String s,String help){TextView t=text(s,18,fg);t.setPadding(0,dp(20),0,dp(4));t.setTypeface(UiStyle.typeface(this,true));page.addView(t);}
 void button(LinearLayout b,String label,Runnable task){TextView t=text(label,16,accent);t.setMinimumHeight(dp(48));t.setGravity(Gravity.CENTER);t.setTag("compare:button");t.setOnClickListener(v -> task.run());b.addView(t);}
 boolean isClaude(){return claude;}boolean isCodex(){return !claude;}boolean isGemini(){return false;}String activePlatformName(){return claude?"Claude":"ChatGPT / Codex";}void openGeminiUsage(){geminiClicks++;}void choosePlatform(){navigations++;}void showPlatformIntroAgain(){}void openSection(int n){lastTarget=n;navigations++;}void chooseFont(){fontClicks++;}void chooseLanguage(){languageClicks++;}void navigate(){navigations++;}
 static DialogBuilder dialog;DialogBuilder dialogBuilder(){return new DialogBuilder();}static class DialogBuilder {java.util.function.BiConsumer<Object,Integer> items;DialogBuilder setTitle(String t){return this;}DialogBuilder setItems(String[] values,java.util.function.BiConsumer<Object,Integer> c){items=c;return this;}DialogBuilder setNegativeButton(String s,Object o){return this;}}
'''+methods+'\n}'
home=Path('src/com/shwan/quotaglass/SettingsPages.java').read_text(encoding="utf-8")
files['com/shwan/quotaglass/SettingsPages.java']='package com.shwan.quotaglass;import android.view.*;import android.widget.*;class SettingsPages {'+extract(home,'static void home(')+extract(home,'private static void choice(')+'}'
files['com/shwan/quotaglass/ColorPreferences.java']='package com.shwan.quotaglass;class ColorPreferences {static final int DYNAMIC=1;static int source(Store.Pref p){return 0;}static int manual(Store.Pref p){return p.getInt("theme_seed",0xff007aff);}}'
files['com/shwan/quotaglass/InteractionMotion.java']='package com.shwan.quotaglass;class InteractionMotion {static String[] NAMES={"跟随系统","减少动态","关闭动画"};static int mode(){return 0;}}'
files['com/shwan/quotaglass/MainActivity.java']=files['com/shwan/quotaglass/MainActivity.java'].replace('void navigate(){navigations++;}','void navigate(){navigations++;}String enabledSummary(String key){return "已关闭";}')
files['android/view/View.java']=files['android/view/View.java'].replace('public void setTag(Object', 'public void setTag(int id,Object v){}public void setTag(Object')
files['com/shwan/quotaglass/AppearancePreferences.java']='package com.shwan.quotaglass;class AppearancePreferences {static int choice(Store.Pref p){return 0;}}'
files['com/shwan/quotaglass/PlatformRegistry.java']='package com.shwan.quotaglass;class PlatformRegistry {static final java.util.List<Definition> ALL=java.util.Arrays.asList(new Definition());static class Definition {boolean shortcut=true;String id="gemini",name="Gemini";}static Session session(MainActivity a,String id){return new Session(a);}static class Session {MainActivity a;Session(MainActivity a){this.a=a;}void read(){a.openGeminiUsage();}}}'

for name,text in files.items():
    if name in ['com/shwan/quotaglass/QuotaHistoryStore.java','com/shwan/quotaglass/GlassMaterial.java']:continue
    p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text, encoding="utf-8")
chars=set(''.join(p.read_text(encoding="utf-8") for p in [Path('assets/ui-en.json'),Path('src/com/shwan/quotaglass/MainActivity.java')]))
glyphs={}
for name in ['interface','serif']:
    f=ImageFont.truetype('res/font/'+name+'_regular.ttf',100)
    glyphs[name]={c:f.getlength(c)/100 for c in chars if ord(c)>=32}
Path('build/settings-glyphs.json').write_text(json.dumps(glyphs,ensure_ascii=False), encoding="utf-8")
