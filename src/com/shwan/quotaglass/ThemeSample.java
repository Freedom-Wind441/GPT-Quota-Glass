package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Quiet, non-interactive sample of the production material. No fake account data. */
final class ThemeSample extends View {

    ThemeColors colors;

    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    final GlassMaterial glass, thumb;
    final RectF bounds = new RectF(), thumbBounds = new RectF();

    ThemeSample(Context c, ThemeColors palette, int mode) {
        super(c);
        glass = new GlassMaterial(this, GlassMaterial.Role.CARD);
        thumb = new GlassMaterial(this, GlassMaterial.Role.THUMB);
        palette(palette, mode);
        setContentDescription(UiStrings.t(c, "效果样例"));
        setFocusable(false);
    }

    void palette(ThemeColors value, int mode) {
        colors = value;
        glass.palette(value);
        thumb.palette(value);
    }

    private void rail(Canvas c) {
        float d = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
        float x = 60 * d, r = Math.max(x + 1, w - 32 * d);
        paint.setShader(null);
        paint.setColor(ThemeColors.blend(colors.card, colors.muted, .32f));
        c.drawRoundRect(x, h / 2 - 4 * d, r, h / 2 + 4 * d, 4 * d, 4 * d, paint);
        paint.setColor(colors.fill);
        c.drawRoundRect(x, h / 2 - 4 * d, x + (r - x) * .64f, h / 2 + 4 * d, 4 * d, 4 * d, paint);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (GlassMaterial.capturing) return;
        float d = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
        bounds.set(3 * d, 3 * d, w - 3 * d, h - 3 * d);
        glass.draw(c, bounds, 22 * d, null, false, null);
        paint.setColor(colors.fill);
        c.drawCircle(34 * d, h / 2, 13 * d, paint);
        rail(c);
        float x = 60 * d + (Math.max(60 * d + 1, w - 32 * d) - 60 * d) * .64f;
        thumbBounds.set(x - 26 * d, h / 2 - 16 * d, x + 26 * d, h / 2 + 16 * d);
        thumb.draw(c, thumbBounds, 16 * d, null, false, source -> rail(source));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        glass.observe();
        thumb.observe();
    }

    @Override
    protected void onDetachedFromWindow() {
        glass.release();
        thumb.release();
        super.onDetachedFromWindow();
    }
}
