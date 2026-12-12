package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;

import com.shwan.quotaglass.core.QuotaHistory;

import java.util.function.IntConsumer;

/** Native chart: independent quota windows share a baseline but are never stacked. */
final class QuotaHistoryChart extends View {

    private final boolean consumption;

    private final IntConsumer selection;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF rect = new RectF();

    private final Path path = new Path();

    private final float[] corners = new float[8];

    private ThemeColors colors;

    private QuotaHistory.Series series;

    private int selected;

    private float downX, downY, plotLeft, plotRight, plotTop, plotBottom;

    // Pending, horizontal scrub, vertical pass-through, or canceled; locked for this gesture.
    private int gesture;

    private final int slop;

    private final UiHaptics.Slider haptic = new UiHaptics.Slider();

    QuotaHistoryChart(Context c, boolean consumption, IntConsumer selection) {
        super(c);
        this.consumption = consumption;
        this.selection = selection;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        colors = new ThemeColors(c);
        setFocusable(true);
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    void palette(ThemeColors value) {
        colors = value;
        invalidate();
    }

    void data(QuotaHistory.Series value, int selected) {
        if (value == null) {
            gesture = 3;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            setContentDescription("—");
            setStateDescription("—");
        }
        series = value;
        select(selected);
    }

    void select(int index) {
        selected = index;
        invalidate();
    }

    int shade(int slot, QuotaHistory.Bucket b) {
        if (!consumption) return colors.dataFill();
        return slot == 0 ? darkBar() : lightBar();
    }

    private int darkBar() {
        return ThemeColors.blend(
                colors.dataFill(),
                Color.BLACK,
                ThemeColors.luminance(colors.card) < .1 ? .28f : .08f);
    }

    private int lightBar() {
        return ThemeColors.blend(
                colors.dataFill(),
                Color.WHITE,
                ThemeColors.luminance(colors.card) < .1 ? .38f : .68f);
    }

    private float dp(float n) {
        return n * getResources().getDisplayMetrics().density;
    }

    private float sp(float n) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, n, getResources().getDisplayMetrics());
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (series == null) return;
        float left = dp(40), right = getWidth() - dp(8), top = dp(12);
        float bottom = getHeight() - sp(24) - dp(10), width = right - left;
        if (width <= 0 || bottom <= top) return;
        int n = series.buckets.size();
        float cell = width / n;
        double maximum = 100;
        if (consumption) {
            maximum = 0;
            for (QuotaHistory.Bucket b : series.buckets)
                for (double v : b.consumed) if (!Double.isNaN(v)) maximum = Math.max(maximum, v);
            maximum = axis(maximum);
        }
        paint.setTypeface(UiStyle.typeface(getContext(), false));
        paint.setTextSize(sp(10));
        paint.setStrokeWidth(dp(.7f));
        left =
                Math.max(
                        left,
                        paint.measureText(
                                        ActivityUsageFormat.axis(maximum)
                                                + (consumption ? "" : "%"))
                                + dp(8));
        width = right - left;
        cell = Math.max(1, width / n);
        plotLeft = left;
        plotRight = right;
        plotTop = top;
        plotBottom = bottom;
        for (int k = 0; k <= 2; k++) {
            float y = bottom - (bottom - top) * k / 2;
            paint.setColor(ThemeColors.blend(colors.card, colors.muted, .15f));
            c.drawLine(left, y, right, y, paint);
            paint.setColor(colors.muted);
            paint.setTextAlign(Paint.Align.RIGHT);
            c.drawText(
                    ActivityUsageFormat.axis(maximum * k / 2) + (consumption ? "" : "%"),
                    left - dp(6),
                    y + sp(3),
                    paint);
        }
        paint.setTextAlign(Paint.Align.CENTER);
        float labelWidth = paint.measureText(series.sevenDays ? "00/00" : "00:00") + dp(5);
        int stride =
                series.sevenDays
                        ? Math.max(1, (int) Math.ceil(labelWidth / cell))
                        : Math.max(6, (int) Math.ceil(labelWidth / cell));
        for (int i = 0; i < n; i++) {
            QuotaHistory.Bucket b = series.buckets.get(i);
            float x = left + (i + .5f) * cell;
            if (i % stride == 0 || i == n - 1 && n - 1 - (n - 1) / stride * stride >= stride / 2) {
                paint.setColor(colors.muted);
                float half = paint.measureText(b.tick) / 2;
                c.drawText(
                        b.tick,
                        Math.max(left + half, Math.min(right - half, x)),
                        bottom + sp(19),
                        paint);
            }
            boolean active = selected == i;
            if (active) {
                paint.setColor(ThemeColors.blend(colors.card, colors.dataFill(), .18f));
                paint.setStrokeWidth(dp(.8f));
                c.drawLine(x, top, x, bottom, paint);
            }
            boolean weeklyOnly = !consumption && series.sevenDays;
            double a = weeklyOnly ? Double.NaN : consumption ? b.consumed[0] : b.remaining[0];
            double v = consumption ? b.consumed[1] : b.remaining[1];
            float barWidth = Math.min(dp(series.sevenDays ? 26 : 9), cell * .68f);
            if (consumption) {
                // Fixed position and shade belong to the window, independent of its value.
                float groupWidth = Math.min(dp(series.sevenDays ? 26 : 9), cell * .76f);
                float itemWidth = groupWidth * .42f;
                float offset = groupWidth * .27f;
                for (int slot = 0; slot < 2; slot++) {
                    double amount = b.consumed[slot];
                    float itemX = x + (slot == 0 ? -offset : offset);
                    int color = shade(slot, b);
                    if (!Double.isNaN(amount) && amount > 0) {
                        bar(c, itemX, itemWidth, amount, maximum, top, bottom, color, active);
                    } else if (b.start <= series.now) {
                        paint.setColor(
                                active ? color : ThemeColors.blend(colors.card, color, .65f));
                        paint.setStrokeWidth(dp(1.3f));
                        if (Double.isNaN(amount)) {
                            float half = Math.min(dp(2.5f), Math.max(dp(.7f), itemWidth * .48f));
                            c.drawLine(
                                    itemX - half,
                                    bottom - dp(3),
                                    itemX + half,
                                    bottom - dp(3),
                                    paint);
                        } else if (b.partial[slot]) {
                            float half = Math.min(dp(2.5f), Math.max(dp(.7f), itemWidth * .48f));
                            c.drawLine(itemX - half, bottom - dp(1), itemX, bottom - dp(4), paint);
                            c.drawLine(itemX, bottom - dp(4), itemX + half, bottom - dp(1), paint);
                        } else {
                            paint.setStyle(Paint.Style.STROKE);
                            c.drawCircle(
                                    itemX,
                                    bottom - dp(2),
                                    Math.min(dp(2), Math.max(dp(.8f), itemWidth * .48f)),
                                    paint);
                            paint.setStyle(Paint.Style.FILL);
                        }
                    }
                }
            } else if (weeklyOnly) {
                bar(c, x, barWidth, v, maximum, top, bottom, colors.dataFill(), active);
            } else {
                bar(c, x, barWidth, a, maximum, top, bottom, colors.dataFill(), active);
            }
            if (!consumption
                    && b.start <= series.now
                    && Double.isNaN(a)
                    && (Double.isNaN(v) || !series.sevenDays)) {
                paint.setColor(ThemeColors.blend(colors.card, colors.muted, .42f));
                paint.setStrokeWidth(dp(1.5f));
                c.drawLine(x - dp(2), bottom - dp(3), x + dp(2), bottom - dp(3), paint);
            }
        }
        if (!consumption && !series.sevenDays) {
            paint.setColor(colors.dataFill());
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setStrokeJoin(Paint.Join.ROUND);
            path.reset();
            boolean connected = false;
            for (int i = 0; i < n; i++) {
                QuotaHistory.Bucket b = series.buckets.get(i);
                double v = b.remaining[1];
                if (Double.isNaN(v)) {
                    connected = false;
                    continue;
                }
                float x = left + (i + .5f) * cell, y = bottom - (float) (v / 100) * (bottom - top);
                if (b.reset[1] >= b.start && b.reset[1] < b.end) {
                    float resetX =
                            left + (i + (float) (b.reset[1] - b.start) / (b.end - b.start)) * cell;
                    if (connected) path.lineTo(resetX, top);
                    else path.moveTo(resetX, top);
                    path.lineTo(x, y);
                } else if (connected) path.lineTo(x, y);
                else path.moveTo(x, y);
                connected = true;
            }
            c.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < n; i++) {
                QuotaHistory.Bucket b = series.buckets.get(i);
                if (Double.isNaN(b.remaining[1])) continue;
                float x = left + (i + .5f) * cell;
                float y = bottom - (float) (b.remaining[1] / 100) * (bottom - top);
                c.drawCircle(x, y, dp(i == selected ? 3 : 1.4f), paint);
                if (b.reset[1] >= b.start && b.reset[1] < b.end) {
                    paint.setTextSize(sp(9));
                    paint.setTextAlign(Paint.Align.CENTER);
                    c.drawText(UiStrings.t(getContext(), "重置"), x, top - dp(2), paint);
                }
            }
        }
        paint.setAlpha(255);
        paint.setTextAlign(Paint.Align.LEFT);
    }

    private void bar(
            Canvas c,
            float x,
            float width,
            double value,
            double max,
            float top,
            float bottom,
            int color,
            boolean selected) {
        if (Double.isNaN(value)) return;
        paint.setColor(selected ? color : ThemeColors.blend(colors.card, color, .46f));
        float height = (float) (value / max) * (bottom - top);
        if (height <= 0) return;
        rect.set(x - width / 2, bottom - height, x + width / 2, bottom);
        // Only the upper corners are rounded. The common baseline stays exact.
        path.reset();
        float r = Math.min(dp(3), height / 2);
        for (int i = 0; i < 4; i++) corners[i] = r;
        path.addRoundRect(rect, corners, Path.Direction.CW);
        c.drawPath(path, paint);
    }

    static double axis(double maximum) {
        if (maximum <= 0) return 10;
        double half = maximum / 2;
        double unit = Math.pow(10, Math.floor(Math.log10(half)));
        double scaled = half / unit;
        double step =
                scaled <= 1
                        ? 1
                        : scaled <= 1.5
                                ? 1.5
                                : scaled <= 2
                                        ? 2
                                        : scaled <= 2.5
                                                ? 2.5
                                                : scaled <= 5 ? 5 : scaled <= 7.5 ? 7.5 : 10;
        return 2 * step * unit;
    }

    static String format(double value) {
        return ActivityUsageFormat.value(value, false);
    }

    boolean ownsGesture(float x, float y) {
        return series != null
                && plotRight > plotLeft
                && x >= plotLeft
                && x <= plotRight
                && y >= plotTop
                && y <= plotBottom;
    }

    private void selectAt(float x) {
        float cell = Math.max(1, (plotRight - plotLeft) / series.buckets.size());
        int index = Math.max(0, Math.min(series.buckets.size() - 1, (int) ((x - plotLeft) / cell)));
        if (index != selected) {
            selection.accept(index);
            haptic.change(this, index, 0, series.buckets.size() - 1);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (!ownsGesture(e.getX(), e.getY())) return false;
            downX = e.getX();
            downY = e.getY();
            gesture = 0;
            haptic.start(selected);
            getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        }
        if (series == null) {
            gesture = 3;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            return false;
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_CANCEL) {
            gesture = 3;
            getParent().requestDisallowInterceptTouchEvent(false);
            return true;
        }
        float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
        if (action == MotionEvent.ACTION_MOVE) {
            if (gesture == 0 && Math.max(dx, dy) > slop) gesture = dx > dy * 1.25f ? 1 : 2;
            if (gesture == 2) getParent().requestDisallowInterceptTouchEvent(false);
            if (gesture == 1) selectAt(e.getX());
        }
        if (action == MotionEvent.ACTION_UP) {
            getParent().requestDisallowInterceptTouchEvent(false);
            if (gesture == 0 && Math.max(dx, dy) <= slop) {
                selectAt(e.getX());
                performClick();
            } else if (gesture == 1) selectAt(e.getX());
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
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (series == null) return;
        info.setClassName("android.widget.SeekBar");
        info.setRangeInfo(
                AccessibilityNodeInfo.RangeInfo.obtain(
                        AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,
                        0,
                        series.buckets.size() - 1,
                        selected));
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean performAccessibilityAction(int action, Bundle args) {
        if (series != null
                && (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
            int target =
                    Math.max(
                            0,
                            Math.min(
                                    series.buckets.size() - 1,
                                    selected
                                            + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                                                    ? 1
                                                    : -1)));
            selection.accept(target);
            announceForAccessibility(getStateDescription());
            return true;
        }
        return super.performAccessibilityAction(action, args);
    }
}
