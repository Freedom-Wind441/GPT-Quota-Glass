package com.shwan.quotaglass;

import android.animation.ValueAnimator;

public final class SpringHandoffTest {
    private static void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }

    public static void main(String[] args) {
        SpringMotion motion = new SpringMotion();
        float[] shown = {0, 0};
        int[] ended = {0};
        SpringMotion.Frame draw = (x, y) -> { shown[0] = x; shown[1] = y; };
        motion.start(.5f, -.2f, 3, -2, 0, 0, .36f, .9f, draw, () -> ended[0]++);
        check(shown[0] == .5f && shown[1] == -.2f && motion.velocityX() == 3, "handoff jumped");
        ValueAnimator old = ValueAnimator.live.get(0);
        old.advance(1);
        check(shown[0] > .5f && shown[1] < -.2f, "release direction lost");
        float position = shown[0], velocity = motion.velocityX();
        motion.start(position, shown[1], velocity, 0, 1, 0, .34f, 1f, draw, () -> ended[0]++);
        check(shown[0] == position && motion.velocityX() == velocity, "retarget discarded motion");
        old.advance(1200);
        check(shown[0] == position && ended[0] == 0, "old callback drew after cancellation");
        ValueAnimator.drain();
        check(shown[0] == 1 && shown[1] == 0 && ended[0] == 1 && ValueAnimator.live.isEmpty(),
                "retarget did not settle once");

        motion.start(1, 0, 0, 0, 0, 0, .38f, 1f, draw, () -> ended[0]++);
        ValueAnimator nav = ValueAnimator.live.get(0);
        float previous = 1;
        for (int i = 0; i < 74; i++) {
            nav.advance(16);
            check(shown[0] >= 0 && shown[0] <= previous, "tap transition overshot");
            previous = shown[0];
        }
        check(shown[0] == 0 && ended[0] == 2, "page spring did not finish");

        SpringMotion.DragVelocity gesture = new SpringMotion.DragVelocity();
        gesture.begin(20, 20, 100);
        gesture.move(30, 14, 110);
        gesture.move(40, 8, 120);
        check(gesture.x(125) > 800 && gesture.y(125) < -450, "drag velocity or axes lost");
        check(gesture.x(190) < gesture.x(125) && gesture.x(220) == 0, "held finger produced stale momentum");
        gesture.begin(15, 15, 250);
        gesture.move(15, 15, 260);
        check(gesture.x(260) == 0 && gesture.y(260) == 0, "clamped drag generated motion");
        System.out.println("PASS spring release direction, both axes, retargeting, stale callbacks, settling and velocity freshness");
    }
}
