package com.shwan.quotaglass;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.IntConsumer;

/** Page construction and local presentation. Navigation and lifecycle remain in the host. */
final class PageUi {

    static void chooseInline(
            MainActivity activityHost,
            LinearLayout parent,
            String[] options,
            int selected,
            IntConsumer change) {
        RadioGroup group = new RadioGroup(activityHost);
        group.setOrientation(RadioGroup.VERTICAL);
        for (int i = 0; i < options.length; i++) {
            RadioButton button = new RadioButton(activityHost);
            UiStyle.font(button);
            button.setText(UiStrings.t(activityHost, options[i]));
            button.setTextColor(activityHost.fg);
            button.setTextSize(17);
            button.setButtonTintList(
                    new ColorStateList(
                            new int[][] {new int[] {android.R.attr.state_checked}, new int[] {}},
                            new int[] {activityHost.accent, activityHost.muted}));
            button.setMinHeight(activityHost.dp(52));
            button.setPadding(
                    activityHost.dp(8), activityHost.dp(8), activityHost.dp(8), activityHost.dp(8));
            button.setTag(R.id.theme_text_role, "fg");
            button.setTag("theme:choice");
            button.setBackground(activityHost.rowBackground(activityHost.colors, true));
            button.setId(View.generateViewId());
            button.setChecked(i == selected);
            button.setOnCheckedChangeListener(
                    (v, checked) -> {
                        v.setStateDescription(UiStrings.t(activityHost, checked ? "已选中" : "未选中"));
                        if (!InteractionMotion.enabled() || InteractionMotion.reduced())
                            v.jumpDrawablesToCurrentState();
                    });
            group.addView(button, new RadioGroup.LayoutParams(-1, -2));
            final int index = i;
            UiHaptics.bind(
                    button,
                    v -> {
                        change.accept(index);
                    });
        }
        parent.addView(group, new LinearLayout.LayoutParams(-1, -2));
    }

    static void group(MainActivity activityHost, String name, String help) {
        TextView heading = activityHost.text(name, 18, activityHost.fg);
        heading.setTypeface(UiStyle.typeface(activityHost, true));
        heading.setPadding(0, activityHost.dp(20), 0, activityHost.dp(4));
        activityHost.page.addView(heading);
        if (!help.isEmpty())
            activityHost.page.addView(activityHost.text(help, 14, activityHost.muted));
    }

    static void sharedSelection(MainActivity activityHost) {
        activityHost.row(
                activityHost.page,
                "第一项额度",
                Store.shortTitle(Store.scope(activityHost)),
                () -> activityHost.chooseScope(false));
        activityHost.row(
                activityHost.page,
                "第二项额度",
                Store.shortTitle(Store.second(activityHost)),
                () -> activityHost.chooseScope(true));
        activityHost.page.addView(activityHost.text("用于额度首页与展示内容", 14, activityHost.muted));
    }

    static String enabledSummary(MainActivity activityHost, String key) {
        return Store.p(activityHost).getBoolean(key, false) ? "已开启" : "已关闭";
    }

    static void surfacePermission(MainActivity activityHost) {
        if (!activityHost.notificationAllowed())
            activityHost.row(
                    activityHost.page,
                    "通知权限",
                    "需要授权",
                    () ->
                            activityHost.startActivity(
                                    new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                            .putExtra(
                                                    Settings.EXTRA_APP_PACKAGE,
                                                    activityHost.getPackageName())));
    }

    static void remindersPage(MainActivity activityHost) {
        SettingsPages.notifications(activityHost);
    }

    static int dp(MainActivity activityHost, int n) {
        return Math.round(n * activityHost.getResources().getDisplayMetrics().density);
    }

    static TextView text(MainActivity activityHost, String s, int size, int color) {
        return activityHost.styledText(new TextView(activityHost), s, size, color);
    }

    static TextView glassText(MainActivity activityHost, String s, int size, int color) {
        return activityHost.styledText(new GlassText(activityHost), s, size, color);
    }

