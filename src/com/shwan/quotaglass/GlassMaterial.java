package com.shwan.quotaglass;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RecordingCanvas;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.animation.PathInterpolator;

/**
 * Native View adapter: live layer -> color controls -> blur -> lens -> clear foreground. SDF and
 * circle mapping adapted from Kyant (2025), Apache-2.0. No Compose dependency.
 */
final class GlassMaterial implements ViewTreeObserver.OnPreDrawListener {

    enum Role {
        NAVIGATION,
        SELECTION,
        THUMB,
        BUTTON,
        HOME_BUTTON,
        DESTRUCTIVE,
        CARD,
        FLOATING,
        OOBE_ORB
    }

    interface Overlay {

        void draw(Canvas canvas);
    }

    static boolean capturing;

    // Circle mapping and SDF normals adapted from Kyant/Backdrop, pinned in docs/glass-v03816.
    static final String LENS =
            "uniform shader content; uniform float2 size; uniform float margin;uniform float"
                + " radius; uniform float width; uniform float amount;uniform float depth; uniform"
                + " float dispersion;float sd(float2 q,float2 h,float r){float2"
                + " d=abs(q)-(h-r);return length(max(d,0.0))+min(max(d.x,d.y),0.0)-r;}float2"
                + " normal(float2 q,float2 h,float r){float2"
                + " d=abs(q)-(h-r);if(d.x>=0.0||d.y>=0.0)return"
                + " sign(q)*normalize(max(d,0.0)+float2(.00001));return"
                + " sign(q)*float2(step(d.y,d.x),1.0-step(d.y,d.x));}half4 main(float2 p){float2"
                + " h=size*.5;float2 q=p-float2(margin)-h;float"
                + " s=sd(q,h,radius);if(s<=-width||amount<=0.0)return content.eval(p);float"
                + " z=clamp(1.0+min(s,0.0)/max(width,.001),0.0,1.0);float"
                + " d=(1.0-sqrt(max(0.0,1.0-z*z)))*amount;float2"
                + " n=normalize(normal(q,h,min(radius*1.5,min(h.x,h.y)))+depth*q/max(length(q),.001));float2"
                + " t=p-d*n;if(dispersion<=0.0)return content.eval(t);float2"
                + " spread=-d*n*dispersion*(.65+.35*abs(q.x*q.y/max(h.x*h.y,.001)));half4"
                + " red=content.eval(t+spread);half4 orange=content.eval(t+spread*(2.0/3.0));half4"
                + " yellow=content.eval(t+spread*(1.0/3.0));half4 green=content.eval(t);half4"
                + " cyan=content.eval(t-spread*(1.0/3.0));half4"
                + " blue=content.eval(t-spread*(2.0/3.0));half4 purple=content.eval(t-spread);half"
                + " a=(red.a+orange.a+yellow.a+green.a+cyan.a+blue.a+purple.a)/7.0;half3"
                + " rgb=half3((red.r+orange.r+yellow.r)/3.5+purple.r/7.0,"
                + "orange.g/7.0+(yellow.g+green.g+cyan.g)/3.5,(cyan.b+blue.b+purple.b)/3.0);return"
                + " half4(min(rgb,half3(a)),a);}";

    private final View owner;

    // White specular lobes follow the shape normal; no dark continuous outline.
    static final String HIGHLIGHT =
            "uniform float2 size; uniform float2 origin;uniform float radius;uniform float"
                + " width;uniform float intensity;float sd(float2 q,float2 h,float r){float2"
                + " d=abs(q)-(h-r);return length(max(d,0.0))+min(max(d.x,d.y),0.0)-r;}half4"
                + " main(float2 p){float2 h=size*.5;float2 q=p-origin-h;float2"
                + " d=abs(q)-(h-radius);float s=sd(q,h,radius);if(s>0.0)return half4(0.0);float2"
                + " n;if(d.x>=0.0||d.y>=0.0)n=sign(q)*normalize(max(d,0.0)+float2(.00001));else"
                + " n=sign(q)*float2(step(d.y,d.x),1.0-step(d.y,d.x));float"
                + " l=pow(abs(dot(n,float2(.70710678,-.70710678))),2.0);float"
                + " a=intensity*l*(1.0-smoothstep(0.0,max(width,.001),-s));return half4(a,a,a,a);}";

