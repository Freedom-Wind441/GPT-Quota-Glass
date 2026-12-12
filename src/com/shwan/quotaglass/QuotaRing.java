package com.shwan.quotaglass;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

import com.shwan.quotaglass.core.QuotaSnapshot;

/** A ring describes remaining quota. Unknown is an empty neutral track, never 0%. */
final class QuotaRing extends View implements InteractionMotion.Owner {

    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF bounds = new RectF();

    final int scope;

    ThemeColors colors;

    QuotaSnapshot.Period data;

    private float shown;

    private ValueAnimator motion;

    private TextView label;

    static final class State {

        final boolean known;

        final float value;

        State(boolean known, float value) {
            this.known = known;
            this.value = value;
        }
    }

    QuotaRing(Context c, int s, ThemeColors t) {
        this(c, s, t, Store.period(c, s));
    }

    QuotaRing(Context c, int s, ThemeColors t, QuotaSnapshot.Period period) {
        super(c);
        scope = s;
        colors = t;
        data = period;
        shown = (float) QuotaText.percent(data);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    State visual() {
        return new State(QuotaText.known(data), shown);
    }

    void bindLabel(TextView value) {
        label = value;
        frame(shown);
    }

    private void frame(float value) {
        shown = value;
        if (label != null)
            label.setText(RingPolicy.label(QuotaText.known(data), QuotaText.percent(data)));
        invalidate();
    }

    void update(QuotaSnapshot.Period value) {
        State previous = visual();
        data = value;
        transitionFrom(previous);
    }

    void transitionFrom(State previous) {
        if (motion != null) {
            motion.cancel();
            motion = null;
        }
        float target = (float) QuotaText.percent(data);
        if (previous == null
                || !previous.known
                || !QuotaText.known(data)
                || !InteractionMotion.enabled()
                || Math.abs(previous.value - target) < .001f) {
            frame(target);
            return;
        }
        frame(previous.value);
        motion = ValueAnimator.ofFloat(previous.value, target);
        motion.setDuration(InteractionMotion.duration(560));
        motion.setInterpolator(new PathInterpolator(.2f, .8f, .2f, 1));
        motion.addUpdateListener(
                a -> {
                    if (isAttachedToWindow() && (!isShown() || getWindowVisibility() != VISIBLE))
                        finishHiddenMotion();
                    else frame((Float) a.getAnimatedValue());
                });
        motion.start();
    }

    public void finishMotion() {
        finishHiddenMotion();
    }

    private void finishHiddenMotion() {
        if (motion != null) {
            motion.cancel();
            motion = null;
            frame((float) QuotaText.percent(data));
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) finishHiddenMotion();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (isAttachedToWindow() && !isShown()) finishHiddenMotion();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (motion != null) {
            motion.cancel();
            motion = null;
        }
        super.onDetachedFromWindow();
    }

    void palette(ThemeColors value) {
        colors = value;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float size = Math.min(getWidth(), getHeight());
        float stroke = Math.max(UiStyle.dp(getContext(), 6), size * .055f);
        float inset = stroke / 2 + UiStyle.dp(getContext(), 3);
        float x = (getWidth() - size) / 2 + inset, y = (getHeight() - size) / 2 + inset;
        bounds.set(x, y, x + size - 2 * inset, y + size - 2 * inset);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(colors.quotaTrack());
        canvas.drawOval(bounds, paint);
        if (QuotaText.known(data)) {
            float value = shown;
            paint.setColor(colors.fill);
            if (value >= 100) canvas.drawOval(bounds, paint);
            else if (value > 0) canvas.drawArc(bounds, -90, RingPolicy.sweep(value), false, paint);
        }
    }
}
