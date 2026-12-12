package com.shwan.quotaglass;

import android.content.Context;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Settings-only layout variant of MainActivity's existing row builder. No business state. */
final class AdaptiveSettingsRow extends LinearLayout {

    final String stateKey;

    private boolean stacked;

    private int arrowWidth, gap, contentWidth;

    private long lastClick = -1;

    AdaptiveSettingsRow(Context context, String stateKey) {
        super(context);
        this.stateKey = stateKey;
    }

    private int dp(int value) {
        return UiStyle.dp(getContext(), value);
    }

    void status(String value) {
        if (getChildCount() != 3) return;
        TextView state = (TextView) getChildAt(1);
        String translated = UiStrings.t(getContext(), value);
        if (!translated.contentEquals(state.getText())) state.setText(translated);
        CharSequence title = ((TextView) ((LinearLayout) getChildAt(0)).getChildAt(0)).getText();
        setContentDescription(
                UiStrings.t(getContext(), title + (translated.isEmpty() ? "" : "，" + translated)));
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        if (getChildCount() < 2) {
            super.onMeasure(widthSpec, heightSpec);
            return;
        }
        View title = getChildAt(0), arrow = getChildAt(getChildCount() - 1);
        View state = getChildCount() == 3 ? getChildAt(1) : null;
        int natural = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        title.measure(natural, natural);
        if (state != null) state.measure(natural, natural);
        arrowWidth = dp(18);
        gap = dp(12);
        arrow.measure(MeasureSpec.makeMeasureSpec(arrowWidth, MeasureSpec.EXACTLY), natural);
        int ideal =
                getPaddingLeft()
                        + getPaddingRight()
                        + title.getMeasuredWidth()
                        + arrowWidth
                        + gap
                        + (state == null ? 0 : state.getMeasuredWidth() + gap);
        int width = resolveSize(ideal, widthSpec);
        contentWidth = Math.max(1, width - getPaddingLeft() - getPaddingRight() - arrowWidth - gap);
        stacked =
                state != null
                        && title.getMeasuredWidth() + state.getMeasuredWidth() + gap > contentWidth;
        int stateWidth = state == null ? 0 : state.getMeasuredWidth();
        int titleWidth =
                stacked || state == null
                        ? contentWidth
                        : Math.max(1, contentWidth - stateWidth - gap);
        title.measure(MeasureSpec.makeMeasureSpec(titleWidth, MeasureSpec.EXACTLY), natural);
        int height = title.getMeasuredHeight();
        if (state != null) {
            ((TextView) state).setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            state.measure(
                    MeasureSpec.makeMeasureSpec(
                            stacked ? contentWidth : stateWidth,
                            stacked ? MeasureSpec.AT_MOST : MeasureSpec.EXACTLY),
                    natural);
            height =
                    stacked
                            ? height + dp(4) + state.getMeasuredHeight()
                            : Math.max(height, state.getMeasuredHeight());
        }
        height = Math.max(arrow.getMeasuredHeight(), height) + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(width, resolveSize(Math.max(dp(54), height), heightSpec));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        if (getChildCount() < 2) {
            super.onLayout(changed, left, top, right, bottom);
            return;
        }
        View title = getChildAt(0), arrow = getChildAt(getChildCount() - 1);
        View state = getChildCount() == 3 ? getChildAt(1) : null;
        int height = bottom - top, x = getPaddingLeft();
        int arrowLeft = right - left - getPaddingRight() - arrowWidth;
        int arrowTop = (height - arrow.getMeasuredHeight()) / 2;
        arrow.layout(
                arrowLeft, arrowTop, arrowLeft + arrowWidth, arrowTop + arrow.getMeasuredHeight());
        int textHeight = title.getMeasuredHeight();
        if (stacked && state != null) textHeight += dp(4) + state.getMeasuredHeight();
        int y = (height - textHeight) / 2;
        title.layout(x, y, x + title.getMeasuredWidth(), y + title.getMeasuredHeight());
        if (state != null) {
            int stateTop =
                    stacked
                            ? y + title.getMeasuredHeight() + dp(4)
                            : (height - state.getMeasuredHeight()) / 2;
            int stateRight = arrowLeft - gap;
            state.layout(
                    stateRight - state.getMeasuredWidth(),
                    stateTop,
                    stateRight,
                    stateTop + state.getMeasuredHeight());
        }
    }

    @Override
    public boolean performClick() {
        long now = SystemClock.uptimeMillis();
        if (lastClick >= 0 && now - lastClick < 300) return true;
        lastClick = now;
        return super.performClick();
    }
}
