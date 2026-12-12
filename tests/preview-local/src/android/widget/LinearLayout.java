package android.widget;

import android.content.*;
import android.view.*;

public class LinearLayout extends ViewGroup {
    public static final int VERTICAL = 1;

    public LinearLayout(Context c) {
        super(c);
    }

    public void setOrientation(int n) {}

    public void setLayoutTransition(android.animation.LayoutTransition t) {}

    public static class LayoutParams {
        public int width,height,topMargin,bottomMargin;
        public LayoutParams(int w, int h) { width=w;height=h; }
    }
}
