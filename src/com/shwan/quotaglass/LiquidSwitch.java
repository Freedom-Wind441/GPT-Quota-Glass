package com.shwan.quotaglass;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Switch;

/**
 * Platform Switch owns check state, drag/cancel, animation and accessibility. Only its thumb
 * changes.
 */
final class LiquidSwitch extends Switch implements InteractionMotion.Owner {

    private final GlassMaterial material;

    private final RippleDrawable feedback;

    private boolean userChanging, feedbackPressed;

    private final RectF bounds = new RectF();

    public void finishMotion() {
        feedbackPressed = false;
        if (material != null) material.clearPress();
        jumpDrawablesToCurrentState();
    }

    LiquidSwitch(Context c) {
        super(c);
        material = new GlassMaterial(this, GlassMaterial.Role.THUMB);
        UiStyle.touch(this);
        setSwitchMinWidth(UiStyle.dp(c, 60));
        setSwitchPadding(UiStyle.dp(c, 12));
        super.setThumbTintList(null);
        setTrackTintList(UiStyle.switchTrack(new ThemeColors(c)));
        setThumbDrawable(
                new Drawable() {

                    @Override
                    public int getIntrinsicWidth() {
                        return UiStyle.dp(c, 36);
                    }

                    @Override
                    public int getIntrinsicHeight() {
                        return UiStyle.dp(c, 28);
                    }

                    @Override
                    public boolean getPadding(Rect padding) {
                        padding.set(UiStyle.dp(c, 2), 0, UiStyle.dp(c, 2), 0);
                        return true;
                    }

                    @Override
                    public void draw(Canvas canvas) {
                        if (GlassMaterial.capturing) return;
                        bounds.set(getBounds());
                        bounds.inset(UiStyle.dp(c, 2), UiStyle.dp(c, 2));
                        material.draw(
                                canvas,
                                bounds,
                                bounds.height() / 2,
                                null,
                                false,
                                rail -> {
                                    Drawable track = getTrackDrawable();
                                    if (track != null) track.draw(rail);
                                });
                    }

                    @Override
                    public void setAlpha(int alpha) {}

                    @Override
                    public void setColorFilter(ColorFilter filter) {}

                    @Override
                    public int getOpacity() {
                        return PixelFormat.TRANSLUCENT;
                    }
                });
        // Native Switch positions this hotspot with its moving thumb. Mask that same
        // capsule so the platform's pressed/focus feedback cannot become an outer disk.
        Drawable mask =
                new Drawable() {

                    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

                    private final RectF shape = new RectF();

                    {
                        paint.setColor(Color.WHITE);
                    }

                    @Override
                    public void draw(Canvas canvas) {
                        Drawable thumb = getThumbDrawable();
                        if (thumb == null) return;
                        shape.set(thumb.getBounds());
                        shape.inset(UiStyle.dp(c, 2), UiStyle.dp(c, 2));
                        canvas.drawRoundRect(shape, shape.height() / 2, shape.height() / 2, paint);
                    }

                    @Override
                    public void setAlpha(int alpha) {}

                    @Override
                    public void setColorFilter(ColorFilter filter) {}

                    @Override
                    public int getOpacity() {
                        return PixelFormat.TRANSLUCENT;
                    }
                };
        feedback =
                new RippleDrawable(ColorStateList.valueOf(new ThemeColors(c).tint), null, mask) {

                    private final Rect position = new Rect();

                    @Override
                    public void setHotspotBounds(int left, int top, int right, int bottom) {
                        boolean moved =
                                position.left != left
                                        || position.top != top
                                        || position.right != right
                                        || position.bottom != bottom;
                        position.set(left, top, right, bottom);
                        super.setHotspotBounds(left, top, right, bottom);
                        // RippleDrawable caches its mask; thumb movement must refresh it
                        // before native Switch draws the background at the new position.
                        if (moved) invalidateSelf();
                    }
                };
        setBackground(feedback);
    }

    @Override
    public void setThumbTintList(ColorStateList ignored) {
        super.setThumbTintList(null);
    }

    void palette(ThemeColors colors) {
        material.palette(colors);
        feedback.setColor(ColorStateList.valueOf(colors.tint));
        setTrackTintList(UiStyle.switchTrack(colors));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) {
            finishMotion();
            return super.onTouchEvent(e);
        }
        GlassTouch.track(this, e);
        material.touch(e.getX(), e.getY());
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            feedbackPressed = true;
            material.press(true);
        }
        if (a == MotionEvent.ACTION_DOWN && getParent() != null)
            getParent().requestDisallowInterceptTouchEvent(true);
        if (feedbackPressed
                && (a == MotionEvent.ACTION_UP
                        || a == MotionEvent.ACTION_CANCEL
                        || a == MotionEvent.ACTION_POINTER_DOWN
                        || a == MotionEvent.ACTION_MOVE
                                && (e.getX() < 0
                                        || e.getY() < 0
                                        || e.getX() > getWidth()
                                        || e.getY() > getHeight()))) {
            feedbackPressed = false;
            material.press(false);
        }
        boolean previous = userChanging;
        userChanging = a != MotionEvent.ACTION_CANCEL;
        try {
            return super.onTouchEvent(e);
        } finally {
            userChanging = previous;
        }
    }

    @Override
    public boolean performClick() {
        boolean previous = userChanging;
        userChanging = true;
        try {
            return super.performClick();
        } finally {
            userChanging = previous;
        }
    }

    @Override
    public void setChecked(boolean checked) {
        boolean changed = isChecked() != checked;
        super.setChecked(checked);
        if (!InteractionMotion.enabled() || InteractionMotion.reduced())
            jumpDrawablesToCurrentState();
        if (changed && userChanging) UiHaptics.toggle(this, checked);
    }

    @Override
    protected void onDetachedFromWindow() {
        finishMotion();
        material.release();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        material.observe();
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (!enabled) finishMotion();
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) finishMotion();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE) finishMotion();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) finishMotion();
    }
}
