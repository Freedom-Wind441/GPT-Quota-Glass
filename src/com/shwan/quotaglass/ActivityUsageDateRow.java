package com.shwan.quotaglass;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A date summary, never an expandable container. Width policy is shared by every date. */
final class ActivityUsageDateRow extends LinearLayout {

    final TextView date, amount, state, marker;

    private final LinearLayout heading;

    ActivityUsageDateRow(
            Context context,
            String day,
            String value,
            String status,
            String description,
            Runnable open) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.TOP);
        setPadding(dp(10), dp(8), dp(8), dp(8));
        setMinimumHeight(dp(56));
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(VERTICAL);
        addView(content, new LayoutParams(0, -2, 1));
        heading = new LinearLayout(context);
        heading.setOrientation(HORIZONTAL);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(heading, new LayoutParams(-1, -2));
        date = AnalysisUi.text(context, day, 14, false, true);
        amount = AnalysisUi.text(context, value, 16, true, true);
        amount.setGravity(Gravity.END);
        AnalysisUi.numbers(date, false);
        AnalysisUi.numbers(amount, true);
        heading.addView(date, new LayoutParams(dp(100), -2));
        heading.addView(amount, new LayoutParams(0, -2, 1));
        state = AnalysisUi.text(context, status, 12, false, false);
        state.setPadding(0, dp(2), 0, 0);
        content.addView(state, new LayoutParams(-1, -2));
        marker = AnalysisUi.text(context, "›", 20, false, false);
        marker.setGravity(Gravity.CENTER);
        addView(marker, new LayoutParams(dp(24), -2));
        AnalysisUi.click(this, description, open);
        setStateDescription(status);
        for (TextView child : new TextView[] {date, amount, state, marker})
            child.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight() - dp(24);
        float scale = getResources().getConfiguration().fontScale;
        int natural = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        amount.measure(natural, natural);
        date.measure(natural, natural);
        int required =
                Math.max(dp(100 * scale), date.getMeasuredWidth())
                        + amount.getMeasuredWidth()
                        + dp(12);
        boolean stacked =
                MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED
                        && (width < dp(230 * scale) || width < required);
        heading.setOrientation(stacked ? VERTICAL : HORIZONTAL);
        int dateWidth = stacked ? -1 : dp(100 * scale), amountWidth = stacked ? -1 : 0;
        LayoutParams d = (LayoutParams) date.getLayoutParams(),
                a = (LayoutParams) amount.getLayoutParams();
        if (d.width != dateWidth) date.setLayoutParams(new LayoutParams(dateWidth, -2));
        if (a.width != amountWidth)
            amount.setLayoutParams(new LayoutParams(amountWidth, -2, stacked ? 0 : 1));
        super.onMeasure(widthSpec, heightSpec);
    }
}
