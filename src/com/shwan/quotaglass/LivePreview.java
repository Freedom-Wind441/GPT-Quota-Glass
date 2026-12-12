package com.shwan.quotaglass;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.shwan.quotaglass.core.QuotaSnapshot;

import java.util.Arrays;

/** App-styled content preview. The platform adapter owns the actual system presentation. */
final class LivePreview extends LinearLayout
        implements SharedPreferences.OnSharedPreferenceChangeListener, InteractionMotion.Owner {

    final TextView title, state;

    final GlassLayout card;

    LinearLayout rendered;

    String fingerprint;

    final Runnable refresh = () -> update();

    LivePreview(Context c) {
        super(c);
        setOrientation(VERTICAL);
        title = line(UiStrings.t(c, "内容预览"), 17, true);
        title.setPadding(0, dp(20), 0, dp(8));
        title.setAccessibilityHeading(true);
        addView(title);
        card = new GlassLayout(c);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setTag("theme:card");
        GlassMaterial.attach(card, GlassMaterial.Role.CARD, 22);
        LayoutParams spacing = new LayoutParams(-1, -2);
        spacing.bottomMargin = dp(12);
        addView(card, spacing);
        state = line("", 12, false);
        card.addView(state);
        finishMotion();
    }

    private int dp(int value) {
        return UiStyle.dp(getContext(), value);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Store.p(getContext()).registerOnSharedPreferenceChangeListener(this);
        update();
    }

    @Override
    protected void onDetachedFromWindow() {
        Store.p(getContext()).unregisterOnSharedPreferenceChangeListener(this);
        removeCallbacks(refresh);
        super.onDetachedFromWindow();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        removeCallbacks(refresh);
        post(refresh);
    }

    public void finishMotion() {
        setLayoutTransition(null);
    }

    private TextView line(String text, int size, boolean bold) {
        TextView view = new TextView(getContext());
        UiStyle.font(view);
        view.setText(text);
        view.setTextSize(size);
        view.setTypeface(UiStyle.typeface(getContext(), bold));
        SystemTextMetrics.bind(view);
        ThemeColors colors = new ThemeColors(getContext());
        view.setTextColor(bold ? colors.fg : colors.muted);
        view.setTag(R.id.theme_text_role, bold ? "fg" : "muted");
        view.setFontFeatureSettings("tnum");
        return view;
    }

    void update() {
        Context c = getContext();
        Store.frame(c, () -> updateFrame(c));
    }

    void updateFrame(Context c) {
        LiveContent data = new LiveContent(c, false);
        String next =
                Arrays.toString(data.scopes)
                        + "\n"
                        + data.expanded()
                        + "\n"
                        + ThemeColors.fingerprint(c)
                        + ":"
                        + UiStyle.fontMode(c)
                        + ":"
                        + UiStyle.mode(c)
                        + ":"
                        + UiStyle.transparency(c);
        for (int scope : data.scopes) {
            QuotaSnapshot.Period period = data.period(scope);
            next += ":" + period.remaining + ":" + period.observedAtMillis;
        }
        if (next.equals(fingerprint)) return;
        ThemeColors colors = new ThemeColors(c);
        LinearLayout replacement = new LinearLayout(c);
        replacement.setOrientation(VERTICAL);
        for (int i = 0; i < data.scopes.length; i++) {
            int scope = data.scopes[i];
            LinearLayout item = new LinearLayout(c);
            item.setOrientation(VERTICAL);
            LayoutParams spacing = new LayoutParams(-1, -2);
            if (i > 0) spacing.topMargin = dp(16);
            replacement.addView(item, spacing);
            item.addView(line(data.row(scope), 17, true));
            QuotaMeter meter = new QuotaMeter(c, scope, colors);
            LayoutParams bar = new LayoutParams(-1, dp(6));
            bar.topMargin = dp(8);
            bar.bottomMargin = dp(8);
            item.addView(meter, bar);
            item.addView(line(data.reset(scope), 12, false));
            item.addView(line(data.freshness(scope), 12, false));
        }
        // Build before replacing: no blank intermediate preview during preference updates.
        card.addView(replacement, new LayoutParams(-1, -2));
        if (rendered != null) card.removeView(rendered);
        rendered = replacement;
        state.setText(data.status());
        state.setVisibility(
                data.snapshot.error == QuotaSnapshot.Error.NONE ? View.GONE : View.VISIBLE);
        state.setPadding(0, 0, 0, dp(8));
        GlassMaterial.palette(card, colors);
        card.setContentDescription(data.expanded());
        fingerprint = next;
    }
}
