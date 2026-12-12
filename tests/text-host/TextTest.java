package com.shwan.quotaglass;
import android.content.*;import android.graphics.*;import android.widget.*;import android.text.*;import android.text.style.*;import android.os.*;import org.json.*;import java.nio.file.*;import java.util.*;
public class TextTest {
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static boolean chinese(String s){return s.codePoints().anyMatch(c->c>=0x4e00&&c<=0x9fff);}
 public static void main(String[]args)throws Exception {
  Context c=new Context();JSONObject catalog=new JSONObject(new String(Files.readAllBytes(Paths.get("assets/ui-en.json")),"UTF-8"));
  java.util.concurrent.atomic.AtomicReference<Throwable> race=new java.util.concurrent.atomic.AtomicReference<>();Thread[] readers=new Thread[8];for(int i=0;i<readers.length;i++){readers[i]=new Thread(()->{try{for(int j=0;j<100;j++)if(!UiStrings.t(c,"设置").equals(catalog.optString("设置")))throw new AssertionError("partial catalog");}catch(Throwable failure){race.set(failure);}});readers[i].start();}for(Thread thread:readers)thread.join();check(race.get()==null,"concurrent first catalog load publishes complete immutable state");
  check(UiStrings.t(c,"prefix设置suffix").equals("prefix设置suffix"),"no global substring replacement");check(UiStrings.format(c,"%1$s 与 %2$s","%2$s then %1$s","A","B").equals("B then A"),"English positional reordering");check(UiStrings.quantity(c,1,"%d 条","%d item","%d items").equals("1 item"),"English singular");check(UiStrings.quantity(c,2,"%d 条","%d item","%d items").equals("2 items"),"English plural");
  for(Iterator<String> it=catalog.keys();it.hasNext();){String raw=it.next();String translated=UiStrings.t(c,raw);check(translated.equals(catalog.getString(raw)),"exact key preserved: "+raw);check(!chinese(translated),"English exact resource contains no Chinese");}
  String[] pieces={"今天","本周 · 18:54","10/12 · 最后一次记录","ChatGPT 对话 · 手动","Work / Codex · 每月 · 手动","Work / Codex · 本周限额","17分钟","30秒","提升通知权限：允许\n当前通知格式：未发布 / 不符合\n系统提升标记：未提升\n流体云使用 API36 标准通知映射（FluidCapsule 路径），不是 OPPO 泛在卡片模板。圆环与双独立进度条不可用；图标位置、材质和最终提升由系统决定。"};
  for(String raw:pieces)check(!chinese(UiStrings.t(c,raw)),"dynamic screenshot text fully English: "+raw);
  Store.pref.language=0;for(String raw:pieces)check(UiStrings.t(c,raw).equals(raw),"Chinese resources untouched");Store.pref.language=1;
  Paint.glyphs=new JSONObject(new String(Files.readAllBytes(Paths.get("build/text-glyphs.json")),"UTF-8"));
  for(int api:new int[]{31,36})for(double profile:new double[]{1.05,1.4})for(int mode:new int[]{0,1,2,3,4})for(int bold:new int[]{0,1})for(float size:new float[]{13,17,26,32})for(float scale:new float[]{1,1.3f,2,2.6f})for(String text:new String[]{"主题与颜色 字体 通知","Settings Permissions & diagnostics","ChatGPT 账户 已连接 ≥47%"}) {
   Build.VERSION.SDK_INT=api;Paint.systemRatio=profile;UiStyle.mode=mode;TextView v=new TextView(c);v.setTag("theme:row");v.setText(text);UiStyle.font(v);v.setTextSize(size*scale);v.setTypeface(new Typeface(mode,bold));SystemTextMetrics.bind(v);
   check(v.getPaint().size==size*scale&&v.getPaint().face.kind==mode,"font and size preserved");check(v.getTag().equals("theme:row"),"semantic tag not overwritten");
   Paint.FontMetricsInt fm=new Paint.FontMetricsInt();v.getPaint().getFontMetricsInt(fm);int originalTop=fm.top,originalBottom=fm.bottom;
   if(mode==1){check(v.watchers.isEmpty(),"system font keeps native path");check(originalTop==fm.top&&originalBottom==fm.bottom,"native metric identity");continue;}
   LineHeightSpan.WithDensity[] spans=((Spanned)v.getText()).getSpans(0,text.length(),LineHeightSpan.WithDensity.class);check(spans.length==1&&v.watchers.size()==1,"single binding and one metric span");spans[0].chooseHeight(v.getText(),0,text.length(),0,0,fm,v.getPaint());
   Paint ref=new Paint();ref.size=size*scale;ref.face=new Typeface(1,bold);Paint.FontMetricsInt expected=new Paint.FontMetricsInt();ref.getFontMetricsInt(expected);Rect ink=new Rect();v.getPaint().getTextBounds(text,0,text.length(),ink);
   check(fm.ascent==Math.min(expected.ascent,ink.top)&&fm.descent==Math.max(expected.descent,ink.bottom),"runtime reference baseline plus actual ink");check(fm.top<=ink.top&&fm.bottom>=ink.bottom,"actual glyph ink protected at all sizes");check(fm.top==Math.min(expected.top,fm.ascent)&&fm.bottom==Math.max(expected.bottom,fm.descent),"system pad plus actual ink, independent of bundled whole-font box");
   check(SystemTextMetrics.lineHeight(v)==Math.round((fm.descent-fm.ascent)*v.spacing),"chrome uses normalized reference line height");
   SystemTextMetrics.bind(v);check(v.watchers.size()==1,"repeat style does not duplicate watcher");v.setText(text+" — 18:54");check(((Spanned)v.getText()).getSpans(0,v.getText().length(),SystemTextMetrics.class).length==1,"dynamic values keep metric span");
  }
  UiStyle.mode=0;TextView a=new TextView(c);SpannableString styled=new SpannableString("设置");Object marker=new Object();styled.setSpan(marker,0,2,18);a.setText(styled);UiStyle.font(a);check(((Spanned)a.getText()).getSpans(0,2,Object.class).length==2,"existing style span preserved");
  TextView b=new TextView(c);UiStyle.font(b);b.setText(a.getText());check(((Spanned)b.getText()).getSpans(0,2,SystemTextMetrics.class).length==1,"copied caption replaces foreign owner binding");
  int sets=a.sets;UiStyle.mode=1;a.setTypeface(Typeface.DEFAULT);SystemTextMetrics.bind(a);check(a.watchers.isEmpty()&&a.sets==sets&&((Spanned)a.getText()).getSpans(0,2,SystemTextMetrics.class).length==0,"return to system removes only metric binding without text reset");
  UiStyle.mode=0;SystemTextMetrics.bind(a);check(a.watchers.size()==1,"switch back installs one binding");
  CharSequence layout=SystemTextMetrics.wrap(a,"另一行 Settings");check(layout instanceof Spanned&&((Spanned)layout).getSpans(0,layout.length(),SystemTextMetrics.class).length==1,"explicit StaticLayout uses same reference span");
  // A genuinely tall rendered glyph expands safely, instead of silently cutting ink.
  Paint.FontMetricsInt fm=new Paint.FontMetricsInt();LineHeightSpan.WithDensity span=((Spanned)a.getText()).getSpans(0,a.getText().length(),LineHeightSpan.WithDensity.class)[0];
  TextPaint tall=new TextPaint(){@Override public void getTextBounds(CharSequence t,int s,int e,Rect r){r.top=-80;r.bottom=24;}};tall.setTypeface(new Typeface(3,0));span.chooseHeight("高",0,1,0,0,fm,tall);check(fm.top<=-80&&fm.bottom>=24,"tall glyph is an explicit expansion exception");
  JSONObject visual=new JSONObject();UiStyle.mode=0;Paint.systemRatio=1.15;Build.VERSION.SDK_INT=36;
  for(int mode:new int[]{0,1,2,3,4}){UiStyle.mode=mode;TextView title=new TextView(c);title.setText("设置 Settings");UiStyle.font(title);title.setTextSize(32);TextView row=new TextView(c);row.setText("主题与颜色 Theme and color");UiStyle.font(row);row.setTextSize(17);JSONObject entry=new JSONObject();for(TextView v:new TextView[]{title,row}){Paint.FontMetricsInt before=new Paint.FontMetricsInt(),after=new Paint.FontMetricsInt();v.getPaint().getFontMetricsInt(before);v.getPaint().getFontMetricsInt(after);if(mode!=1)((Spanned)v.getText()).getSpans(0,v.getText().length(),LineHeightSpan.WithDensity.class)[0].chooseHeight(v.getText(),0,v.getText().length(),0,0,after,v.getPaint());entry.put(v==title?"title":"row",new JSONObject().put("beforeTop",before.top).put("beforeBottom",before.bottom).put("top",after.top).put("bottom",after.bottom));}visual.put(Integer.toString(mode),entry);}
  Files.createDirectories(Paths.get("docs/v0403"));Files.write(Paths.get("docs/v0403/text-metrics-host.json"),visual.toString(2).getBytes("UTF-8"));
  System.out.println("PASS text "+checks+" production translation/span/font-binding checks; real bundled ink bounds, substitute runtime font metrics, no Android shaping/layout evidence");
 }
}
