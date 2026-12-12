package com.shwan.quotaglass;

final class SwipePolicy {

    static boolean horizontal(float dx, float dy, float slop) {
        return Math.abs(dx) > slop * 2 && Math.abs(dx) > Math.abs(dy) * 1.35f;
    }

    static boolean advance(
            float dx, float velocity, float width, float density, boolean valid, boolean canceled) {
        return !canceled
                && valid
                && (Math.abs(dx) > Math.max(48 * density, width * .18f)
                        || (Math.abs(velocity) > 600 * density
                                && Math.abs(dx) > 24 * density
                                && Math.signum(velocity) == Math.signum(dx)));
    }
}
