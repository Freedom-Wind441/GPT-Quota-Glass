package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;

import com.shwan.quotaglass.core.ActivityUsage;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;

/** Date selection follows the records chart: tap, horizontal scrub and vertical scroll handoff. */
final class ActivityUsageChart extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF rect = new RectF();

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MM/dd");

    private final Consumer<LocalDate> selection;

    private final Runnable details;

    private final int slop;

    private ThemeColors colors;

    private CharSequence legendText;

    private ActivityUsage data;

    private int selected = -1, downIndex = -1;

    private ActivityUsageChartData plot = new ActivityUsageChartData(null);

    private float left, right, top, bottom, downX, downY;

    private boolean axisLabels;

    private int gesture = 3;

    private final UiHaptics.Slider haptic = new UiHaptics.Slider();

    private double maximum;

    ActivityUsageChart(Context context, Consumer<LocalDate> selection, Runnable details) {
        super(context);
        this.selection = selection;
        this.details = details;
        colors = new ThemeColors(context);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setFocusable(true);
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    private String t(String raw) {
        return UiStrings.t(getContext(), raw);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private float sp(float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
    }

    static String format(double value) {
        return ActivityUsageFormat.value(value, false);
    }

    static double axisMaximum(ActivityUsage value) {
        double max = 0;
        for (ActivityUsage.Day day : value.days)
            if (day.total != null) max = Math.max(max, day.total);
        double axis = QuotaHistoryChart.axis(max);
        if (!Double.isFinite(axis) || axis <= 0 || axis < max) axis = max;
        if (value.metric != ActivityUsage.Metric.USAGE) {
            double rounded = Math.ceil(axis / 2) * 2;
            if (Double.isFinite(rounded) && rounded >= max) axis = rounded;
        }
        return axis > 0 ? axis : 10;
    }

    static String axisLabel(double value, boolean count) {
        return ActivityUsageFormat.axis(value);
    }

    String scale() {
        return data == null
                ? ""
                : "0 – " + axisLabel(maximum, data.metric != ActivityUsage.Metric.USAGE);
    }

    void data(ActivityUsage value, String date) {
        cancelInput();
        legendText = null;
        data = value;
        plot = new ActivityUsageChartData(value);
        maximum = value == null ? 10 : axisMaximum(value);
        selected = value == null || value.days.isEmpty() ? -1 : value.days.size() - 1;
        if (value != null && date != null)
            for (int i = 0; i < value.days.size(); i++)
                if (day(i).date.toString().equals(date)) selected = i;
        describe();
        invalidate();
    }

    // Original result stays unchanged; drawing, touch and accessible indices share UTC order.
    private ActivityUsage.Day day(int index) {
        return plot.days.get(index);
    }

    ActivityUsage.Day selectedDay() {
        return selected < 0 || data == null ? null : day(selected);
    }

    void select(LocalDate date) {
        if (data == null) return;
        for (int i = 0; i < data.days.size(); i++)
            if (day(i).date.equals(date)) {
                selected = i;
                describe();
                invalidate();
                return;
            }
    }

    private String unit() {
        if (data.metric == ActivityUsage.Metric.USAGE && data.isPercent())
            return t("模型合计（%）· 基准未知");
        if (data.metric == ActivityUsage.Metric.USAGE)
            return data.units.equals("credits")
                    ? t("套餐用量积分")
                    : t("服务端用量单位") + " (" + data.units + ")";
        return t(data.metric == ActivityUsage.Metric.MESSAGES ? "轮次" : "次");
    }

    private void describe() {
        ActivityUsage.Day day = selectedDay();
        String text =
                day == null
                        ? t("尚未读取此项统计")
                        : "UTC "
                                + day.date
                                + ", "
                                + (day.total == null
                                        ? t("当日总量未知")
                                        : ActivityUsageFormat.compact(
                                                day.total,
                                                data.metric != ActivityUsage.Metric.USAGE))
                                + " "
                                + unit();
        if (day != null)
            text +=
                    ", "
                            + t(
                                    data.completeness(day)
                                                    == ActivityUsage.Completeness.NOT_FULL_DAY
                                            ? "截至时未完整"
                                            : data.completeness(day)
                                                            == ActivityUsage.Completeness
                                                                    .CUTOFF_UNKNOWN
                                                    ? "截止时间未知"
                                                    : "完整性未确认");
        setContentDescription(t("每日活动") + ", " + t("查看当日分项"));
        setStateDescription(text);
    }

    CharSequence legend() {
        if (legendText != null) return legendText;
        SpannableStringBuilder text = new SpannableStringBuilder();
        if (data != null
                && (data.metric == ActivityUsage.Metric.SKILLS
                        || data.metric == ActivityUsage.Metric.PLUGINS))
            text.append(t("已返回项目合计")).append("\n");
        legendText =
                text.append("■ ")
                        .append(t("有用量"))
                        .append(" · ○ ")
                        .append(t("零"))
                        .append(" · — ")
                        .append(t("无数据"));
        return legendText;
    }

    void palette(ThemeColors value) {
        colors = value;
        legendText = null;
        invalidate();
    }

    private void geometry() {
        paint.setTypeface(UiStyle.typeface(getContext(), false));
        paint.setTextSize(sp(11));
        boolean count = data != null && data.metric != ActivityUsage.Metric.USAGE;
        float width =
                Math.max(
                        paint.measureText(axisLabel(maximum, count)),
                        paint.measureText(axisLabel(maximum / 2, count)));
        // Wrapping scale text above the plot preserves the range if side labels do not fit.
        axisLabels = data != null && data.knownDays() > 0 && width + dp(10) <= getWidth() * .42f;
        left = axisLabels ? Math.max(dp(36), width + dp(10)) : dp(8);
        right = getWidth() - dp(8);
        top = Math.max(dp(12), sp(14));
        bottom = getHeight() - sp(24) - dp(8);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (data == null || data.days.isEmpty()) return;
        geometry();
        if (right <= left || bottom <= top) return;
        boolean count = data.metric != ActivityUsage.Metric.USAGE;
        paint.setTextAlign(Paint.Align.RIGHT);
        for (int i = 0; i <= 2; i++) {
            float y = bottom - (bottom - top) * i / 2;
            paint.setStrokeWidth(dp(.7f));
            paint.setColor(ThemeColors.blend(colors.card, colors.muted, .15f));
            canvas.drawLine(left, y, right, y, paint);
            if (axisLabels && (i != 1 || maximum / 2 > 0)) {
                paint.setColor(colors.muted);
                canvas.drawText(
                        axisLabel(maximum * (i / 2.0), count), left - dp(7), y + sp(4), paint);
            }
        }
        float cell = (right - left) / data.days.size(), dateWidth = 0;
        for (ActivityUsage.Day d : data.days)
            dateWidth = Math.max(dateWidth, paint.measureText(d.date.format(DATE)));
        int stride = Math.max(1, (int) Math.ceil((dateWidth + dp(14)) / cell));
        float previousRight = Float.NEGATIVE_INFINITY;
        float finalLeft = right - paint.measureText(day(data.days.size() - 1).date.format(DATE));
        paint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < data.days.size(); i++) {
            ActivityUsage.Day day = day(i);
            float x = left + cell * (i + .5f), half = Math.min(dp(14), cell * .36f);
            if (day.total == null) {
                paint.setColor(colors.muted);
                paint.setStrokeWidth(dp(1.4f));
                canvas.drawLine(
                        x - Math.min(dp(3), half),
                        bottom - dp(3),
                        x + Math.min(dp(3), half),
                        bottom - dp(3),
                        paint);
            } else {
                paint.setColor(
                        selected == i
                                ? colors.dataFill()
                                : ThemeColors.blend(colors.card, colors.dataFill(), .65f));
                if (day.total > 0) {
                    float height =
                            Math.max(dp(1.5f), (float) (day.total / maximum) * (bottom - top));
                    rect.set(x - half, bottom - height, x + half, bottom);
                    canvas.drawRoundRect(rect, dp(2), dp(2), paint);
                } else {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(1.2f));
                    canvas.drawCircle(x, bottom - dp(2), Math.min(dp(2), half), paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            }
            if ((i % stride == 0 || i == data.days.size() - 1) && dateWidth <= right - left) {
                String label = day.date.format(DATE);
                float width = paint.measureText(label);
                float labelX = Math.max(left + width / 2, Math.min(right - width / 2, x));
                if (labelX - width / 2 >= previousRight + dp(8)
                        && (i == data.days.size() - 1 || labelX + width / 2 + dp(8) <= finalLeft)) {
                    paint.setColor(colors.muted);
                    canvas.drawText(label, labelX, bottom + sp(20), paint);
                    previousRight = labelX + width / 2;
                }
            }
        }
    }

    private boolean inPlot(float x, float y) {
        geometry();
        return data != null
                && !data.days.isEmpty()
                && right > left
                && bottom > top
                && x >= left
                && x <= right
                && y >= top
                && y <= bottom + dp(4);
    }

    // Reserve only the plot, matching records/local charts; axes remain normal page space.
    boolean ownsGesture(float x, float y) {
        return isEnabled() && getVisibility() == VISIBLE && inPlot(x, y);
    }

    private int indexAt(float x) {
        return Math.max(
                0,
                Math.min(
                        plot.days.size() - 1,
                        (int) ((x - left) * plot.days.size() / (right - left))));
    }

    private void reserveTouch(boolean value) {
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(value);
    }

    void cancelInput() {
        gesture = 3;
        downIndex = -1;
        setPressed(false);
        reserveTouch(false);
    }

    private void scrub(float x) {
        int index = indexAt(x);
        if (index != selected) {
            change(index);
            haptic.change(this, index, 0, plot.days.size() - 1);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (!isEnabled()) {
            cancelInput();
            return false;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            cancelInput();
            if (!inPlot(e.getX(), e.getY())) return false;
            downX = e.getX();
            downY = e.getY();
            downIndex = indexAt(downX);
            gesture = 0;
            haptic.start(selected);
            reserveTouch(true);
            return true;
        }
        if (data == null
                || action == MotionEvent.ACTION_CANCEL
                || action == MotionEvent.ACTION_POINTER_DOWN) {
            cancelInput();
            return true;
        }
        float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
        if (action == MotionEvent.ACTION_MOVE) {
            if (gesture == 0 && Math.max(dx, dy) > slop) gesture = dx > dy * 1.25f ? 1 : 2;
            if (gesture == 2) reserveTouch(false);
            if (gesture == 1) scrub(e.getX());
        }
        if (action == MotionEvent.ACTION_UP) {
            if (gesture == 0 && Math.max(dx, dy) <= slop && inPlot(e.getX(), e.getY())) {
                if (downIndex != selected) {
                    change(downIndex);
                    haptic.change(this, downIndex, 0, plot.days.size() - 1);
                }
                // Touch selects; accessible click retains the explicit details action.
                super.performClick();
            } else if (gesture == 1) scrub(e.getX());
            cancelInput();
        }
        return true;
    }

    private void change(int index) {
        if (data == null || index < 0 || index >= data.days.size()) return;
        selected = index;
        describe();
        invalidate();
        selection.accept(day(index).date);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        if (!isEnabled() || selectedDay() == null) return false;
        details.run();
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean onKeyDown(int code, KeyEvent event) {
        if (data != null && selected >= 0 && isEnabled()) {
            int index;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) index = selected - 1;
            else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) index = selected + 1;
            else if (code == KeyEvent.KEYCODE_MOVE_HOME) index = 0;
            else if (code == KeyEvent.KEYCODE_MOVE_END) index = data.days.size() - 1;
            else return super.onKeyDown(code, event);
            index = Math.max(0, Math.min(data.days.size() - 1, index));
            if (index != selected) {
                change(index);
                announceForAccessibility(getStateDescription());
            }
            return true;
        }
        return super.onKeyDown(code, event);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (selectedDay() == null || !isEnabled()) return;
        info.setClassName("android.widget.SeekBar");
        info.setRangeInfo(
                AccessibilityNodeInfo.RangeInfo.obtain(
                        AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,
                        0,
                        data.days.size() - 1,
                        selected));
        if (selected < data.days.size() - 1)
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        if (selected > 0)
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean performAccessibilityAction(int action, Bundle args) {
        if (data != null
                && selected >= 0
                && isEnabled()
                && (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
            int next = selected + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : -1);
            if (next < 0 || next >= data.days.size()) return false;
            change(next);
            announceForAccessibility(getStateDescription());
            return true;
        }
        return super.performAccessibilityAction(action, args);
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelInput();
        super.onDetachedFromWindow();
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) cancelInput();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE) cancelInput();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) cancelInput();
    }

    @Override
    public void setEnabled(boolean enabled) {
        if (!enabled) cancelInput();
        super.setEnabled(enabled);
    }
}
