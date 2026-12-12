package com.shwan.quotaglass;

import android.graphics.Color;

/** A shared primary-button foreground and fill, computed for the actual material opacity. */
final class ButtonPalette {

    final int fill, foreground;

    ButtonPalette(ThemeColors theme, float opacity) {
        this(theme, opacity, false);
    }

    static ButtonPalette whiteOnTheme(ThemeColors theme, float opacity) {
        return new ButtonPalette(theme, opacity, true);
    }

    private ButtonPalette(ThemeColors theme, float opacity, boolean whiteOnly) {
        int original = theme.fill;
        fill = original;
        if (whiteOnly) {
            foreground = Color.WHITE;
            return;
        }
        foreground =
                minimumContrast(theme, original, Color.WHITE, opacity)
                                >= minimumContrast(theme, original, Color.BLACK, opacity)
                        ? Color.WHITE
                        : Color.BLACK;
    }

    private static double minimumContrast(
            ThemeColors theme, int fill, int foreground, float opacity) {
        float alpha = Math.round(255 * opacity) / 255f;
        double minimum = Double.POSITIVE_INFINITY;
        for (int background : new int[] {theme.background, theme.card, theme.tint})
            for (float effectiveAlpha : new float[] {alpha, 1f})
                for (float press : new float[] {0, 1}) {
                    int surface =
                            ThemeColors.blend(
                                    background,
                                    ThemeColors.blend(fill, Color.BLACK, .06f * press),
                                    effectiveAlpha);
                    minimum = Math.min(minimum, ThemeColors.contrast(foreground, surface));
                    minimum =
                            Math.min(
                                    minimum,
                                    ThemeColors.contrast(
                                            foreground,
                                            ThemeColors.blend(surface, Color.WHITE, 10 / 255f)));
                }
        return minimum;
    }
}
