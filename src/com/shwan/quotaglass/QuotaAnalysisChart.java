package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;

import com.shwan.quotaglass.core.QuotaAnalysis;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.function.IntConsumer;

/** Single-denominator daily chart. The entire plot supports touch and accessible scrubbing. */
final class QuotaAnalysisChart extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF bar = new RectF();

    private final IntConsumer selection;

    private final UiHaptics.Slider haptic = new UiHaptics.Slider();

    private final int slop;

    private ThemeColors colors;

    private QuotaAnalysis.Result result;

    private int selected, gesture;
    private float left, right, top, bottom, downX, downY;

    QuotaAnalysisChart(Context c, IntConsumer selection) {
        super(c);
        this.selection = selection;
        colors = new ThemeColors(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setFocusable(true);
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    private float dp(float n) {
        return n * getResources().getDisplayMetrics().density;
    }

    private float sp(float n) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, n, getResources().getDisplayMetrics());
    }

    void palette(ThemeColors value) {
        colors = value;
        invalidate();
    }

    void data(QuotaAnalysis.Result value, int index) {
        gesture = 3;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
        result = value;
        select(index);
    }

    void select(int index) {
        selected = result == null ? 0 : Math.max(0, Math.min(result.days.size() - 1, index));
        invalidate();
    }

    boolean ownsGesture(float x, float y) {
        return result != null && right > left && x >= left && x <= right && y >= top && y <= bottom;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (result == null) return;
        paint.setTypeface(UiStyle.typeface(getContext(), false));
        paint.setTextSize(sp(11));
        double max = 0;
        for (QuotaAnalysis.Day day : result.days)
            if (!Double.isNaN(day.consumed)) max = Math.max(max, day.consumed);
        max = QuotaHistoryChart.axis(max);
        float axisWidth = 0;
        for (int i = 0; i <= 2; i++)
            axisWidth =
                    Math.max(axisWidth, paint.measureText(ActivityUsageFormat.axis(max * i / 2)));
        left = Math.max(dp(36), axisWidth + dp(10));
        right = getWidth() - dp(8);
        top = dp(12);
        bottom = getHeight() - sp(24) - dp(8);
        if (right <= left || bottom <= top) return;
        for (int i = 0; i <= 2; i++) {
            float y = bottom - (bottom - top) * i / 2;
            paint.setStrokeWidth(dp(.7f));
            paint.setColor(ThemeColors.blend(colors.card, colors.muted, .15f));
            canvas.drawLine(left, y, right, y, paint);
            paint.setColor(colors.muted);
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(ActivityUsageFormat.axis(max * i / 2), left - dp(7), y + sp(4), paint);
        }
        float cell = (right - left) / result.days.size();
        int stride = Math.max(1, (int) Math.ceil((paint.measureText("00/00") + dp(12)) / cell));
        DateTimeFormatter date = DateTimeFormatter.ofPattern("MM/dd");
        String finalLabel =
                Instant.ofEpochMilli(result.days.get(result.days.size() - 1).start)
                        .atZone(result.zone)
                        .format(date);
        float finalLabelLeft = right - paint.measureText(finalLabel);
        float lastLabelRight = Float.NEGATIVE_INFINITY;
        paint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < result.days.size(); i++) {
            QuotaAnalysis.Day day = result.days.get(i);
            float x = left + (i + .5f) * cell;
            if (selected == i) {
                paint.setColor(ThemeColors.blend(colors.card, colors.dataFill(), .22f));
                canvas.drawLine(x, top, x, bottom, paint);
            }
            if (!Double.isNaN(day.consumed)) {
                paint.setColor(
                        selected == i
                                ? colors.dataFill()
                                : ThemeColors.blend(colors.card, colors.dataFill(), .48f));
                float height = (float) (day.consumed / max) * (bottom - top);
                float half = Math.min(dp(12), cell * .32f);
                if (height > 0) {
                    bar.set(x - half, bottom - height, x + half, bottom);
                    canvas.drawRoundRect(bar, dp(2), dp(2), paint);
                } else canvas.drawCircle(x, bottom, dp(1.5f), paint);
            } else {
                paint.setColor(colors.muted);
                paint.setStrokeWidth(dp(1.4f));
                canvas.drawLine(x - dp(1.5f), bottom - dp(3), x + dp(1.5f), bottom - dp(3), paint);
            }
            if (i % stride == 0 || i == result.days.size() - 1) {
                String label = Instant.ofEpochMilli(day.start).atZone(result.zone).format(date);
                float half = paint.measureText(label) / 2;
                float labelX = Math.max(left + half, Math.min(right - half, x));
                if (labelX - half >= lastLabelRight + dp(8)
                        && (i == result.days.size() - 1
                                || labelX + half + dp(8) <= finalLabelLeft)) {
                    paint.setColor(colors.muted);
                    canvas.drawText(label, labelX, bottom + sp(20), paint);
                    lastLabelRight = labelX + half;
                }
            }
        }
    }

    private void selectAt(float x) {
        if (result == null || right <= left) return;
        int index =
                Math.max(
                        0,
                        Math.min(
                                result.days.size() - 1,
                                (int) ((x - left) * result.days.size() / (right - left))));
        if (index != selected) {
            selection.accept(index);
            haptic.change(this, index, 0, result.days.size() - 1);
        }
    }

    private void reserveTouch(boolean value) {
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(value);
    }

    @Override
    protected void onDetachedFromWindow() {
        gesture = 3;
        reserveTouch(false);
        super.onDetachedFromWindow();
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) {
            gesture = 3;
            reserveTouch(false);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) {
            gesture = 3;
            reserveTouch(false);
            return false;
        }
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (!ownsGesture(e.getX(), e.getY())) return false;
            downX = e.getX();
            downY = e.getY();
            gesture = 0;
            haptic.start(selected);
            reserveTouch(true);
            return true;
        }
        if (result == null
                || action == MotionEvent.ACTION_CANCEL
                || action == MotionEvent.ACTION_POINTER_DOWN) {
            gesture = 3;
            reserveTouch(false);
            return true;
        }
        float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
        if (action == MotionEvent.ACTION_MOVE) {
            if (gesture == 0 && Math.max(dx, dy) > slop) gesture = dx > dy * 1.25f ? 1 : 2;
            if (gesture == 2) reserveTouch(false);
            if (gesture == 1) selectAt(e.getX());
        }
        if (action == MotionEvent.ACTION_UP) {
            reserveTouch(false);
            if (gesture == 0 && Math.max(dx, dy) <= slop || gesture == 1) {
                selectAt(e.getX());
                if (gesture == 0) performClick();
            }
            gesture = 3;
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (result != null && isEnabled()) {
            int next;
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) next = selected - 1;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) next = selected + 1;
            else if (keyCode == KeyEvent.KEYCODE_MOVE_HOME) next = 0;
            else if (keyCode == KeyEvent.KEYCODE_MOVE_END) next = result.days.size() - 1;
            else return super.onKeyDown(keyCode, event);
            next = Math.max(0, Math.min(result.days.size() - 1, next));
            if (next != selected) {
                selection.accept(next);
                announceForAccessibility(getStateDescription());
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (result == null || !isEnabled()) return;
        info.setClassName("android.widget.SeekBar");
        info.setRangeInfo(
                AccessibilityNodeInfo.RangeInfo.obtain(
                        AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,
                        0,
                        result.days.size() - 1,
                        selected));
        if (selected < result.days.size() - 1)
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        if (selected > 0)
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean performAccessibilityAction(int action, Bundle args) {
        if (result != null
                && isEnabled()
                && (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
            int next =
                    Math.max(
                            0,
                            Math.min(
                                    result.days.size() - 1,
                                    selected
                                            + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                                                    ? 1
                                                    : -1)));
            if (next == selected) return false;
            selection.accept(next);
            announceForAccessibility(getStateDescription());
            return true;
        }
        return super.performAccessibilityAction(action, args);
    }
}
