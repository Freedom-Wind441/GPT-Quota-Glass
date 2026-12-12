package android.graphics;

public class Color {
    public static final int WHITE = 0xffffffff, BLACK = 0xff000000;

    public static int red(int c) {
        return c >> 16 & 255;
    }

    public static int green(int c) {
        return c >> 8 & 255;
    }

    public static int blue(int c) {
        return c & 255;
    }

    public static int rgb(int r, int g, int b) {
        return 0xff000000 | r << 16 | g << 8 | b;
    }

    public static void colorToHSV(int c, float[] h) {
        java.awt.Color.RGBtoHSB(red(c), green(c), blue(c), h);
        h[0] *= 360;
    }

    public static int HSVToColor(float[] h) {
        return java.awt.Color.HSBtoRGB(h[0] / 360, h[1], h[2]);
    }
}
