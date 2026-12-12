package android.view;

import android.content.*;
import java.util.*;

public class ViewGroup extends View {
    public List<View> children = new ArrayList<>();
    public int clears;

    public ViewGroup(Context c) {
        super(c);
    }

    public void addView(View v) {
        children.add(v);
    }

    public void addView(View v, Object p) {
        v.params = p;
        children.add(v);
    }

    public void removeView(View v) {
        children.remove(v);
    }

    public void removeAllViews() {
        clears++;
        children.clear();
    }

    public int getChildCount() {
        return children.size();
    }

    public View getChildAt(int i) {
        return children.get(i);
    }
}
