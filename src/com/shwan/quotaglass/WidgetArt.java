package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * RemoteViews cannot sample launcher wallpaper. These pixels retain real alpha, not a wallpaper
 * screenshot.
 */
final class WidgetArt {

    static int progressColor(int seed) {
        // Geometry uses the chosen color exactly. Text contrast is handled separately.
        return seed | 0xff000000;
    }

    static Bitmap immutable(Bitmap bitmap) {
        Bitmap copy = bitmap.copy(Bitmap.Config.ARGB_8888, false);
        bitmap.recycle();
        return copy;
    }

    static Bitmap bar(Context c, int scope, boolean vertical, int seed) {
        return ratioBar(Store.period(c, scope).remaining.orElse(0), vertical, seed);
    }

    static Bitmap ratioBar(double remaining, boolean vertical, int seed) {
        int width = vertical ? 4 : 96, height = vertical ? 96 : 4;
        Bitmap b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        Paint p = new Paint(3);
        p.setColor(0x601d2d45);
        canvas.drawRoundRect(0, 0, width, height, 2, 2, p);
        float ratio = (float) remaining;
        p.setColor(progressColor(seed));
        if (ratio > 0)
            canvas.drawRoundRect(
                    0,
                    vertical ? height * (1 - ratio) : 0,
                    vertical ? width : width * ratio,
                    height,
                    2,
                    2,
                    p);
        return immutable(b);
    }
}
