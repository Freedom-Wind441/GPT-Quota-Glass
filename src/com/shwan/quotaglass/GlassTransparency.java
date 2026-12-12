package com.shwan.quotaglass;

/** Presentation paint preference, independent of Android and quota business rules. */
final class GlassTransparency {

    static final String KEY = "glass_transparency";

    static final int DEFAULT = 50;

    static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }

    // 50 preserves existing material. 100 is the clearest readable tint, not invisible controls.
    static float opacity(float baseline, int transparency, boolean primary) {
        int value = clamp(transparency);
        if (value == DEFAULT) return baseline;
        float floor = primary ? .72f : Math.min(.025f, baseline);
        return value > DEFAULT
                ? baseline + (floor - baseline) * (value - DEFAULT) / 50f
                : baseline + (.96f - baseline) * (DEFAULT - value) / 50f;
    }
}
