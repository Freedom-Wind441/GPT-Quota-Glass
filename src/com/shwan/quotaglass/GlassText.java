package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Canvas;
import android.widget.TextView;

/** Clear foreground, excluded from the source capture. */
final class GlassText extends TextView {

    GlassText(Context c) {
        super(c);
    }

    @Override
    public void draw(Canvas c) {
        if (!GlassMaterial.capturing) super.draw(c);
    }
}
