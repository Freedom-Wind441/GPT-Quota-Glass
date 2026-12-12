package com.shwan.quotaglass;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.shwan.quotaglass.repository.QuotaRepository;

import java.lang.ref.WeakReference;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Manual task ownership survives Activity recreation. */
final class UiQueryTask {

    static volatile boolean running;

    static WeakReference<MainActivity> observer = new WeakReference<>(null);

    static QuotaRepository.Receipt pendingResult;

    private static final ExecutorService WORKER =
            Executors.newSingleThreadExecutor(
                    work -> {
                        Thread thread = new Thread(work, "quota-manual");
                        thread.setDaemon(true);
                        return thread;
                    });

    static void attach(MainActivity activity) {
        observer = new WeakReference<>(activity);
        activity.querying = running;
        QuotaRepository.Receipt result;
        synchronized (Vault.class) {
            result = QueryState.current(activity, pendingResult) ? pendingResult : null;
            pendingResult = null;
        }
        if (result != null) activity.toast(FailureAdvice.message(result.snapshot.error));
    }

    static void updated(Context context, QuotaRepository.Receipt receipt) {
        new Handler(Looper.getMainLooper())
                .post(
                        () -> {
                            synchronized (Vault.class) {
                                if (!QueryState.current(context, receipt)) return;
                            }
                            MainActivity activity = observer.get();
                            if (usable(activity)) activity.refreshQuotaPresentation();
                        });
    }

    static void detach(MainActivity activity) {
        if (observer.get() == activity) observer.clear();
    }

    private static boolean usable(MainActivity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    static synchronized void start(Context context) {
        if (running) return;
        running = true;
        Context app = context.getApplicationContext();
        try {
            WORKER.execute(
                    () -> {
                        QuotaRepository.Receipt receipt = null;
                        boolean failed = false;
                        try {
                            receipt = QueryClient.queryManual(app, true);
                        } catch (RuntimeException error) {
                            failed = true;
                            Diagnostics.failure("manual-query", error);
                        } finally {
                            running = false;
                        }
                        final QuotaRepository.Receipt result = receipt;
                        final boolean unexpected = failed;
                        new Handler(Looper.getMainLooper())
                                .post(() -> complete(app, result, unexpected));
                    });
        } catch (RuntimeException error) {
            running = false;
            Diagnostics.failure("manual-dispatch", error);
            new Handler(Looper.getMainLooper()).post(() -> complete(app, null, true));
        }
    }

    private static void complete(Context app, QuotaRepository.Receipt result, boolean unexpected) {
        synchronized (Vault.class) {
            pendingResult = QueryState.current(app, result) ? result : null;
        }
        MainActivity activity = observer.get();
        if (!usable(activity)) return;
        attach(activity);
        if (result == null)
            activity.toast(unexpected ? "查询失败，请重试" : MonitorRuntime.manualWaitMessage(app));
        activity.refreshQuotaPresentation();
    }
}
