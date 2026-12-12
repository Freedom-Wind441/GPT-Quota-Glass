package com.shwan.quotaglass;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.MotionEvent;
import android.widget.LinearLayout;

/** Reversible, measured expansion. Only this section clips its content during the transition. */
final class SettingsReveal extends LinearLayout implements InteractionMotion.Owner {

    private boolean expanded;

    private float fraction;

    private ValueAnimator animation;

    SettingsReveal(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setVisibility(GONE);
        setAlpha(0);
        setClipChildren(true);
        setClipToPadding(true);
    }

    void expanded(boolean value, boolean animate) {
        if (expanded == value && (animation != null || fraction == (value ? 1 : 0))) return;
        expanded = value;
        setImportantForAccessibility(
                value
                        ? IMPORTANT_FOR_ACCESSIBILITY_AUTO
                        : IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if (animation != null) {
            animation.cancel();
            animation = null;
        }
        setVisibility(VISIBLE);
        if (!animate || !InteractionMotion.enabled() || !isAttachedToWindow()) {
            finishMotion();
            return;
        }
        final float from = fraction, target = value ? 1 : 0;
        if (from == target) {
            finishMotion();
            return;
        }
        animation = ValueAnimator.ofFloat(from, target);
        animation.setDuration(InteractionMotion.duration(InteractionMotion.PAGE));
        animation.setInterpolator(InteractionMotion.curve());
        animation.addUpdateListener(
                a -> {
                    if (animation != a) return;
                    fraction = (Float) a.getAnimatedValue();
                    if (a.getAnimatedFraction() >= 1) fraction = target;
                    setAlpha(fraction * fraction);
                    requestLayout();
                    if (fraction == target) {
                        animation = null;
                        if (!expanded) setVisibility(GONE);
                    }
                });
        animation.start();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        return !expanded || super.dispatchTouchEvent(event);
    }

    @Override
    protected void onMeasure(int width, int height) {
        // Measure natural content once per pass; parent constraints must not feed
        // the previous partial height back into the next animation frame.
        super.onMeasure(width, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        setMeasuredDimension(getMeasuredWidth(), Math.round(getMeasuredHeight() * fraction));
    }

    public void finishMotion() {
        if (animation != null) {
            animation.cancel();
            animation = null;
        }
        fraction = expanded ? 1 : 0;
        setAlpha(fraction);
        setVisibility(expanded ? VISIBLE : GONE);
        requestLayout();
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) finishMotion();
    }

    @Override
    protected void onDetachedFromWindow() {
        finishMotion();
        super.onDetachedFromWindow();
    }
}