    final Role role;

    private ThemeColors colors;

    private ThemeColors selectionColors;

    private int selectionMode = -1;

    private float selectionOpacity = -1, buttonOpacity = -1;

    private DockAppearance.Selection selectionPaint;

    private ThemeColors buttonColors;

    private int buttonPaint;

    private final RenderNode sample = new RenderNode("glass-material");

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private LinearGradient fallbackEdge;

    private float edgeLeft, edgeTop, edgeRight, edgeBottom;

    private RadialGradient pressLight;

    private float lightX, lightY, lightRadius;

    private int lightColor;

    private final Path clip = new Path();

    private final RectF shape = new RectF(), shadow = new RectF();
    private final Matrix sourceGlobal = new Matrix(),
            ownerGlobal = new Matrix(),
            inverse = new Matrix(),
            mapping = new Matrix();
    private RuntimeShader lens, highlight, tabsLens;

    private boolean renderFailed;

    private boolean sampleRecording, tabsRecording;

    private RenderNode tabsSample;

    private float lastTabsStrength = -1;

    private RenderEffect effect;

    private float lastW = -1, lastH, lastRadius, lastBlur, lastRim, lastAmount;
    private int lastMode = -1, lastPad;

    private boolean lastTabs;

    private float press, touchX, touchY;
    private ValueAnimator animation, tintAnimation;

    private int tintMode;

    private float tintValue, tintTarget;

    Runnable selectionTintChanged;

    private ViewTreeObserver observer;

    private BackdropContent reference;

    private final float[] transform = new float[9], previous = new float[9];
    private int observedWidth = -1, observedHeight;

    private final GlassTouch light;

    private final AppearanceState appearance;

    private int appearanceEpoch = -1;

    private boolean lensAttempted;

    private LinearGradient fallbackEdge() {
        if (fallbackEdge == null
                || edgeLeft != shape.left
                || edgeTop != shape.top
                || edgeRight != shape.right
                || edgeBottom != shape.bottom) {
            int[] edge =
                    role == Role.OOBE_ORB
                            ? new int[] {
                                0x66ffffff, 0x00ffffff, (colors.accent & 0x00ffffff) | 0x48000000
                            }
                            : new int[] {0x70ffffff, 0x04ffffff, 0x22000000};
            fallbackEdge =
                    new LinearGradient(
                            shape.left,
                            shape.top,
                            shape.right,
                            shape.bottom,
                            edge,
                            new float[] {0, .55f, 1},
                            Shader.TileMode.CLAMP);
            edgeLeft = shape.left;
            edgeTop = shape.top;
            edgeRight = shape.right;
            edgeBottom = shape.bottom;
        }
        return fallbackEdge;
    }

    private RadialGradient pressLight(float height) {
        float radius = Math.max(1, height);
        int color = Color.argb(Math.round(10 * press), 255, 255, 255);
        if (pressLight == null
                || lightX != touchX
                || lightY != touchY
                || lightRadius != radius
                || lightColor != color) {
            pressLight =
                    new RadialGradient(touchX, touchY, radius, color, 0, Shader.TileMode.CLAMP);
            lightX = touchX;
            lightY = touchY;
            lightRadius = radius;
            lightColor = color;
        }
        return pressLight;
    }

    GlassMaterial(View owner, Role role) {
        this.owner = owner;
        this.role = role;
        colors = new ThemeColors(owner.getContext());
        light = new GlassTouch(owner);
        appearance = AppearanceState.from(owner.getContext());
        tintMode = UiStyle.mode(owner.getContext());
        tintValue = tintTarget = rawOpacity();
    }

    private boolean lensAllowed() {
        return Build.VERSION.SDK_INT >= 33
                && (appearance == null || appearance.config.path == AppearancePolicy.LENS);
    }

    private void syncAppearance() {
        if (appearance == null || appearanceEpoch == appearance.epoch) return;
        appearanceEpoch = appearance.epoch;
        renderFailed = appearance.config.path == AppearancePolicy.CLEAR;
        if (lensAllowed()
                && (lens == null
                        || highlight == null
                        || role == Role.SELECTION && tabsLens == null)) lensAttempted = false;
        lastW = -1;
    }