    static TextView styledText(
            MainActivity activityHost, TextView t, String s, int size, int color) {
        t.setText(UiStrings.t(activityHost, s));
        UiStyle.font(t);
        t.setTextSize(size);
        t.setTextColor(color);
        if (color == activityHost.accent) t.setTag("theme:accent");
        t.setTag(
                R.id.theme_text_role,
                color == activityHost.fg ? "fg" : color == activityHost.muted ? "muted" : "accent");
        t.setPadding(0, activityHost.dp(4), 0, activityHost.dp(4));
        t.setFontFeatureSettings("tnum");
        return t;
    }

    static LinearLayout block(MainActivity activityHost) {
        LinearLayout b = new LinearLayout(activityHost);
        b.setOrientation(1);
        b.setPadding(0, activityHost.dp(14), 0, activityHost.dp(14));
        activityHost.page.addView(b, new LinearLayout.LayoutParams(-1, -2));
        return b;
    }

    static void divider(MainActivity activityHost, LinearLayout b) {
        View v = new View(activityHost);
        v.setBackgroundColor(activityHost.dark ? 0xff303034 : 0xffe9e9ed);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, activityHost.dp(1));
        p.topMargin = activityHost.dp(10);
        b.addView(v, p);
    }

    static void button(MainActivity activityHost, LinearLayout b, String label, Runnable task) {
        activityHost.button(b, label, task, false);
    }

    static void button(
            MainActivity activityHost, LinearLayout b, String label, Runnable task, boolean plain) {
        TextView t = activityHost.glassText(label, plain ? 14 : 16, activityHost.accent);
        t.setGravity(Gravity.CENTER);
        t.setFocusable(true);
        t.setAccessibilityDelegate(
                new View.AccessibilityDelegate() {

                    @Override
                    public void onInitializeAccessibilityNodeInfo(
                            View view, AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(view, info);
                        info.setClassName("android.widget.Button");
                    }
                });
        t.setMinHeight(activityHost.dp(48));
        if (plain) UiStyle.textAction(t);
        else GlassMaterial.attach(t, GlassMaterial.Role.FLOATING, 24);
        if (plain)
            t.setPadding(
                    activityHost.dp(10),
                    activityHost.dp(8),
                    activityHost.dp(10),
                    activityHost.dp(8));
        b.addView(t, new LinearLayout.LayoutParams(plain ? -2 : -1, -2));
        t.setTag("theme:button");
        UiStyle.touch(t);
        UiHaptics.bind(
                t,
                v -> {
                    task.run();
                });
    }

    static void primary(MainActivity activityHost, LinearLayout b, String label, Runnable task) {
        activityHost.button(b, label, task);
        TextView t = (TextView) b.getChildAt(b.getChildCount() - 1);
        t.setTag("theme:primary");
        t.setTextColor(UiStyle.buttonText(activityHost, activityHost.colors));
        t.setTypeface(UiStyle.typeface(activityHost, true));
        GlassMaterial.attach(t, GlassMaterial.Role.BUTTON, 28);
    }

    static void homePrimary(
            MainActivity activityHost, LinearLayout b, String label, Runnable task) {
        activityHost.primary(b, label, task);
        TextView view = (TextView) b.getChildAt(b.getChildCount() - 1);
        view.setTag(R.id.home_button, Boolean.TRUE);
        view.setTextColor(UiStyle.homeButtonText(activityHost.colors));
        GlassMaterial.attach(view, GlassMaterial.Role.HOME_BUTTON, 28);
    }

    static void row(
            MainActivity activityHost, LinearLayout b, String label, String value, Runnable task) {
        activityHost.row(b, label, value, task, null);
    }

    static void settingsRow(MainActivity activityHost, String label, String key, Runnable task) {
        activityHost.row(activityHost.page, label, activityHost.settingState(key), task, key);
    }

    static void row(
            MainActivity activityHost,
            LinearLayout b,
            String label,
            String value,
            Runnable task,
            String stateKey) {
        boolean compact = stateKey != null;
        LinearLayout line =
                compact
                        ? new AdaptiveSettingsRow(activityHost, stateKey)
                        : new LinearLayout(activityHost);
        line.setOrientation(0);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, activityHost.dp(compact ? 8 : 10), 0, activityHost.dp(compact ? 8 : 10));
        line.setMinimumHeight(activityHost.dp(compact ? 54 : 60));
        LinearLayout copy = new LinearLayout(activityHost);
        copy.setOrientation(1);
        TextView name = activityHost.text(label, 17, activityHost.fg);
        if (compact) {
            name.setPadding(0, 0, 0, 0);
            name.setIncludeFontPadding(true);
        }
        copy.addView(name, new LinearLayout.LayoutParams(-1, -2));
        TextView state = value.isEmpty() ? null : activityHost.text(value, 14, activityHost.muted);
        if (!compact && state != null) copy.addView(state, new LinearLayout.LayoutParams(-1, -2));
        line.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        if (compact && state != null) {
            state.setPadding(0, 0, 0, 0);
            state.setIncludeFontPadding(true);
            line.addView(state, new LinearLayout.LayoutParams(-2, -2));
        }
        TextView arrow = activityHost.text("›", 22, activityHost.muted);
        if (compact) {
            arrow.setTextSize(TypedValue.COMPLEX_UNIT_PX, activityHost.dp(18));
            arrow.setPadding(0, 0, 0, 0);
        }
        arrow.setGravity(Gravity.CENTER);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        line.addView(arrow, new LinearLayout.LayoutParams(activityHost.dp(compact ? 18 : 32), -2));
        line.setBackground(activityHost.rowBackground(activityHost.colors, compact));
        if (compact) line.setPadding(0, activityHost.dp(8), 0, activityHost.dp(8));
        line.setTag("theme:row");
        line.setContentDescription(UiStrings.t(activityHost, label + "，" + value));
        line.setFocusable(true);
        UiStyle.touch(line);
        UiHaptics.bind(
                line,
                v -> {
                    if (!compact
                            || !activityHost.paging
                                    && activityHost.previewScroll == null
                                    && activityHost.inCurrent(line)) task.run();
                });
        if (compact) PressMotion.install(line, 1.012f);
        b.addView(line);
        if (!compact) activityHost.divider(b);
    }

    static void toggle(
            MainActivity activityHost,
            LinearLayout b,
            String label,
            boolean checked,
            CompoundButton.OnCheckedChangeListener listener) {
        Switch sw = new LiquidSwitch(activityHost);
        UiStyle.font(sw);
        sw.setText(UiStrings.t(activityHost, label));
        sw.setTextSize(17);
        sw.setTextColor(activityHost.fg);
        sw.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        sw.setPadding(0, 0, 0, 0);
        sw.setMinHeight(activityHost.dp(56));
        sw.setChecked(checked);
        sw.setStateDescription(UiStrings.t(activityHost, checked ? "已开启" : "已关闭"));
        sw.setThumbTintList(
                new ColorStateList(
                        new int[][] {new int[] {android.R.attr.state_checked}, new int[] {}},
                        new int[] {
                            activityHost.colors.fill, activityHost.dark ? 0xffaaaaaa : 0xffc9c9ce
                        }));
        sw.setTrackTintList(UiStyle.switchTrack(activityHost.colors));
        b.addView(sw, new LinearLayout.LayoutParams(-1, -2));
        sw.setOnCheckedChangeListener(
                (v, on) -> {
                    v.setStateDescription(UiStrings.t(activityHost, on ? "已开启" : "已关闭"));
                    listener.onCheckedChanged(v, on);
                });
    }

    static AlertDialog.Builder dialogBuilder(MainActivity activityHost) {
        return new LocalizedDialog(
                new ContextThemeWrapper(
                        activityHost.uiContext(),
                        activityHost.dark ? R.style.QuotaDialogDark : R.style.QuotaDialogLight));
    }

    static void info(MainActivity activityHost, String title, String message) {
        UiStyle.show(
                activityHost
                        .dialogBuilder()
                        .setTitle(title)
                        .setMessage(message)
                        .setPositiveButton("知道了", null));
    }

    static void refreshTheme(MainActivity activityHost, boolean animate) {
        if (activityHost.themeAnimator != null) {
            activityHost.themeAnimator.cancel();
            activityHost.themeAnimator = null;
        }
        final ThemeColors target = new ThemeColors(activityHost), from = activityHost.colors;
        activityHost.dark = ThemeColors.isDark(activityHost);
        UiStyle.systemBars(activityHost, activityHost.dark);
        activityHost.refreshAppearancePages(activityHost.currentScroll, animate);
        if (animate && InteractionMotion.enabled()) {
            final ValueAnimator motion = ValueAnimator.ofFloat(0, 1);
            activityHost.themeAnimator = motion;
            motion.setDuration(InteractionMotion.duration(InteractionMotion.FEEDBACK));
            motion.addUpdateListener(
                    a -> {
                        if (activityHost.themeAnimator == motion)
                            activityHost.applyThemePalette(
                                    ThemeColors.interpolate(
                                            from, target, (Float) a.getAnimatedValue()));
                    });
            motion.start();
        } else activityHost.applyThemePalette(target);
    }

    static void applyThemePalette(MainActivity activityHost, ThemeColors p) {
        activityHost.colors = p;
        activityHost.accent = p.accent;
        activityHost.card = p.card;
        activityHost.fg = p.fg;
        activityHost.muted = p.muted;
        UiStyle.systemBars(activityHost, ThemeColors.luminance(p.background) < .18);
        if (activityHost.screenRoot != null && activityHost.screenRoot.getChildCount() > 0)
            activityHost.screenRoot.getChildAt(0).setBackgroundColor(p.background);
        if (activityHost.contentHost != null) activityHost.contentHost.palette(p);
        if (activityHost.contentHost != null) {
            WidgetAppearance appearance = new WidgetAppearance(p.fill, UiStyle.mode(activityHost));
            for (int i = 0; i < activityHost.contentHost.getChildCount(); i++)
                activityHost.updatePalette(activityHost.contentHost.getChildAt(i), p, appearance);
        }
        if (activityHost.navigationDock != null) activityHost.navigationDock.palette(p);
        activityHost.renderedAppearanceKey = activityHost.settingsAppearance();
    }

    static void updatePalette(
            MainActivity activityHost, View v, ThemeColors palette, WidgetAppearance appearance) {
        if (v instanceof PersonalizationPage) {
            ((PersonalizationPage) v).palette(palette, false);
            return;
        }
        if (v instanceof ColorSourceRow) {
            ((ColorSourceRow) v).palette(palette);
            return;
        }
        if (v instanceof ChromeScrollView) ((ChromeScrollView) v).palette(palette);
        if (v instanceof GlassSegmentedControl) {
            ((GlassSegmentedControl) v).palette(palette);
            return;
        }
        if ("theme:settings-separator".equals(v.getTag()))
            v.setBackgroundColor(ThemeColors.blend(palette.background, palette.muted, .14f));
        if ("theme:automatic-material".equals(v.getTag()))
            v.setBackground(activityHost.bg(palette.card, 18));
        if (v instanceof QuotaRecordsPage) ((QuotaRecordsPage) v).palette(palette);
        if (v instanceof QuotaHistoryChart) ((QuotaHistoryChart) v).palette(palette);
        if (v instanceof QuotaAnalysisPage) ((QuotaAnalysisPage) v).palette(palette);
        if (v instanceof QuotaAnalysisChart) ((QuotaAnalysisChart) v).palette(palette);
        if ("theme:analysis-divider".equals(v.getTag()))
            v.setBackgroundColor(ThemeColors.blend(palette.card, palette.muted, .15f));
        if (v instanceof ThemeSample) {
            ((ThemeSample) v).palette(palette, UiStyle.mode(activityHost));
            return;
        }
        if (v instanceof ColorChoice) {
            ColorChoice c = (ColorChoice) v;
            c.update(ColorPreferences.manual(activityHost.prefs()), palette);
            return;
        }
        if ("theme:choice".equals(v.getTag()) && !UiStyle.updateRipple(v, palette.tint))
            v.setBackground(activityHost.rowBackground(palette, true));
        if (v instanceof RadioButton)
            ((RadioButton) v)
                    .setButtonTintList(
                            new ColorStateList(
                                    new int[][] {
                                        new int[] {android.R.attr.state_checked}, new int[] {}
                                    },
                                    new int[] {palette.accent, palette.muted}));
        if (v instanceof WidgetPreview) {
            ((WidgetPreview) v).appearance(appearance);
            return;
        }
        Object role = v.getTag();
        if ("theme:card".equals(role)) GlassMaterial.palette(v, palette);
        if ("theme:row".equals(role)) {
            boolean compact = v instanceof AdaptiveSettingsRow;
            if (!UiStyle.updateRipple(v, palette.tint))
                v.setBackground(activityHost.rowBackground(palette, compact));
            if (compact) v.setPadding(0, activityHost.dp(8), 0, activityHost.dp(8));
        }
        if (v instanceof TextView) {
            Object textRole = v.getTag(R.id.theme_text_role);
            if ("fg".equals(textRole) || "theme:fg".equals(role))
                ((TextView) v).setTextColor(palette.fg);
            else if ("muted".equals(textRole) || "theme:muted".equals(role))
                ((TextView) v).setTextColor(palette.muted);
        }
        if (v instanceof TextView && ("theme:accent".equals(role) || "theme:button".equals(role)))
            ((TextView) v).setTextColor(palette.accent);
        UiStyle.textActionPalette(v);
        if ("theme:destructive".equals(role)) ((TextView) v).setTextColor(0xffffffff);
        if ("theme:primary".equals(role)) {
            ((TextView) v)
                    .setTextColor(
                            Boolean.TRUE.equals(v.getTag(R.id.home_button))
                                    ? UiStyle.homeButtonText(palette)
                                    : UiStyle.buttonText(activityHost, palette));
            GlassMaterial.palette(v, palette);
        }
        if ("theme:button-foreground".equals(role))
            ((TextView) v).setTextColor(UiStyle.buttonForeground(activityHost, palette));
        if ("theme:button-icon".equals(role))
            ((ImageView) v).setColorFilter(UiStyle.buttonForeground(activityHost, palette));
        if ("theme:home-foreground".equals(role)) ((TextView) v).setTextColor(Color.WHITE);
        if ("theme:home-icon".equals(role)) ((ImageView) v).setColorFilter(Color.WHITE);
        if (v instanceof Switch)
            ((Switch) v)
                    .setThumbTintList(
                            new ColorStateList(
                                    new int[][] {
                                        new int[] {android.R.attr.state_checked}, new int[] {}
                                    },
                                    new int[] {
                                        palette.fill, activityHost.dark ? 0xffaaaaaa : 0xffc9c9ce
                                    }));
        if (v instanceof Switch) ((Switch) v).setTrackTintList(UiStyle.switchTrack(palette));
        if (v instanceof QuotaMeter) ((QuotaMeter) v).palette(palette);
        if (v instanceof LiquidSlider) ((LiquidSlider) v).palette(palette);
        if (v instanceof LiquidSwitch) ((LiquidSwitch) v).palette(palette);
        GlassMaterial.palette(v, palette);
        if (v instanceof QuotaRing) ((QuotaRing) v).palette(palette);
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++)
                activityHost.updatePalette(group.getChildAt(i), palette, appearance);
        }
    }
}
