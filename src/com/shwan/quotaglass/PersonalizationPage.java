package com.shwan.quotaglass;

import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;

/** Appearance layout and state binding. Mutation and publication belong to SettingsController. */
final class PersonalizationPage extends LinearLayout {

    private final MainActivity activity;

    private final GlassSegmentedControl night, adaptation;
    private final SettingsReveal automatic, manual, liquid;
    private final TextView actual, transparency;

    private final RadioGroup materials;

    private final LiquidSlider slider;

    private boolean binding;

    PersonalizationPage(MainActivity activity, SettingsController controller) {
        super(activity);
        this.activity = activity;
        setOrientation(VERTICAL);
        heading("明暗外观");
        night =
                new GlassSegmentedControl(
                        activity,
                        new String[] {"跟随系统", "浅色", "深色"},
                        activity.prefs().getInt(PreferenceKeys.THEME_MODE, 0),
                        n -> {
                            if (!active()) return false;
                            controller.night(n);
                            return true;
                        });
        addView(night, new LayoutParams(-1, -2));
        heading("界面材质");
        adaptation =
                new GlassSegmentedControl(
                        activity,
                        new String[] {"自动", "自定义"},
                        AppearancePreferences.automatic(activity.prefs()) ? 0 : 1,
                        n -> {
                            if (!active()) return false;
                            controller.material(
                                    n == 0
                                            ? 0
                                            : AppearancePreferences.manual(activity.prefs()) + 1);
                            return true;
                        });
        addView(adaptation, new LayoutParams(-1, -2));
        automatic = new SettingsReveal(activity);
        actual = activity.text("", 15, activity.muted);
        actual.setPadding(0, activity.dp(12), 0, activity.dp(4));
        automatic.addView(actual);
        addView(automatic, new LayoutParams(-1, -2));
        manual = new SettingsReveal(activity);
        activity.chooseInline(
                manual,
                UiStyle.NAMES,
                AppearancePreferences.manual(activity.prefs()),
                n -> {
                    if (active()) controller.material(n + 1);
                });
        materials = (RadioGroup) manual.getChildAt(0);
        addView(manual, new LayoutParams(-1, -2));
        liquid = new SettingsReveal(activity);
        LinearLayout label = new LinearLayout(activity);
        label.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = activity.text("液态玻璃透明度", 17, activity.fg);
        label.addView(title, new LayoutParams(0, -2, 1));
        transparency = activity.text("", 15, activity.muted);
        label.addView(transparency);
        liquid.addView(label);
        slider = new LiquidSlider(activity);
        slider.setMax(100);
        slider.setContentDescription(UiStrings.t(activity, "液态玻璃透明度"));
        liquid.addView(slider, new LayoutParams(-1, activity.dp(64)));
        addView(liquid, new LayoutParams(-1, -2));
        slider.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {

                    public void onStartTrackingTouch(SeekBar bar) {}

                    public void onStopTrackingTouch(SeekBar bar) {
                        if (active()) activity.publish();
                    }

                    public void onProgressChanged(SeekBar bar, int value, boolean user) {
                        if (!binding && (user || slider.tracking) && active())
                            controller.transparency(value);
                    }
                });
        heading("主题颜色");
        addView(
                new ColorSourceRow(
                        activity,
                        true,
                        () -> {
                            if (active()) controller.dynamic();
                        }));
        int columns = getResources().getConfiguration().fontScale > 1.3f ? 2 : 3;
        for (int start = 0; start < ColorPreferences.SEEDS.length; start += columns) {
            LinearLayout row = new LinearLayout(activity);
            for (int i = start; i < Math.min(start + columns, ColorPreferences.SEEDS.length); i++) {
                final int seed = ColorPreferences.SEEDS[i];
                ColorChoice choice =
                        new ColorChoice(
                                activity,
                                ColorPreferences.NAMES[i],
                                seed,
                                false,
                                () -> {
                                    if (active()) controller.preset(seed);
                                });
                row.addView(choice, new LayoutParams(0, -2, 1));
            }
            addView(row, new LayoutParams(-1, -2));
        }
        addView(
                new ColorSourceRow(
                        activity,
                        false,
                        () -> {
                            if (active()) activity.colorDialog();
                        }));
        activity.row(
                this,
                "动画效果",
                InteractionMotion.NAMES[InteractionMotion.mode()],
                () -> {
                    if (!active()) return;
                    UiStyle.show(
                            activity.dialogBuilder()
                                    .setTitle("动画效果")
                                    .setSingleChoiceItems(
                                            InteractionMotion.NAMES,
                                            InteractionMotion.mode(),
                                            (d, n) -> {
                                                d.dismiss();
                                                controller.motion(n);
                                            })
                                    .setNegativeButton("取消", null));
                },
                "motion");
        activity.button(
                this,
                "恢复默认外观",
                () -> {
                    if (!active()) return;
                    UiStyle.show(
                            activity.dialogBuilder()
                                    .setTitle("恢复默认外观？")
                                    .setNegativeButton("取消", null)
                                    .setPositiveButton(
                                            "恢复", (d, w) -> controller.restoreAppearance()));
                });
        palette(activity.colors, false);
    }

    private boolean active() {
        return !binding
                && activity.inCurrent(this)
                && !activity.paging
                && activity.previewScroll == null;
    }

    private void heading(String name) {
        TextView label = activity.text(name, 17, activity.fg);
        label.setTypeface(UiStyle.typeface(activity, true));
        label.setPadding(0, activity.dp(22), 0, activity.dp(8));
        label.setAccessibilityHeading(true);
        addView(label);
    }

    void palette(ThemeColors colors, boolean animateLayout) {
        binding = true;
        try {
            boolean auto = AppearancePreferences.automatic(activity.prefs());
            night.selectValue(activity.prefs().getInt(PreferenceKeys.THEME_MODE, 0));
            adaptation.selectValue(auto ? 0 : 1);
            automatic.expanded(auto, animateLayout);
            manual.expanded(!auto, animateLayout);
            liquid.expanded(UiStyle.mode(activity) == 0, animateLayout);
            int material = AppearancePreferences.manual(activity.prefs());
            materials.check(materials.getChildAt(material).getId());
            AppearancePolicy.Config config = activity.appearanceState().config;
            String summary = UiStyle.NAMES[config.material];
            if (config.path == AppearancePolicy.CLEAR
                    || config.material == 0 && config.path != AppearancePolicy.LENS)
                summary += " · 兼容显示";
            actual.setText(UiStrings.t(activity, summary));
            int value = UiStyle.transparency(activity);
            if (!slider.tracking) slider.setProgress(value);
            transparency.setText(value + "%");
            slider.setStateDescription(value + "%");
            for (int i = 0; i < getChildCount(); i++)
                activity.updatePalette(
                        getChildAt(i),
                        colors,
                        new WidgetAppearance(colors.fill, UiStyle.mode(activity)));
            activity.refreshSettingsStates(this);
        } finally {
            binding = false;
        }
    }
}
