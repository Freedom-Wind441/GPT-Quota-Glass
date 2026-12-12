package android.view;

import android.content.*;
import java.util.*;

public class View {
    public static final int VISIBLE = 0, INVISIBLE = 4, GONE = 8;
    public int[] padding;
    public Object tag, params;
    public CharSequence description;
    public int visibility = 0;
    public String content = "";
    Context c;
    public static List<Runnable> queue = new ArrayList<>();

    public View(Context c) {
        this.c = c;
    }

    public Context getContext() {
        return c;
    }

    public android.content.res.Resources getResources() {
        return c.getResources();
    }

    public void setVisibility(int v) {
        visibility = v;
    }

    public void setClickable(boolean v) {}

    public void setLongClickable(boolean v) {}

    public void setFocusable(boolean v) {}

    public void setTag(Object value) { tag = value; }
    public void setTag(int key, Object value) { tag = value; }
    public void setPadding(int l, int t, int r, int b) { padding = new int[]{l,t,r,b}; }
    public void setContentDescription(CharSequence value) { description = value; }

    public void removeCallbacks(Runnable r) {
        queue.removeIf(v -> v == r);
    }

    public void post(Runnable r) {
        queue.add(r);
    }

    public static void drain() {
        while (!queue.isEmpty()) {
            Runnable r = queue.remove(0);
            r.run();
        }
    }

    protected void onAttachedToWindow() {}

    protected void onDetachedFromWindow() {}
}
