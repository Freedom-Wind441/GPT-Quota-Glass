"""Run the actual colorDialog method using explicit UI and input stand-ins."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import os, subprocess
root=Path(__file__).resolve().parents[2]
def method(source, signature):
    start=source.index(signature); begin=source.index('{',start); depth=1; i=begin+1
    while depth:
        if source[i]=='{': depth+=1
        elif source[i]=='}': depth-=1
        i+=1
    return source[start:i]
main=method(source_text(root/'src/com/shwan/quotaglass/MainActivity.java'),'void colorDialog()')
wheel=method((root/'src/com/shwan/quotaglass/ColorWheel.java').read_text(encoding="utf-8"),'int color()')
java='''package com.shwan.quotaglass;
import android.content.Context;
import android.graphics.Color;
import java.util.*;
import java.util.function.Consumer;
public final class DialogFidelity {
 static class View {interface OnClickListener {void click(View v);} OnClickListener action;void click(){if(action!=null)action.click(this);}}
 static class Button extends View {int color;void setTextColor(int v){color=v;}}
 static class TextView extends View {String value;TextView(String s){value=s;}void setGravity(int n){}void setText(String s){value=s;}}
 static class LinearLayout extends View {static class LayoutParams {LayoutParams(int a,int b){}}List<View> children=new ArrayList<>();LinearLayout(Context c){}void setOrientation(int i){}void setPadding(int a,int b,int c,int d){}void addView(View v){children.add(v);}void addView(View v,LayoutParams p){children.add(v);}}
 static class ChromeScrollView extends View {LinearLayout content;ChromeScrollView(Context c){}void attachContent(LinearLayout l){content=l;}}
 static class Gravity {static final int CENTER=1;}
 static class ColorWheel extends View {float hue,saturation,value;final float[] hsv=new float[3];Runnable changed;ColorWheel(Context c,int color){float[] h=new float[3];Color.colorToHSV(color,h);hue=h[0];saturation=h[1];value=h[2];}void invalidate(){} WHEEL }
 static class SeekBar extends View {interface OnSeekBarChangeListener {void onStartTrackingTouch(SeekBar v);void onStopTrackingTouch(SeekBar v);void onProgressChanged(SeekBar v,int n,boolean user);}}
 static class LiquidSlider extends SeekBar {boolean brightnessRail,tracking;int progress,rail;OnSeekBarChangeListener listener;LiquidSlider(Context c){}void setContentDescription(String s){}void setStateDescription(String s){}void setMax(int n){}int getProgress(){return progress;}void setProgress(int n){progress=n;if(listener!=null)listener.onProgressChanged(this,n,false);}void setOnSeekBarChangeListener(OnSeekBarChangeListener l){listener=l;}void brightnessColor(int color){rail=color;}void user(int n){progress=n;listener.onProgressChanged(this,n,true);}}
 static class AlertDialog {boolean showing=true;Button positive=new Button(),negative=new Button();Consumer<AlertDialog> dismissListener;AlertDialog(){negative.action=v->dismiss();}boolean isShowing(){return showing;}Button getButton(int id){return id==-1?positive:negative;}Object getWindow(){return this;}void setOnDismissListener(Consumer<AlertDialog> listener){dismissListener=listener;}void dismiss(){showing=false;if(dismissListener!=null)dismissListener.accept(this);}}
 static class Builder {ChromeScrollView content;Builder setTitle(String s){return this;}Builder setView(ChromeScrollView s){content=s;return this;}Builder setNegativeButton(String s,Object v){return this;}Builder setPositiveButton(String s,Object v){return this;}}
 static class UiStyle {static ChromeScrollView content;static AlertDialog show(Builder b){content=b.content;return new AlertDialog();}static void dialogSurface(Object o,ThemeColors t){}}
 static class UiStrings {static String t(Context c,String s){return s;}}
 static class UiHaptics {static void bind(Button v,View.OnClickListener l){v.action=l;}static void reject(View v){}}
 static class Animator {void cancel(){}}
 static class Activity extends Context {Animator themeAnimator;AlertDialog colorPanel;ColorEditSession colorSession;boolean dark;ThemeColors colors=new ThemeColors(this);int publishes,fg,muted;
  int dp(int n){return n;}TextView text(String s,int n,int color){return new TextView(s);}Builder dialogBuilder(){return new Builder();}void applyThemePalette(ThemeColors t){colors=t;}void updatePalette(LinearLayout v,ThemeColors t,Object w){}void publish(){publishes++;}void toast(String s){throw new AssertionError(s);}void refreshTheme(boolean b){colors=new ThemeColors(this);}
  METHOD
 }
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 public static void main(String[] args){
  Activity a=new Activity();int initial=0xffff6e58;Store.p(a).edit().putInt("theme_seed",initial).apply();a.colors=new ThemeColors(a);
  a.colorDialog();LinearLayout content=UiStyle.content.content;ColorWheel wheel=(ColorWheel)content.children.get(0);TextView hex=(TextView)content.children.get(1);LiquidSlider slider=(LiquidSlider)content.children.get(3);
  float h=wheel.hue,s=wheel.saturation;int previous=-1;
  for(int n:new int[]{20,40,60,80,100}){slider.user(n);int selected=Color.HSVToColor(new float[]{h,s,n/100f});check(a.colorSession.selected==selected,"slider did not update edit session");check(a.colors.fill==selected,"preview did not receive selected color");check(hex.value.equals(String.format("#%06X",selected&0xffffff)),"hex does not match selected color");check(ButtonPalette.whiteOnTheme(a.colors,.82f).fill==selected,"button does not follow selected color");check(a.colors.dataFill()==selected,"chart does not follow selected color");check(WidgetArt.progressColor(selected)==selected,"widget does not follow selected color");check(Store.p(a).getInt("theme_seed",0)==initial,"preview wrote stored color prematurely");int intensity=Color.red(selected)+Color.green(selected)+Color.blue(selected);check(intensity>previous,"slider brightness did not change");previous=intensity;}
  a.colorPanel.getButton(-2).click();check(a.colorPanel==null && Store.p(a).getInt("theme_seed",0)==initial && a.colors.fill==initial,"cancel did not restore old color");
  a.colorDialog();content=UiStyle.content.content;slider=(LiquidSlider)content.children.get(3);slider.user(60);int chosen=a.colorSession.selected;a.colorPanel.getButton(-1).click();check(a.colorPanel==null && Store.p(a).getInt("theme_seed",0)==chosen && a.colors.fill==chosen,"saved color was not retained");check(a.publishes==1,"save did not publish once");
  a.colorDialog();content=UiStyle.content.content;slider=(LiquidSlider)content.children.get(3);check(slider.getProgress()==60,"reopened slider did not restore brightness");slider.tracking=true;slider.user(25);slider.setProgress(60);slider.tracking=false;check(a.colorSession.selected==chosen,"cancelled gesture did not restore selected color");a.colorPanel.getButton(-2).click();
  System.out.println("PASS actual colorDialog callback: preview, selected fill, chart/widget, cancel, save, reopen and cancelled gesture (mock UI)");
 }
}
'''.replace('WHEEL',wheel).replace('METHOD',main)
out=root/'build/v0476-dialog';out.mkdir(parents=True,exist_ok=True)
source=out/'DialogFidelity.java';source.write_text(java, encoding="utf-8")
cp=str(root/'build/ui-host')+os.pathsep+str((root/'../toolchain/json.jar').resolve())
subprocess.run(['java','-jar',str(root/'../toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-classpath',cp,'-d',str(out),str(root/'src/com/shwan/quotaglass/ColorEditSession.java'),str(source)],check=True)
subprocess.run(['java','-cp',str(out)+os.pathsep+cp,'com.shwan.quotaglass.DialogFidelity'],check=True)
