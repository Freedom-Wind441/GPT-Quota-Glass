package com.shwan.quotaglass;

/** Coordinates existing preferences and presentation effects; owns no quota state. */
final class SettingsController {

    final MainActivity activity;

    SettingsController(MainActivity activity) {
        this.activity = activity;
    }

    void material(int choice) {
        if (choice == AppearancePreferences.choice(activity.prefs())) return;
        AppearancePreferences.choose(activity.prefs(), choice);
        activity.appearanceState().refresh(false);
        activity.refreshTheme(true);
        activity.publish();
    }

    void night(int choice) {
        if (choice == activity.prefs().getInt(PreferenceKeys.THEME_MODE, 0)) return;
        activity.prefs().edit().putInt(PreferenceKeys.THEME_MODE, choice).apply();
        activity.refreshTheme(true);
        activity.publish();
    }

    void preset(int seed) {
        if (ColorPreferences.source(activity.prefs()) == ColorPreferences.PRESET
                && ColorPreferences.manual(activity.prefs()) == seed) return;
        ColorPreferences.choosePreset(activity.prefs(), seed);
        activity.refreshTheme(true);
        activity.publish();
    }

    void dynamic() {
        if (ColorPreferences.source(activity.prefs()) == ColorPreferences.DYNAMIC) return;
        ColorPreferences.chooseDynamic(activity.prefs());
        activity.refreshTheme(true);
        activity.publish();
    }

    void transparency(int value) {
        activity.prefs()
                .edit()
                .putInt(GlassTransparency.KEY, GlassTransparency.clamp(value))
                .apply();
        activity.refreshTheme(false);
    }

    void motion(int mode) {
        activity.prefs().edit().putInt(InteractionMotion.KEY, mode).apply();
        InteractionMotion.sync(activity);
        activity.settleNavigation();
        if (activity.themeAnimator != null) activity.themeAnimator.end();
        PressMotion.resetTree(activity.screenRoot);
        GlassTouch.cancelRoot(activity.screenRoot);
        InteractionMotion.finishTree(activity.screenRoot);
        activity.refreshSettingsStates(activity.currentScroll);
        activity.refreshTheme(false);
    }

    void restoreAppearance() {
        activity.prefs()
                .edit()
                .remove("theme_seed")
                .remove(PreferenceKeys.THEME_MODE)
                .remove("material")
                .remove(ColorPreferences.SOURCE)
                .remove(ColorPreferences.CUSTOM)
                .remove(GlassTransparency.KEY)
                .remove(InteractionMotion.KEY)
                .putBoolean(AppearancePreferences.AUTO, true)
                .putInt(AppearancePreferences.SCHEMA, 1)
                .apply();
        InteractionMotion.sync(activity);
        InteractionMotion.finishTree(activity.screenRoot);
        activity.appearanceState().refresh(false);
        activity.refreshTheme(true);
        activity.publish();
    }
}
