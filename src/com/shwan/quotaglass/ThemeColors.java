package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Color;

public final class ThemeColors {

    public final int background, card, fg, muted, accent, onAccent, tint, fill, onFill;

    public static boolean isDark(Context c) {
        int m = UiPreferences.p(c).getInt(PreferenceKeys.THEME_MODE, 0);
        return m == 2 || m == 0 && (c.getResources().getConfiguration().uiMode & 0x30) == 0x20;
    }

    public ThemeColors(Context c) {
        this(resolve(c));
    }

    private ThemeColors(ThemeColors value) {
        background = value.background;
        card = value.card;
        fg = value.fg;
        muted = value.muted;
        accent = value.accent;
        onAccent = value.onAccent;
        tint = value.tint;
        fill = value.fill;
        onFill = value.onFill;
    }

    private ThemeColors(
            int background,
            int card,
            int fg,
            int muted,
            int accent,
            int onAccent,
            int tint,
            int fill,
            int onFill) {
        this.background = background;
        this.card = card;
        this.fg = fg;
        this.muted = muted;
        this.accent = accent;
        this.onAccent = onAccent;
        this.tint = tint;
        this.fill = fill;
        this.onFill = onFill;
    }

    private static ThemeColors resolve(Context c) {
        boolean dark = isDark(c);
        if (ColorPreferences.source(UiPreferences.p(c)) == ColorPreferences.DYNAMIC) {
            SystemPalette system = SystemPalette.read(c, dark);
            if (system != null) {
                int accent = readable(system.primary, system.surface);
                int fg = readable(system.foreground, system.background);
                int muted = readable(system.muted, system.background);
                return new ThemeColors(
                        system.background,
                        system.surface,
                        fg,
                        muted,
                        accent,
                        foreground(accent),
                        system.container,
                        system.primary,
                        foreground(system.primary));
            }
        }
        return new ThemeColors(ColorPreferences.manual(UiPreferences.p(c)), dark);
    }

    static int seed(Context c) {
        return new ThemeColors(c).fill;
    }

    /** Shared neutral track for quota rings and bars, including dynamic palettes. */
    int quotaTrack() {
        return blend(card, fg, .12f);
    }

    int readableOn(int requested, int surface) {
        return readable(requested, surface);
    }

    /**
     * Graphical marks start from the chosen color; any role-specific blend is applied by the view.
     */
    int dataFill() {
        return fill;
    }

    static String fingerprint(Context c) {
        ThemeColors p = new ThemeColors(c);
        return p.fill
                + ":"
                + p.tint
                + ":"
                + p.background
                + ":"
                + p.card
                + ":"
                + p.fg
                + ":"
                + p.muted;
    }

    private static int foreground(int fill) {
        return contrast(Color.WHITE, fill) >= contrast(Color.BLACK, fill)
                ? Color.WHITE
                : Color.BLACK;
    }

    private static int readable(int color, int background) {
        return contrast(color, background) >= 4.5 ? color : foreground(background);
    }

    static ThemeColors interpolate(ThemeColors from, ThemeColors to, float value) {
        if (value >= 1) return to;
        float t = Math.max(0, value);
        int background = blend(from.background, to.background, t),
                card = blend(from.card, to.card, t);
        int accent = readable(blend(from.accent, to.accent, t), card),
                fill = blend(from.fill, to.fill, t);
        return new ThemeColors(
                background,
                card,
                readable(blend(from.fg, to.fg, t), background),
                readable(blend(from.muted, to.muted, t), background),
                accent,
                foreground(accent),
                blend(from.tint, to.tint, t),
                fill,
                foreground(fill));
    }

    public ThemeColors(int seed, boolean dark) {
        float[] h = new float[3];
        Color.colorToHSV(seed, h);
        background = dark ? 0xff08080a : 0xffffffff;
        card = dark ? 0xff19191c : 0xfff7f8fa;
        fg = dark ? 0xfff4f4f4 : 0xff191919;
        muted = dark ? 0xffc3c3c3 : 0xff595959;
        int a = Color.HSVToColor(new float[] {h[0], h[1], h[2]});
        while (contrast(a, card) < 4.5) {
            float[] v = new float[3];
            Color.colorToHSV(a, v);
            v[2] += dark ? .025f : -.025f;
            if (v[2] < .03f || v[2] > .99f) {
                a = dark ? Color.WHITE : Color.BLACK;
                break;
            }
            a = Color.HSVToColor(v);
        }
        fill = seed;
        accent = a;
        onAccent = contrast(Color.WHITE, a) >= contrast(Color.BLACK, a) ? Color.WHITE : Color.BLACK;
        onFill =
                contrast(Color.WHITE, fill) >= contrast(Color.BLACK, fill)
                        ? Color.WHITE
                        : Color.BLACK;
        tint = blend(card, fill, dark ? .10f : .045f);
    }

    static int blend(int a, int b, float t) {
        return Color.rgb(
                Math.round(Color.red(a) * (1 - t) + Color.red(b) * t),
                Math.round(Color.green(a) * (1 - t) + Color.green(b) * t),
                Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }

    static double channel(int x) {
        double v = x / 255.0;
        return v <= .04045 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4);
    }

    static double luminance(int c) {
        return .2126 * channel(Color.red(c))
                + .7152 * channel(Color.green(c))
                + .0722 * channel(Color.blue(c));
    }

    static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
    }
}
