package com.shwan.quotaglass;

import com.shwan.quotaglass.core.QuotaSnapshot;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Host-rendered controls inherit fonts, language, material, motion and lifecycle guards. Call only
 * during module construction/on the UI thread. Preference keys retain their existing meaning.
 */
public interface FeatureUi {

    DeviceProfile device();

    String localized(String chinese, String english);

    void heading(String text);

    void note(String text);

    void action(String text, Runnable action);

    void link(String text, Runnable action);

    void toggle(String title, String key, boolean fallback, Consumer<Boolean> afterSave);

    void choice(String title, String key, String[] labels, int fallback, Runnable afterSave);

    void value(String title, Supplier<String> value);

    void quota(String surface);

    QuotaSnapshot snapshot();

    QuotaRevision revision();

    void refreshQuota();

    void publish();

    void notificationPermission();

    void info(String title, String message);

    /**
     * Existing display settings are a standard host-rendered quota surface, with stable route ids.
     */
    void displaySettings(int route);

    void pinWidget();

    default void platformSession(String id) {}
}
