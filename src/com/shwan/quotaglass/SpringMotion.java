package com.shwan.quotaglass;

import android.animation.ValueAnimator;

/** Drives presentation springs in normalized coordinates. The animator supplies only frame time. */
final class SpringMotion {

    interface Frame {

        void draw(float x, float y);
    }

    private static final int MAX_PLAYBACK_MS = 1200;

    private final DockSpring x = new DockSpring(), y = new DockSpring();

    private ValueAnimator animator;

    float velocityX() {
        return animator == null ? 0 : x.velocity;
    }

    void cancel() {
        if (animator == null) return;
        ValueAnimator current = animator;
        animator = null;
        current.cancel();
    }

    void start(
            float fromX,
            float fromY,
            float vx,
            float vy,
            float toX,
            float toY,
            float durationSeconds,
            float damping,
            Frame frame,
            Runnable end) {
        cancel();
        float frequency = (float) (2 * Math.PI / durationSeconds);
        float stiffness = frequency * frequency;
        x.start(fromX, limit(vx), toX, stiffness, damping);
        y.start(fromY, limit(vy), toY, stiffness, damping);
        if (x.settled() && y.settled()) {
            frame.draw(toX, toY);
            end.run();
            return;
        }
        animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(MAX_PLAYBACK_MS);
        final long[] previous = {0};
        animator.addUpdateListener(
                current -> {
                    if (animator != current) return;
                    long time = current.getCurrentPlayTime();
                    float elapsed = Math.max(0, time - previous[0]) / 1000f;
                    previous[0] = time;
                    x.step(elapsed);
                    y.step(elapsed);
                    if (time >= MAX_PLAYBACK_MS || (x.settled() && y.settled())) {
                        cancel();
                        frame.draw(toX, toY);
                        end.run();
                    } else {
                        frame.draw(x.value, y.value);
                    }
                });
        animator.start();
    }

    private static float limit(float velocity) {
        return Float.isFinite(velocity) ? Math.max(-10, Math.min(10, velocity)) : 0;
    }

    /** Estimates velocity from the actual drawn position, including any edge constraints. */
    static final class DragVelocity {

        private float x, y, vx, vy;

        private long time;

        void begin(float x, float y, long time) {
            this.x = x;
            this.y = y;
            this.time = time;
            vx = vy = 0;
        }

        void move(float x, float y, long time) {
            long elapsed = time - this.time;
            if (elapsed <= 0) return;
            if (elapsed > 85) {
                begin(x, y, time);
                return;
            }
            vx = .25f * vx + .75f * (x - this.x) * 1000 / elapsed;
            vy = .25f * vy + .75f * (y - this.y) * 1000 / elapsed;
            this.x = x;
            this.y = y;
            this.time = time;
        }

        float x(long releaseTime) {
            return vx * freshness(releaseTime);
        }

        float y(long releaseTime) {
            return vy * freshness(releaseTime);
        }

        private float freshness(long releaseTime) {
            return Math.max(0, Math.min(1, (85f - (releaseTime - time)) / 50f));
        }
    }
}
