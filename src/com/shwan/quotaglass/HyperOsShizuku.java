package com.shwan.quotaglass;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

/**
 * Xiaomi-only, explicitly authorized Binder window. No root shell, UserService or account access.
 * Mechanism reference: IslandRecorder; implemented here against the system Binder contract.
 */
final class HyperOsShizuku {

    private static final String PREF = "quota_xmsf_recovery";

    private static final int CHAIN = 9, DENY = 2, REQUEST = 9443;

    private static final ExecutorService worker =
            Executors.newSingleThreadExecutor(
                    r -> {
                        Thread t = new Thread(r, "quota-xmsf");
                        t.setDaemon(true);
                        return t;
                    });

    private static final Map<Integer, Long> tickets = new HashMap<>();

    private static long serial;

    private static volatile String detail = "";

    private static boolean initialized;

    static boolean authorized() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    static void init(Context c) {
        final Context app = c.getApplicationContext();
        synchronized (HyperOsShizuku.class) {
            if (initialized) return;
            initialized = true;
        }
        try {
            Shizuku.addBinderReceivedListenerSticky(() -> worker.execute(() -> recover(app)));
            Shizuku.addRequestPermissionResultListener(
                    (code, result) -> {
                        if (code == REQUEST) {
                            detail = result == PackageManager.PERMISSION_GRANTED ? "已授权" : "未授权";
                            worker.execute(() -> recover(app));
                        }
                    });
        } catch (RuntimeException | LinkageError unavailable) {
            detail = "Shizuku不可用";
        }
    }

    static void request(Context c) {
        init(c);
        if (!Surfaces.permission(c)) {
            Toast.makeText(
                            c,
                            UiStrings.english(c)
                                    ? "Allow notifications first, then authorize Shizuku"
                                    : "请先允许通知，再授权 Shizuku",
                            Toast.LENGTH_LONG)
                    .show();
            return;
        }
        try {
            if (!Shizuku.pingBinder()) {
                Toast.makeText(
                                c,
                                UiStrings.english(c) ? "Start Shizuku first" : "请先安装并启动 Shizuku",
                                Toast.LENGTH_LONG)
                        .show();
                return;
            }
            if (!authorized()) Shizuku.requestPermission(REQUEST);
            else
                Toast.makeText(
                                c,
                                UiStrings.english(c) ? "Shizuku authorized" : "Shizuku 已授权",
                                Toast.LENGTH_SHORT)
                        .show();
        } catch (RuntimeException | LinkageError failure) {
            detail = failure.getClass().getSimpleName();
        }
    }

    static String status(Context c) {
        init(c);
        boolean pending = c.getSharedPreferences(PREF, 0).getBoolean("pending", false);
        return (authorized() ? "Shizuku: 已授权" : "Shizuku: 未运行或未授权")
                + (pending ? " · XMSF 待恢复" : "")
                + (detail.isEmpty() ? "" : " · " + detail);
    }

    static boolean submit(Context c, int id, Notification focus, QuotaRevision revision) {
        if (!authorized() || !focus.extras.containsKey("miui.focus.param")) return false;
        final Context app = c.getApplicationContext();
        init(app);
        final long ticket;
        synchronized (tickets) {
            ticket = ++serial;
            tickets.put(id, ticket);
        }
        worker.submit(
                () -> {
                    BooleanSupplier current =
                            () -> {
                                synchronized (tickets) {
                                    if (!Long.valueOf(ticket).equals(tickets.get(id))) return false;
                                }
                                return revision.isCurrent()
                                        && Store.p(app).getBoolean("flash", false)
                                        && SystemClock.elapsedRealtime()
                                                < focus.extras.getLong(HyperOsAdapter.UNTIL, 0);
                            };
                    if (!current.getAsBoolean()) return;
                    Backend backend = new Backend(app);
                    boolean accepted =
                            HyperOsValidationWindow.run(
                                    backend,
                                    current,
                                    () -> {
                                        final boolean[] sent = {false};
                                        revision.runIfCurrent(
                                                () -> {
                                                    if (!current.getAsBoolean()) return;
                                                    app.getSystemService(NotificationManager.class)
                                                            .notify(id, focus);
                                                    Surfaces.published(app, id);
                                                    HyperOsAdapter.publication(
                                                            app, focus, "SUBMITTED_SHIZUKU");
                                                    sent[0] = true;
                                                });
                                        if (!sent[0])
                                            throw new IllegalStateException(
                                                    "publication cancelled or failed");
                                    });
                    if (!accepted && current.getAsBoolean())
                        revision.runIfCurrent(
                                () -> {
                                    Notification ordinary = HyperOsAdapter.plain(app, focus);
                                    app.getSystemService(NotificationManager.class)
                                            .notify(id, ordinary);
                                    Surfaces.published(app, id);
                                    HyperOsAdapter.publication(app, ordinary, "SHIZUKU_FALLBACK");
                                });
                    synchronized (tickets) {
                        if (Long.valueOf(ticket).equals(tickets.get(id))) tickets.remove(id);
                    }
                });
        return true;
    }

