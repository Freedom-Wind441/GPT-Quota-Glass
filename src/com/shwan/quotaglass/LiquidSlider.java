package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.widget.SeekBar;

/** Native SeekBar input/value semantics, with a shared page + live rail material. */
final class LiquidSlider extends SeekBar implements InteractionMotion.Owner {

    ThemeColors colors;

    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final float[] railHsv = new float[3];

    private LinearGradient brightnessGradient;

    private float gradientLeft, gradientRight, gradientY;

    private int gradientColor;

    private int brightnessEnd;

    final GlassMaterial material;

    final RectF thumbBounds = new RectF();

    boolean tracking, brightnessRail;

    int initialProgress;

    final UiHaptics.Slider haptics = new UiHaptics.Slider();

    public void finishMotion() {
        material.clearPress();
    }

    LiquidSlider(Context c) {
        super(c);
        colors = new ThemeColors(c);
        material = new GlassMaterial(this, GlassMaterial.Role.THUMB);
        setMinimumHeight(dp(64));
        setPadding(dp(40), dp(12), dp(40), dp(12));
        setBackground(null);
        setThumb(
                new ColorDrawable(Color.TRANSPARENT) {

                    @Override
                    public int getIntrinsicWidth() {
                        return dp(52);
                    }

                    @Override
                    public int getIntrinsicHeight() {
                        return dp(32);
                    }
                });
        setThumbOffset(dp(26));
        setSplitTrack(false);
    }

    @Override
    public void setOnSeekBarChangeListener(OnSeekBarChangeListener listener) {
        haptics.start(getProgress());
        super.setOnSeekBarChangeListener(
                new OnSeekBarChangeListener() {

                    public void onStartTrackingTouch(SeekBar bar) {
                        haptics.start(getProgress());
                        if (listener != null) listener.onStartTrackingTouch(bar);
                    }

                    public void onStopTrackingTouch(SeekBar bar) {
                        if (listener != null) listener.onStopTrackingTouch(bar);
                    }

                    public void onProgressChanged(SeekBar bar, int value, boolean user) {
                        if (user) haptics.change(LiquidSlider.this, value, getMin(), getMax());
                        else haptics.start(value);
                        if (listener != null) listener.onProgressChanged(bar, value, user);
                    }
                });
    }

    int dp(int n) {
        return UiStyle.dp(getContext(), n);
    }

    void palette(ThemeColors value) {
        colors = value;
        material.palette(value);
    }

    void brightnessColor(int color) {
        brightnessEnd = color | 0xff000000;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) {
            if (material != null) material.clearPress();
            return super.onTouchEvent(e);
        }
        GlassTouch.track(this, e);
        material.touch(e.getX(), e.getY());
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            tracking = true;
            initialProgress = getProgress();
            material.press(true);
        }
        if (action == MotionEvent.ACTION_DOWN && getParent() != null)
            getParent().requestDisallowInterceptTouchEvent(true);
        if (action == MotionEvent.ACTION_CANCEL && tracking) setProgress(initialProgress);
        boolean handled = super.onTouchEvent(e);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (action == MotionEvent.ACTION_CANCEL && tracking) setProgress(initialProgress);
            tracking = false;
            material.press(false);
        }
        return handled;
    }

    private void rail(Canvas c, float left, float right, float cy, float progress) {
        paint.setShader(null);
        paint.setColor(ThemeColors.blend(colors.card, colors.muted, .32f));
        if (brightnessRail) {
            paint.setShader(brightnessGradient(left, right, cy));
        }
        c.drawRoundRect(left, cy - dp(4), right, cy + dp(4), dp(4), dp(4), paint);
        if (!brightnessRail) {
            paint.setColor(colors.fill);
            float x = left + (right - left) * progress;
            if (getLayoutDirection() == LAYOUT_DIRECTION_RTL)
                c.drawRoundRect(x, cy - dp(4), right, cy + dp(4), dp(4), dp(4), paint);
            else c.drawRoundRect(left, cy - dp(4), x, cy + dp(4), dp(4), dp(4), paint);
        }
        paint.setShader(null);
    }

    private LinearGradient brightnessGradient(float left, float right, float cy) {
        int end = brightnessEnd;
        if (end == 0) {
            Color.colorToHSV(colors.fill, railHsv);
            railHsv[2] = 1;
            end = Color.HSVToColor(railHsv);
        }
        if (brightnessGradient == null
                || gradientLeft != left
                || gradientRight != right
                || gradientY != cy
                || gradientColor != end) {
            brightnessGradient =
                    new LinearGradient(
                            left, cy, right, cy, Color.BLACK, end, Shader.TileMode.CLAMP);
            gradientLeft = left;
            gradientRight = right;
            gradientY = cy;
            gradientColor = end;
        }
        return brightnessGradient;
    }

    @Override
    protected synchronized void onDraw(Canvas canvas) {
        float left = getPaddingLeft(),
                right = getWidth() - getPaddingRight(),
                cy = getHeight() * .5f;
        float fraction = (getProgress() - getMin()) / (float) Math.max(1, getMax() - getMin());
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) fraction = 1 - fraction;
        final float progress = fraction;
        rail(canvas, left, right, cy, progress);
        if (GlassMaterial.capturing) return;
        float x = left + (right - left) * progress;
        thumbBounds.set(x - dp(26), cy - dp(16), x + dp(26), cy + dp(16));
        material.draw(
                canvas, thumbBounds, dp(16), null, false, c -> rail(c, left, right, cy, progress));
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelTouch();
        material.release();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        material.observe();
    }

    private void cancelTouch() {
        if (tracking) {
            long now = SystemClock.uptimeMillis();
            MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0, 0, 0);
            try {
                onTouchEvent(cancel);
            } finally {
                cancel.recycle();
            }
        }
        if (material != null) material.clearPress();
    }

    @Override
    public void setEnabled(boolean enabled) {
        if (!enabled) cancelTouch();
        super.setEnabled(enabled);
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) cancelTouch();
    }
}
