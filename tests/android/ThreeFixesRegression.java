package com.shwan.quotaglass;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;

/** Disposable native UI regression. Compiling this is not evidence of device execution. */
public final class ThreeFixesRegression extends UiRegression {
    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            Context context = getTargetContext();
            Store.p(context)
                    .edit()
                    .clear()
                    .putBoolean("onboarding_v20", true)
                    .putInt("font_mode", 3)
                    .apply();
            a =
                    (MainActivity)
                            startActivitySync(
                                    new Intent(context, MainActivity.class)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            settle();
            final View[] outgoing = {null};
            final TextView[] primary = {null};
            final int[] foreground = {0};
            runOnMainSync(
                    () -> {
                        primary[0] = text(a.page, "刷新额度");
                        check(primary[0] != null, "Primary refresh button exists");
                        foreground[0] = primary[0].getCurrentTextColor();
                        outgoing[0] = a.currentScroll;
                        a.switchTab(1);
                        check(a.paging, "Navigation is in flight");
                        check(
                                outgoing[0].isEnabled() && primary[0].isEnabled(),
                                "Outgoing page/control remains enabled during slide");
                        check(
                                primary[0].getCurrentTextColor() == foreground[0],
                                "Outgoing primary foreground does not switch to disabled color");
                    });
            settle();
            for (int mode = 0; mode < 3; mode++) {
                final int material = mode;
                ui(
                        () -> {
                            Store.p(a).edit().putInt("material", material).apply();
                            a.refreshTheme(false);
                        });
                TextView selected = text(a.navigationDock, "展示");
                check(
                        selected.getCurrentTextColor()
                                == DockAppearance.selection(new ThemeColors(a), mode).foreground,
                        "Dock uses material-aware selected text, mode " + mode);
            }
            final AlertDialog[] dialog = {null};
            ui(
                    () ->
                            dialog[0] =
                                    UiStyle.show(
                                            a.dialogBuilder()
                                                    .setTitle("查询间隔")
                                                    .setSingleChoiceItems(
                                                            new String[] {"每5分钟", "每15分钟", "每5小时"},
                                                            1,
                                                            (d, n) -> {})
                                                    .setNegativeButton("取消", null)));
            runOnMainSync(
                    () -> {
                        ListView list = dialog[0].getListView();
                        check(
                                list.getCheckedItemPosition() == 1,
                                "Native radio checked state preserved");
                        View row = list.getAdapter().getView(0, null, list);
                        TextView label = (TextView) row.findViewById(android.R.id.text1);
                        check(
                                label.getTypeface()
                                        .equals(UiStyle.typeface(label.getContext(), false)),
                                "New dialog row uses selected Song font");
                        row = list.getAdapter().getView(2, row, list);
                        label = (TextView) row.findViewById(android.R.id.text1);
                        check(
                                label.getTypeface()
                                        .equals(UiStyle.typeface(label.getContext(), false)),
                                "Recycled dialog row uses selected Song font");
                        dialog[0].dismiss();
                    });
            result.putString("stream", checks.toString());
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("stream", checks.toString() + "FAIL " + failure);
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
