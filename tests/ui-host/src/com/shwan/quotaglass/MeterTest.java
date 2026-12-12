package com.shwan.quotaglass;

public class MeterTest {
    public static void main(String[] a) {
        android.content.Context c = new android.content.Context();
        android.graphics.Bitmap b = QuotaMeter.bitmap(c, 1);
        if (b.fills.size() != 1)
            throw new AssertionError("unknown filled");
        for (float v : new float[] {0, 25, 50, 100}) {
            Store.p(c).edit().putFloat("v1", v).apply();
            b = QuotaMeter.bitmap(c, 1);
            if (b.fills.size() != 2 || Math.abs(b.fills.get(1) - 480 * v / 100) > .01)
                throw new AssertionError("widget ratio");
            android.graphics.Bitmap screen =
                    android.graphics.Bitmap.createBitmap(
                            480, 20, android.graphics.Bitmap.Config.ARGB_8888);
            new QuotaMeter(c, 1, new ThemeColors(c)).onDraw(new android.graphics.Canvas(screen));
            if (!screen.fills.equals(b.fills))
                throw new AssertionError("screen/widget mismatch");
        }
        System.out.println("PASS V0.20 screen/widget fill ratios 0/25/50/100 and unknown state");
    }
}
