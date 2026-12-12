package com.shwan.quotaglass;

import android.animation.ValueAnimator;

public final class PagePairHost {
    private final SpringMotion navigationMotion = new SpringMotion();

    private static final class ScrollView {
        float translation;
        ScrollView(float translation) { this.translation = translation; }
        float getTranslationX() { return translation; }
        void setTranslationX(float value) { translation = value; }
    }

    /* PRODUCTION */

    private static void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }

    private void verify() {
        for (int side : new int[] {-1, 1}) {
            for (int velocity : new int[] {-20000, 0, 20000}) {
                ScrollView page = new ScrollView(85 * side);
                ScrollView companion = new ScrollView(-315 * side);
                int[] completed = {0};
                springPages(page, companion, -side, 400, velocity, () -> completed[0]++);
                ValueAnimator clock = ValueAnimator.live.get(0);
                check(Math.abs(page.translation - 85 * side) < .001f, "release jumped");
                for (int i = 0; i < 75; i++) {
                    clock.advance(16);
                    check(page.translation * side >= 0 && page.translation * side <= 400,
                            "page exposed an uncovered edge");
                    check(Math.abs(companion.translation - page.translation + side * 400) < .001,
                            "transition opened a seam");
                }
                check(completed[0] == 1 && page.translation == 0, "page pair did not settle");
            }
        }
        ScrollView page = new ScrollView(-50);
        springPages(page, null, 1, 400, 0, () -> {});
        ValueAnimator.drain();
        check(page.translation == 0, "edge resistance did not return");
        System.out.println("PASS production paired-page translation, both directions, fast release, no gaps and edge return");
    }

    public static void main(String[] args) { new PagePairHost().verify(); }
}
