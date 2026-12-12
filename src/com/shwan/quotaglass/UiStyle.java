package com.shwan.quotaglass;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

final class UiStyle {

    static final int DESTRUCTIVE_FILL = 0xffc62828;

    @SuppressWarnings("deprecation")
    static void systemBars(Activity activity, boolean dark) {
        Window window = activity.getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setStatusBarContrastEnforced(false);
        window.setNavigationBarContrastEnforced(false);
        window.getInsetsController().setSystemBarsAppearance(dark ? 0 : 24, 24);
    }

    static final String[] NAMES = {"液态玻璃", "灵动光效", "毛玻璃"};

    static final String[] MATERIAL_CHOICES = {"自动", "液态玻璃", "灵动光效", "毛玻璃"};

    static int mode(Context c) {
        AppearanceState state = AppearanceState.from(c);
        if (state != null) return state.config.material;
        if (AppearancePreferences.automatic(UiPreferences.p(c))) return 0;
        return AppearancePreferences.manual(UiPreferences.p(c));
    }

    static int transparency(Context c) {
        return GlassTransparency.clamp(
                UiPreferences.p(c).getInt(GlassTransparency.KEY, GlassTransparency.DEFAULT));
    }

    static int dp(Context c, int n) {
        return Math.round(n * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    static GradientDrawable widgetSurface(Context c, int radius) {
        ThemeColors t = new ThemeColors(c);
        boolean dark = ThemeColors.isDark(c);
        int top = ThemeColors.blend(t.card, t.fill, dark ? .10f : .025f),
                bottom = ThemeColors.blend(t.card, t.fill, dark ? .22f : .10f);
        GradientDrawable d =
                new GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        new int[] {
                            (top & 0xffffff) | 0x98000000, (bottom & 0xffffff) | 0x58000000
                        });
        d.setCornerRadius(dp(c, radius));
        d.setStroke(dp(c, 1), dark ? 0x40ffffff : 0xb0ffffff);
        return d;
    }

    static int buttonForeground(Context c) {
        return buttonForeground(c, new ThemeColors(c));
    }

    static int buttonFill(ThemeColors t) {
        return new ButtonPalette(t, .88f).fill;
    }

    static int buttonForeground(ThemeColors t) {
        return new ButtonPalette(t, .88f).foreground;
    }

    static ButtonPalette buttonPalette(Context c, ThemeColors t) {
        return new ButtonPalette(t, buttonOpacity(c));
    }

    static ButtonPalette homeButtonPalette(Context c, ThemeColors t) {
        return ButtonPalette.whiteOnTheme(t, buttonOpacity(c));
    }

    private static float buttonOpacity(Context c) {
        return mode(c) == 0 ? GlassTransparency.opacity(.82f, transparency(c), true) : .88f;
    }

    static int buttonForeground(Context c, ThemeColors t) {
        return buttonPalette(c, t).foreground;
    }

    static ColorStateList buttonText(Context c, ThemeColors t) {
        return new ColorStateList(
                new int[][] {new int[] {-android.R.attr.state_enabled}, new int[] {}},
                new int[] {t.muted, buttonForeground(c, t)});
    }

    static ColorStateList homeButtonText(ThemeColors t) {
        return new ColorStateList(
                new int[][] {new int[] {-android.R.attr.state_enabled}, new int[] {}},
                new int[] {0x99ffffff, Color.WHITE});
    }

    static ColorStateList switchTrack(ThemeColors t) {
        return new ColorStateList(
                new int[][] {new int[] {android.R.attr.state_checked}, new int[] {}},
                new int[] {
                    ThemeColors.blend(ThemeColors.blend(t.card, t.fill, .92f), t.fg, .10f),
                    ThemeColors.blend(t.card, t.muted, .32f)
                });
    }

    static RippleDrawable ripple(Context c, Drawable content, int radius) {
        ThemeColors t = new ThemeColors(c);
        return new RippleDrawable(
                ColorStateList.valueOf(t.fill & 0xffffff | 0x20000000),
                content,
                round(0xffffffff, dp(c, radius)));
    }

    /** Borderless actions have no painted button boundary; foreground states remain visible. */
    static void textAction(TextView view) {
        view.setTag(R.id.text_action, Boolean.TRUE);
        view.setBackground(null);
        view.setTextSize(14);
        view.setFocusable(true);
        view.setMinHeight(dp(view.getContext(), 48));
        view.setMinWidth(dp(view.getContext(), 48));
        textActionPalette(view);
    }

    static void textActionPalette(View view) {
        if (!(view instanceof TextView) || !Boolean.TRUE.equals(view.getTag(R.id.text_action)))
            return;
        TextView text = (TextView) view;
        int base = text.getTextColors().getDefaultColor();
        int feedback = ThemeColors.blend(base, new ThemeColors(view.getContext()).background, .38f);
        text.setTextColor(
                new ColorStateList(
                        new int[][] {
                            new int[] {-android.R.attr.state_enabled},
                            new int[] {android.R.attr.state_pressed},
                            new int[] {android.R.attr.state_focused},
                            new int[] {}
                        },
                        new int[] {(base & 0xffffff) | 0x61000000, feedback, feedback, base}));
    }

    static void touch(View v) {
        // Reserve font ascent/descent for tall glyphs; button minimums still govern normal size.
        if (v instanceof TextView) ((TextView) v).setIncludeFontPadding(true);
        // The switch already animates its own thumb. Scaling a full text-row
        // background moves its native hotspot away from that thumb.
        if (v instanceof LiquidSwitch) return;
        if (Boolean.TRUE.equals(v.getTag(R.id.text_action))) return;
        boundNativeButtonFeedback(v);
        if (Boolean.TRUE.equals(v.getTag(R.id.text_action))) return;
        PressMotion.install(v);
        v.setOnTouchListener(
                (w, e) -> {
                    if (!w.isEnabled()) return false;
                    GlassTouch.track(w, e);
                    if (w.getBackground() instanceof GlassMaterial.Surface) {
                        GlassMaterial m = ((GlassMaterial.Surface) w.getBackground()).material;
                        m.touch(e.getX(), e.getY());
                        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) m.press(true);
                        if (e.getActionMasked() == MotionEvent.ACTION_UP
                                || e.getActionMasked() == MotionEvent.ACTION_CANCEL
                                || e.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN
                                || e.getActionMasked() == MotionEvent.ACTION_MOVE
                                        && (e.getX() < 0
                                                || e.getY() < 0
                                                || e.getX() > w.getWidth()
                                                || e.getY() > w.getHeight())) m.press(false);
                    }
                    if (w.getBackground() != null) w.getBackground().setHotspot(e.getX(), e.getY());
                    PressMotion.event(w, e);
                    return false;
                });
    }

