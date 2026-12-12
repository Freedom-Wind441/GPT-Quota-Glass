package com.shwan.quotaglass;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A color source is a whole-row action with a truthful swatch and a non-color selection cue. */
final class ColorSourceRow extends LinearLayout {

    private final boolean dynamic;

    private final TextView label, state;

    private final View swatch;

    private final RippleDrawable feedback;

    private ThemeColors colors;

    private int seed;

    ColorSourceRow(Context context, boolean dynamic, Runnable action) {
        super(context);
        this.dynamic = dynamic;
        colors = new ThemeColors(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(UiStyle.dp(context, 56));
        setPadding(
                UiStyle.dp(context, 8),
                UiStyle.dp(context, 4),
                UiStyle.dp(context, 8),
                UiStyle.dp(context, 4));
        swatch =
                new View(context) {

                    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

                    @Override
                    protected void onDraw(Canvas canvas) {
                        float center = getWidth() / 2f,
                                y = getHeight() / 2f,
                                r = UiStyle.dp(context, 12);
                        paint.setColor(seed);
                        canvas.drawCircle(center, y, r, paint);
                        if (dynamic) {
                            paint.setColor(colors.tint);
                            canvas.drawCircle(center + r * .45f, y + r * .45f, r * .65f, paint);
                        }
                    }
                };
        swatch.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(swatch, new LayoutParams(UiStyle.dp(context, 40), UiStyle.dp(context, 44)));
        label = new GlassText(context);
        UiStyle.font(label);
        label.setText(UiStrings.t(context, dynamic ? "动态颜色" : "自定义颜色"));
        label.setTextSize(17);
        label.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(label, new LayoutParams(0, -2, 1));
        state = new GlassText(context);
        UiStyle.font(state);
        state.setTextSize(20);
        state.setGravity(Gravity.CENTER);
        state.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(state, new LayoutParams(UiStyle.dp(context, 32), -2));
        setFocusable(true);
        feedback =
                new RippleDrawable(
                        ColorStateList.valueOf(colors.tint),
                        null,
                        UiStyle.round(0xffffffff, UiStyle.dp(context, 12)));
        setBackground(feedback);
        UiHaptics.bind(this, v -> action.run());
        palette(colors);
    }

    void palette(ThemeColors value) {
        colors = value;
        SharedPreferences p = Store.p(getContext());
        boolean chosen =
                dynamic
                        ? ColorPreferences.source(p) == ColorPreferences.DYNAMIC
                        : ColorPreferences.customSelected(p);
        seed =
                dynamic
                        ? systemSeed()
                        : p.getInt(ColorPreferences.CUSTOM, ColorPreferences.manual(p));
        state.setText(chosen ? "✓" : dynamic ? "" : "›");
        state.setTextColor(value.accent);
        label.setTextColor(value.fg);
        setSelected(chosen);
        setStateDescription(UiStrings.t(getContext(), chosen ? "已选中" : "未选中"));
        setContentDescription(label.getText());
        // Keep the bounded ripple, hotspot and any PressBackground wrapper across palette frames.
        feedback.setColor(ColorStateList.valueOf(value.tint));
        swatch.invalidate();
    }

    private int systemSeed() {
        SystemPalette value = SystemPalette.read(getContext(), ThemeColors.isDark(getContext()));
        return value == null ? ColorPreferences.manual(Store.p(getContext())) : value.primary;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(dynamic ? "android.widget.RadioButton" : "android.widget.Button");
        info.setCheckable(dynamic);
        info.setChecked(isSelected());
    }
}
