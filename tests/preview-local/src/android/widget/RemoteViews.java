package android.widget;

import android.content.*;
import android.view.*;

public class RemoteViews {
    public static int applies, reapplies;
    int id;
    Context c;

    public RemoteViews(Context c) {
        this.c = c;
        id = c.mode == 2 ? 20 : 10;
    }

    public int getLayoutId() {
        return id;
    }

    public String getPackage() {
        return "android";
    }

    public View apply(Context c, ViewGroup g) {
        applies++;
        if (c.fail)
            throw new RuntimeException();
        View v = new View(c);
        v.content = c.mode + ":" + c.style;
        return v;
    }

    public void reapply(Context c, View v) {
        reapplies++;
        if (c.reapplyFail)
            throw new RuntimeException();
        v.content = c.mode + ":" + c.style;
    }
}