    private static void boundNativeButtonFeedback(View view) {
        if (!(view instanceof Button) || view instanceof CompoundButton) return;
        RippleDrawable background = findRipple(view.getBackground());
        // Content or mask layers already constrain their ripple; keep those objects.
        if (background == null || background.getNumberOfLayers() != 0) return;
        int left = view.getPaddingLeft(), top = view.getPaddingTop();
        int right = view.getPaddingRight(), bottom = view.getPaddingBottom();
        textAction((TextView) view);
        view.setPadding(left, top, right, bottom);
    }

    private static RippleDrawable findRipple(Drawable background) {
        for (int depth = 0; depth < 8 && background != null; depth++) {
            if (background instanceof RippleDrawable) return (RippleDrawable) background;
            if (!(background instanceof DrawableWrapper)) break;
            background = ((DrawableWrapper) background).getDrawable();
        }
        return null;
    }

    static boolean updateRipple(View view, int color) {
        RippleDrawable ripple = findRipple(view.getBackground());
        if (ripple == null) return false;
        ripple.setColor(ColorStateList.valueOf(color));
        return true;
    }

    static final String[] FONT_NAMES = {"思源黑体", "跟随系统", "Roboto", "思源宋体", "Inter"};

    static int fontMode(Context c) {
        return Math.max(0, Math.min(4, UiPreferences.p(c).getInt(PreferenceKeys.FONT_MODE, 0)));
    }

    static Typeface typeface(Context c, boolean bold) {
        return typeface(c, fontMode(c), bold);
    }

