package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/** Window capability observation; saved material and transparency remain user intent. */
final class DialogBlur implements View.OnAttachStateChangeListener {

    private static final WeakHashMap<Window, WeakReference<DialogBlur>> bindings =
            new WeakHashMap<>();

    private final Window window;

    private GradientDrawable fill;

    private int tint, material, transparency;

    private final WindowManager manager;

    private boolean active, registered, observationValid;

    private long generation;

    private Consumer<Boolean> changed;

    private DialogBlur(Window window, GradientDrawable fill, ThemeColors colors) {
        this.window = window;
        Context c = window.getContext();
        manager = c.getSystemService(WindowManager.class);
        update(fill, colors);
    }

    static void bind(Window window, GradientDrawable fill, ThemeColors colors) {
        WeakReference<DialogBlur> previous = bindings.get(window);
        DialogBlur existing = previous == null ? null : previous.get();
        if (existing != null) {
            existing.update(fill, colors);
            return;
        }
        DialogBlur binding = new DialogBlur(window, fill, colors);
        bindings.put(window, new WeakReference<>(binding));
        View decor = window.getDecorView();
        decor.addOnAttachStateChangeListener(binding);
        if (decor.isAttachedToWindow()) binding.onViewAttachedToWindow(decor);
    }

    private void update(GradientDrawable fill, ThemeColors colors) {
        this.fill = fill;
        tint = colors.tint;
        material = UiStyle.mode(window.getContext());
        transparency = UiStyle.transparency(window.getContext());
        apply((!active || observationValid) && enabled());
    }

    private boolean enabled() {
        try {
            return manager != null && manager.isCrossWindowBlurEnabled();
        } catch (RuntimeException unavailable) {
            Log.w("QuotaGlass", "Window blur unavailable", unavailable);
            return false;
        }
    }

    private void apply(boolean blur) {
        int alpha = blur ? (material == 2 ? 235 : 215) : 255;
        if (blur && material == 0)
            alpha = Math.round(255 * GlassTransparency.opacity(215 / 255f, transparency, true));
        fill.setColor((tint & 0xffffff) | (alpha << 24));
        try {
            window.setBackgroundBlurRadius(
                    blur ? UiStyle.dp(window.getContext(), material == 2 ? 24 : 14) : 0);
        } catch (RuntimeException unavailable) {
            fill.setColor(tint | 0xff000000);
            Log.w("QuotaGlass", "Using opaque dialog fallback", unavailable);
        }
    }

    public void onViewAttachedToWindow(View view) {
        if (active) return;
        active = true;
        observationValid = false;
        final long epoch = ++generation;
        apply(enabled());
        if (registered && !unregister()) {
            apply(false);
            return;
        }
        WeakReference<DialogBlur> reference = new WeakReference<>(this);
        changed =
                enabled -> {
                    DialogBlur binding = reference.get();
                    if (binding != null && binding.active && epoch == binding.generation)
                        binding.apply(Boolean.TRUE.equals(enabled));
                };
        if (manager != null) {
            try {
                manager.addCrossWindowBlurEnabledListener(
                        window.getContext().getMainExecutor(), changed);
                registered = true;
                observationValid = true;
            } catch (RuntimeException unavailable) {
                observationValid = false;
                apply(false);
                Log.w("QuotaGlass", "Window blur observation unavailable", unavailable);
            }
        }
    }

    public void onViewDetachedFromWindow(View view) {
        active = false;
        observationValid = false;
        generation++;
        unregister();
    }

    private boolean unregister() {
        if (registered) {
            try {
                manager.removeCrossWindowBlurEnabledListener(changed);
            } catch (RuntimeException unavailable) {
                Log.w("QuotaGlass", "Window blur listener release failed", unavailable);
                return false;
            }
            registered = false;
        }
        changed = null;
        return true;
    }
}
