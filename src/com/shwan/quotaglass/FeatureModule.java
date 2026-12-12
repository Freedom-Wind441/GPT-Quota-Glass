package com.shwan.quotaglass;

/**
 * Compile-time extension contract. Implementations hold no Activity/View or account credentials.
 */
public interface FeatureModule {

    enum Placement {
        DISPLAY,
        UPDATES,
        ACCOUNT
    }

    String id();

    int route();

    String title();

    default String title(DeviceProfile device) {
        return title();
    }

    Placement placement();

    default boolean available(DeviceProfile device) {
        return true;
    }

    default String enabledPreference() {
        return "";
    }

    void settings(FeatureUi ui);

    default void onboarding(FeatureUi ui) {}
}
