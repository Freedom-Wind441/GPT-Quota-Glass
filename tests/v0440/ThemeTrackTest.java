package com.shwan.quotaglass;

public class ThemeTrackTest {
    public static void main(String[] args) {
        int count = 0;
        for (boolean dark : new boolean[]{false, true}) {
            for (int seed : new int[]{0xff007aff, 0xff267a65, 0xffc64380}) {
                ThemeColors colors = new ThemeColors(seed, dark);
                if (colors.quotaTrack() != ThemeColors.blend(colors.card, colors.fg, .12f))
                    throw new AssertionError("track must follow the resolved surface and foreground");
                if (colors.quotaTrack() == colors.card || colors.quotaTrack() == colors.fg)
                    throw new AssertionError("track should remain an intermediate neutral tone");
                count += 2;
                for (int surface : new int[]{colors.tint, 0xff000000, 0xffffffff, seed}) {
                    if (ThemeColors.contrast(colors.readableOn(colors.fg, surface), surface) < 4.5
                            || ThemeColors.contrast(colors.readableOn(colors.muted, surface), surface) < 4.5)
                        throw new AssertionError("widget text must remain readable against its surface");
                    count += 2;
                }
            }
        }
        System.out.println("PASS quota track palette " + count);
    }
}