    private void reportFailure(boolean sampling) {
        if (appearance != null) appearance.failed(appearanceEpoch, sampling);
    }

    private void prepareLens() {
        if (lensAttempted || renderFailed || !lensAllowed()) return;
        lensAttempted = true;
        try {
            lens = new RuntimeShader(LENS);
            highlight = new RuntimeShader(HIGHLIGHT);
            if (role == Role.SELECTION) {
                tabsLens = new RuntimeShader(LENS);
                if (tabsSample == null) tabsSample = new RenderNode("glass-tabs");
            }
        } catch (RuntimeException unavailable) {
            lens = highlight = tabsLens = null;
            reportFailure(false);
            Log.w("QuotaGlass", "Lens unavailable", unavailable);
        }
    }

    void palette(ThemeColors value) {
        if (role == Role.OOBE_ORB && colors.accent != value.accent) fallbackEdge = null;
        colors = value;
        updateSelectionTint();
        owner.invalidate();
    }

    void paletteSilent(ThemeColors value) {
        if (role == Role.OOBE_ORB && colors.accent != value.accent) fallbackEdge = null;
        colors = value;
    }

    void state(float progress, float x, float y) {
        press = progress;
        touchX = x;
        touchY = y;
    }

    float dp(float value) {
        return value * owner.getResources().getDisplayMetrics().density;
    }

    void touch(float x, float y) {
        touchX = x;
        touchY = y;
    }

    void press(boolean down) {
        if (animation != null) {
            animation.cancel();
            animation = null;
        }
        float target = down ? 1 : 0;
        if (!InteractionMotion.enabled() || InteractionMotion.reduced()) {
            press = InteractionMotion.reduced() ? 0 : target;
            owner.invalidate();
            return;
        }
        animation = ValueAnimator.ofFloat(press, target);
        animation.setDuration(InteractionMotion.duration(down ? 100 : 220));
        animation.setInterpolator(new PathInterpolator(.2f, .8f, .2f, 1));
        animation.addUpdateListener(
                a -> {
                    if (!owner.isShown() || owner.getWindowVisibility() != View.VISIBLE) {
                        a.cancel();
                        animation = null;
                        press = 0;
                        return;
                    }
                    press = (Float) a.getAnimatedValue();
                    owner.invalidate();
                });
        animation.start();
    }

    void clearPress() {
        if (animation != null) {
            animation.cancel();
            animation = null;
        }
        press = 0;
        owner.invalidate();
    }

    float progress() {
        return press;
    }

    boolean supportsLens() {
        syncAppearance();
        return lensAllowed()
                && !renderFailed
                && lens != null
                && (role != Role.SELECTION || tabsLens != null);
    }

    // Foreground refraction fades in only during direct capsule interaction.
    static float tabRefraction(float progress) {
        float t = Math.max(0, Math.min(1, progress));
        return t * t * (3 - 2 * t);
    }

    static float opacity(Role role, int mode, boolean white) {
        if (role == Role.DESTRUCTIVE) return 1f;
        if (role == Role.BUTTON || role == Role.HOME_BUTTON) return mode == 0 ? .82f : .88f;
        if (role == Role.SELECTION) return DockAppearance.opacity(mode);
        if (mode == 2) return .86f;
        if (mode == 1) return .48f;
        if (role == Role.OOBE_ORB) return .035f;
        return role == Role.CARD
                ? (white ? .62f : .58f)
                : role == Role.THUMB ? .16f : role == Role.FLOATING ? .22f : (white ? .16f : .24f);
    }

    private float rawOpacity() {
        int mode = UiStyle.mode(owner.getContext());
        float base = opacity(role, mode, colors.background == Color.WHITE);
        return mode == 0 && role != Role.DESTRUCTIVE
                ? GlassTransparency.opacity(
                        base,
                        UiStyle.transparency(owner.getContext()),
                        role == Role.BUTTON || role == Role.HOME_BUTTON)
                : base;
    }

    private float paintOpacity() {
        return role == Role.SELECTION && tintAnimation != null ? tintValue : rawOpacity();
    }

