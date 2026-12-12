"""Extract actual production paint functions and independently compose color surfaces."""
from pathlib import Path
import subprocess
root=Path(__file__).resolve().parents[1]
source=(root/'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8")
ui=(root/'src/com/shwan/quotaglass/UiStyle.java').read_text(encoding="utf-8")
def method(text,marker):
 start=text.index(marker);brace=text.index('{',start);n=1;i=brace+1
 while n:
  if text[i]=='{':n+=1
  if text[i]=='}':n-=1
  i+=1
 return text[start:i]
body=method(source,'static float opacity(')+'\n'+method(source,'private float rawOpacity(')+'\n'+method(source,'private float paintOpacity(')+'\n'+method(source,'private int liquidButtonFill(')
if 'private boolean buttonReadable(' in source:body+='\n'+method(source,'private boolean buttonReadable(')
code='''package com.shwan.quotaglass;import android.graphics.Color;
public class GlassPaintTest {
enum Role {NAVIGATION,SELECTION,THUMB,BUTTON,HOME_BUTTON,DESTRUCTIVE,CARD,FLOATING,OOBE_ORB}
ThemeColors colors,buttonColors;int buttonPaint;float buttonOpacity=-1,tintValue;Object tintAnimation;Role role=Role.BUTTON;static class Owner{Object getContext(){return null;}}Owner owner=new Owner();
%s
static class UiStyle {static int setting=50;static int mode(Object c){return 0;}static int transparency(Object c){return setting;}static ButtonPalette buttonPalette(Object c,ThemeColors t){return new ButtonPalette(t,GlassTransparency.opacity(.82f,setting,true));}static ButtonPalette homeButtonPalette(Object c,ThemeColors t){return ButtonPalette.whiteOnTheme(t,GlassTransparency.opacity(.82f,setting,true));}}
public static void main(String[] args){
 int count=0,lowHome=0;double minimum=100,homeMinimum=100;GlassPaintTest material=new GlassPaintTest();
 for(int transparency:new int[]{0,1,25,49,50,51,75,99,100})for(boolean dark:new boolean[]{false,true})for(int h=0;h<360;h+=15)for(float sat:new float[]{0,.25f,.65f,1})for(float val:new float[]{0,.2f,.5f,.8f,1}){
  UiStyle.setting=transparency;material.role=Role.BUTTON;material.colors=new ThemeColors(Color.HSVToColor(new float[]{h,sat,val}),dark);int foreground=UiStyle.buttonPalette(null,material.colors).foreground;
  int fill=material.liquidButtonFill();
  if(fill!=material.colors.fill)throw new AssertionError("primary button changed selected fill");
  int disabledFill=ThemeColors.blend(material.colors.card,material.colors.muted,.16f);
  for(int background:new int[]{material.colors.background,material.colors.card,material.colors.tint})for(float light:new float[]{0,10/255f}){
   int surface=ThemeColors.blend(ThemeColors.blend(background,disabledFill,.66f),0xffffffff,light);
   if(ThemeColors.contrast(material.colors.muted,surface)<4.5)throw new AssertionError("disabled primary label readability");count++;
  }
  for(int background:new int[]{material.colors.background,material.colors.card,material.colors.tint})for(float press:new float[]{0,.5f,1})for(float light:new float[]{0,10/255f}){
   float alpha=Math.round(255*material.paintOpacity())/255f;
   int pressed=ThemeColors.blend(fill,0xff000000,.06f*press);int surface=ThemeColors.blend(ThemeColors.blend(background,pressed,alpha),0xffffffff,light);
   double contrast=ThemeColors.contrast(foreground,surface);minimum=Math.min(minimum,contrast);count++;
  }
  material.role=Role.HOME_BUTTON;material.buttonColors=null;int homeFill=material.liquidButtonFill();
  if(homeFill!=material.colors.fill)throw new AssertionError("home button changed selected fill");
  for(int background:new int[]{material.colors.background,material.colors.card,material.colors.tint})for(float press:new float[]{0,.5f,1})for(float light:new float[]{0,10/255f}){
   float alpha=Math.round(255*material.paintOpacity())/255f;
   int pressed=ThemeColors.blend(homeFill,0xff000000,.06f*press);int surface=ThemeColors.blend(ThemeColors.blend(background,pressed,alpha),0xffffffff,light);
   double contrast=ThemeColors.contrast(0xffffffff,surface);homeMinimum=Math.min(homeMinimum,contrast);count++;
   if(contrast<4.5)lowHome++;
  }
 }
 for(int mode:new int[]{1,2})for(Role role:Role.values()){
  float expected=role==Role.DESTRUCTIVE?1:role==Role.BUTTON||role==Role.HOME_BUTTON?.88f:mode==1?.48f:.86f;
  if(opacity(role,mode,true)!=expected||opacity(role,mode,false)!=expected)throw new AssertionError("nonliquid paint changed");
 }
 if(opacity(Role.DESTRUCTIVE,0,true)!=1)throw new AssertionError("red opaque exit changed");
 if(opacity(Role.OOBE_ORB,0,true)!=.035f||opacity(Role.OOBE_ORB,0,false)!=.035f)throw new AssertionError("OOBE sphere should use a clear veil");
 System.out.println("PASS selected primary fill and opacity across "+count+" compositions; lowest regular contrast="+minimum+", lowest white-home contrast="+homeMinimum+", white-home below 4.5="+lowHome+" (color model, not device contrast)");
}
}'''%body
out=root/'build/GlassPaintTest.java';out.parent.mkdir(exist_ok=True);out.write_text(code, encoding="utf-8")
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-classpath',str(root/'build/ui-host'),'-d',str(root/'build/ui-host'),str(root/'src/com/shwan/quotaglass/GlassTransparency.java'),str(root/'src/com/shwan/quotaglass/DockAppearance.java'),str(root/'src/com/shwan/quotaglass/ButtonPalette.java'),str(out)],check=True)
subprocess.run(['java','-cp',str(root/'build/ui-host'),'com.shwan.quotaglass.GlassPaintTest'],check=True)
