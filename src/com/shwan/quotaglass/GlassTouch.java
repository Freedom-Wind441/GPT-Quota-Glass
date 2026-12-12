package com.shwan.quotaglass;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.WeakHashMap;

/** Window-local light. Observes input without consuming events or changing hit areas. */
final class GlassTouch {

    private static final WeakHashMap<View, State> windows = new WeakHashMap<>();

    private static final class State {

        float x, y, strength;
        boolean watched, rootInput, active;

        ValueAnimator fade;

        final WeakHashMap<View, Integer> owners = new WeakHashMap<>();

        void invalidate() {
            boolean visible = false;
            for (View v : owners.keySet()) {
                if (v != null && v.isShown() && v.getWindowVisibility() == View.VISIBLE) {
                    visible = true;
                    v.invalidate();
                }
            }
            if (!visible) clear();
        }

        void clear() {
            if (fade != null) {
                fade.cancel();
                fade = null;
            }
            active = false;
            strength = 0;
        }
    }

    private static State state(View v) {
        View root = v.getRootView();
        State s = windows.get(root);
        if (s == null) {
            s = new State();
            windows.put(root, s);
        }
        return s;
    }

    static void track(View view, MotionEvent event) {
        if (UiStyle.mode(view.getContext()) != 0) return;
        State s = state(view);
        int action = event.getActionMasked();
        if (s.rootInput && view != view.getRootView()) return;
        input(s, event, action);
    }

    static void trackRoot(View view, MotionEvent event) {
        if (UiStyle.mode(view.getContext()) != 0) return;
        State s = state(view);
        s.rootInput = true;
        input(s, event, event.getActionMasked());
    }

    static void cancelRoot(View view) {
        if (view == null) return;
        State s = windows.get(view.getRootView());
        if (s != null) {
            s.clear();
            s.invalidate();
        }
    }

    private static void input(State s, MotionEvent event, int action) {
        if (action == MotionEvent.ACTION_DOWN) s.active = true;
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE && s.active) {
            if (s.fade != null) {
                s.fade.cancel();
                s.fade = null;
            }
            s.x = event.getRawX();
            s.y = event.getRawY();
            s.strength = 1;
            s.invalidate();
        } else if (action == MotionEvent.ACTION_UP
                || action == MotionEvent.ACTION_CANCEL
                || action == MotionEvent.ACTION_POINTER_DOWN) {
            s.active = false;
            if (s.fade != null) {
                s.fade.cancel();
                s.fade = null;
            }
            if (s.strength <= 0 || !InteractionMotion.enabled()) {
                s.strength = 0;
                s.invalidate();
                return;
            }
            s.fade = ValueAnimator.ofFloat(s.strength, 0);
            s.fade.setDuration(InteractionMotion.duration(220));
            s.fade.addUpdateListener(
                    a -> {
                        s.strength = (Float) a.getAnimatedValue();
                        s.invalidate();
                    });
            s.fade.start();
        }
    }

    /** Includes native dialog controls; every other callback remains with the original owner. */
    static void watch(Window window) {
        Window.Callback original = window.getCallback();
        if (original == null) return;
        State s = state(window.getDecorView());
        if (s.watched) return;
        s.watched = true;
        WeakReference<View> decor = new WeakReference<>(window.getDecorView());
        Window.Callback forwarding =
                (Window.Callback)
                        Proxy.newProxyInstance(
                                Window.Callback.class.getClassLoader(),
                                new Class<?>[] {Window.Callback.class},
                                (proxy, method, args) -> {
                                    View root = decor.get();
                                    if (root != null
                                            && method.getName().equals("dispatchTouchEvent")
                                            && args != null) trackRoot(root, (MotionEvent) args[0]);
                                    if (root != null
                                            && method.getName().equals("onWindowFocusChanged")
                                            && args != null
                                            && !((Boolean) args[0])) {
                                        PressMotion.resetTree(root);
                                        cancelRoot(root);
                                    }
                                    try {
                                        return method.invoke(original, args);
                                    } catch (InvocationTargetException error) {
                                        throw error.getCause();
                                    }
                                });
        window.setCallback(forwarding);
    }

    private final View owner;

    private State observed;

    private final Matrix global = new Matrix(), inverse = new Matrix();

    private final float[] point = new float[2];

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private RadialGradient gradient;

    private float lastX, lastY, lastReach;
    private int lastCenter = -1, lastMiddle;

    GlassTouch(View owner) {
        this.owner = owner;
    }

    void observe() {
        State next = state(owner);
        if (observed != next) {
            release();
            observed = next;
            Integer count = observed.owners.get(owner);
            observed.owners.put(owner, count == null ? 1 : count + 1);
        }
    }

    void release() {
        if (observed != null) {
            Integer count = observed.owners.get(owner);
            if (count != null && count > 1) observed.owners.put(owner, count - 1);
            else observed.owners.remove(owner);
            if (observed.owners.isEmpty()) {
                observed.clear();
            }
            observed = null;
        }
        gradient = null;
    }

    void draw(Canvas canvas, RectF bounds, float radius) {
        if (UiStyle.mode(owner.getContext()) != 0) return;
        observe();
        if (observed.strength <= 0) return;
        global.reset();
        owner.transformMatrixToGlobal(global);
        if (!global.invert(inverse)) return;
        point[0] = observed.x;
        point[1] = observed.y;
        inverse.mapPoints(point);
        float reach = UiStyle.dp(owner.getContext(), 112);
        if (point[0] < bounds.left - reach
                || point[0] > bounds.right + reach
                || point[1] < bounds.top - reach
                || point[1] > bounds.bottom + reach) return;
        int center = Math.round(10 * observed.strength), middle = Math.round(3 * observed.strength);
        if (gradient == null
                || lastX != point[0]
                || lastY != point[1]
                || lastReach != reach
                || lastCenter != center
                || lastMiddle != middle) {
            gradient =
                    new RadialGradient(
                            point[0],
                            point[1],
                            reach,
                            new int[] {
                                Color.argb(center, 255, 255, 255),
                                Color.argb(middle, 255, 255, 255),
                                0
                            },
                            new float[] {0, .42f, 1},
                            Shader.TileMode.CLAMP);
            lastX = point[0];
            lastY = point[1];
            lastReach = reach;
            lastCenter = center;
            lastMiddle = middle;
        }
        paint.setShader(gradient);
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setShader(null);
    }
}
