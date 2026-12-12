package android.widget;

import android.content.*;
import android.view.*;

public class TextView extends View {
    public TextView(Context c) {
        super(c);
    }

    public void setText(String s) {
        content = s;
    }

    public void setTextSize(int n) {}

    public void setTextColor(int n) {}

    public void setFontFeatureSettings(String s) {}
    public void setTypeface(Object value) {}
    public void setAccessibilityHeading(boolean value) {}

    public void setPadding(int a, int b, int c, int d) {}
}
