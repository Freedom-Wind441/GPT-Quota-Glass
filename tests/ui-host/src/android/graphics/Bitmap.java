package android.graphics;

public class Bitmap {
    public enum Config {
        ARGB_8888
    }

    public java.util.List<Float> fills = new java.util.ArrayList<>();
    public java.util.List<float[]> rectangles = new java.util.ArrayList<>();
    public java.util.List<Integer> colors = new java.util.ArrayList<>();
    public boolean mutable = true, recycled;

    public static Bitmap createBitmap(int w, int h, Config c) {
        return new Bitmap();
    }

    public Bitmap copy(Config c, boolean mutable) {
        Bitmap b = new Bitmap();
        b.fills.addAll(fills);
        b.rectangles.addAll(rectangles);
        b.colors.addAll(colors);
        b.mutable = mutable;
        return b;
    }

    public void recycle() {
        recycled = true;
    }
}
