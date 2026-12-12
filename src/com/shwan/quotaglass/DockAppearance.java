package com.shwan.quotaglass;

/** Dock foreground and selection paint share the material's opacity contract. */
final class DockAppearance {

    static float opacity(int mode) {
        return mode == 2 ? .86f : mode == 1 ? .48f : .10f;
    }

    static final class Selection {

        final int fill, foreground;

        Selection(int fill, int foreground) {
            this.fill = fill;
            this.foreground = foreground;
        }
    }

    private static double readability(int foreground, int fill, ThemeColors colors, float alpha) {
        double result = Double.POSITIVE_INFINITY;
        for (int base : new int[] {colors.background, colors.card, colors.tint}) {
            int surface = ThemeColors.blend(base, fill, alpha);
            result = Math.min(result, ThemeColors.contrast(foreground, surface));
            // The same small pressed highlight used by GlassMaterial.
            result =
                    Math.min(
                            result,
                            ThemeColors.contrast(
                                    foreground, ThemeColors.blend(surface, 0xffffffff, 10 / 255f)));
        }
        return result;
    }

    private static int foreground(int fill, ThemeColors colors, float alpha) {
        if (readability(colors.accent, fill, colors, alpha) >= 4.5) return colors.accent;
        int best = colors.fg;
        for (int candidate : new int[] {0xffffffff, 0xff191919, 0xff000000})
            if (readability(candidate, fill, colors, alpha)
                    > readability(best, fill, colors, alpha)) best = candidate;
        return best;
    }

    static Selection selection(ThemeColors colors, int mode) {
        return selection(colors, opacity(mode));
    }

    static Selection selection(ThemeColors colors, float alpha) {
        int foreground = foreground(colors.fill, colors, alpha);
        return new Selection(colors.fill, foreground);
    }
}
