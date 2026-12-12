package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

public final class ColorWheel extends View {

    float hue, saturation, value;

    Runnable changed;

    final Paint paint = new Paint(3);

    float cx, cy, r;

    private final float[] hsv = new float[3];

    private final int[] wheelColors = new int[13], radialColors = new int[2];

    private Shader wheelShader;

    private float shaderX, shaderY, shaderRadius, shaderValue;

    public ColorWheel(Context c, int color) {
        super(c);
        float[] h = new float[3];
        Color.colorToHSV(color, h);
        hue = h[0];
        saturation = h[1];
        value = h[2];
        setContentDescription(UiStrings.t(c, "主题色轮；左右滑动调整色相，上下滑动调整饱和度"));
        setFocusable(true);
    }

    int color() {
        hsv[0] = hue;
        hsv[1] = saturation;
        hsv[2] = value;
        return Color.HSVToColor(hsv);
    }

    private Shader wheelShader() {
        if (wheelShader == null
                || shaderX != cx
                || shaderY != cy
                || shaderRadius != r
                || shaderValue != value) {
            hsv[1] = 1;
            hsv[2] = value;
            for (int i = 0; i < 13; i++) {
                hsv[0] = i * 30f;
                wheelColors[i] = Color.HSVToColor(hsv);
            }
            hsv[0] = hsv[1] = 0;
            radialColors[0] = Color.HSVToColor(hsv);
            radialColors[1] = Color.TRANSPARENT;
            Shader sweep = new SweepGradient(cx, cy, wheelColors, null);
            Shader radial =
                    new RadialGradient(cx, cy, r, radialColors, null, Shader.TileMode.CLAMP);
            wheelShader = new ComposeShader(sweep, radial, PorterDuff.Mode.SRC_OVER);
            shaderX = cx;
            shaderY = cy;
            shaderRadius = r;
            shaderValue = value;
        }
        return wheelShader;
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        cx = getWidth() / 2f;
        cy = getHeight() / 2f;
        r = Math.max(1, Math.min(cx, cy) - 18 * getResources().getDisplayMetrics().density);
        paint.setShader(wheelShader());
        c.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
        float x = cx + (float) Math.cos(Math.toRadians(hue)) * saturation * r,
                y = cy + (float) Math.sin(Math.toRadians(hue)) * saturation * r;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5);
        paint.setColor(Color.BLACK);
        c.drawCircle(x, y, 11, paint);
        paint.setStrokeWidth(3);
        paint.setColor(Color.WHITE);
        c.drawCircle(x, y, 11, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN
                || e.getAction() == MotionEvent.ACTION_MOVE
                || e.getAction() == MotionEvent.ACTION_UP) {
            getParent().requestDisallowInterceptTouchEvent(true);
            float x = e.getX() - cx, y = e.getY() - cy;
            hue = (float) ((Math.toDegrees(Math.atan2(y, x)) + 360) % 360);
            saturation = Math.min(1, (float) Math.hypot(x, y) / r);
            invalidate();
            if (changed != null) changed.run();
            if (e.getAction() == MotionEvent.ACTION_UP) performClick();
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    public boolean onKeyDown(int key, KeyEvent e) {
        if (key == KeyEvent.KEYCODE_DPAD_LEFT) hue = (hue + 355) % 360;
        else if (key == KeyEvent.KEYCODE_DPAD_RIGHT) hue = (hue + 5) % 360;
        else if (key == KeyEvent.KEYCODE_DPAD_UP) saturation = Math.min(1, saturation + .05f);
        else if (key == KeyEvent.KEYCODE_DPAD_DOWN) saturation = Math.max(0, saturation - .05f);
        else return super.onKeyDown(key, e);
        invalidate();
        if (changed != null) changed.run();
        return true;
    }
}
