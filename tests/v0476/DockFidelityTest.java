package com.shwan.quotaglass;
import android.graphics.Color;
public final class DockFidelityTest {
 public static void main(String[] args) {
  int checks=0;
  for(boolean dark:new boolean[]{false,true})for(int h=0;h<360;h+=15)for(float s:new float[]{0,.25f,.65f,1})for(float v:new float[]{0,.2f,.5f,.8f,1}) {
   int seed=Color.HSVToColor(new float[]{h,s,v});ThemeColors colors=new ThemeColors(seed,dark);
   for(int mode=0;mode<3;mode++){if(DockAppearance.selection(colors,mode).fill!=seed)throw new AssertionError("Dock modified selected color, mode="+mode+", seed="+Integer.toHexString(seed));checks++;}
  }
  System.out.println("PASS Dock selection retains chosen base color across "+checks+" combinations");
 }
}
