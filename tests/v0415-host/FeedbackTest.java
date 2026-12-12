package com.shwan.quotaglass;
import android.content.*;import android.graphics.*;import android.graphics.drawable.*;import android.view.*;import android.widget.*;import java.lang.reflect.*;
public class FeedbackTest {
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static GlassMaterial material(LiquidSwitch s)throws Exception{Field f=LiquidSwitch.class.getDeclaredField("material");f.setAccessible(true);return (GlassMaterial)f.get(s);}
 static MotionEvent e(int a,float x,float y){return new MotionEvent(a,x,y);}
 public static void main(String[]args)throws Exception{
  Context c=new Context();int[] actions={0};
  if(args.length>0){
   int installed=PressMotion.installs;LiquidSwitch s=new LiquidSwitch(c);check(s.getBackground() instanceof RippleDrawable&&((RippleDrawable)s.getBackground()).mask==null,"V0.41.4 native switch background has no mask");check(PressMotion.installs==installed+1,"V0.41.4 whole-row press registered on switch");
   ColorChoice color=new ColorChoice(c,"Blue",0xff007aff,true,()->{});RippleDrawable ripple=(RippleDrawable)color.getBackground();check(ripple.mask==null,"V0.41.4 preset color feedback unbounded");PressBackground.attach(color);Drawable wrapped=color.getBackground();color.update(0xff007aff,new ThemeColors(c));check(color.getBackground()!=wrapped,"V0.41.4 palette replaces active press wrapper");
   Button button=new Button(c);UiStyle.touch(button);check(((RippleDrawable)button.getBackground()).mask==null,"V0.41.4 native dialog/font feedback remains unbounded");System.out.println("PASS baseline: "+checks+" actual V0.41.4 feedback defects reproduced; explicit framework adapters");return;
  }
  for(float density:new float[]{1,1.6f,2,3}){
   c.density=density;int installed=PressMotion.installs;LiquidSwitch sw=new LiquidSwitch(c);GlassMaterial m=material(sw);RippleDrawable ripple=(RippleDrawable)sw.getBackground();
   check(ripple.mask!=null&&ripple.content==null,"switch feedback has local capsule mask, no permanent row fill");check(PressMotion.installs==installed&&sw.touch==null&&sw.fontPadding,"switch owns input feedback while retaining font padding");
   for(int x:new int[]{0,80,250}){Rect b=sw.getThumbDrawable().getBounds();b.left=x;b.top=10;b.right=x+36;b.bottom=38;int invalidations=ripple.maskInvalidations;ripple.setHotspotBounds(b.left,b.top,b.right,b.bottom);check(ripple.maskInvalidations==invalidations+1,"moving native thumb invalidates cached ripple mask before background draw");ripple.setHotspotBounds(b.left,b.top,b.right,b.bottom);check(ripple.maskInvalidations==invalidations+1,"unchanged thumb position does not repeatedly invalidate mask");Canvas canvas=new Canvas();ripple.mask.draw(canvas);check(canvas.left==x+Math.round(density*2)&&canvas.right==x+36-Math.round(density*2),"mask tracks actual thumb at either edge or intermediate position");}
   int[] pressed={1};ripple.setState(pressed);ripple.setHotspot(290,23);int assignments=sw.backgroundAssignments;
   for(int frame=0;frame<12;frame++){ThemeColors p=new ThemeColors(c);p.tint=0x11000000+frame;sw.palette(p);check(sw.getBackground()==ripple&&ripple.state==pressed&&ripple.hotspotX==290&&ripple.color.color==p.tint,"switch theme preserves feedback identity/state/hotspot");}
   UiStyle.touch(sw);check(sw.backgroundAssignments==assignments&&PressMotion.installs==installed,"dialog styling cannot reintroduce row press or replace thumb feedback");
   sw.parent=value->{};sw.onTouchEvent(e(0,290,23));check(m.pressed,"glass thumb still responds to down");sw.onTouchEvent(e(3,290,23));check(!m.pressed&&!sw.isChecked(),"cancel clears local pressure without toggle");
   sw.onTouchEvent(e(0,290,23));sw.onTouchEvent(e(5,290,23));check(!m.pressed,"second pointer releases visual pressure");sw.onTouchEvent(e(3,290,23));
   sw.onTouchEvent(e(0,290,23));sw.onTouchEvent(e(2,-1,23));check(!m.pressed,"moving outside releases visual pressure");sw.onTouchEvent(e(3,-1,23));
   int before=UiHaptics.toggles;sw.setChecked(true);check(UiHaptics.toggles==before,"programmatic check remains silent");sw.change=v->actions[0]++;sw.performClick();check(!sw.isChecked()&&UiHaptics.toggles==before+1,"native keyboard/accessibility click toggles once with user haptic");
   sw.onTouchEvent(e(0,290,23));sw.onWindowFocusChanged(false);check(!m.pressed,"focus loss clears glass press");sw.onTouchEvent(e(3,290,23));
   sw.onTouchEvent(e(0,290,23));sw.onWindowVisibilityChanged(8);check(!m.pressed,"hidden window clears pressure");sw.onTouchEvent(e(3,290,23));sw.onTouchEvent(e(0,290,23));sw.onVisibilityChanged(sw,8);check(!m.pressed,"hidden ancestor clears pressure");sw.onTouchEvent(e(3,290,23));
   sw.onTouchEvent(e(0,290,23));sw.setEnabled(false);check(!m.pressed,"disable clears pressure");sw.onTouchEvent(e(0,290,23));check(!m.pressed,"disabled control cannot start pressure");sw.setEnabled(true);
   InteractionMotion.enable=false;sw.setChecked(true);check(sw.jumps>0,"motion off preserves native final-state settling");InteractionMotion.enable=true;
   sw.onAttachedToWindow();sw.onTouchEvent(e(0,290,23));sw.onDetachedFromWindow();check(!m.pressed&&m.observes==1&&m.releases==1,"detach clears pressure and releases sampler");
   ColorChoice color=new ColorChoice(c,"Blue",0xff007aff,true,()->actions[0]++);RippleDrawable feedback=(RippleDrawable)color.getBackground();check(feedback.mask instanceof GradientDrawable&&((GradientDrawable)feedback.mask).radius==Math.round(density*12),"preset palette has bounded rounded feedback");
   feedback.setState(pressed);feedback.setHotspot(42,20);PressBackground.attach(color);Drawable wrapper=color.getBackground();assignments=color.backgroundAssignments;
   for(int frame=0;frame<12;frame++){ThemeColors p=new ThemeColors(c);p.tint=0x12000000+frame;color.update(0xff007aff,p);check(color.getBackground()==wrapper&&feedback.state==pressed&&feedback.hotspotX==42&&feedback.callback==wrapper,"palette update preserves active wrapper/native state");}
   check(color.backgroundAssignments==assignments,"color palette never recreates feedback per frame");int a=actions[0];color.performClick();check(actions[0]==a+1,"color selection callback once");
   for(Button button:new Button[]{new Button(c),new RadioButton(c)}){button.setPadding(3,4,5,6);UiStyle.touch(button);RippleDrawable bounded=(RippleDrawable)button.getBackground();check(bounded.mask instanceof GradientDrawable&&bounded.content==null,"native action/font buttons receive mask only if unbounded");check(button.pl==3&&button.pt==4&&button.pr==5&&button.pb==6,"native padding preserved");UiStyle.touch(button);check(button.getBackground()==bounded,"repeat preparation preserves existing bounded object");}
   Button already=new Button(c);Drawable fill=new GradientDrawable();RippleDrawable opaque=new RippleDrawable(android.content.res.ColorStateList.valueOf(7),fill,null);already.setBackground(opaque);UiStyle.touch(already);check(already.getBackground()==opaque,"content-bounded login/native buttons preserved");
   Button masked=new Button(c);RippleDrawable bounded=new RippleDrawable(android.content.res.ColorStateList.valueOf(8),null,new GradientDrawable());masked.setBackground(bounded);PressBackground.attach(masked);Drawable old=masked.getBackground();UiStyle.touch(masked);check(masked.getBackground()==old,"existing masked press wrapper preserved");
  }
  View row=new View(c);RippleDrawable rowRipple=new RippleDrawable(android.content.res.ColorStateList.valueOf(1),null,new GradientDrawable());row.setBackground(rowRipple);PressBackground.attach(row);Drawable rowWrapper=row.getBackground();int[] rowState={1};rowRipple.setState(rowState);rowRipple.setHotspot(80,24);
  for(int frame=0;frame<32;frame++)check(UiStyle.updateRipple(row,frame)&&row.getBackground()==rowWrapper&&rowRipple.color.color==frame&&rowRipple.state==rowState&&rowRipple.hotspotX==80,"shared native row/radio palette keeps press wrapper and native state");
  View none=new View(c);check(!UiStyle.updateRipple(none,7),"missing feedback uses caller fallback");
  System.out.println("PASS V0.41.5 feedback: "+checks+" actual controls/extracted style contracts; recording native/drawable adapters, no Android/OEM/GPU claim");
 }
}