    static Typeface typeface(Context c, int mode, boolean bold) {
        if (mode == 1)
            return Typeface.create(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        int resource =
                mode == 2
                        ? R.font.roboto_sans
                        : mode == 3
                                ? R.font.serif_sans
                                : mode == 4 ? R.font.inter_sans : R.font.interface_sans;
        return Typeface.create(
                c.getResources().getFont(resource), bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    static void font(TextView v) {
        v.setTypeface(typeface(v.getContext(), false));
        v.setLineSpacing(0, 1.2f);
        v.setIncludeFontPadding(false);
        SystemTextMetrics.bind(v);
    }

    static AlertDialog show(AlertDialog.Builder b) {
        AlertDialog d = b.create();
        prepare(d);
        d.show();
        return d;
    }

    /** Inflate, style and size BEFORE showing. No second layout after opening. */
    static void prepare(AlertDialog d) {
        d.create();
        decorate(d);
    }

    @SuppressWarnings("deprecation")
    static void decorate(AlertDialog d) {
        Window w = d.getWindow();
        if (w == null) return;
        Context c = d.getContext();
        ThemeColors t = new ThemeColors(c);
        dialogSurface(w, t);
        GlassTouch.watch(w);
        w.getDecorView().setClipToOutline(true);
        w.setDimAmount(.18f);
        WindowManager.LayoutParams a = w.getAttributes();
        a.width =
                Math.min(c.getResources().getDisplayMetrics().widthPixels - dp(c, 40), dp(c, 420));
        a.height = WindowManager.LayoutParams.WRAP_CONTENT;
        a.gravity = Gravity.CENTER;
        a.x = 0;
        a.y = 0;
        a.windowAnimations =
                InteractionMotion.enabled()
                        ? InteractionMotion.reduced()
                                ? R.style.DialogMotionReduced
                                : R.style.DialogMotion
                        : 0;
        w.setAttributes(a);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        styleTree(w.getDecorView(), t);
        ListView list = d.getListView();
        if (list != null) {
            final View[] pressed = {null};
            final float[] start = {0, 0};
            list.setOnTouchListener(
                    (v, event) -> {
                        int action = event.getActionMasked();
                        if (action == MotionEvent.ACTION_DOWN) {
                            int position =
                                    list.pointToPosition((int) event.getX(), (int) event.getY());
                            pressed[0] =
                                    position == ListView.INVALID_POSITION
                                            ? null
                                            : list.getChildAt(
                                                    position - list.getFirstVisiblePosition());
                            start[0] = event.getX();
                            start[1] = event.getY();
                        }
                        if (pressed[0] != null) {
                            View row = pressed[0];
                            MotionEvent local = MotionEvent.obtain(event);
                            local.offsetLocation(-row.getLeft(), -row.getTop());
                            if (action == MotionEvent.ACTION_MOVE
                                    && Math.hypot(event.getX() - start[0], event.getY() - start[1])
                                            > ViewConfiguration.get(v.getContext())
                                                    .getScaledTouchSlop())
                                local.setAction(MotionEvent.ACTION_CANCEL);
                            PressMotion.event(row, local);
                            boolean stop =
                                    local.getActionMasked() == MotionEvent.ACTION_CANCEL
                                            || action == MotionEvent.ACTION_UP;
                            local.recycle();
                            if (stop) pressed[0] = null;
                        }
                        return false;
                    });
        }
    }

    /**
     * Separate system Window backdrop, never an app-root screenshot. Readability fallback is
     * opaque.
     */
    static void dialogSurface(Window w, ThemeColors t) {
        WeakReference<DialogSurface> previous = dialogSurfaces.get(w);
        DialogSurface surface = previous == null ? null : previous.get();
        if (surface == null) {
            surface = new DialogSurface(w);
            dialogSurfaces.put(w, new WeakReference<>(surface));
        }
        w.setBackgroundDrawable(surface.background);
        DialogBlur.bind(w, surface.fill, t);
    }

    private static final WeakHashMap<Window, WeakReference<DialogSurface>> dialogSurfaces =
            new WeakHashMap<>();

    private static final class DialogSurface implements View.OnAttachStateChangeListener {

        final GradientDrawable fill;

        final Drawable background;

        final GlassTouch light;

        DialogSurface(Window window) {
            Context context = window.getContext();
            View decor = window.getDecorView();
            fill = round(0, dp(context, 28));
            light = new GlassTouch(decor);
            background =
                    new LayerDrawable(new Drawable[] {fill}) {

                        @Override
                        public void draw(Canvas canvas) {
                            super.draw(canvas);
                            if (mode(context) == 0)
                                light.draw(canvas, new RectF(getBounds()), dp(context, 28));
                        }
                    };
            decor.addOnAttachStateChangeListener(this);
            if (decor.isAttachedToWindow()) light.observe();
        }

        public void onViewAttachedToWindow(View view) {
            light.observe();
        }

        public void onViewDetachedFromWindow(View view) {
            light.release();
        }
    }

    private static void styleTree(View v, ThemeColors t) {
        if (v instanceof TextView) {
            TextView x = (TextView) v;
            font(x);
            x.setText(UiStrings.t(x.getContext(), x.getText()));
            if (x instanceof EditText)
                ((EditText) x)
                        .setHint(
                                SystemTextMetrics.wrap(
                                        x, UiStrings.t(x.getContext(), ((EditText) x).getHint())));
            x.setTextColor(v instanceof Button ? t.accent : t.fg);
            if (v.getId() == v.getResources().getIdentifier("alertTitle", "id", "android")) {
                x.setTypeface(typeface(v.getContext(), true));
                x.setTextSize(22);
            }
            if (v.getId() == android.R.id.message) {
                x.setTextSize(16);
                x.setPadding(
                        dp(v.getContext(), 24),
                        dp(v.getContext(), 10),
                        dp(v.getContext(), 24),
                        dp(v.getContext(), 20));
            }
            if (v instanceof Button) {
                x.setAllCaps(false);
                if (v.getId() == android.R.id.button1
                        || v.getId() == android.R.id.button2
                        || v.getId() == android.R.id.button3) textAction(x);
                touch(x);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) styleTree(g.getChildAt(i), t);
        }
    }
}
