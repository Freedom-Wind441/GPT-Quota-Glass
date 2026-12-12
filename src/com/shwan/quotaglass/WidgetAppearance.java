package com.shwan.quotaglass;

import android.content.Context;

/** Rendering-only style: uses existing theme/material settings, no new preference schema. */
final class WidgetAppearance {

    final int seed, material, surface;

    WidgetAppearance(Context c) {
        this(ThemeColors.seed(c), UiStyle.mode(c));
    }

    WidgetAppearance(int seed, int material) {
        this.seed = seed;
        this.material = Math.max(0, Math.min(2, material));
        int pale = ThemeColors.blend(0xfff5f8fc, seed, this.material == 1 ? .07f : .035f);
        int alpha = this.material == 2 ? 210 : this.material == 1 ? 184 : 164;
        surface = (pale & 0xffffff) | (alpha << 24);
    }
}
