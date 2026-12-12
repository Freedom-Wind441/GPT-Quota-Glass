package com.shwan.quotaglass;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.AbsListView;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * Background enlargement only; text and hit bounds stay fixed; clipping is borrowed for the press
 * and restored on every exit.
 */
final class PressMotion {

    private static final WeakHashMap<View, Press> presses = new WeakHashMap<>();

    private static final WeakHashMap<ViewGroup, Clip> clips = new WeakHashMap<>();

    private static final class Clip {

        final boolean children, padding;

        int users;

        Clip(ViewGroup v) {
            children = v.getClipChildren();
            padding = v.getClipToPadding();
        }
    }

    private static final class Press {

        final ArrayList<ViewGroup> parents = new ArrayList<>();

        boolean down;

        int token;

        float scale = 1;

        float pressedScale = 1.06f;

        ValueAnimator animation;
    }

    static void install(View view) {
        if (presses.containsKey(view)) return;
        presses.put(view, new Press());
        view.addOnAttachStateChangeListener(
                new View.OnAttachStateChangeListener() {

                    public void onViewAttachedToWindow(View v) {}

                    public void onViewDetachedFromWindow(View v) {
                        reset(v);
                    }
                });
    }

    static void install(View view, float pressedScale) {
        install(view);
        presses.get(view).pressedScale = Math.max(1, Math.min(1.06f, pressedScale));
    }

    private static void restore(Press press) {
        for (ViewGroup parent : press.parents) {
            Clip clip = clips.get(parent);
            if (clip != null && --clip.users == 0) {
                parent.setClipChildren(clip.children);
                parent.setClipToPadding(clip.padding);
                clips.remove(parent);
            }
        }
        press.parents.clear();
    }

    static void resetTree(View view) {
        if (view == null) return;
        reset(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) resetTree(group.getChildAt(i));
        }
    }

    private static void borrow(View view, Press press) {
        for (ViewParent parent = view.getParent();
                parent instanceof ViewGroup;
                parent = parent.getParent()) {
            ViewGroup group = (ViewGroup) parent;
            // Preserve the scroll viewport and the Dock's dedicated optical clipping policy.
            if (group instanceof ScrollView
                    || group instanceof AbsListView
                    || group instanceof GlassDock) break;
            Clip clip = clips.get(group);
            if (clip == null) {
                clip = new Clip(group);
                clips.put(group, clip);
            }
            clip.users++;
            press.parents.add(group);
            group.setClipChildren(false);
            group.setClipToPadding(false);
        }
    }

    static float scale(View view) {
        Press press = presses.get(view);
        return press == null ? 1 : press.scale;
    }

    private static void cancel(Press press) {
        press.token++;
        if (press.animation != null) {
            press.animation.removeAllUpdateListeners();
            press.animation.removeAllListeners();
            press.animation.cancel();
            press.animation = null;
        }
    }

    private static void reset(View view) {
        Press press = presses.get(view);
        if (press == null) return;
        cancel(press);
        press.down = false;
        press.scale = 1;
        if (view.getBackground() instanceof GlassMaterial.Surface)
            ((GlassMaterial.Surface) view.getBackground()).material.clearPress();
        restore(press);
        view.invalidate();
    }

    private static void animate(View view, Press press, float target, boolean down) {
        cancel(press);
        final int token = press.token;
        ValueAnimator animation = ValueAnimator.ofFloat(press.scale, target);
        press.animation = animation;
        animation.setDuration(InteractionMotion.duration(down ? 110 : 220));
        animation.setInterpolator(
                down || InteractionMotion.reduced()
                        ? new DecelerateInterpolator()
                        : new OvershootInterpolator(.6f));
        animation.addUpdateListener(
                a -> {
                    if (press.token != token) return;
                    if (!view.isEnabled() || !InteractionMotion.enabled()) {
                        reset(view);
                        return;
                    }
                    press.scale = (Float) a.getAnimatedValue();
                    view.invalidate();
                });
        animation.addListener(
                new AnimatorListenerAdapter() {

                    @Override
                    public void onAnimationEnd(Animator a) {
                        if (press.token != token) return;
                        press.animation = null;
                        if (!press.down) {
                            press.scale = 1;
                            restore(press);
                            view.invalidate();
                        }
                    }
                });
        animation.start();
    }

    static void event(View view, MotionEvent event) {
        install(view);
        Press press = presses.get(view);
        int action = event.getActionMasked();
        if (!InteractionMotion.enabled() || InteractionMotion.reduced() || !view.isEnabled()) {
            reset(view);
            return;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            PressBackground.attach(view);
            if (press.parents.isEmpty()) borrow(view, press);
            press.down = true;
            animate(view, press, press.pressedScale, true);
        } else if (press.down
                && (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL
                        || action == MotionEvent.ACTION_POINTER_DOWN
                        || action == MotionEvent.ACTION_MOVE
                                && (event.getX() < 0
                                        || event.getY() < 0
                                        || event.getX() > view.getWidth()
                                        || event.getY() > view.getHeight()))) {
            press.down = false;
            animate(view, press, 1, false);
        }
    }
}
