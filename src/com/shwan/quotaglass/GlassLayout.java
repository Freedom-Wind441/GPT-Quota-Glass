package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Canvas;
import android.widget.LinearLayout;

class GlassLayout extends LinearLayout {

    GlassLayout(Context c) {
        super(c);
        setClipChildren(false);
        setClipToPadding(false);
    }

    @Override
    public void draw(Canvas c) {
        if (!GlassMaterial.capturing) super.draw(c);
    }
}
