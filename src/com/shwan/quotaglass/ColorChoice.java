package com.shwan.quotaglass;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A real color, text name and non-color selection cue with one touch target. */
final class ColorChoice extends LinearLayout {

    int seed;

    boolean chosen, custom;

    final TextView label;

    final View dot;

    ThemeColors palette;

    private final RippleDrawable feedback;

    final Path tick = new Path();

    int dotForeground;

    ColorChoice(Context c, String name, int seed, boolean chosen, Runnable click) {
        super(c);
        this.seed = seed;
        this.chosen = chosen;
        palette = new ThemeColors(c);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setPadding(dp(4), dp(8), dp(4), dp(8));
        setMinimumHeight(dp(88));
        setFocusable(true);
        setClickable(true);
        dot =
                new View(c) {

                    final Paint p = new Paint(3);

                    @Override
                    protected void onDraw(Canvas canvas) {
                        float x = getWidth() / 2f, y = getHeight() / 2f;
                        p.setColor(ColorChoice.this.seed);
                        p.setStyle(Paint.Style.FILL);
                        float radius = dp(17) * PressMotion.scale(ColorChoice.this);
                        canvas.drawCircle(x, y, radius, p);
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(dp(1));
                        p.setColor(palette.muted);
                        canvas.drawCircle(x, y, dp(17), p);
                        if (ColorChoice.this.chosen) {
                            p.setStrokeWidth(dp(2));
                            p.setColor(palette.fg);
                            canvas.drawCircle(x, y, dp(22), p);
                            p.setColor(dotForeground);
                            tick.reset();
                            tick.moveTo(x - dp(7), y);
                            tick.lineTo(x - dp(2), y + dp(5));
                            tick.lineTo(x + dp(8), y - dp(6));
                            canvas.drawPath(tick, p);
                        }
                        if (custom) {
                            p.setStyle(Paint.Style.FILL);
                            p.setColor(dotForeground);
                            p.setTextSize(dp(20));
                            p.setTextAlign(Paint.Align.CENTER);
                            canvas.drawText("+", x, y + dp(7), p);
                        }
                        p.setStyle(Paint.Style.FILL);
                    }
                };
        dot.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(dot, new LayoutParams(dp(48), dp(48)));
        label = new TextView(c);
        UiStyle.font(label);
        label.setText(UiStrings.t(c, name));
        label.setTextSize(14);
        label.setGravity(Gravity.CENTER);
        label.setTextColor(palette.fg);
        label.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(label, new LayoutParams(-1, -2));
        setContentDescription(UiStrings.t(c, name));
        feedback =
                new RippleDrawable(
                        ColorStateList.valueOf(palette.tint),
                        null,
                        UiStyle.round(Color.WHITE, dp(12)));
        setBackground(feedback);
        UiStyle.touch(this);
        setOnClickListener(
                v -> {
                    UiHaptics.select(v);
                    click.run();
                });
        update(Store.p(c).getInt("theme_seed", 0xff007aff), palette);
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (dot != null) dot.invalidate();
    }

    int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    void update(int current, ThemeColors p) {
        palette = p;
        if (custom) {
            seed = p.fill;
            chosen = false;
        } else
            chosen =
                    ColorPreferences.source(Store.p(getContext())) == ColorPreferences.PRESET
                            && seed == current;
        dotForeground = new ThemeColors(seed, false).onFill;
        setSelected(chosen);
        setStateDescription(UiStrings.t(getContext(), custom ? "可编辑" : chosen ? "已选中" : "未选中"));
        label.setTextColor(p.fg);
        feedback.setColor(ColorStateList.valueOf(p.tint));
        dot.invalidate();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(custom ? "android.widget.Button" : "android.widget.RadioButton");
        info.setCheckable(!custom);
        info.setChecked(chosen);
    }
}