    private void updateSelectionTint() {
        if (role != Role.SELECTION) return;
        int mode = UiStyle.mode(owner.getContext());
        float target = rawOpacity();
        if (mode == tintMode && target == tintTarget) return;
        float from = tintAnimation == null ? tintTarget : tintValue;
        boolean materialChanged = mode != tintMode;
        if (tintAnimation != null) {
            tintAnimation.cancel();
            tintAnimation = null;
        }
        tintMode = mode;
        tintTarget = target;
        if (!materialChanged
                || !InteractionMotion.enabled()
                || !owner.isAttachedToWindow()
                || from == target) {
            tintValue = target;
            return;
        }
        tintValue = from;
        tintAnimation = ValueAnimator.ofFloat(from, target);
        tintAnimation.setDuration(InteractionMotion.duration(InteractionMotion.FEEDBACK));
        tintAnimation.setInterpolator(InteractionMotion.curve());
        tintAnimation.addUpdateListener(
                a -> {
                    if (tintAnimation != a) return;
                    tintValue = (Float) a.getAnimatedValue();
                    if (a.getAnimatedFraction() >= 1) {
                        tintValue = tintTarget;
                        tintAnimation = null;
                    }
                    if (selectionTintChanged != null) selectionTintChanged.run();
                    owner.invalidate();
                });
        tintAnimation.start();
    }

    void finishTint() {
        if (tintAnimation != null) {
            tintAnimation.cancel();
            tintAnimation = null;
        }
        tintValue = tintTarget = rawOpacity();
        tintMode = UiStyle.mode(owner.getContext());
        if (selectionTintChanged != null) selectionTintChanged.run();
    }

    DockAppearance.Selection selectionAppearance() {
        int mode = UiStyle.mode(owner.getContext());
        float alpha = paintOpacity();
        if (selectionColors != colors || selectionMode != mode || selectionOpacity != alpha) {
            selectionPaint = DockAppearance.selection(colors, alpha);
            selectionColors = colors;
            selectionMode = mode;
            selectionOpacity = alpha;
        }
        return selectionPaint;
    }

    private int liquidButtonFill() {
        if (buttonColors != colors || buttonOpacity != paintOpacity()) {
            buttonPaint =
                    (role == Role.HOME_BUTTON
                                    ? UiStyle.homeButtonPalette(owner.getContext(), colors)
                                    : UiStyle.buttonPalette(owner.getContext(), colors))
                            .fill;
            buttonColors = colors;
            buttonOpacity = paintOpacity();
        }
        return buttonPaint;
    }

    void observe() {
        light.observe();
        if (observer == null) {
            observer = owner.getViewTreeObserver();
            observer.addOnPreDrawListener(this);
            observedWidth = -1;
        }
    }

    @Override
    public boolean onPreDraw() {
        // Keep observation for visibility recovery; no self-scheduled frame loop.
        if (!owner.isShown() || owner.getWindowVisibility() != View.VISIBLE) return true;
        if (appearance != null && appearance.config.path == AppearancePolicy.CLEAR) return true;
        ownerGlobal.reset();
        owner.transformMatrixToGlobal(ownerGlobal);
        BackdropContent src = reference != null ? reference : source();
        if (src != null) {
            sourceGlobal.reset();
            src.transformMatrixToGlobal(sourceGlobal);
            if (ownerGlobal.invert(inverse)) {
                mapping.setConcat(inverse, sourceGlobal);
                mapping.getValues(transform);
            }
        } else ownerGlobal.getValues(transform);
        boolean changed = observedWidth != owner.getWidth() || observedHeight != owner.getHeight();
        for (int i = 0; i < 9; i++) if (transform[i] != previous[i]) changed = true;
        if (changed) {
            System.arraycopy(transform, 0, previous, 0, 9);
            observedWidth = owner.getWidth();
            observedHeight = owner.getHeight();
            owner.invalidate();
        }
        return true;
    }

    void release() {
        finishTint();
        light.release();
        if (animation != null) {
            animation.cancel();
            animation = null;
        }
        press = 0;
        sample.discardDisplayList();
        if (tabsSample != null) tabsSample.discardDisplayList();
        if (observer != null && observer.isAlive()) observer.removeOnPreDrawListener(this);
        observer = null;
        reference = null;
    }

