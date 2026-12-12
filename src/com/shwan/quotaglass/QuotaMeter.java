package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import com.shwan.quotaglass.core.QuotaSnapshot;

public final class QuotaMeter extends View {

    final Paint paint = new Paint(3);

    final int scope;

    final Context context;

    ThemeColors colors;

    final QuotaSnapshot.Period data;

    public QuotaMeter(Context c, int s, ThemeColors t) {
        super(c);
        context = c;
        scope = s;
        colors = t;
        data = Store.period(c, s);
        setContentDescription(Store.shortTitle(c, s) + "剩余 " + Store.value(c, s));
    }

    void palette(ThemeColors value) {
        colors = value;
        invalidate();
    }

    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float h = getHeight(), w = getWidth();
        paint.setColor(colors.quotaTrack());
        canvas.drawRoundRect(0, 0, w, h, h / 2, h / 2, paint);
        if (QuotaText.known(data)) {
            float remaining = (float) QuotaText.percent(data);
            paint.setColor(colors.fill);
            canvas.drawRoundRect(0, 0, w * remaining / 100, h, h / 2, h / 2, paint);
        }
    }

    public static Bitmap bitmap(Context c, int scope) {
        ThemeColors colors = new ThemeColors(c);
        Bitmap bitmap = Bitmap.createBitmap(480, 20, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(3);
        paint.setColor(colors.quotaTrack());
        canvas.drawRoundRect(0, 0, 480, 20, 10, 10, paint);
        if (QuotaText.known(Store.period(c, scope))) {
            paint.setColor(colors.fill);
            canvas.drawRoundRect(
                    0,
                    0,
                    480 * (float) QuotaText.percent(Store.period(c, scope)) / 100,
                    20,
                    10,
                    10,
                    paint);
        }
        return bitmap;
    }
}
