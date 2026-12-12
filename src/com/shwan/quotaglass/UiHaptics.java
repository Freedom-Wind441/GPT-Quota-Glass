package com.shwan.quotaglass;

import android.os.Build;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.Button;
import android.widget.RadioButton;

/**
 * Android interaction adapter. System settings and device effect calibration remain authoritative.
 */
final class UiHaptics {

    private UiHaptics() {}

    static void emit(View view, int effect) {
        if (view != null && view.isEnabled()) view.performHapticFeedback(effect);
    }

    static void tap(View view) {
        emit(view, HapticFeedbackConstants.VIRTUAL_KEY);
    }

    static void dock(View view) {
        emit(view, HapticFeedbackConstants.CONFIRM);
    }

    static void select(View view) {
        emit(
                view,
                Build.VERSION.SDK_INT >= 34
                        ? HapticFeedbackConstants.SEGMENT_TICK
                        : HapticFeedbackConstants.CLOCK_TICK);
    }

    static void confirm(View view) {
        emit(view, HapticFeedbackConstants.CONFIRM);
    }

    static void reject(View view) {
        emit(view, HapticFeedbackConstants.REJECT);
    }

    static void toggle(View view, boolean on) {
        emit(
                view,
                Build.VERSION.SDK_INT >= 34
                        ? (on
                                ? HapticFeedbackConstants.TOGGLE_ON
                                : HapticFeedbackConstants.TOGGLE_OFF)
                        : HapticFeedbackConstants.CONTEXT_CLICK);
    }

    static void bind(View view, View.OnClickListener listener) {
        UiStyle.touch(view);
        view.setOnClickListener(
                v -> {
                    if (!v.isEnabled()) return;
                    if ("interaction:dock".equals(v.getTag())) dock(v);
                    else if (v instanceof RadioButton) select(v);
                    else if ("theme:destructive".equals(v.getTag()))
                        emit(v, HapticFeedbackConstants.LONG_PRESS);
                    else if ("theme:primary".equals(v.getTag())
                            || v instanceof Button && v.getId() == android.R.id.button1) confirm(v);
                    else tap(v);
                    listener.onClick(v);
                });
    }

    /** One per slider; value changes from code, rendering, rollback and cancellation are silent. */
    static final class Slider {

        private boolean initialized;

        private int lastValue;

        private long lastTick;

        void start(int value) {
            initialized = true;
            lastValue = value;
            lastTick = 0;
        }

        void change(View view, int value, int min, int max) {
            if (!initialized) {
                start(value);
                return;
            }
            if (value == lastValue) return;
            lastValue = value;
            long now = SystemClock.uptimeMillis();
            if (value == min || value == max) {
                confirm(view);
                lastTick = now;
            } else if (lastTick == 0 || now - lastTick >= 45) {
                emit(
                        view,
                        Build.VERSION.SDK_INT >= 34
                                ? HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                                : HapticFeedbackConstants.TEXT_HANDLE_MOVE);
                lastTick = now;
            }
        }
    }
}