    private BackdropContent source() {
        for (ViewParent p = owner.getParent(); p instanceof View; p = p.getParent())
            if (p instanceof BackdropContent) return (BackdropContent) p;
        return null;
    }

    void draw(
            Canvas canvas,
            RectF bounds,
            float radius,
            BackdropContent supplied,
            boolean composed,
            Overlay overlay) {
        if (capturing || bounds.width() <= 0 || bounds.height() <= 0) return;
        syncAppearance();
        int save = canvas.save();
        try {
            drawFrame(canvas, bounds, radius, supplied, composed, overlay);
        } catch (RuntimeException failure) {
            // Disable the failing advanced path for this material instance, never its preference.
            renderFailed = true;
            reportFailure(true);
            lens = highlight = tabsLens = null;
            finishFailedNode(sample, sampleRecording);
            if (tabsSample != null) finishFailedNode(tabsSample, tabsRecording);
            sampleRecording = tabsRecording = false;
            paint.setShader(null);
            Log.w("QuotaGlass", "Using clear material fallback", failure);
            canvas.restoreToCount(save);
            save = canvas.save();
            paint.setStyle(Paint.Style.FILL);
            paint.setAlpha(255);
            paint.setColor(
                    role == Role.DESTRUCTIVE
                            ? UiStyle.DESTRUCTIVE_FILL
                            : role == Role.BUTTON
                                    ? UiStyle.buttonPalette(owner.getContext(), colors).fill
                                    : role == Role.HOME_BUTTON
                                            ? UiStyle.homeButtonPalette(owner.getContext(), colors)
                                                    .fill
                                            : role == Role.SELECTION
                                                    ? DockAppearance.selection(
                                                                    colors, paintOpacity())
                                                            .fill
                                                    : colors.card);
            canvas.drawRoundRect(bounds, radius, radius, paint);
            if (overlay != null) {
                clip.reset();
                clip.addRoundRect(bounds, radius, radius, Path.Direction.CW);
                canvas.clipPath(clip);
                overlay.draw(canvas);
            }
        } finally {
            canvas.restoreToCount(save);
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setAlpha(255);
        }
    }

    private static void finishFailedNode(RenderNode node, boolean recording) {
        try {
            if (recording) node.endRecording();
        } catch (RuntimeException failure) {
            Log.w("QuotaGlass", "Material recording release failed", failure);
        }
        try {
            node.discardDisplayList();
        } catch (RuntimeException failure) {
            Log.w("QuotaGlass", "Material display list release failed", failure);
        }
    }

