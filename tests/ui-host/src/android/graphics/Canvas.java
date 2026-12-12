package android.graphics;

public class Canvas {
    public Bitmap b;

    public Canvas(Bitmap b) {
        this.b = b;
    }

    public void drawRoundRect(
            float x, float y, float right, float bottom, float rx, float ry, Paint p) {
        b.fills.add(right);
        b.rectangles.add(new float[] {x, y, right, bottom});
        b.colors.add(p.color);
    }
}
