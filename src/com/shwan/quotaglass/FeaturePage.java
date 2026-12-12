package com.shwan.quotaglass;

import android.content.SharedPreferences;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;

import com.shwan.quotaglass.core.PlatformSession;
import com.shwan.quotaglass.core.QuotaSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * The native UI adapter. A module supplies intent; this attached owner supplies appearance and
 * input.
 */
final class FeaturePage extends LinearLayout
        implements FeatureUi, SharedPreferences.OnSharedPreferenceChangeListener {

    private final MainActivity activity;

    private final FeatureModule module;

    private final DeviceProfile device;

    private final List<Runnable> bindings = new ArrayList<>();

    private boolean binding;

    private final Runnable refresh = this::bind;

    FeaturePage(MainActivity activity, FeatureModule module, boolean onboarding) {
        super(activity);
        this.activity = activity;
        this.module = module;
        device = DeviceCapabilities.current();
        setOrientation(VERTICAL);
        if (!module.available(DeviceCapabilities.current())) {
            setVisibility(GONE);
            return;
        }
        Store.frame(
                activity,
                () -> {
                    if (onboarding) module.onboarding(this);
                    else module.settings(this);
                });
    }

    public DeviceProfile device() {
        return device;
    }

    public String localized(String chinese, String english) {
        return UiStrings.english(activity) ? english : chinese;
    }

    private boolean active() {
        return isAttachedToWindow()
                && activity.inCurrent(this)
                && !activity.paging
                && activity.previewScroll == null
                && module.available(DeviceCapabilities.current());
    }

    public void heading(String text) {
        TextView title = activity.text(text, 17, activity.fg);
        title.setTypeface(UiStyle.typeface(activity, true));
        title.setPadding(0, activity.dp(20), 0, activity.dp(8));
        title.setAccessibilityHeading(true);
        addView(title);
    }

    public void note(String text) {
        addView(activity.text(text, 14, activity.muted));
    }

    public void action(String text, Runnable action) {
        activity.button(
                this,
                text,
                () -> {
                    if (active()) action.run();
                });
    }

    public void link(String text, Runnable action) {
        activity.row(
                this,
                text,
                "",
                () -> {
                    if (active()) action.run();
                },
                "");
    }

    public void toggle(String title, String key, boolean fallback, Consumer<Boolean> afterSave) {
        activity.toggle(
                this,
                title,
                activity.prefs().getBoolean(key, fallback),
                (view, on) -> {
                    if (binding || !active()) return;
                    activity.prefs().edit().putBoolean(key, on).apply();
                    if (afterSave != null) afterSave.accept(on);
                    if (on
                            && "flash".equals(key)
                            && device().system == DeviceProfile.SystemFamily.HYPER_OS)
                        HyperOsShizuku.request(activity);
                });
        View control = getChildAt(getChildCount() - 1);
        bindings.add(
                () -> {
                    if (control instanceof CompoundButton)
                        ((CompoundButton) control)
                                .setChecked(activity.prefs().getBoolean(key, fallback));
                });
    }

    public void choice(
            String title, String key, String[] labels, int fallback, Runnable afterSave) {
        if (labels.length == 0) throw new IllegalArgumentException("Empty choices");
        String[] copy = labels.clone();
        heading(title);
        IntSupplier selection =
                () ->
                        Math.max(
                                0,
                                Math.min(copy.length - 1, activity.prefs().getInt(key, fallback)));
        activity.chooseInline(
                this,
                copy,
                selection.getAsInt(),
                n -> {
                    if (!active() || n < 0 || n >= copy.length) return;
                    activity.prefs().edit().putInt(key, n).apply();
                    if (afterSave != null) afterSave.run();
                    bind();
                });
        RadioGroup choices = (RadioGroup) getChildAt(getChildCount() - 1);
        bindings.add(() -> choices.check(choices.getChildAt(selection.getAsInt()).getId()));
    }

    public void value(String title, Supplier<String> value) {
        heading(title);
        TextView text = activity.text("", 14, activity.muted);
        addView(text);
        Runnable update = () -> text.setText(UiStrings.t(activity, value.get()));
        bindings.add(update);
        update.run();
    }

    public void quota(String surface) {
        value("剩余额度", () -> Store.details(activity, surface));
    }

    public QuotaSnapshot snapshot() {
        return Store.snapshot(activity, System.currentTimeMillis());
    }

    public QuotaRevision revision() {
        return QuotaRevision.capture(activity);
    }

    public void refreshQuota() {
        if (active()) activity.query();
    }

    public void publish() {
        if (active()) activity.publish();
    }

    public void notificationPermission() {
        if (active() && !activity.notificationAllowed()) activity.permission();
    }

    public void info(String title, String message) {
        if (active()) activity.info(title, message);
    }

    public void platformSession(String id) {
        PlatformSession session = PlatformRegistry.session(activity, id);
        action("连接账户", session::login);
        action("刷新额度", session::read);
        action(
                "退出连接",
                () ->
                        UiStyle.show(
                                activity.dialogBuilder()
                                        .setTitle("退出账户？")
                                        .setNegativeButton("取消", null)
                                        .setPositiveButton(
                                                "退出",
                                                (dialog, which) -> {
                                                    if (active()) session.clear();
                                                })));
    }

    public void pinWidget() {
        if (active()) activity.pin();
    }

    public void displaySettings(int route) {
        if (route != module.route() || route < 5 || route > 7 || !AppFeatures.allowed(route))
            return;
        addView(new SettingsSurfacePage(activity, route), new LayoutParams(-1, -2));
    }

    void bind() {
        if (!active()) return;
        binding = true;
        try {
            Store.frame(
                    activity,
                    () -> {
                        for (Runnable update : bindings) update.run();
                    });
        } finally {
            binding = false;
        }
    }

    public void onSharedPreferenceChanged(SharedPreferences preferences, String key) {
        removeCallbacks(refresh);
        post(refresh);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        activity.prefs().registerOnSharedPreferenceChangeListener(this);
        bind();
    }

    @Override
    protected void onDetachedFromWindow() {
        activity.prefs().unregisterOnSharedPreferenceChangeListener(this);
        removeCallbacks(refresh);
        super.onDetachedFromWindow();
    }
}
