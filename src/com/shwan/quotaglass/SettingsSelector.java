package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckedTextView;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** Single-choice settings panel with a shared row style and native list navigation. */
final class SettingsSelector {

    static void show(
            MainActivity activity,
            String title,
            String[] labels,
            int selected,
            IntConsumer onSelect) {
        show(activity, title, labels, selected, null, onSelect);
    }

    static void show(
            MainActivity activity,
            String title,
            String[] labels,
            int selected,
            IntFunction<Typeface> sample,
            IntConsumer onSelect) {
        AlertDialog.Builder builder = activity.dialogBuilder();
        Context context = builder.getContext();
        ThemeColors colors = new ThemeColors(context);
        ArrayAdapter<CharSequence> choices =
                new ArrayAdapter<CharSequence>(context, 0, UiStrings.items(context, labels)) {

                    @Override
                    public View getView(int position, View recycled, ViewGroup parent) {
                        CheckedTextView row =
                                recycled instanceof CheckedTextView
                                        ? (CheckedTextView) recycled
                                        : createRow(context, colors);
                        row.setText(getItem(position));
                        if (sample != null) {
                            row.setTypeface(sample.apply(position));
                            SystemTextMetrics.bind(row);
                        }
                        return row;
                    }
                };
        AlertDialog dialog =
                builder.setTitle(title)
                        .setSingleChoiceItems(
                                choices,
                                selected,
                                (window, index) -> {
                                    AlertDialog panel = (AlertDialog) window;
                                    if (!panel.isShowing()) return;
                                    UiHaptics.select(panel.getListView());
                                    panel.dismiss();
                                    onSelect.accept(index);
                                })
                        .setNegativeButton("取消", null)
                        .create();
        UiStyle.prepare(dialog);
        dialog.getListView().setDivider(null);
        dialog.show();
    }

    private static CheckedTextView createRow(Context context, ThemeColors colors) {
        CheckedTextView row = new CheckedTextView(context);
        UiStyle.font(row);
        row.setTextSize(17);
        row.setMinHeight(UiStyle.dp(context, 52));
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        int horizontal = UiStyle.dp(context, 26), vertical = UiStyle.dp(context, 10);
        row.setTextColor(colors.readableOn(colors.fg, colors.tint));
        int[] checked = {android.R.attr.state_checked};
        StateListDrawable fill = new StateListDrawable();
        fill.addState(
                checked,
                new InsetDrawable(
                        UiStyle.round(colors.tint, UiStyle.dp(context, 18)),
                        UiStyle.dp(context, 12),
                        UiStyle.dp(context, 2),
                        UiStyle.dp(context, 12),
                        UiStyle.dp(context, 2)));
        row.setBackground(fill);
        Drawable check = context.getDrawable(R.drawable.settings_check).mutate();
        check.setTint(colors.readableOn(colors.accent, colors.tint));
        StateListDrawable indicator = new StateListDrawable();
        indicator.addState(checked, check);
        Drawable spacer = context.getDrawable(R.drawable.settings_check).mutate();
        spacer.setTint(Color.TRANSPARENT);
        indicator.addState(new int[0], spacer);
        row.setCheckMarkDrawable(indicator);
        row.setPaddingRelative(horizontal, vertical, horizontal, vertical);
        return row;
    }

    private SettingsSelector() {}
}
