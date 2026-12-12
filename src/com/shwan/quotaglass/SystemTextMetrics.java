package com.shwan.quotaglass;

import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Editable;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.style.LineHeightSpan;
import android.widget.TextView;

/** Uses this device's default font rhythm, expanding only for ink actually on the line. */
final class SystemTextMetrics implements TextWatcher, LineHeightSpan.WithDensity {

    private final TextView view;

    private final Paint reference = new Paint();

    private final Paint.FontMetricsInt system = new Paint.FontMetricsInt();

    private final Rect ink = new Rect();

    private final Paint.FontMetricsInt line = new Paint.FontMetricsInt();

    private int style = -1;

    private Typeface defaultFace;

    private SystemTextMetrics(TextView view) {
        this.view = view;
    }

    static void bind(TextView view) {
        SystemTextMetrics binding = (SystemTextMetrics) view.getTag(R.id.system_text_metrics);
        if (UiStyle.fontMode(view.getContext()) == 1) {
            if (binding != null) {
                view.removeTextChangedListener(binding);
                if (view.getText() instanceof Spannable)
                    ((Spannable) view.getText()).removeSpan(binding);
                view.setTag(R.id.system_text_metrics, null);
            }
            return;
        }
        if (binding == null) {
            binding = new SystemTextMetrics(view);
            view.setTag(R.id.system_text_metrics, binding);
            view.addTextChangedListener(binding);
        }
        if (view.getText() instanceof Editable) binding.afterTextChanged((Editable) view.getText());
        else view.setText(wrap(view, view.getText()), TextView.BufferType.SPANNABLE);
    }

    static int lineHeight(TextView view) {
        SystemTextMetrics binding = (SystemTextMetrics) view.getTag(R.id.system_text_metrics);
        if (binding == null || UiStyle.fontMode(view.getContext()) == 1)
            return view.getLineHeight();
        binding.chooseHeight(
                view.getText(), 0, view.getText().length(), 0, 0, binding.line, view.getPaint());
        return Math.round(
                (binding.line.descent - binding.line.ascent) * view.getLineSpacingMultiplier()
                        + view.getLineSpacingExtra());
    }

    // Used by existing explicit StaticLayout measurements as well as the visible TextView.
    static CharSequence wrap(TextView view, CharSequence text) {
        if (UiStyle.fontMode(view.getContext()) == 1 || text.length() == 0) return text;
        SpannableString result = new SpannableString(text);
        for (SystemTextMetrics old : result.getSpans(0, result.length(), SystemTextMetrics.class))
            result.removeSpan(old);
        result.setSpan(
                new SystemTextMetrics(view), 0, result.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        return result;
    }

    @Override
    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {}

    @Override
    public void afterTextChanged(Editable text) {
        for (SystemTextMetrics old : text.getSpans(0, text.length(), SystemTextMetrics.class))
            if (old != this) text.removeSpan(old);
        text.removeSpan(this);
        if (text.length() > 0)
            text.setSpan(this, 0, text.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
    }

    @Override
    public void chooseHeight(
            CharSequence text,
            int start,
            int end,
            int spanStart,
            int vertical,
            Paint.FontMetricsInt metrics) {
        chooseHeight(text, start, end, spanStart, vertical, metrics, view.getPaint());
    }

    @Override
    public void chooseHeight(
            CharSequence text,
            int start,
            int end,
            int spanStart,
            int vertical,
            Paint.FontMetricsInt metrics,
            TextPaint paint) {
        if (UiStyle.fontMode(view.getContext()) == 1) return;
        reference.set(paint);
        int nextStyle =
                paint.getTypeface() == null ? Typeface.NORMAL : paint.getTypeface().getStyle();
        if (style != nextStyle) {
            style = nextStyle;
            defaultFace = Typeface.create(Typeface.DEFAULT, style);
        }
        reference.setTypeface(defaultFace);
        if (Build.VERSION.SDK_INT >= 33 && end > start)
            reference.getFontMetricsInt(
                    text, start, end - start, start, end - start, false, system);
        else reference.getFontMetricsInt(system);
        paint.getTextBounds(text, start, end, ink);
        metrics.ascent = Math.min(system.ascent, ink.top);
        metrics.descent = Math.max(system.descent, ink.bottom);
        metrics.top = Math.min(system.top, metrics.ascent);
        metrics.bottom = Math.max(system.bottom, metrics.descent);
        metrics.leading = system.leading;
    }
}
