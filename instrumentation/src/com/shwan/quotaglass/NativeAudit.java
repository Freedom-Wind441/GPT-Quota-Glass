package com.shwan.quotaglass;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.LocaleManager;
import android.app.NotificationManager;
import android.app.job.JobScheduler;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.LocaleList;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.shwan.quotaglass.core.GeminiReading;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Runs only on an installed Android target. Does not log in or issue quota requests. */
public final class NativeAudit extends Instrumentation {
    private int checks;

    private void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }

    @Override
    public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    @Override
    public void onStart() {
        SharedPreferences preferences = getTargetContext().getSharedPreferences("quota", 0);
        Map<String, ?> previous = preferences.getAll();
        LocaleManager manager =
                Build.VERSION.SDK_INT >= 33
                        ? getTargetContext().getSystemService(LocaleManager.class)
                        : null;
        LocaleList locales = manager == null ? null : manager.getApplicationLocales();
        ArrayList<Activity> owned = new ArrayList<>();
        Map<String, byte[]> snapshots = new LinkedHashMap<>();
        String account = "native-audit@example.test";
        long now = System.currentTimeMillis();
        GeminiReading fixture =
                new GeminiReading(account, "Pro", 35d, null, now + 3_600_000, 0, now - 2_000);
        String history = "gemini-history-" + fixture.accountKey() + ".json";
        String[] files = {"gemini-current-v1.json", "gemini-usage-route-v1.txt", history};
        Bundle result = new Bundle();
        int outcome = Activity.RESULT_CANCELED;
        try {
            for (String name : files) {
                java.io.File file =
                        new java.io.File(getTargetContext().getNoBackupFilesDir(), name);
                snapshots.put(
                        name,
                        file.exists() ? java.nio.file.Files.readAllBytes(file.toPath()) : null);
            }
            SnapshotFile.write(getTargetContext(), "gemini-current-v1.json", "");
            SnapshotFile.write(getTargetContext(), history, "[]");
            GeminiStore.save(
                    getTargetContext(),
                    new GeminiReading(account, "Pro", 25d, null, now + 3_600_000, 0, now - 120_000),
                    "https://gemini.google.com/usage");
            GeminiStore.save(getTargetContext(), fixture, "https://gemini.google.com/usage");
            preferences
                    .edit()
                    .putBoolean("setup", true)
                    .putBoolean("poll", false)
                    .putBoolean("onboarding_v20", true)
                    .putBoolean("notify", true)
                    .putInt("gemini_widget_mode", 2)
                    .putInt(PreferenceKeys.LANGUAGE, 1)
                    .putInt(PreferenceKeys.THEME_MODE, 2)
                    .putString(PreferenceKeys.ACTIVE_PLATFORM, "gemini")
                    .commit();
            if (manager != null) manager.setApplicationLocales(new LocaleList(Locale.ENGLISH));
            MainActivity first =
                    (MainActivity)
                            startActivitySync(
                                    new Intent(getTargetContext(), MainActivity.class)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            owned.add(first);
            runOnMainSync(
                    () -> {
                        first.wizard = false;
                        first.render();
                        View root = first.screenRoot;
                        first.render();
                        check(first.screenRoot == root, "ordinary refresh retains window root");
                        check(
                                first.platforms.geminiReading != null
                                        && first.platforms.geminiReading.account.equals(account),
                                "native home uses published Gemini frame");
                        Map<Integer, QuotaRing.State> rings = new LinkedHashMap<>();
                        first.collectRings(first.currentScroll, rings);
                        check(
                                rings.get(-1).known && rings.get(-1).value == 65,
                                "real homepage ring is remaining, not used");
                        check(!rings.get(-2).known, "unknown weekly ring has no value");
                        View widget =
                                QuotaWidget.textFallback(first)
                                        .apply(first, new FrameLayout(first));
                        check(
                                "65%"
                                                .contentEquals(
                                                        ((TextView)
                                                                        widget.findViewById(
                                                                                R.id.dual_value_0))
                                                                .getText())
                                        && "—"
                                                .contentEquals(
                                                        ((TextView)
                                                                        widget.findViewById(
                                                                                R.id.dual_value_1))
                                                                .getText()),
                                "real Android RemoteViews renders Gemini ratio and unknown");
                        first.tab = NavigationTabs.RECORDS;
                        first.render();
                        check(
                                hasText(first.currentScroll, "10 pp"),
                                "native records show locally measured points");
                        first.tab = NavigationTabs.QUOTA;
                        first.render();
                        preferences.edit().putBoolean("poll", true).apply();
                        GeminiRefresh.plan(first);
                        check(
                                first
                                        .getSystemService(JobScheduler.class)
                                        .getAllPendingJobs()
                                        .stream()
                                        .anyMatch(
                                                j ->
                                                        j.getService()
                                                                        .getClassName()
                                                                        .endsWith(
                                                                                ".GeminiRefreshJob")
                                                                && j.getExtras()
                                                                                .getLong(
                                                                                        GeminiRefresh
                                                                                                .TICKET)
                                                                        == fixture.observedAt),
                                "real JobScheduler accepts observation-bound Gemini job");
                        preferences.edit().putBoolean("poll", false).apply();
                        GeminiRefresh.plan(first);
                        check(
                                first
                                        .getSystemService(JobScheduler.class)
                                        .getAllPendingJobs()
                                        .stream()
                                        .noneMatch(
                                                j ->
                                                        j.getService()
                                                                .getClassName()
                                                                .endsWith(".GeminiRefreshJob")),
                                "turning off automation cancels Gemini job");
                        if (Surfaces.permission(first)) {
                            GeminiSurfaces.refresh(first);
                            check(
                                    java.util.Arrays.stream(
                                                    first.getSystemService(
                                                                    NotificationManager.class)
                                                            .getActiveNotifications())
                                            .anyMatch(
                                                    n ->
                                                            "Gemini · Remaining quota"
                                                                    .contentEquals(
                                                                            n.getNotification()
                                                                                    .extras
                                                                                    .getCharSequence(
                                                                                            "android.title"))),
                                    "Android accepts Gemini notification panel");
                        }
                        first.platforms.geminiPending = true;
                        first.platforms.geminiRequestGeneration = 9;
                        first.onActivityResult(RequestCodes.GEMINI, Activity.RESULT_CANCELED, null);
                        check(
                                first.platforms.geminiReading != null
                                        && !first.platforms.geminiPending,
                                "real Main cancel path");
                        first.platforms.geminiPending = true;
                        first.onActivityResult(
                                RequestCodes.GEMINI,
                                Activity.RESULT_OK,
                                new Intent()
                                        .putExtra("request_generation", 8L)
                                        .putExtra("clear_reading", true));
                        check(
                                first.platforms.geminiReading != null
                                        && first.platforms.geminiPending,
                                "real Main stale path preserves current request");
                        first.platforms.geminiPending = false;
                    });
            boolean hasPublished =
                    new java.io.File(
                                    getTargetContext().getNoBackupFilesDir(),
                                    "gemini-current-v1.json")
                            .exists();
            GeminiReading published = GeminiStore.published(getTargetContext());
            ActivityMonitor monitor = addMonitor(MainActivity.class.getName(), null, false);
            runOnMainSync(first::recreate);
            MainActivity recreated = (MainActivity) waitForMonitorWithTimeout(monitor, 10000);
            removeMonitor(monitor);
            check(recreated != null && recreated != first, "framework Activity recreation");
            owned.add(recreated);
            runOnMainSync(
                    () -> {
                        check(
                                hasPublished
                                        ? (recreated.platforms.geminiReading == null)
                                                == (published == null)
                                        : recreated.platforms.geminiReading != null,
                                "recreation respects published snapshot and Bundle fallback");
                        recreated.launchGemini(false, true); // History-only: no network query.
                    });
            boolean child = false;
            long deadline = System.currentTimeMillis() + 10000;
            while (System.currentTimeMillis() < deadline) {
                AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
                if (root != null && !root.findAccessibilityNodeInfosByText("Back").isEmpty()) {
                    child = true;
                    break;
                }
                Thread.sleep(50);
            }
            check(child, "separate Gemini process receives English appearance snapshot");
            Bitmap screenshot = getUiAutomation().takeScreenshot();
            check(screenshot != null, "native compositor capture");
            check(
                    Color.luminance(screenshot.getPixel(4, screenshot.getHeight() / 2)) < .5f,
                    "child dark palette");
            screenshot.recycle();
            sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            waitForIdleSync();
            long returnDeadline = System.currentTimeMillis() + 5000;
            while (recreated.platforms.geminiPending && System.currentTimeMillis() < returnDeadline)
                Thread.sleep(20);
            runOnMainSync(
                    () ->
                            check(
                                    !recreated.platforms.geminiPending,
                                    "system back returns to parent and releases gate"));
            result.putString(
                    "result",
                    "PASS " + checks + " native lifecycle, Gemini surfaces and system-back checks");
            outcome = Activity.RESULT_OK;
        } catch (Throwable failure) {
            result.putString(
                    "result",
                    "FAIL " + failure.getClass().getSimpleName() + ": " + failure.getMessage());
        } finally {
            runOnMainSync(
                    () -> {
                        for (Activity activity : owned)
                            if (!activity.isFinishing()) activity.finish();
                    });
            waitForIdleSync();
            SharedPreferences.Editor restore = preferences.edit().clear();
            for (Map.Entry<String, ?> entry : previous.entrySet())
                put(restore, entry.getKey(), entry.getValue());
            restore.commit();
            for (Map.Entry<String, byte[]> entry : snapshots.entrySet()) {
                try {
                    java.nio.file.Path path =
                            new java.io.File(
                                            getTargetContext().getNoBackupFilesDir(),
                                            entry.getKey())
                                    .toPath();
                    if (entry.getValue() == null) java.nio.file.Files.deleteIfExists(path);
                    else java.nio.file.Files.write(path, entry.getValue());
                } catch (java.io.IOException failure) {
                    result.putString("result", "FAIL fixture cleanup");
                    outcome = Activity.RESULT_CANCELED;
                }
            }
            UiPreferences.publish(getTargetContext());
            if (manager != null) manager.setApplicationLocales(locales);
        }
        finish(outcome, result); // Cleanup must run before ending instrumentation.
    }

    private static boolean hasText(View view, String text) {
        if (view instanceof TextView && ((TextView) view).getText().toString().contains(text))
            return true;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                if (hasText(group.getChildAt(i), text)) return true;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static void put(SharedPreferences.Editor editor, String key, Object value) {
        if (value instanceof String) editor.putString(key, (String) value);
        else if (value instanceof Integer) editor.putInt(key, (Integer) value);
        else if (value instanceof Long) editor.putLong(key, (Long) value);
        else if (value instanceof Float) editor.putFloat(key, (Float) value);
        else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
        else if (value instanceof Set) editor.putStringSet(key, (Set<String>) value);
    }
}