    static void awaitPending() {
        if (!initialized
                || Thread.holdsLock(Vault.class)
                || Looper.myLooper() == Looper.getMainLooper()) return;
        try {
            worker.submit(() -> {}).get(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            detail = "校验任务尚未结束，请查看恢复状态";
        }
    }

    private static void recover(Context app) {
        if (authorized()) new Backend(app).restore();
    }

    static final class Backend implements HyperOsValidationWindow.Port {

        private final Context app;

        private final SharedPreferences recovery;

        private Object remote;

        Backend(Context app) {
            this.app = app;
            this.recovery = app.getSharedPreferences(PREF, 0);
        }

        private Object service() throws Exception {
            if (!authorized()) throw new SecurityException("Shizuku unavailable");
            if (remote == null) {
                IBinder binder = SystemServiceHelper.getSystemService(Context.CONNECTIVITY_SERVICE);
                if (binder == null) throw new IllegalStateException("connectivity unavailable");
                remote =
                        HiddenApiBypass.invoke(
                                Class.forName("android.net.IConnectivityManager$Stub"),
                                null,
                                "asInterface",
                                new ShizukuBinderWrapper(binder));
            }
            return remote;
        }

        private Object call(String name, Object... args) throws Exception {
            return HiddenApiBypass.invoke(
                    Class.forName("android.net.IConnectivityManager"), service(), name, args);
        }

        public boolean block() throws Exception {
            if (!restore()) return false;
            int uid = app.getPackageManager().getApplicationInfo("com.xiaomi.xmsf", 0).uid;
            int old = (Integer) call("getUidFirewallRule", CHAIN, uid);
            if (old == DENY) {
                detail = "XMSF 已受其他规则限制，未覆盖";
                return false;
            }
            Boolean chain = null;
            try {
                chain = (Boolean) call("getFirewallChainEnabled", CHAIN);
            } catch (Exception unavailable) {
                Diagnostics.failure("HyperOsShizuku-fallback", unavailable);
                /* upstream does not require this getter */
            }
            if (!recovery.edit()
                    .putInt("uid", uid)
                    .putInt("old_rule", old)
                    .putBoolean("chain_known", chain != null)
                    .putBoolean("old_chain", Boolean.TRUE.equals(chain))
                    .putBoolean("pending", true)
                    .commit()) return false;
            call("setFirewallChainEnabled", CHAIN, true);
            call("setUidFirewallRule", CHAIN, uid, DENY);
            if ((Integer) call("getUidFirewallRule", CHAIN, uid) != DENY)
                throw new IllegalStateException("rule readback failed");
            detail = "XMSF 校验窗口已建立";
            return true;
        }

        public boolean restore() {
            if (!recovery.getBoolean("pending", false)) return true;
            try {
                int uid = recovery.getInt("uid", -1), old = recovery.getInt("old_rule", 0);
                if (uid < 10000) return false;
                call("setUidFirewallRule", CHAIN, uid, old);
                if ((Integer) call("getUidFirewallRule", CHAIN, uid) != old) return false;
                if (recovery.getBoolean("chain_known", false))
                    call("setFirewallChainEnabled", CHAIN, recovery.getBoolean("old_chain", false));
                if (!recovery.edit().clear().commit()) return false;
                detail = "XMSF 规则已恢复";
                return true;
            } catch (Exception | LinkageError failed) {
                detail = "XMSF 待恢复：" + failed.getClass().getSimpleName();
                return false;
            }
        }

        public void pause(long ms) throws InterruptedException {
            Thread.sleep(ms);
        }
    }

    private HyperOsShizuku() {}
}
