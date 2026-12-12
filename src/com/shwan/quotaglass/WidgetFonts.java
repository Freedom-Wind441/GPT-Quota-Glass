package com.shwan.quotaglass;

import android.content.Context;

/** Finite compile-time resource mapping; no resource-name lookup or duplicate layout logic. */
final class WidgetFonts {

    static int layout(Context c, int base) {
        int mode = UiStyle.fontMode(c);
        if (mode == 0)
            // widget default: native system sans, existing custom modes preserved
            mode = 1;
        switch (base) {
            case R.layout.widget_columns:
                return mode == 2
                        ? R.layout.widget_columns_roboto
                        : mode == 3
                                ? R.layout.widget_columns_serif
                                : mode == 4
                                        ? R.layout.widget_columns_inter
                                        : mode == 1 ? R.layout.widget_columns_system : base;
            case R.layout.widget_stack:
                return mode == 2
                        ? R.layout.widget_stack_roboto
                        : mode == 3
                                ? R.layout.widget_stack_serif
                                : mode == 4
                                        ? R.layout.widget_stack_inter
                                        : mode == 1 ? R.layout.widget_stack_system : base;
            case R.layout.widget_rows:
                return mode == 2
                        ? R.layout.widget_rows_roboto
                        : mode == 3
                                ? R.layout.widget_rows_serif
                                : mode == 4
                                        ? R.layout.widget_rows_inter
                                        : mode == 1 ? R.layout.widget_rows_system : base;
            case R.layout.widget_vertical:
                return mode == 2
                        ? R.layout.widget_vertical_roboto
                        : mode == 3
                                ? R.layout.widget_vertical_serif
                                : mode == 4
                                        ? R.layout.widget_vertical_inter
                                        : mode == 1 ? R.layout.widget_vertical_system : base;
            default:
                return base;
        }
    }
}
