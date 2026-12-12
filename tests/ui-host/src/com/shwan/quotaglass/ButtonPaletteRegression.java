package com.shwan.quotaglass;
import android.graphics.Color;

public final class ButtonPaletteRegression {
    public static void main(String[] args) {
        int checks=0;
        for (boolean dark : new boolean[]{false,true}) {
            for (float opacity : new float[]{.72f,.82f,.88f,.96f}) {
                for (int hue=0; hue<360; hue+=30) for (float saturation : new float[]{0,.5f,1}) for (float value : new float[]{0,.2f,.4f,.6f,.8f,1}) {
                    int seed=Color.HSVToColor(new float[]{hue,saturation,value});
                    ThemeColors theme=new ThemeColors(seed,dark);
                    ButtonPalette button=new ButtonPalette(theme,opacity);
                    ButtonPalette home=ButtonPalette.whiteOnTheme(theme,opacity);
                    if(home.foreground!=Color.WHITE || home.fill!=seed || button.fill!=seed)throw new AssertionError("selected fill/white home foreground");
                    if(worst(theme,seed,button.foreground,opacity)+1e-9 < Math.max(worst(theme,seed,Color.WHITE,opacity),worst(theme,seed,Color.BLACK,opacity)))
                        throw new AssertionError("regular buttons must choose the better foreground for the selected fill");
                    for (int bg : new int[]{theme.background,theme.card,theme.tint}) for(float alpha:new float[]{Math.round(opacity*255)/255f,1f}) for(float press:new float[]{0,1}) for(float light:new float[]{0,10/255f}) {
                        int surface=ThemeColors.blend(bg,ThemeColors.blend(button.fill,Color.BLACK,.06f*press),alpha);
                        surface=ThemeColors.blend(surface,Color.WHITE,light);
                        int homeSurface=ThemeColors.blend(bg,ThemeColors.blend(home.fill,Color.BLACK,.06f*press),alpha);
                        homeSurface=ThemeColors.blend(homeSurface,Color.WHITE,light);
                        checks++;
                    }
                }
            }
        }
        int previous=-1, homePrevious=-1;
        for(float value:new float[]{.6f,.8f,1f}) {
            int seed=Color.HSVToColor(new float[]{212,.82f,value});
            ButtonPalette b=new ButtonPalette(new ThemeColors(seed,false),.82f);
            int brightness=(b.fill >> 16 & 255)+(b.fill >> 8 & 255)+(b.fill & 255);
            if(brightness<=previous)throw new AssertionError("button brightness collapsed");
            previous=brightness;
            ButtonPalette home=ButtonPalette.whiteOnTheme(new ThemeColors(seed,false),.82f);
            int homeBrightness=(home.fill >> 16 & 255)+(home.fill >> 8 & 255)+(home.fill & 255);
            if(homeBrightness<=homePrevious)throw new AssertionError("white-text home brightness collapsed");
            homePrevious=homeBrightness;
        }
        System.out.println("PASS button selected color, best regular foreground and brightness " + checks + "; white home contrast varies with color");
    }

    private static double worst(ThemeColors theme,int fill,int foreground,float opacity) {
        double min=Double.POSITIVE_INFINITY;
        for(int bg:new int[]{theme.background,theme.card,theme.tint}) for(float alpha:new float[]{Math.round(opacity*255)/255f,1f}) for(float press:new float[]{0,1}) for(float light:new float[]{0,10/255f}) {
            int surface=ThemeColors.blend(bg,ThemeColors.blend(fill,Color.BLACK,.06f*press),alpha);
            min=Math.min(min,ThemeColors.contrast(foreground,ThemeColors.blend(surface,Color.WHITE,light)));
        }
        return min;
    }
}
