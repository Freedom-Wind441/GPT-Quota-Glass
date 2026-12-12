package com.shwan.quotaglass;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;

/**
 * A compiled-in ROM integration, not proof of delivery. Calls inherit the host's immutable frame.
 * Keep OS-specific SDKs and publishing here; never query, change quota state, or rewrite user
 * intent.
 */
public interface SystemSurfaceAdapter {

    String id();

    String title();

    boolean supports(DeviceProfile device);

    String explanation();

    /** Declare controls through the common host; do not reuse another ROM's preview implicitly. */
    void settings(FeatureUi ui);

    default void onboarding(FeatureUi ui) {
        ui.toggle(
                title(),
                "flash",
                false,
                on -> {
                    if (on) ui.notificationPermission();
                });
        ui.action(
                ui.localized(title() + "说明", "About " + title()),
                () -> ui.info(title(), explanation()));
    }

    void show(Context context, QuotaRevision revision, String notice);

    void refresh(Context context, QuotaRevision revision);

    void querying(Context context, QuotaRevision revision);

    void completed(Context context, QuotaRevision revision);

    /** A ROM may enrich the ordinary result instead of publishing a duplicate live card. */
    default boolean usesResultNotification() {
        return false;
    }

    default void decorateResult(
            Context context, QuotaRevision revision, Notification.Builder builder) {}

    /** Revision guard prevents a late end from canceling a newer account/result. */
    default void end(Context context, QuotaRevision revision) {
        revision.runIfCurrent(
                () ->
                        context.getSystemService(NotificationManager.class)
                                .cancel(SystemSurfaces.NOTIFICATION_ID));
    }

    String status(Context context);
}
