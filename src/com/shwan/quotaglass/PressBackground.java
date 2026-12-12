package com.shwan.quotaglass;

import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.view.View;

import java.lang.ref.WeakReference;

/** Background-only transform for native/ripple controls; DrawableWrapper keeps native state. */
final class PressBackground extends DrawableWrapper {

    private final WeakReference<View> owner;

    private PressBackground(View view, Drawable drawable) {
        super(drawable);
        owner = new WeakReference<>(view);
    }

    static void attach(View view) {
        Drawable original = view.getBackground();
        // Glass draws its enlarged geometry directly, preserving live-source coordinates.
        if (original == null
                || original instanceof GlassMaterial.Surface
                || original instanceof PressBackground) return;
        int left = view.getPaddingLeft(), top = view.getPaddingTop();
        int right = view.getPaddingRight(), bottom = view.getPaddingBottom();
        PressBackground wrapper = new PressBackground(view, original);
        view.setBackground(wrapper);
        // View clears the old background callback while assigning its replacement.
        original.setCallback(wrapper);
        view.setPadding(left, top, right, bottom);
    }

    @Override
    public void draw(Canvas canvas) {
        float scale = PressMotion.scale(owner.get());
        if (scale == 1) {
            super.draw(canvas);
            return;
        }
        int save = canvas.save();
        canvas.scale(scale, scale, getBounds().exactCenterX(), getBounds().exactCenterY());
        super.draw(canvas);
        canvas.restoreToCount(save);
    }
}
