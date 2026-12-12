package com.shwan.quotaglass;

/** Pure position mapping. No animator, clock, state latch or business dependency. */
final class ScrollChromePolicy {

    static float smooth(float value) {
        float p = Math.max(0, Math.min(1, value));
        return p * p * (3 - 2 * p);
    }

    static float progress(float scroll, float start, float height) {
        return smooth((scroll - start) / Math.max(1, height));
    }
}
