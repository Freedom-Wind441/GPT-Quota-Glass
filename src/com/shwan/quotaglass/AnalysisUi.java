package com.shwan.quotaglass;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.IntPredicate;

/** Analysis-only presentation roles, using the existing app palette, type and touch system. */
final class AnalysisUi {

    static TextView text(Context context, String raw, float size, boolean bold, boolean primary) {
        ThemeColors colors = new ThemeColors(context);
        TextView text = new TextView(context);
        UiStyle.font(text);
        text.setIncludeFontPadding(true);
        if (bold) text.setTypeface(UiStyle.typeface(context, true));
        text.setText(UiStrings.t(context, raw));
        text.setTextSize(size);
        text.setTextColor(primary ? colors.fg : colors.muted);
        text.setTag(primary ? "theme:fg" : "theme:muted");
        return text;
    }

    /**
     * The bundled serif has proportional digits and no tnum; numeric fields use the app's tabular
     * face.
     */
    static void numbers(TextView text, boolean bold) {
        text.setFontFeatureSettings("tnum");
        if (UiStyle.fontMode(text.getContext()) == 3)
            text.setTypeface(UiStyle.typeface(text.getContext(), 0, bold));
    }

    static TextView action(
            MainActivity activity,
            LinearLayout parent,
            String label,
            Runnable run,
            boolean primary) {
        if (primary) activity.primary(parent, label, run);
        else activity.button(parent, label, run, true);
        return (TextView) parent.getChildAt(parent.getChildCount() - 1);
    }

    static void click(View view, String description, Runnable run) {
        view.setFocusable(true);
        view.setContentDescription(description);
        if (view instanceof TextView) UiStyle.textAction((TextView) view);
        else view.setBackground(UiStyle.ripple(view.getContext(), null, 12));
        view.setAccessibilityDelegate(
                new View.AccessibilityDelegate() {

                    @Override
                    public void onInitializeAccessibilityNodeInfo(
                            View v, AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(v, info);
                        info.setClassName("android.widget.Button");
                    }
                });
        UiStyle.touch(view);
        UiHaptics.bind(view, v -> run.run());
    }

