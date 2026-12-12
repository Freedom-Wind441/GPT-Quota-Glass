"""Real font outlines feed Paint adapters; production span and translation algorithms execute."""
from pathlib import Path
from fontTools.ttLib import TTFont
from fontTools.pens.boundsPen import BoundsPen
import json
root=Path('build/text-host-src');root.mkdir(parents=True,exist_ok=True)
files={
'android/os/Build.java':'package android.os;public class Build {public static class VERSION {public static int SDK_INT=36;}}',
'android/os/LocaleList.java':'package android.os;import java.util.*;public class LocaleList {final Locale[] locales;public LocaleList(Locale... a){locales=a;}public boolean isEmpty(){return locales.length==0;}public Locale get(int i){return locales[i];}}',
'android/app/LocaleManager.java':'package android.app;import android.os.*;public class LocaleManager {LocaleList list=new LocaleList();public LocaleList getApplicationLocales(){return list;}public void setApplicationLocales(LocaleList l){list=l;}}',
'android/content/res/Configuration.java':'package android.content.res;public class Configuration {public Configuration(){}public Configuration(Configuration c){}public void setLocales(android.os.LocaleList l){}}',
'android/content/res/Resources.java':'package android.content.res;public class Resources {public Configuration getConfiguration(){return new Configuration();}}',
'android/content/res/AssetManager.java':'package android.content.res;import java.io.*;public class AssetManager {public InputStream open(String name)throws IOException{return new FileInputStream("assets/"+name);}}',
'android/content/Context.java':'package android.content;public class Context {public final android.app.LocaleManager locale=new android.app.LocaleManager();public <T>T getSystemService(Class<T> c){return c.cast(locale);}public android.content.res.AssetManager getAssets(){return new android.content.res.AssetManager();}public android.content.res.Resources getResources(){return new android.content.res.Resources();}public Context createConfigurationContext(android.content.res.Configuration c){return this;}}',
'android/app/Activity.java':'package android.app;public class Activity extends android.content.Context {public void recreate(){}}',
'android/graphics/Rect.java':'package android.graphics;public class Rect {public int top,bottom,left,right;}',
'android/graphics/Typeface.java':'package android.graphics;public class Typeface {public static final int NORMAL=0,BOLD=1;public static final Typeface DEFAULT=new Typeface(1,0);public final int kind,style;public Typeface(int k,int s){kind=k;style=s;}public int getStyle(){return style;}public static Typeface create(Typeface t,int s){return new Typeface(t.kind,s);}}',
'android/graphics/Paint.java':'''package android.graphics;import org.json.*;public class Paint {
 public static JSONObject glyphs;public static double systemRatio=1.15;public float size=17;public Typeface face=Typeface.DEFAULT;
 public static class FontMetricsInt {public int ascent,descent,top,bottom,leading;}
 public Paint(){}public void set(Paint p){size=p.size;face=p.face;}public void setTypeface(Typeface t){face=t;}public Typeface getTypeface(){return face;}public void setTextSize(float s){size=s;}
 public int getFontMetricsInt(FontMetricsInt f){JSONArray nativeMetrics=glyphs.optJSONObject(face.kind+":"+face.style).optJSONArray("_metrics");double asc=face.kind==1?systemRatio:nativeMetrics.optDouble(0),desc=face.kind==1?.29:nativeMetrics.optDouble(1);f.ascent=-(int)Math.ceil(size*asc);f.descent=(int)Math.ceil(size*desc);f.top=face.kind==1?f.ascent-(int)Math.ceil(size*.05):-(int)Math.ceil(size*nativeMetrics.optDouble(2));f.bottom=face.kind==1?f.descent+(int)Math.ceil(size*.03):(int)Math.ceil(size*nativeMetrics.optDouble(3));f.leading=0;return f.descent-f.ascent;}
 public void getFontMetricsInt(CharSequence s,int start,int count,int context,int contextCount,boolean rtl,FontMetricsInt f){getFontMetricsInt(f);}
 public void getTextBounds(CharSequence text,int start,int end,Rect r){double top=0,bottom=0;JSONObject profile=glyphs.optJSONObject(face.kind+":"+face.style);for(int i=start;i<end;i++){JSONArray box=profile.optJSONArray(Integer.toString(text.charAt(i)));if(box!=null){top=Math.min(top,-box.optDouble(1));bottom=Math.max(bottom,-box.optDouble(0));}}r.top=(int)Math.floor(top*size);r.bottom=(int)Math.ceil(bottom*size);}
}''',
'android/text/TextPaint.java':'package android.text;public class TextPaint extends android.graphics.Paint {}',
'android/text/Spanned.java':'package android.text;public interface Spanned extends CharSequence {int SPAN_INCLUSIVE_INCLUSIVE=18;<T>T[] getSpans(int a,int b,Class<T> t);}',
'android/text/Spannable.java':'package android.text;public interface Spannable extends Spanned {void setSpan(Object o,int a,int b,int f);void removeSpan(Object o);}',
'android/text/Editable.java':'package android.text;public interface Editable extends Spannable {}',
'android/text/TestSpans.java':'''package android.text;import java.util.*;public class TestSpans implements Spannable {final String text;final List<Object> spans=new ArrayList<>();public TestSpans(CharSequence t){text=t.toString();if(t instanceof Spanned)for(Object o:((Spanned)t).getSpans(0,t.length(),Object.class))spans.add(o);}public int length(){return text.length();}public char charAt(int i){return text.charAt(i);}public CharSequence subSequence(int a,int b){return text.substring(a,b);}public String toString(){return text;}@SuppressWarnings("unchecked")public <T>T[] getSpans(int a,int b,Class<T> t){List<T> l=new ArrayList<>();for(Object o:spans)if(t.isInstance(o))l.add(t.cast(o));return l.toArray((T[])java.lang.reflect.Array.newInstance(t,l.size()));}public void setSpan(Object o,int a,int b,int f){removeSpan(o);spans.add(o);}public void removeSpan(Object o){spans.remove(o);}}''',
'android/text/SpannableString.java':'package android.text;public class SpannableString extends TestSpans {public SpannableString(CharSequence s){super(s);}}',
'android/text/SpannableStringBuilder.java':'package android.text;public class SpannableStringBuilder extends TestSpans implements Editable {public SpannableStringBuilder(CharSequence s){super(s);}}',
'android/text/TextWatcher.java':'package android.text;public interface TextWatcher {void beforeTextChanged(CharSequence s,int a,int b,int c);void onTextChanged(CharSequence s,int a,int b,int c);void afterTextChanged(Editable e);}',
'android/text/style/LineHeightSpan.java':'package android.text.style;import android.graphics.*;import android.text.*;public interface LineHeightSpan {void chooseHeight(CharSequence text,int start,int end,int spanStart,int v,Paint.FontMetricsInt m);interface WithDensity extends LineHeightSpan {void chooseHeight(CharSequence text,int start,int end,int spanStart,int v,Paint.FontMetricsInt m,TextPaint p);}}',
'android/widget/TextView.java':'''package android.widget;import android.content.*;import android.text.*;import android.graphics.*;import java.util.*;public class TextView {final Context context;CharSequence text="";final TextPaint paint=new TextPaint();Object tag;final Map<Integer,Object> keyed=new HashMap<>();public final List<TextWatcher> watchers=new ArrayList<>();public int sets;public boolean fontPadding;public float spacing=1.2f;public TextView(Context c){context=c;}public Context getContext(){return context;}public Object getTag(int k){return keyed.get(k);}public Object getTag(){return tag;}public void setTag(int k,Object v){keyed.put(k,v);}public void setTag(Object t){tag=t;}public enum BufferType {SPANNABLE}
 public CharSequence getText(){return text;}public void setText(CharSequence s){sets++;text=watchers.isEmpty()?s:new SpannableStringBuilder(s);for(TextWatcher w:new ArrayList<>(watchers)){w.onTextChanged(text,0,0,s.length());w.afterTextChanged((Editable)text);}}public void setText(CharSequence s,BufferType t){setText(s);}public void addTextChangedListener(TextWatcher w){watchers.add(w);}public void removeTextChangedListener(TextWatcher w){watchers.remove(w);}public TextPaint getPaint(){return paint;}public void setTextSize(float s){paint.setTextSize(s);}public void setTypeface(Typeface t){paint.setTypeface(t);}public float getLineSpacingMultiplier(){return spacing;}public float getLineSpacingExtra(){return 0;}public int getLineHeight(){Paint.FontMetricsInt m=new Paint.FontMetricsInt();paint.getFontMetricsInt(m);return Math.round((m.descent-m.ascent)*spacing);}public void setLineSpacing(float a,float m){spacing=m;}public void setIncludeFontPadding(boolean b){fontPadding=b;}
}''',
'com/shwan/quotaglass/R.java':'package com.shwan.quotaglass;class R {static class id {static final int system_text_metrics=10;}}',
'com/shwan/quotaglass/Store.java':'package com.shwan.quotaglass;class Store {static Pref pref=new Pref();static Pref p(android.content.Context c){return pref;}static class Pref {int language=1;int getInt(String k,int d){return language;}Pref edit(){return this;}Pref putInt(String k,int v){language=v;return this;}void apply(){}}}',
'com/shwan/quotaglass/Surfaces.java':'package com.shwan.quotaglass;class Surfaces {static void refresh(android.content.Context c){}}'
}
s=Path('src/com/shwan/quotaglass/UiStyle.java').read_text(encoding="utf-8");a=s.index('static void font(TextView v)');b=s.index('\n    static AlertDialog',a)
files['com/shwan/quotaglass/UiStyle.java']='''package com.shwan.quotaglass;import android.widget.*;import android.graphics.*;class UiStyle {static int mode;static int fontMode(android.content.Context c){return mode;}static Typeface typeface(android.content.Context c,boolean bold){return new Typeface(mode,bold?1:0);}'''+s[a:b]+'}'
for name,text in files.items():
 p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text, encoding="utf-8")
glyphs={}
for mode,name in [(0,'interface'),(1,'roboto'),(2,'roboto'),(3,'serif'),(4,'inter')]:
 for weight,suffix in enumerate(['regular','semibold']):
  f=TTFont(Path('res/font')/(name+'_'+suffix+'.ttf'));fallback=TTFont(Path('res/font')/('interface_'+suffix+'.ttf'));records={}
  for face in [fallback,f]:
   gs=face.getGlyphSet();em=face['head'].unitsPerEm
   for cp,gn in face.getBestCmap().items():
    pen=BoundsPen(gs);gs[gn].draw(pen)
    if pen.bounds:records[str(cp)]=[pen.bounds[1]/em,pen.bounds[3]/em]
  em=f['head'].unitsPerEm;records['_metrics']=[f['hhea'].ascent/em,-f['hhea'].descent/em,f['head'].yMax/em,-f['head'].yMin/em]
  glyphs[f'{mode}:{weight}']=records
Path('build/text-glyphs.json').write_text(json.dumps(glyphs), encoding="utf-8")
