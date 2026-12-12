package com.shwan.quotaglass;

import android.graphics.Color;

/** The selected graphic color is a shared input, independently of text contrast. */
public final class BrightnessFidelityRegression {
    public static void main(String[] args) {
        int checks=0;
        for (boolean dark : new boolean[]{false,true})
            for (float alpha : new float[]{.72f,.82f,.88f,.96f})
                for (int hue=0; hue<360; hue+=30)
                    for (float saturation : new float[]{0,.5f,1})
                        for (float value : new float[]{0,.2f,.4f,.6f,.8f,1}) {
                            int selected=Color.HSVToColor(new float[]{hue,saturation,value});
                            ThemeColors colors=new ThemeColors(selected,dark);
                            ButtonPalette home=ButtonPalette.whiteOnTheme(colors,alpha);
                            if(home.foreground!=Color.WHITE)throw new AssertionError("home text must stay white");
                            if(home.fill!=selected)throw new AssertionError("home color differs from selected color: "+Integer.toHexString(selected)+" -> "+Integer.toHexString(home.fill));
                            if(new ButtonPalette(colors,alpha).fill!=selected)throw new AssertionError("other primary button changed selected color");
                            if(colors.dataFill()!=selected)throw new AssertionError("chart changed selected color");
                            if(WidgetArt.progressColor(selected)!=selected)throw new AssertionError("widget changed selected color");
                            checks++;
                        }
        System.out.println("PASS exact selected color for home, primary buttons, charts and widgets: "+checks);
    }
}