    private void drawFrame(
            Canvas canvas,
            RectF bounds,
            float radius,
            BackdropContent supplied,
            boolean composed,
            Overlay overlay) {
        if (capturing || bounds.width() <= 0 || bounds.height() <= 0) return;
        int mode = UiStyle.mode(owner.getContext());
        boolean liquid = mode == 0 && role != Role.DESTRUCTIVE;
        boolean orb = role == Role.OOBE_ORB;
        if (liquid && canvas.isHardwareAccelerated() && !renderFailed) {
            prepareLens();
            // Keep the label overlay clear even on API31/32's blur-only path.
            if (role == Role.SELECTION && tabsSample == null)
                tabsSample = new RenderNode("glass-tabs");
        }
        shape.set(bounds);
        float alpha = paintOpacity();
        if (role == Role.SELECTION) selectionAppearance();
        boolean hardware = canvas.isHardwareAccelerated() && !renderFailed;
        boolean layeredTabs =
                hardware
                        && liquid
                        && role == Role.SELECTION
                        && overlay != null
                        && tabsSample != null;
        float tabsStrength = layeredTabs ? tabRefraction(press) : 0;
        // Flex the shape only. Never scale the sampled scene or the hit area.
        float expansion = role == Role.CARD ? 0 : dp(role == Role.THUMB ? 1.2f : .6f) * press;
        shape.inset(-expansion, -expansion);
        float w = shape.width(),
                h = shape.height(),
                r = Math.min(radius + expansion, Math.min(w, h) * .5f);
        float rim =
                Math.min(
                        r,
                        dp(
                                role == Role.CARD
                                        ? 3
                                        : role == Role.NAVIGATION
                                                ? 8
                                                : role == Role.THUMB ? 6 : 5));
        float amount =
                Math.min(
                                Math.min(w, h) * .18f,
                                dp(
                                        role == Role.CARD
                                                ? 1.5f
                                                : role == Role.NAVIGATION
                                                        ? 7
                                                        : role == Role.THUMB ? 4 : 3))
                        * (1 + .15f * press);
        float blur =
                dp(
                        mode == 2
                                ? 12
                                : mode == 1
                                        ? 4
                                        : role == Role.CARD ? 2 : role == Role.THUMB ? 1.2f : 3);
        if (liquid) {
            rim =
                    Math.min(
                            Math.min(r, Math.min(w, h) * .34f),
                            dp(
                                    role == Role.NAVIGATION
                                            ? 14
                                            : role == Role.CARD
                                                    ? 5
                                                    : role == Role.THUMB
                                                            ? 7
                                                            : role == Role.SELECTION
                                                                    ? 9 + 3 * press
                                                                    : 9));
            // Stronger liquid refraction, bounded for small controls; tint and blur stay
            // independent.
            amount =
                    Math.min(
                                    Math.min(w, h) * .36f,
                                    dp(
                                                    role == Role.NAVIGATION
                                                            ? 16
                                                            : role == Role.CARD
                                                                    ? 4
                                                                    : role == Role.THUMB
                                                                            ? 9
                                                                            : role == Role.SELECTION
                                                                                    ? 10 + 4 * press
                                                                                    : 10)
                                            * 1.35f)
                            * (1 + .15f * press);
            blur =
                    dp(
                            role == Role.NAVIGATION
                                    ? 1.6f
                                    : role == Role.CARD
                                            ? 1.2f
                                            : role == Role.THUMB
                                                    ? .75f
                                                    : role == Role.SELECTION ? .1f : 1.2f);
            if (orb) {
                rim = r * .28f;
                amount = r * .42f;
                blur = dp(1.5f);
            }
        }
        int pad = Math.round(Math.max(blur * 3, amount * (liquid ? 1.45f : 1f) + dp(3)));
        BackdropContent src = supplied != null ? supplied : source();
        reference = supplied;
        if (hardware) {
            RecordingCanvas recording =
                    sample.beginRecording(
                            Math.max(1, Math.round(w) + pad * 2),
                            Math.max(1, Math.round(h) + pad * 2));
            sampleRecording = true;
            recording.drawColor(colors.background);
            recording.save();
            recording.translate(pad - shape.left, pad - shape.top);
            if (src != null && src.ready) {
                sourceGlobal.reset();
                ownerGlobal.reset();
                src.transformMatrixToGlobal(sourceGlobal);
                owner.transformMatrixToGlobal(ownerGlobal);
                if (ownerGlobal.invert(inverse)) {
                    mapping.setConcat(inverse, sourceGlobal);
                    recording.concat(mapping);
                    recording.drawRenderNode(composed ? src.scene : src.ordinary(owner));
                }
            }
            recording.restore();
            if (layeredTabs) {
                // Tint the backdrop before adding the clear tab layer; otherwise
                // a final color veil would also dim the captured text and icons.
                recording.save();
                recording.translate(pad - shape.left, pad - shape.top);
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(selectionPaint.fill);
                paint.setAlpha(Math.round(255 * alpha));
                recording.drawRoundRect(shape, r, r, paint);
                recording.restore();
            }
            if (overlay != null && !layeredTabs) {
                recording.save();
                recording.translate(pad - shape.left, pad - shape.top);
                overlay.draw(recording);
                recording.restore();
            }
            sample.endRecording();
            sampleRecording = false;
            sample.setPosition(0, 0, Math.round(w) + pad * 2, Math.round(h) + pad * 2);
            if (layeredTabs) {
                // Transparent sibling layer: clear at rest, independently refracted
                // while held. Background lens/highlight remain active at all times.
                RecordingCanvas tabs =
                        tabsSample.beginRecording(
                                Math.max(1, Math.round(w) + pad * 2),
                                Math.max(1, Math.round(h) + pad * 2));
                tabsRecording = true;
                tabs.translate(pad - shape.left, pad - shape.top);
                overlay.draw(tabs);
                tabsSample.endRecording();
                tabsRecording = false;
                tabsSample.setPosition(0, 0, Math.round(w) + pad * 2, Math.round(h) + pad * 2);
            }
            if (lastW != w
                    || lastH != h
                    || lastRadius != r
                    || lastBlur != blur
                    || lastRim != rim
                    || lastAmount != amount
                    || lastMode != mode
                    || lastPad != pad
                    || lastTabs != layeredTabs
                    || lastTabsStrength != tabsStrength) {
                ColorMatrix color = new ColorMatrix();
                color.setSaturation(mode == 0 && !layeredTabs ? 1.04f : 1f);
                RenderEffect adjusted =
                        RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(color));
                effect = RenderEffect.createBlurEffect(blur, blur, adjusted, Shader.TileMode.CLAMP);
                if (liquid && lensAllowed() && lens != null)
                    try {
                        lens.setFloatUniform("size", w, h);
                        lens.setFloatUniform("margin", pad);
                        lens.setFloatUniform("radius", r);
                        lens.setFloatUniform("width", rim);
                        lens.setFloatUniform("amount", amount);
                        lens.setFloatUniform(
                                "depth", orb ? .24f : role == Role.NAVIGATION ? .18f : .12f);
                        lens.setFloatUniform(
                                "dispersion",
                                orb
                                        ? .18f
                                        : role == Role.SELECTION
                                                ? .28f + .12f * press
                                                : role == Role.NAVIGATION
                                                        ? .24f
                                                        : role == Role.CARD ? .20f : .24f);
                        effect =
                                RenderEffect.createChainEffect(
                                        RenderEffect.createRuntimeShaderEffect(lens, "content"),
                                        effect);
                    } catch (RuntimeException failure) {
                        lens = null;
                        reportFailure(false);
                        Log.w("QuotaGlass", "Using blur fallback", failure);
                    }
                sample.setRenderEffect(effect);
                if (layeredTabs) {
                    RenderEffect tabsEffect = null;
                    if (tabsStrength > 0 && lensAllowed() && tabsLens != null)
                        try {
                            tabsLens.setFloatUniform("size", w, h);
                            tabsLens.setFloatUniform("margin", pad);
                            tabsLens.setFloatUniform("radius", r);
                            tabsLens.setFloatUniform("width", rim);
                            tabsLens.setFloatUniform("amount", amount * tabsStrength);
                            tabsLens.setFloatUniform("depth", .12f);
                            tabsLens.setFloatUniform("dispersion", .28f + .12f * press);
                            tabsEffect =
                                    RenderEffect.createRuntimeShaderEffect(tabsLens, "content");
                            tabsEffect =
                                    RenderEffect.createChainEffect(
                                            tabsEffect,
                                            RenderEffect.createBlurEffect(
                                                    blur * tabsStrength,
                                                    blur * tabsStrength,
                                                    Shader.TileMode.CLAMP));
                        } catch (RuntimeException failure) {
                            tabsLens = null;
                            reportFailure(false);
                            Log.w("QuotaGlass", "Using clear tabs fallback", failure);
                        }
                    tabsSample.setRenderEffect(tabsEffect);
                }
                lastTabsStrength = tabsStrength;
                lastW = w;
                lastH = h;
                lastRadius = r;
                lastBlur = blur;
                lastRim = rim;
                lastAmount = amount;
                lastMode = mode;
                lastPad = pad;
                lastTabs = layeredTabs;
            }
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x09000000);
        shadow.set(shape);
        shadow.offset(0, dp(1));
        canvas.drawRoundRect(shadow, r, r, paint);
        clip.reset();
        clip.addRoundRect(shape, r, r, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(clip);
        if (hardware) {
            canvas.translate(shape.left - pad, shape.top - pad);
            canvas.drawRenderNode(sample);
            if (layeredTabs) canvas.drawRenderNode(tabsSample);
            canvas.translate(pad - shape.left, pad - shape.top);
        } else if (!orb || !liquid) {
            paint.setColor(colors.card);
            canvas.drawRoundRect(shape, r, r, paint);
        }
        // Primary controls keep their tint at rest; transparent surfaces remain quiet.
        float veil = layeredTabs ? 0f : alpha;
        int surface =
                role == Role.DESTRUCTIVE
                        ? UiStyle.DESTRUCTIVE_FILL
                        : role == Role.HOME_BUTTON || role == Role.BUTTON
                                ? liquidButtonFill()
                                : role == Role.SELECTION
                                        ? selectionPaint.fill
                                        : orb && liquid
                                                ? Color.WHITE
                                                : role == Role.CARD ? colors.tint : colors.card;
        if (!owner.isEnabled()) {
            surface = ThemeColors.blend(colors.card, colors.muted, .16f);
            veil = .66f;
        }
        if ((role == Role.BUTTON || role == Role.HOME_BUTTON || role == Role.DESTRUCTIVE)
                && owner.isEnabled())
            surface = ThemeColors.blend(surface, Color.BLACK, .06f * press);
        paint.setColor(surface);
        paint.setAlpha(Math.round(255 * veil));
        canvas.drawRoundRect(shape, r, r, paint);
        if (press > 0 && !liquid) {
            paint.setShader(pressLight(h));
            paint.setAlpha(255);
            canvas.drawRoundRect(shape, r, r, paint);
            paint.setShader(null);
        }
        if (liquid) light.draw(canvas, shape, r);
        if (!hardware && overlay != null) overlay.draw(canvas);
        canvas.restoreToCount(save);
        boolean specular = liquid && hardware && lensAllowed() && highlight != null;
        if (specular) {
            highlight.setFloatUniform("size", w, h);
            highlight.setFloatUniform("origin", shape.left, shape.top);
            highlight.setFloatUniform("radius", r);
            highlight.setFloatUniform(
                    "width", dp(orb ? 1f : role == Role.NAVIGATION ? 1.6f : 1.2f));
            highlight.setFloatUniform(
                    "intensity", orb ? .55f : role == Role.CARD ? .18f : .30f + .12f * press);
            paint.setStyle(Paint.Style.FILL);
            paint.setAlpha(255);
            paint.setShader(highlight);
            canvas.drawRoundRect(shape, r, r, paint);
            paint.setShader(null);
        }
        if (orb || !specular) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(orb ? .8f : .55f));
            paint.setAlpha(255);
            paint.setShader(fallbackEdge());
            canvas.drawRoundRect(shape, r, r, paint);
            paint.setShader(null);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    static void attach(View view, Role role, float radiusDp) {
        Drawable old = view.getBackground();
        if (old instanceof Surface) {
            Surface surface = (Surface) old;
            if (surface.material.role == role && surface.radius == radiusDp) {
                surface.material.palette(new ThemeColors(view.getContext()));
                return;
            }
            surface.dispose();
        }
        view.setBackground(new Surface(view, role, radiusDp));
    }

