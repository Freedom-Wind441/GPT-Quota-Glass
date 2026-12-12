package com.shwan.quotaglass;

import android.content.*;
import android.widget.*;

class UiStyle {
    static void font(TextView v) {}
    static Object typeface(Context c, boolean bold) { return null; }
    static int fontMode(Context c) { return c.font; }
    static int mode(Context c) { return c.material; }
    static int transparency(Context c) { return c.transparency; }

    static int dp(Context c, int n) {
        return n;
    }
}
