package com.shwan.quotaglass;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;

import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;

/** One ROM adapter catalogue drives both user-facing names and actual publication eligibility. */
public final class SystemSurfaces {

    /** One system-surface notification slot, included in account cleanup. */
    public static final int NOTIFICATION_ID = Surfaces.LIVE;

    // Add a tested ROM adapter here. Recognition alone never registers an unsupported integration.
    private static final List<SystemSurfaceAdapter> ADAPTERS =
            Arrays.asList(new ColorOs(), new HyperOsAdapter());

    public static SystemSurfaceAdapter resolve(DeviceProfile device) {
        return resolve(device, ADAPTERS);
    }

    static SystemSurfaceAdapter resolve(DeviceProfile device, List<SystemSurfaceAdapter> adapters) {
        SystemSurfaceAdapter found = null;
        for (SystemSurfaceAdapter adapter : adapters)
            if (adapter.supports(device)) {
                // Ambiguous registrations never guess a system UI.
                if (found != null) return null;
                found = adapter;
            }
        return found;
    }

    public static boolean available() {
        return resolve(DeviceCapabilities.current()) != null;
    }

    public static String title() {
        SystemSurfaceAdapter adapter = resolve(DeviceCapabilities.current());
        return adapter == null ? "" : adapter.title();
    }

    private static void dispatch(
            Context c, BiConsumer<SystemSurfaceAdapter, QuotaRevision> operation) {
        Store.frame(
                c,
                () ->
                        Surfaces.attempt(
                                "system surface",
                                () -> {
                                    SystemSurfaceAdapter adapter =
                                            resolve(DeviceCapabilities.current());
                                    if (adapter == null) {
                                        c.getSystemService(NotificationManager.class)
                                                .cancel(NOTIFICATION_ID);
                                        return;
                                    }
                                    operation.accept(adapter, QuotaRevision.capture(c));
                                }));
    }

    static boolean usesResultNotification() {
        SystemSurfaceAdapter adapter = resolve(DeviceCapabilities.current());
        return adapter != null && adapter.usesResultNotification();
    }

    static void decorateResult(Context c, Notification.Builder builder) {
        dispatch(c, (a, r) -> a.decorateResult(c, r, builder));
    }

    public static void end(Context c) {
        dispatch(c, (a, r) -> a.end(c, r));
    }

    public static void show(Context c) {
        show(c, null);
    }

    public static void show(Context c, String notice) {
        dispatch(c, (a, r) -> a.show(c, r, notice));
    }

    public static void refresh(Context c) {
        dispatch(c, (a, r) -> a.refresh(c, r));
    }

    public static void querying(Context c) {
        dispatch(c, (a, r) -> a.querying(c, r));
    }

    public static void completed(Context c) {
        dispatch(c, (a, r) -> a.completed(c, r));
    }

    public static String status(Context c) {
        SystemSurfaceAdapter adapter = resolve(DeviceCapabilities.current());
        return adapter == null
                ? (UiStrings.english(c) ? "Standard notifications" : "普通通知")
                : adapter.status(c);
    }

    private static final class ColorOs implements SystemSurfaceAdapter {

        public String id() {
            return "coloros.fluid_cloud";
        }

        public String title() {
            return "流体云";
        }

        public boolean supports(DeviceProfile device) {
            return device.fluidCloudSupported();
        }

        public String explanation() {
            return "查询后请求展示8秒；是否展示由ColorOS决定。";
        }

        public void settings(FeatureUi ui) {
            ui.displaySettings(7);
        }

        public void show(Context c, QuotaRevision r, String notice) {
            r.runIfCurrent(() -> LiveCapsule.show(c, notice));
        }

        public void refresh(Context c, QuotaRevision r) {
            r.runIfCurrent(() -> LiveCapsule.refresh(c));
        }

        public void querying(Context c, QuotaRevision r) {
            r.runIfCurrent(() -> LiveCapsule.querying(c));
        }

        public void completed(Context c, QuotaRevision r) {
            r.runIfCurrent(() -> LiveCapsule.completed(c));
        }

        public String status(Context c) {
            return Surfaces.colorOsStatus(c);
        }
    }

    private SystemSurfaces() {}
}