    static void palette(View view, ThemeColors colors) {
        if (view.getBackground() instanceof Surface)
            ((Surface) view.getBackground()).material.palette(colors);
    }

    static final class Surface extends Drawable {

        final GlassMaterial material;

        final float radius;

        private final RectF bounds = new RectF();

        final View owner;

        final View.OnAttachStateChangeListener lifecycle;

        Surface(View owner, Role role, float radius) {
            this.owner = owner;
            this.radius = radius;
            material = new GlassMaterial(owner, role);
            lifecycle =
                    new View.OnAttachStateChangeListener() {

                        public void onViewAttachedToWindow(View v) {
                            material.observe();
                        }

                        public void onViewDetachedFromWindow(View v) {
                            material.release();
                        }
                    };
            owner.addOnAttachStateChangeListener(lifecycle);
            if (owner.isAttachedToWindow()) material.observe();
        }

        void dispose() {
            owner.removeOnAttachStateChangeListener(lifecycle);
            material.release();
        }

        @Override
        public void draw(Canvas c) {
            bounds.set(getBounds());
            float scale = PressMotion.scale(owner);
            bounds.inset(-bounds.width() * (scale - 1) * .5f, -bounds.height() * (scale - 1) * .5f);
            material.draw(c, bounds, material.dp(radius) * scale, null, false, null);
        }

        @Override
        public void setAlpha(int alpha) {}

        @Override
        public void setColorFilter(ColorFilter filter) {}

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public void getOutline(Outline outline) {
            outline.setRoundRect(getBounds(), material.dp(radius));
        }
    }
}
