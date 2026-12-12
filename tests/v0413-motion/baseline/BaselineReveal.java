package com.shwan.quotaglass;

import android.animation.ValueAnimator;
import android.content.Context;
import android.widget.LinearLayout;

/** Reversible, measured expansion. Only this section clips its content during the transition. */
final class BaselineReveal extends LinearLayout implements InteractionMotion.Owner {
    private boolean expanded;
    private float fraction;
    private ValueAnimator animation;

    BaselineReveal(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setClipChildren(true);
        setClipToPadding(true);
    }

    void expanded(boolean value, boolean animate) {
        if (expanded == value && (animation != null || fraction == (value ? 1 : 0))) return;
        expanded = value;
        setImportantForAccessibility(value ? IMPORTANT_FOR_ACCESSIBILITY_AUTO : IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if (animation != null) { animation.cancel(); animation = null; }
        setVisibility(VISIBLE);
        if (!animate || !InteractionMotion.enabled() || !isAttachedToWindow()) {
            finishMotion();
            return;
        }
        final float from = fraction, target = value ? 1 : 0;
        animation = ValueAnimator.ofFloat(from, target);
        animation.setDuration(InteractionMotion.duration(InteractionMotion.PAGE));
        animation.setInterpolator(InteractionMotion.curve());
        animation.addUpdateListener(a -> {
            fraction = (Float) a.getAnimatedValue();
            requestLayout();
            if (fraction == 0 && !expanded) setVisibility(GONE);
        });
        animation.start();
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        return !expanded || super.dispatchTouchEvent(event);
    }

    @Override protected void onMeasure(int width, int height) {
        super.onMeasure(width, height);
        setMeasuredDimension(getMeasuredWidth(), Math.round(getMeasuredHeight() * fraction));
    }

    public void finishMotion() {
        if (animation != null) { animation.cancel(); animation = null; }
        fraction = expanded ? 1 : 0;
        setVisibility(expanded ? VISIBLE : GONE);
        requestLayout();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) finishMotion();
    }
    @Override protected void onDetachedFromWindow() {
        finishMotion();
        super.onDetachedFromWindow();
    }
}
