package com.shwan.quotaglass;

/** Shared fit-first policy. Ring geometry and native text bands are evaluated together. */
public final class WidgetLayoutPolicy {

    public static final int[] WIDTHS = {120, 220, 300, 480};

    public static final int[] HEIGHTS = {80, 180, 320, 560};

    public final boolean stacked, tiny, ring, details, full;

    public final int padding;

    public WidgetLayoutPolicy(int width, int height, float fontScale, boolean dual) {
        float scale = Math.max(1, Math.min(2, fontScale));
        int count = dual ? 2 : 1;
        padding = Math.max(8, Math.min(20, Math.round(Math.min(width, height) * .05f)));
        float w = Math.max(0, width - 2 * padding), h = Math.max(0, height - 2 * padding);
        float sideW = (w - (dual ? 10 : 0)) / count, sideH = h;
        float tallW = w, tallH = (h - (dual ? 10 : 0)) / count;
        float side = diameter(sideW, sideH, scale), tall = diameter(tallW, tallH, scale);
        ring = Math.max(side, tall) > 0;
        // Prefer the arrangement that affords the larger readable ring. Single quota has no split.
        stacked = ring ? dual && tall > side : height > width && tallH >= 64;
        tiny = !ring && !stacked;
        float cellW = stacked ? tallW : sideW, cellH = stacked ? tallH : sideH;
        // First remove the reset band. Its 13% share must fit a readable native text line.
        details =
                ring
                        && cellW >= 125 * scale
                        && cellH * .13f >= 17 * scale
                        && Math.min(cellW, cellH * .70f) >= 68 * scale;
        full = details;
    }

    private static float diameter(float width, float height, float scale) {
        // With the reset band gone the title/ring shares are 13/87 and 70/87.
        // Reserve label line height and enough circle area for a centered 100%.
        float diameter = Math.min(width, height * 70 / 87);
        return height * 13 / 87 >= 17 * scale && diameter >= 68 * scale ? diameter : 0;
    }
}
