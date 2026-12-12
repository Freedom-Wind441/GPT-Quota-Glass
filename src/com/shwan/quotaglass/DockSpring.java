package com.shwan.quotaglass;

/** Presentation-only, unit-mass damped spring. Retargeting preserves position and velocity. */
final class DockSpring {

    static final float PRESS_STIFFNESS = 900f, RELEASE_STIFFNESS = 380f, RELEASE_DAMPING = .58f;
    float value, velocity, target;
    private float stiffness = PRESS_STIFFNESS, damping = 1f;

    void snap(float value) {
        this.value = target = value;
        velocity = 0;
    }

    void target(boolean down) {
        target = down ? 1 : 0;
        stiffness = down ? PRESS_STIFFNESS : RELEASE_STIFFNESS;
        damping = down ? 1f : RELEASE_DAMPING;
    }

    void start(float value, float velocity, float target, float stiffness, float damping) {
        this.value = value;
        this.velocity = velocity;
        this.target = target;
        this.stiffness = stiffness;
        this.damping = damping;
    }

    void step(float seconds) {
        if (seconds <= 0) return;
        double w = Math.sqrt(stiffness), x = value - target, v = velocity;
        if (damping == 1f) {
            double b = v + w * x, e = Math.exp(-w * seconds);
            value = (float) (target + (x + b * seconds) * e);
            velocity = (float) ((v - w * b * seconds) * e);
        } else {
            double a = damping * w, d = w * Math.sqrt(1 - damping * damping), b = (v + a * x) / d;
            double c = Math.cos(d * seconds), s = Math.sin(d * seconds), e = Math.exp(-a * seconds);
            value = (float) (target + e * (x * c + b * s));
            velocity = (float) (e * ((-a * x + d * b) * c + (-a * b - d * x) * s));
        }
    }

    boolean settled() {
        return Math.abs(value - target) < .001f && Math.abs(velocity) < .01f;
    }

    float optical() {
        return Math.max(0, Math.min(1, value));
    }

    float scale() {
        return Math.max(-.18f, Math.min(1.12f, value));
    }
}
