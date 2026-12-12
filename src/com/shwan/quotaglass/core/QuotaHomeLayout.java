package com.shwan.quotaglass.core;

/** Keep the two Claude quota windows readable on narrow or large-text screens. */
public final class QuotaHomeLayout {

    public static boolean stack(int widthDp, float fontScale) {
        return widthDp < 360 || !Float.isFinite(fontScale) || fontScale <= 0 || fontScale > 1.2f;
    }

    private QuotaHomeLayout() {}
}