    static void palette(View view, ThemeColors colors) {
        UiStyle.updateRipple(view, colors.tint);
        if (view instanceof TextView) {
            Object role = view.getTag();
            if ("theme:fg".equals(role)) ((TextView) view).setTextColor(colors.fg);
            else if ("theme:muted".equals(role)) ((TextView) view).setTextColor(colors.muted);
            else if ("theme:accent".equals(role)) ((TextView) view).setTextColor(colors.accent);
        }
        UiStyle.textActionPalette(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) palette(group.getChildAt(i), colors);
        }
    }

    /** Compact text action: local 48dp target, with a noninteractive slot for page alignment. */
    static TextView compact(
            MainActivity activity, LinearLayout parent, String label, Runnable run) {
        TextView item = text(activity, label, 14, false, true);
        item.setMinHeight(UiStyle.dp(activity, 48));
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(
                UiStyle.dp(activity, 10),
                UiStyle.dp(activity, 4),
                UiStyle.dp(activity, 10),
                UiStyle.dp(activity, 4));
        click(item, UiStrings.t(activity, label), run);
        slot(parent, item, new LinearLayout.LayoutParams(-1, -2));
        return item;
    }

    /** Layout slots may share a row; only the text and its padding accept input. */
    static void slot(LinearLayout parent, TextView item, LinearLayout.LayoutParams params) {
        LinearLayout slot = new LinearLayout(parent.getContext());
        slot.setOrientation(LinearLayout.VERTICAL);
        slot.addView(item, new LinearLayout.LayoutParams(-2, -2));
        parent.addView(slot, params);
    }

    static void place(TextView item, LinearLayout.LayoutParams params) {
        ((View) item.getParent()).setLayoutParams(params);
    }

    /** Range and metric share a row; large type / narrow windows stack without truncation. */
    static final class Filters extends LinearLayout {

        Filters(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
            boolean next =
                    MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED
                            && width
                                    < UiStyle.dp(getContext(), 280)
                                            * getResources().getConfiguration().fontScale;
            setOrientation(next ? VERTICAL : HORIZONTAL);
            for (int i = 0; i < getChildCount(); i++) {
                LayoutParams params = (LayoutParams) getChildAt(i).getLayoutParams();
                int targetWidth = next ? -1 : 0;
                float targetWeight = next ? 0 : i == 0 ? 1.1f : 1f;
                if (params.width != targetWidth || params.weight != targetWeight) {
                    params.width = targetWidth;
                    params.weight = targetWeight;
                    getChildAt(i).setLayoutParams(params);
                }
            }
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    /** No glass background: source selection retains the strongest navigation treatment. */
    static final class Tabs extends LinearLayout {

        private int selected;

        private ThemeColors colors;

        Tabs(Context context, String[] labels, int index, IntPredicate change) {
            super(context);
            colors = new ThemeColors(context);
            setOrientation(HORIZONTAL);
            for (int i = 0; i < labels.length; i++) {
                final int choice = i;
                TextView item = text(context, labels[i], 15, false, false);
                item.setGravity(Gravity.CENTER);
                item.setMinHeight(UiStyle.dp(context, 48));
                item.setPadding(
                        UiStyle.dp(context, 8),
                        UiStyle.dp(context, 8),
                        UiStyle.dp(context, 8),
                        UiStyle.dp(context, 8));
                click(
                        item,
                        UiStrings.t(context, labels[i]),
                        () -> {
                            if (change.test(choice)) select(choice);
                        });
                addView(item, new LayoutParams(0, -2, 1));
            }
            select(index);
        }

        void select(int index) {
            selected = index;
            for (int i = 0; i < getChildCount(); i++) {
                TextView item = (TextView) getChildAt(i);
                item.setSelected(i == selected);
                item.setTypeface(UiStyle.typeface(getContext(), i == selected));
                item.setTextColor(i == selected ? colors.accent : colors.muted);
                item.setTag(i == selected ? "theme:accent" : "theme:muted");
                UiStyle.textActionPalette(item);
                item.setStateDescription(UiStrings.t(getContext(), i == selected ? "已选择" : "未选择"));
            }
        }

        void palette(ThemeColors value) {
            colors = value;
            select(selected);
            AnalysisUi.palette(this, value);
        }
    }

    /** Name/value columns; naturally wraps long names and stacks when the value needs the width. */
    static final class ValueRow extends LinearLayout {

        final TextView name, value;

        private boolean stacked;

        private final String amount;

        ValueRow(Context context, String title, String amount, boolean prominent) {
            super(context);
            this.amount = amount;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            name = text(context, title, 15, false, true);
            value = text(context, amount, prominent ? 17 : 15, true, true);
            numbers(value, true);
            value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            int space = UiStyle.dp(context, 12);
            value.setPadding(space, 0, 0, 0);
            addView(name, new LayoutParams(0, -2, 1));
            addView(value, new LayoutParams(-2, -2));
            setPadding(0, UiStyle.dp(context, 8), 0, UiStyle.dp(context, 8));
            setMinimumHeight(UiStyle.dp(context, 40));
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int natural = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            value.measure(natural, natural);
            int width = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
            int valueWidth =
                    value.getMeasuredWidth()
                            - value.getPaddingLeft()
                            - value.getPaddingRight()
                            + UiStyle.dp(getContext(), 12);
            boolean next =
                    MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED
                            && (valueWidth > width * .46f
                                    || width - valueWidth < UiStyle.dp(getContext(), 112));
            if (next != stacked) {
                stacked = next;
                setOrientation(next ? VERTICAL : HORIZONTAL);
                name.setLayoutParams(new LayoutParams(next ? -1 : 0, -2, next ? 0 : 1));
                value.setLayoutParams(new LayoutParams(next ? -1 : -2, -2));
                value.setPadding(
                        next ? 0 : UiStyle.dp(getContext(), 12),
                        next ? UiStyle.dp(getContext(), 4) : 0,
                        0,
                        0);
            }
            super.onMeasure(widthSpec, heightSpec);
        }

        void disclosure(boolean open, Runnable run) {
            setMinimumHeight(UiStyle.dp(getContext(), 48));
            setTag("theme:row");
            value.setText(amount + (open ? "  −" : "  ›"));
            String action = UiStrings.t(getContext(), open ? "收起分项" : "查看分项");
            setContentDescription(name.getText() + "，" + value.getText() + "，" + action);
            setStateDescription(action);
            if (!isClickable()) click(this, getContentDescription().toString(), run);
            name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            value.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
    }
}
