package com.shwan.quotaglass;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import android.graphics.Bitmap;
import java.io.File;
import java.io.FileOutputStream;

/** Disposable emulator only. No credentials, no synthetic upstream quota claims. */
public final class GeminiDeviceRegression extends Instrumentation {
    private Bundle arguments;
    @Override public void onCreate(Bundle args) { arguments = args; super.onCreate(args); start(); }
    private void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        Bundle progress = new Bundle(); progress.putString("stream", "PASS " + message + "\n");
        sendStatus(0, progress);
    }
    private boolean visible(String text) {
        AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
        if (root == null) return false;
        for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(text))
            if (matches(node, text) && node.isVisibleToUser()) return true;
        return false;
    }
    private void click(String text) {
        AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
        if (root != null) for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(text)) {
            if (!matches(node, text) || !node.isVisibleToUser()) continue;
            while (node != null && !node.isClickable()) node = node.getParent();
            if (node != null && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
        }
        throw new AssertionError("No clickable visible control: " + text);
    }
    private boolean matches(AccessibilityNodeInfo node, String text) {
        return text.contentEquals(node.getText() == null ? "" : node.getText())
            || text.contentEquals(node.getContentDescription() == null ? "" : node.getContentDescription());
    }
    private void waitText(String text) {
        long until = SystemClock.elapsedRealtime() + 30000;
        while (SystemClock.elapsedRealtime() < until) {
            if (visible(text)) return;
            SystemClock.sleep(250);
        }
        throw new AssertionError("Timed out waiting for visible text: " + text);
    }
    private void screenshot(String name) throws Exception {
        Bitmap bitmap = getUiAutomation().takeScreenshot();
        if (bitmap == null) throw new AssertionError("Screenshot unavailable");
        File dir = new File(getTargetContext().getExternalFilesDir(null), "gemini-proof"); dir.mkdirs();
        try (FileOutputStream output = new FileOutputStream(new File(dir, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
        }
        bitmap.recycle();
    }
    private void tree(AccessibilityNodeInfo node, StringBuilder out, int depth) {
        if (node == null || depth > 20 || out.length() > 20000) return;
        out.append(node.getClassName()).append(" | ").append(node.getText())
            .append(" | ").append(node.getContentDescription()).append('\n');
        for (int i = 0; i < node.getChildCount(); i++) tree(node.getChild(i), out, depth + 1);
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context context = getTargetContext();
            android.os.UserManager users = context.getSystemService(android.os.UserManager.class);
            long unlockDeadline = SystemClock.elapsedRealtime() + 120000;
            while (!users.isUserUnlocked() && SystemClock.elapsedRealtime() < unlockDeadline)
                SystemClock.sleep(250);
            check(users.isUserUnlocked(), "Android UserManager confirms credential storage unlocked");
            if ("seed".equals(arguments.getString("phase"))) {
                Store.p(context).edit().putBoolean("onboarding_v20", true)
                    .putBoolean("platform_intro_done", true).putInt("language", 0)
                    .putString("active_platform", "codex").putString("gemini_upgrade_marker", "synthetic-only")
                    .putFloat("v1", 42f).putString("s1", "手动记录").putLong("t1", 1234567L).commit();
                check(true, "disposable 0.48.1 local fixture written; no account credentials");
            } else {
                check("synthetic-only".equals(Store.p(context).getString("gemini_upgrade_marker", "")), "upgrade retained local marker");
                check(Store.p(context).getFloat("v1", -1) == 42f, "upgrade retained synthetic Codex cache");
                MainActivity main = (MainActivity) startActivitySync(new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                waitText("更换平台 · ChatGPT / Codex");
                click("更换平台 · ChatGPT / Codex");
                SystemClock.sleep(700);
                waitText("Gemini");
                check(visible("Gemini"), "Gemini appears in normal platform selector");
                click("Gemini");
                SystemClock.sleep(1200);
                waitText("刷新额度");
                check(main.isGemini(), "normal selector committed Gemini");
                check(visible("刷新额度"), "Gemini home refresh visible");
                screenshot("gemini-home");
                click("刷新额度");
                SystemClock.sleep(1800);
                waitText("登录或切换 Gemini 账户");
                check(visible("Gemini"), "native Gemini activity opened from normal refresh control");
                check(visible("登录或切换 Gemini 账户"), "native login control visible");
                screenshot("gemini-query");
                check(Store.p(context).getFloat("v1", -1) == 42f, "Gemini entry preserved Codex cache");
                result.putString("scope", "emulator UI and synthetic upgrade only; no real account query");
            }
            result.putString("stream", "PASS Gemini device regression\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            StringBuilder state = new StringBuilder();
            try { tree(getUiAutomation().getRootInActiveWindow(), state, 0); screenshot("failure"); }
            catch (Throwable captureFailure) { state.append("capture failed: ").append(captureFailure.getClass().getSimpleName()); }
            result.putString("stream", "FAIL " + android.util.Log.getStackTraceString(failure) + "\nVISIBLE UI\n" + state);
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
