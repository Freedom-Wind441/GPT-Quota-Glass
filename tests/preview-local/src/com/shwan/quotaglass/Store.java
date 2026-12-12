package com.shwan.quotaglass;

import android.content.*;

class Store {
    static SharedPreferences p(Context c) {
        return c.prefs;
    }

    static void frame(Context c, Runnable r) {
        c.frames++;c.framed=true;try { r.run(); } finally { c.framed=false; }
    }
}
