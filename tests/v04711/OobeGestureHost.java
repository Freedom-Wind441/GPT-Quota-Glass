package com.shwan.quotaglass;

import android.animation.ValueAnimator;
import com.shwan.quotaglass.core.PlatformSelection;

public class OobeGestureHost {
    private final View ball = new View(98, 98);
    private final View[] targets = {new View(112, 104), new View(112, 104), new View(112, 104)};
    private final SpringMotion returnMotion = new SpringMotion();
    private final SpringMotion.DragVelocity dragVelocity = new SpringMotion.DragVelocity();
    private final PlatformSelection.Drag drag = new PlatformSelection.Drag();
    private final Parent parent = new Parent();
    private float downDx, downDy;
    private int pointer = -1;
    private boolean completing;
    private String selected;

    private int getWidth() { return 400; }
    private int getHeight() { return 500; }
    private Parent getParent() { return parent; }
    private void getLocationOnScreen(int[] location) { location[0] = 12; location[1] = 80; }
    private int dp(int value) { return value; }
    private void complete(String platform) { selected = platform; completing = true; }

    /* PRODUCTION */

    private static final class Parent {
        boolean disallowed;
        void requestDisallowInterceptTouchEvent(boolean value) { disallowed = value; }
    }

    private static final class MotionEvent {
        static final int ACTION_DOWN = 0, ACTION_UP = 1, ACTION_MOVE = 2,
                ACTION_CANCEL = 3, ACTION_POINTER_DOWN = 5;
        final int action;
        final float x, y;
        static long clock;
        final long time = clock += 16;
        final boolean valid;

        MotionEvent(int action, float x, float y, boolean valid) {
            this.action = action;
            this.x = x;
            this.y = y;
            this.valid = valid;
        }

        long getEventTime() { return time; }
        int getActionMasked() { return action; }
        int getPointerId(int index) { return 3; }
        int findPointerIndex(int pointer) { return valid && pointer == 3 ? 0 : -1; }
        float getRawX() { return x; }
        float getRawY() { return y; }
    }

    private static final class View {
        final int width, height;
        float x, y, scaleX = 1, scaleY = 1;
        int taps, ticks;
        final Motion animator = new Motion(this);

        View(int width, int height) { this.width = width; this.height = height; }
        float getX() { return x; }
        float getY() { return y; }
        int getWidth() { return width; }
        int getHeight() { return height; }
        float getScaleX() { return scaleX; }
        void setX(float value) { x = value; }
        void setY(float value) { y = value; }
        void setScaleX(float value) { scaleX = value; }
        void setScaleY(float value) { scaleY = value; }
        Motion animate() { return animator; }
    }

    private static final class Motion {
        final View view;
        Float sx, sy;
        boolean running;

        Motion(View view) { this.view = view; }
        Motion scaleX(float value) { sx = value; return this; }
        Motion scaleY(float value) { sy = value; return this; }
        Motion setDuration(long value) { return this; }
        Motion setInterpolator(Object value) { return this; }
        void start() { running = true; }
        void cancel() { sx = sy = null; running = false; }
        void finish() {
            if (sx != null) view.setScaleX(sx);
            if (sy != null) view.setScaleY(sy);
            cancel();
        }
    }

    private static final class UiHaptics {
        static void tap(View view) { view.taps++; }
        static void select(View view) { view.ticks++; }
    }

    private static final class InteractionMotion {
        static boolean enabled = true, reduced;
        static boolean enabled() { return enabled; }
        static boolean reduced() { return reduced; }
        static Object curve() { return null; }
    }

    private void touch(int action, float x, float y) {
        check(touchBall(new MotionEvent(action, x + 12, y + 80, true)), "event not handled");
    }

    private void down() {
        touch(MotionEvent.ACTION_DOWN, ball.x + 49, ball.y + 49);
    }

    private void resetAndCheck() {
        ValueAnimator.drain();
        ball.animate().finish();
        check(ball.scaleX == 1 && ball.scaleY == 1 && ball.x == 151 && !parent.disallowed
                && pointer == -1, "gesture did not restore idle");
    }

    private static void check(boolean condition, String failure) {
        if (!condition) throw new AssertionError(failure);
    }

    private void verify() {
        resetBall(false);
        targets[0].setX(20);
        targets[0].setY(60);
        targets[1].setX(252);
        targets[1].setY(344);
        targets[2].setX(20);
        targets[2].setY(344);
        down();
        check(ball.taps == 1 && ball.scaleX >= 1.10f && parent.disallowed, "no immediate press feedback");
        touch(MotionEvent.ACTION_UP, 200, 263);
        check(ball.taps == 1 && selected == null && ball.scaleX >= 1.10f, "tap released twice or selected");
        resetAndCheck();

        down();
        ball.animate().finish();
        touch(MotionEvent.ACTION_MOVE, -20, -20);
        check(ball.scaleX == PRESS_SCALE && ball.x >= 7 && ball.y >= 7 && ball.taps == 2,
                "held orb clipped or repeated press feedback");
        touch(MotionEvent.ACTION_CANCEL, 0, 0);
        resetAndCheck();
        down();
        touch(MotionEvent.ACTION_POINTER_DOWN, 200, 263);
        touch(MotionEvent.ACTION_UP, 200, 263);
        resetAndCheck();

        down();
        touchBall(new MotionEvent(MotionEvent.ACTION_MOVE, 0, 0, false));
        resetAndCheck();
        down();
        touch(MotionEvent.ACTION_MOVE, 220, 260);
        touch(MotionEvent.ACTION_MOVE, 235, 260);
        float releasedX = ball.x;
        touch(MotionEvent.ACTION_UP, 235, 260);
        ValueAnimator returnTimer = ValueAnimator.live.get(0);
        returnTimer.advance(4);
        check(ball.x > releasedX, "fast release did not carry forward");
        float grabbedX = ball.x;
        down();
        returnTimer.advance(1200);
        check(ball.x == grabbedX, "re-grab did not cancel old return");
        ball.animate().finish();
        check(ball.scaleX == PRESS_SCALE && parent.disallowed, "rapid second press lost");
        endDrag();
        resetBall(false);
        resetAndCheck();

        for (boolean reduced : new boolean[] {false, true}) {
            InteractionMotion.enabled = reduced;
            InteractionMotion.reduced = reduced;
            int taps = ball.taps;
            down();
            check(ball.taps == taps + 1 && ball.scaleX == PRESS_SCALE && !ball.animate().running,
                    "static press feedback missing");
            touch(MotionEvent.ACTION_UP, 200, 263);
            check(ball.scaleX == 1 && !ball.animate().running, "static release animated");
        }

        down();
        int ticks = ball.ticks;
        touch(MotionEvent.ACTION_MOVE, 308, 396);
        touch(MotionEvent.ACTION_MOVE, 309, 395);
        check(ball.ticks == ticks + 1, "target entry feedback repeated on move");
        touch(MotionEvent.ACTION_UP, 309, 395);
        check(PlatformSelection.CLAUDE.equals(selected) && !parent.disallowed, "valid drop did not commit");
    }

    public static void main(String[] args) {
        new OobeGestureHost().verify();
        System.out.println("PASS OOBE press, drag, cancellation, rapid retap, reduced motion and selection");
    }
}
