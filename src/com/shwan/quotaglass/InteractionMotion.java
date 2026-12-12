package com.shwan.quotaglass;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

/** Project defaults, not platform-mandated durations. Animator APIs honor system scaling. */
final class InteractionMotion {

    static final long FEEDBACK = 140, PAGE = 260;

    static final String KEY = "motion_mode";

    static final String[] NAMES = {"跟随系统", "减少动态", "关闭动画"};

    private static int mode;

    interface Owner {

        void finishMotion();
    }

    static void sync(Context context) {
        try {
            mode = Math.max(0, Math.min(2, UiPreferences.p(context).getInt(KEY, 0)));
        } catch (ClassCastException damaged) {
            mode = 0;
        }
    }

    static int mode() {
        return mode;
    }

    static boolean reduced() {
        return mode == 1;
    }

    static long duration(long normal) {
        return reduced() ? Math.min(140, normal) : normal;
    }

    static void finishTree(View view) {
        if (view == null) return;
        if (view.getBackground() instanceof GlassMaterial.Surface)
            ((GlassMaterial.Surface) view.getBackground()).material.clearPress();
        if (view instanceof Owner) ((Owner) view).finishMotion();
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) finishTree(group.getChildAt(i));
        }
    }

    static boolean enabled() {
        return mode != 2 && ValueAnimator.areAnimatorsEnabled();
    }

    static PathInterpolator curve() {
        return new PathInterpolator(.22f, .8f, .24f, 1);
    }
}
