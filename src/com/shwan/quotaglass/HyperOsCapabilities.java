package com.shwan.quotaglass;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One background probe; never blocks notification publication or retains an Activity. Null is
 * unknown, false is explicitly denied. No account or quota state is written.
 */
final class HyperOsCapabilities {

    static final class State {

        final int protocol;

        final Boolean island, permission;

        State(int protocol, Boolean island, Boolean permission) {
            this.protocol = protocol;
            this.island = island;
            this.permission = permission;
        }

        boolean focus() {
            return (protocol == 2 || protocol == 3) && Boolean.TRUE.equals(permission);
        }

        boolean island() {
            return protocol == 3 && Boolean.TRUE.equals(island) && focus();
        }
    }

    private static volatile State state = new State(0, null, null);

    private static final Map<Integer, Runnable> pending = new HashMap<>();

    static void whenReady(Context c, int id, Runnable callback) {
        synchronized (HyperOsCapabilities.class) {
            current(c);
            if (running) pending.put(id, callback);
            else new Handler(Looper.getMainLooper()).post(callback);
        }
    }

    private static long checkedAt;

    private static boolean running;

    static synchronized State current(Context context) {
        long now = SystemClock.elapsedRealtime();
        if (!running && (checkedAt == 0 || now - checkedAt >= 30000)) {
            running = true;
            Context app = context.getApplicationContext();
            new Thread(() -> probe(app), "quota-hyperos-capabilities").start();
        }
        // Expired permission evidence must not authorize while a refresh is pending.
        return checkedAt != 0 && now - checkedAt < 30000 ? state : new State(0, null, null);
    }

    private static void probe(Context c) {
        int protocol = 0;
        Boolean island = null, permission = null;
        try {
            protocol =
                    Settings.System.getInt(
                            c.getContentResolver(), "notification_focus_protocol", 0);
        } catch (RuntimeException unavailable) {
            Diagnostics.failure("HyperOsCapabilities-fallback", unavailable);
            /* preserve unknown */
        }
        String raw = DeviceCapabilities.property("persist.sys.feature.island");
        if ("true".equalsIgnoreCase(raw) || "1".equals(raw)) island = true;
        else if ("false".equalsIgnoreCase(raw) || "0".equals(raw)) island = false;
        try {
            Bundle input = new Bundle();
            input.putString("package", c.getPackageName());
            Bundle reply =
                    c.getContentResolver()
                            .call(
                                    Uri.parse("content://miui.statusbar.notification.public"),
                                    "canShowFocus",
                                    null,
                                    input);
            if (reply != null && reply.containsKey("canShowFocus"))
                permission = reply.getBoolean("canShowFocus");
        } catch (RuntimeException unavailable) {
            Diagnostics.failure("HyperOsCapabilities-fallback", unavailable);
            /* unsupported provider is not an explicit denial */
        }
        List<Runnable> callbacks;
        synchronized (HyperOsCapabilities.class) {
            state = new State(protocol, island, permission);
            checkedAt = SystemClock.elapsedRealtime();
            running = false;
            callbacks = new ArrayList<>(pending.values());
            pending.clear();
        }
        for (Runnable callback : callbacks) new Handler(Looper.getMainLooper()).post(callback);
    }

    private HyperOsCapabilities() {}
}
