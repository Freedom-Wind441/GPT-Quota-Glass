package com.shwan.quotaglass;

import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Bounded background ROM probe per process. No hidden API, root, shell, identifier or network. */
public final class DeviceCapabilities {

    static final String[] KEYS = {
        "ro.build.version.oplusrom",
        "ro.build.version.opporom",
        "ro.vendor.oplus.regionmark",
        "ro.rom.version",
        "ro.oxygen.version",
        "ro.build.version.oxygen",
        "ro.build.version.realmeui",
        "ro.lineage.version",
        "ro.mi.os.version.name"
    };

    private static volatile DeviceProfile profile = unresolved();

    private static volatile String probeStatus = "pending";

    private static boolean started;

    private static final List<WeakReference<Runnable>> listeners = new ArrayList<>();

    public static DeviceProfile current() {
        start();
        return profile;
    }

    public static synchronized void start() {
        if (started) return;
        started = true;
        new Thread(
                        () -> {
                            Map<String, String> values = new HashMap<>();
                            // A missing optional property must not veto independently verified ROM
                            // evidence.
                            // Retry only failed reads once; successful empty reads are valid absent
                            // properties.
                            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(6);
                            for (int pass = 0; pass < 2; pass++) {
                                for (String key : KEYS) {
                                    if (values.containsKey(key)) continue;
                                    if (System.nanoTime() >= deadline
                                            || Thread.currentThread().isInterrupted()) break;
                                    String value = property(key);
                                    if (value != null) values.put(key, value);
                                }
                                if (values.size() == KEYS.length) break;
                            }
                            DeviceProfile next = values.isEmpty() ? unresolved() : resolve(values),
                                    previous = profile;
                            probeStatus =
                                    (values.size() == KEYS.length ? "complete" : "partial")
                                            + " "
                                            + values.size()
                                            + "/"
                                            + KEYS.length;
                            profile = next;
                            if (previous.system != next.system
                                    || !previous.systemVersion.equals(next.systemVersion))
                                new Handler(Looper.getMainLooper())
                                        .post(DeviceCapabilities::notifyListeners);
                        },
                        "quota-device-profile")
                .start();
    }

    private static DeviceProfile resolve(Map<String, String> values) {
        return DeviceProfile.resolve(
                Build.BRAND,
                Build.MANUFACTURER,
                Build.MODEL,
                Build.DISPLAY,
                Build.VERSION.SDK_INT,
                values);
    }

    private static DeviceProfile unresolved() {
        return DeviceProfile.unresolved(
                Build.BRAND, Build.MANUFACTURER, Build.MODEL, Build.DISPLAY, Build.VERSION.SDK_INT);
    }

    static String property(String key) {
        Process process = null;
        try {
            // SELinux/getprop diagnostics can contain ROM property names. Never parse stderr.
            process =
                    new ProcessBuilder("/system/bin/getprop", key)
                            .redirectError(new File("/dev/null"))
                            .start();
            if (!process.waitFor(500, TimeUnit.MILLISECONDS) || process.exitValue() != 0)
                return null;
            try (InputStream in = process.getInputStream()) {
                byte[] bytes = new byte[256];
                int size = in.read(bytes);
                return size == bytes.length
                        ? null
                        : size <= 0 ? "" : new String(bytes, 0, size, "UTF-8").trim();
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return null;
        } catch (IOException | SecurityException unavailable) {
            return null;
        } finally {
            if (process != null) process.destroy();
        }
    }

    /** Non-sensitive transport summary for the existing explicit diagnostic export. */
    public static String diagnostic() {
        current();
        return "ROM probe=" + probeStatus;
    }

    static synchronized void observe(Runnable listener) {
        remove(listener);
        listeners.add(new WeakReference<>(listener));
        start();
    }

    static synchronized void remove(Runnable listener) {
        listeners.removeIf(ref -> ref.get() == null || ref.get() == listener);
    }

    private static void notifyListeners() {
        List<Runnable> active = new ArrayList<>();
        synchronized (DeviceCapabilities.class) {
            for (WeakReference<Runnable> ref : listeners) {
                Runnable listener = ref.get();
                if (listener != null) active.add(listener);
            }
        }
        for (Runnable listener : active) listener.run();
    }

    private DeviceCapabilities() {}
}
