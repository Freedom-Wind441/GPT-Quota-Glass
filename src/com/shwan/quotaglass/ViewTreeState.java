package com.shwan.quotaglass;

import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Same-page fallback. Restores only matching control identities, never another action at the old
 * index.
 */
final class ViewTreeState {

    private static final class Target {

        final Class<?> type;

        final int id;

        final String label, edit;

        final int selection;

        final List<Integer> path;

        Target(View root, View view) {
            type = view.getClass();
            id = view.getId();
            label = label(view);
            edit = view instanceof EditText ? ((EditText) view).getText().toString() : null;
            selection = view instanceof EditText ? ((EditText) view).getSelectionStart() : 0;
            path = path(root, view);
        }

        boolean matches(View view) {
            return view != null
                    && view.getClass() == type
                    && (id != View.NO_ID ? view.getId() == id : label.equals(label(view)));
        }
    }

    private final Target focused, spoken;

    private final boolean ime;

    private ViewTreeState(View root) {
        View focus = root.findFocus(), accessibility = accessibility(root);
        focused = focus == null ? null : new Target(root, focus);
        spoken = accessibility == null ? null : new Target(root, accessibility);
        WindowInsets insets = root.getRootWindowInsets();
        ime = insets != null && insets.isVisible(WindowInsets.Type.ime());
    }

    static ViewTreeState capture(View root) {
        return new ViewTreeState(root);
    }

    void restore(View root) {
        if (focused != null) {
            View view = find(root, focused);
            if (view != null) {
                if (view instanceof EditText && focused.edit != null) {
                    EditText input = (EditText) view;
                    input.setText(focused.edit);
                    input.setSelection(
                            Math.max(0, Math.min(focused.selection, focused.edit.length())));
                }
                view.requestFocus();
                if (ime && view instanceof EditText)
                    view.getContext()
                            .getSystemService(InputMethodManager.class)
                            .showSoftInput(view, 0);
            }
        }
        if (spoken != null) {
            View view = find(root, spoken);
            if (view != null)
                view.performAccessibilityAction(
                        AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        }
    }

    private static String label(View view) {
        CharSequence description = view.getContentDescription();
        if (description != null) return description.toString();
        if (view instanceof EditText) {
            CharSequence hint = ((EditText) view).getHint();
            return hint == null ? "" : hint.toString();
        }
        return view instanceof TextView ? ((TextView) view).getText().toString() : "";
    }

    private static View find(View root, Target target) {
        View at = root;
        for (int index : target.path) {
            if (!(at instanceof ViewGroup) || index >= ((ViewGroup) at).getChildCount()) {
                at = null;
                break;
            }
            at = ((ViewGroup) at).getChildAt(index);
        }
        if (target.matches(at)) return at;
        if (target.id != View.NO_ID) {
            View identified = root.findViewById(target.id);
            if (target.matches(identified)) return identified;
        }
        return null;
    }

    private static List<Integer> path(View root, View target) {
        if (root == target) return new ArrayList<>();
        if (root instanceof ViewGroup)
            for (int i = 0; i < ((ViewGroup) root).getChildCount(); i++) {
                List<Integer> nested = path(((ViewGroup) root).getChildAt(i), target);
                if (nested != null) {
                    nested.add(0, i);
                    return nested;
                }
            }
        return null;
    }

    private static View accessibility(View root) {
        if (root.isAccessibilityFocused()) return root;
        if (root instanceof ViewGroup)
            for (int i = 0; i < ((ViewGroup) root).getChildCount(); i++) {
                View child = accessibility(((ViewGroup) root).getChildAt(i));
                if (child != null) return child;
            }
        return null;
    }
}
