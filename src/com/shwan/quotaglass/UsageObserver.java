package com.shwan.quotaglass;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

public final class UsageObserver extends AccessibilityService {

    private long last = 0;

    @Override
    @SuppressWarnings("deprecation")
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!"com.openai.chatgpt"
                .contentEquals(event.getPackageName() == null ? "" : event.getPackageName()))
            return;
        long now = System.currentTimeMillis();
        if (now - last < 1800) return;
        last = now;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        try {
            if (!"com.openai.chatgpt"
                    .contentEquals(root.getPackageName() == null ? "" : root.getPackageName()))
                return;
            if (!hasHeading(root, 0, new int[] {0})) return;
            // Refuse conversation/composer screens even if a message happens to contain a Usage
            // heading.
            if (hasEditor(root, 0, new int[] {0})) return;
            List<String> lines = new ArrayList<>();
            collect(root, lines, 0, new int[] {0});
            List<QuotaParser.Reading> readings = QuotaParser.parse(lines);
            Context app = getApplicationContext();
            final long owner;
            synchronized (Vault.class) {
                owner = QueryState.generation(app);
            }
            QuotaHistoryStore.execute(
                    () -> {
                        for (QuotaParser.Reading reading : readings) {
                            synchronized (Vault.class) {
                                if (owner != QueryState.generation(app)) return;
                                Store.saveObservation(
                                        app, reading.scope, reading.remaining, "额度页读取");
                            }
                        }
                        Surfaces.refresh(app);
                    });
        } finally {
            root.recycle();
        }
    }

    @SuppressWarnings("deprecation")
    private boolean hasHeading(AccessibilityNodeInfo n, int d, int[] count) {
        if (d > 28 || ++count[0] > 800) return false;
        if (n.isVisibleToUser()
                && n.getText() != null
                && QuotaParser.heading(n.getText().toString())) return true;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = n.getChild(i);
            if (c != null) {
                try {
                    if (hasHeading(c, d + 1, count)) return true;
                } finally {
                    c.recycle();
                }
            }
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    private boolean hasEditor(AccessibilityNodeInfo n, int d, int[] count) {
        if (d > 28 || ++count[0] > 800) return false;
        if (n.isVisibleToUser()
                && (n.isEditable()
                        || "android.widget.EditText"
                                .contentEquals(n.getClassName() == null ? "" : n.getClassName())))
            return true;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = n.getChild(i);
            if (c != null) {
                try {
                    if (hasEditor(c, d + 1, count)) return true;
                } finally {
                    c.recycle();
                }
            }
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    private void collect(AccessibilityNodeInfo n, List<String> out, int d, int[] count) {
        if (d > 28 || ++count[0] > 800 || !n.isVisibleToUser() || n.isEditable() || n.isPassword())
            return;
        if (n.getText() != null && n.getText().length() < 240) out.add(n.getText().toString());
        else if (n.getContentDescription() != null && n.getContentDescription().length() < 240)
            out.add(n.getContentDescription().toString());
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = n.getChild(i);
            if (c != null) {
                try {
                    collect(c, out, d + 1, count);
                } finally {
                    c.recycle();
                }
            }
        }
    }

    @Override
    public void onInterrupt() {}
}
