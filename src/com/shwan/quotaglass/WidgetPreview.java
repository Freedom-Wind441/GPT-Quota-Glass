package com.shwan.quotaglass;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Real RemoteViews preview. Listens only while attached, never queries or configures the launcher.
 */
final class WidgetPreview extends FrameLayout
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    private View widget;

    private WidgetAppearance override;

    private int mode = -1;

    private boolean details;

    private int padding;

    private boolean dirty = true;

    private final Runnable repaint = () -> refresh();

    WidgetPreview(Context c) {
        super(c);
        setClickable(false);
    }

    void appearance(WidgetAppearance value) {
        override = value;
        dirty = true;
        schedule();
    }

    private void schedule() {
        removeCallbacks(repaint);
        post(repaint);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Store.p(getContext()).registerOnSharedPreferenceChangeListener(this);
        schedule();
    }

    @Override
    protected void onDetachedFromWindow() {
        Store.p(getContext()).unregisterOnSharedPreferenceChangeListener(this);
        removeCallbacks(repaint);
        super.onDetachedFromWindow();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        dirty = true;
        // coalesce all fields of one cache/style commit
        schedule();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        schedule();
    }

    private void refresh() {
        float d = getResources().getDisplayMetrics().density;
        int width = Math.round(getWidth() / d), height = Math.round(getHeight() / d);
        if (width <= 0 || height <= 0) return;
        WidgetLayoutPolicy policy =
                new WidgetLayoutPolicy(
                        width,
                        height,
                        getResources().getConfiguration().fontScale,
                        GeminiRefresh.selected(getContext())
                                ? GeminiSurfaces.windows(getContext(), "widget").length == 2
                                : Store.selection(getContext(), "widget").length == 2);
        int next = policy.tiny ? 0 : policy.stacked ? (policy.ring ? 3 : 1) : 2;
        if (widget == null
                || mode != next
                || details != policy.details
                || padding != policy.padding
                || dirty) {
            removeAllViews();
            widget =
                    QuotaWidget.render(
                                    getContext(),
                                    width,
                                    height,
                                    override == null
                                            ? new WidgetAppearance(getContext())
                                            : override)
                            .apply(getContext(), this);
            // An inert preview must not open MainActivity via the RemoteViews root PendingIntent.
            widget.setOnClickListener(null);
            widget.setClickable(false);
            addView(widget, new FrameLayout.LayoutParams(-1, -1));
            mode = next;
            details = policy.details;
            padding = policy.padding;
            dirty = false;
        }
    }
}
