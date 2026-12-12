package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shared scroll chrome. The live content and fixed, accessible controls draw separately. */
final class ChromeScrollView extends ScrollView {

    static final String EDGE_SHADER =
            "uniform shader content; uniform float band; uniform float core; uniform float amount;"
                + " uniform float radius;half4 main(float2 p) { half4"
                + " original=content.eval(p);float"
                + " edge=(1.0-smoothstep(core,band,p.y))*amount;if(edge<=0.0) return original;"
                + " float r=radius*edge;half4"
                + " soft=original*0.20;soft+=content.eval(p+float2(r,0))*0.12;"
                + " soft+=content.eval(p-float2(r,0))*0.12;soft+=content.eval(p+float2(0,r))*0.12;"
                + " soft+=content.eval(p-float2(0,r))*0.12;soft+=content.eval(p+float2(r,r))*0.08;"
                + " soft+=content.eval(p+float2(-r,r))*0.08;soft+=content.eval(p+float2(r,-r))*0.08;"
                + " soft+=content.eval(p-float2(r,r))*0.08;return"
                + " mix(original,soft,edge)*(1.0-edge); }";

    private final FrameLayout layers;

    private final ContentScene scene;

    private final TextView compactTitle;

    private LinearLayout content;

    private TextView largeTitle, back;

    private boolean transitionInputBlocked;

    // Input ownership changes during navigation; enabled/drawable state must stay unchanged.
    void blockTransitionInput(boolean blocked) {
        transitionInputBlocked = blocked;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        return transitionInputBlocked || super.dispatchTouchEvent(event);
    }

    private float band, core;

    ChromeScrollView(Context context) {
        super(context);
        setVerticalScrollBarEnabled(false);
        layers = new FrameLayout(context);
        layers.setClipChildren(false);
        band = dp(80);
        scene = new ContentScene(context);
        layers.addView(scene, new FrameLayout.LayoutParams(-1, -1));
        compactTitle = new TextView(context);
        UiStyle.font(compactTitle);
        compactTitle.setIncludeFontPadding(true);
        compactTitle.setTextSize(20);
        compactTitle.setGravity(Gravity.CENTER_VERTICAL);
        compactTitle.setSingleLine(true);
        compactTitle.setEllipsize(TextUtils.TruncateAt.END);
        compactTitle.setAlpha(0);
        compactTitle.setBackgroundColor(new ThemeColors(context).background);
        compactTitle.setVisibility(View.GONE);
        compactTitle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        layers.addView(compactTitle, new FrameLayout.LayoutParams(-1, -2));
        super.addView(layers, new ScrollView.LayoutParams(-1, -2));
    }

    static ChromeScrollView owner(View view) {
        for (ViewParent p = view.getParent(); p != null; p = p.getParent())
            if (p instanceof ChromeScrollView) return (ChromeScrollView) p;
        throw new IllegalStateException("Content must belong to ChromeScrollView");
    }

    void attachContent(LinearLayout page) {
        content = page;
        scene.addView(page, new FrameLayout.LayoutParams(-1, -1));
    }

    LinearLayout content() {
        return content;
    }

    void palette(ThemeColors colors) {
        compactTitle.setTextColor(colors.fg);
        compactTitle.setBackgroundColor(colors.background);
    }

    void bindTitle(TextView title) {
        largeTitle = title;
        title.setIncludeFontPadding(true);
        title.setAccessibilityHeading(true);
        compactTitle.setText(title.getText());
        compactTitle.setTypeface(title.getTypeface());
        compactTitle.setTextColor(title.getCurrentTextColor());
        title.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> updateChrome());
        updateChrome();
    }

    void bindBack(TextView button) {
        back = button;
        button.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * .4f));
        button.setSingleLine(true);
        button.setEllipsize(TextUtils.TruncateAt.END);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, -2);
        params.leftMargin = dp(24);
        params.topMargin = dp(8);
        layers.addView(button, params);
        button.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> updateChrome());
        updateChrome();
    }

    void contentInsets(int left, int top, int right, int bottom) {
        content.setPadding(
                left,
                top + (back == null ? 0 : Math.max(dp(48), back.getMeasuredHeight()) + dp(12)),
                right,
                bottom);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private float navHeight() {
        return Math.max(
                Math.max(dp(56), SystemTextMetrics.lineHeight(compactTitle) + dp(24)),
                back == null ? 0 : back.getMeasuredHeight() + dp(16));
    }

    private float titleProgress() {
        if (largeTitle == null || largeTitle.getHeight() == 0) return 0;
        float start = Math.max(0, largeTitle.getTop() - navHeight());
        return ScrollChromePolicy.progress(getScrollY(), start, largeTitle.getHeight());
    }

    private void updateChrome() {
        float progress = titleProgress();
        float visible = ScrollChromePolicy.smooth((progress - .65f) / .35f);
        compactTitle.setVisibility(
                largeTitle == null ? View.GONE : visible > 0 ? View.VISIBLE : View.INVISIBLE);
        compactTitle.setClickable(visible > 0);
        if (largeTitle != null) {
            largeTitle.setAlpha(1 - progress);
            compactTitle.setAlpha(visible);
            float blur = dp(3) * (1 - visible);
            compactTitle.setRenderEffect(
                    InteractionMotion.enabled() && visible > 0 && blur > .1f
                            ? RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP)
                            : null);
            compactTitle.setTextColor(largeTitle.getCurrentTextColor());
        }
        compactTitle.setTranslationY(getScrollY());
        if (back != null) {
            back.setTranslationY(getScrollY());
            if (getWidth() > 0 && back.getMaxWidth() != Math.round(getWidth() * .4f))
                back.setMaxWidth(Math.round(getWidth() * .4f));
        }
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) compactTitle.getLayoutParams();
        int left = dp(24) + (back == null ? 0 : back.getMeasuredWidth() + dp(12));
        int height = Math.round(navHeight());
        if (params.leftMargin != left || params.rightMargin != dp(24) || params.height != height) {
            params.leftMargin = left;
            params.rightMargin = dp(24);
            params.height = height;
            compactTitle.setLayoutParams(params);
        }
        core = Math.max(navHeight(), back == null ? 0 : back.getHeight() + dp(16)) + dp(4);
        band =
                core
                        + Math.max(
                                dp(40),
                                largeTitle == null
                                        ? 0
                                        : SystemTextMetrics.lineHeight(largeTitle) * .8f);
        scene.invalidate();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        updateChrome();
        if (content != null && back != null) {
            int top = dp(20) + Math.max(dp(48), back.getMeasuredHeight()) + dp(12);
            if (content.getPaddingTop() != top)
                content.setPadding(
                        content.getPaddingLeft(),
                        top,
                        content.getPaddingRight(),
                        content.getPaddingBottom());
        }
    }

    @Override
    protected void onScrollChanged(int x, int y, int ox, int oy) {
        super.onScrollChanged(x, y, ox, oy);
        updateChrome();
    }

    private float edgeAmount() {
        return ScrollChromePolicy.smooth(getScrollY() / (float) dp(24));
    }

    // The ordinary glass source must apply the same scroll fade as the visible scene.
    void captureScene(View child, Canvas canvas, Runnable draw) {
        if (child != scene) {
            draw.run();
            return;
        }
        float amount = edgeAmount();
        if (amount == 0) {
            draw.run();
            return;
        }
        int offset = getScrollY(), width = getWidth(), height = getHeight();
        int layer = canvas.saveLayer(0, offset, width, offset + height, null);
        draw.run();
        int save = canvas.save();
        canvas.translate(0, offset);
        scene.fade(canvas, amount, width, height);
        canvas.restoreToCount(save);
        canvas.restoreToCount(layer);
    }

    private final class ContentScene extends FrameLayout {

        private final RenderNode viewport = new RenderNode("quota-scroll-viewport");

        private final Paint mask = new Paint();

        private RuntimeShader shader;

        private boolean shaderFailed;

        private boolean viewportFailed, viewportRecording;

        private RenderEffect edgeEffect;

        private float effectBand, effectCore, effectAmount, effectRadius;

        private LinearGradient fadeGradient;

        private float fadeBand, fadeCore;

        private int fadeAlpha;

        private final AppearanceState appearance;

        private int appearanceEpoch = -1;

        ContentScene(Context c) {
            super(c);
            appearance = AppearanceState.from(c);
        }

        private void fade(Canvas canvas, float amount, int width, int height) {
            mask.setShader(fadeGradient(amount));
            mask.setBlendMode(BlendMode.DST_OUT);
            canvas.drawRect(0, 0, width, Math.min(height, band), mask);
            mask.setShader(null);
            mask.setBlendMode(null);
        }

        private LinearGradient fadeGradient(float amount) {
            int alpha = Math.round(255 * amount);
            if (fadeGradient == null
                    || fadeBand != band
                    || fadeCore != core
                    || fadeAlpha != alpha) {
                fadeGradient =
                        new LinearGradient(
                                0,
                                0,
                                0,
                                band,
                                new int[] {
                                    Color.argb(alpha, 0, 0, 0),
                                    Color.argb(alpha, 0, 0, 0),
                                    Color.TRANSPARENT
                                },
                                new float[] {0, Math.min(.99f, core / Math.max(1, band)), 1},
                                Shader.TileMode.CLAMP);
                fadeBand = band;
                fadeCore = core;
                fadeAlpha = alpha;
            }
            return fadeGradient;
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            int save = canvas.save();
            try {
                drawScene(canvas);
            } catch (RuntimeException failure) {
                if (viewportFailed) throw failure;
                viewportFailed = shaderFailed = true;
                if (appearance != null) appearance.failed(appearanceEpoch, true);
                shader = null;
                edgeEffect = null;
                releaseViewport();
                Log.w("QuotaGlass", "Using direct scroll fallback", failure);
                canvas.restoreToCount(save);
                save = canvas.save();
                drawScene(canvas);
            } finally {
                canvas.restoreToCount(save);
            }
        }

        private void releaseViewport() {
            try {
                if (viewportRecording) viewport.endRecording();
            } catch (RuntimeException failure) {
                Log.w("QuotaGlass", "Scroll recording release failed", failure);
            } finally {
                viewportRecording = false;
            }
            try {
                viewport.setRenderEffect(null);
            } catch (RuntimeException failure) {
                Log.w("QuotaGlass", "Scroll effect release failed", failure);
            }
            try {
                viewport.discardDisplayList();
            } catch (RuntimeException failure) {
                Log.w("QuotaGlass", "Scroll display list release failed", failure);
            }
        }

        private void drawScene(Canvas canvas) {
            if (appearance != null && appearanceEpoch != appearance.epoch) {
                appearanceEpoch = appearance.epoch;
                viewportFailed = appearance.config.path == AppearancePolicy.CLEAR;
                shaderFailed = appearance.config.path != AppearancePolicy.LENS;
                edgeEffect = null;
            }
            float amount = edgeAmount();
            if (amount == 0) {
                if (!viewportFailed) viewport.setRenderEffect(null);
                super.dispatchDraw(canvas);
                return;
            }
            int width = getWidth(),
                    height = ChromeScrollView.this.getHeight(),
                    offset = ChromeScrollView.this.getScrollY();
            if (width <= 0 || height <= 0) return;
            boolean reduced = !InteractionMotion.enabled();
            if (!canvas.isHardwareAccelerated() || viewportFailed) {
                int save = canvas.save();
                canvas.translate(0, offset);
                int layer = canvas.saveLayer(0, 0, width, height, null);
                canvas.translate(0, -offset);
                super.dispatchDraw(canvas);
                canvas.translate(0, offset);
                fade(canvas, amount, width, height);
                canvas.restoreToCount(layer);
                canvas.restoreToCount(save);
                return;
            }
            boolean spatial = Build.VERSION.SDK_INT >= 33 && !reduced && !shaderFailed;
            if (spatial && shader == null) {
                try {
                    shader = new RuntimeShader(EDGE_SHADER);
                } catch (RuntimeException failure) {
                    shaderFailed = true;
                    if (appearance != null) appearance.failed(appearanceEpoch, false);
                    spatial = false;
                }
            }
            if (spatial) {
                try {
                    viewport.setRenderEffect(edgeEffect(amount));
                } catch (RuntimeException failure) {
                    shaderFailed = true;
                    if (appearance != null) appearance.failed(appearanceEpoch, false);
                    shader = null;
                    edgeEffect = null;
                    spatial = false;
                    viewport.setRenderEffect(null);
                    Log.w("QuotaGlass", "Using scroll fade fallback", failure);
                }
            } else viewport.setRenderEffect(null);
            // Record the current viewport, never the entire long page or a static bitmap.
            RecordingCanvas recording = viewport.beginRecording(width, height);
            viewportRecording = true;
            int isolation = spatial ? -1 : recording.saveLayer(0, 0, width, height, null);
            int save = recording.save();
            recording.translate(0, -offset);
            super.dispatchDraw(recording);
            recording.restoreToCount(save);
            if (!spatial) {
                fade(recording, amount, width, height);
                recording.restoreToCount(isolation);
            }
            viewport.endRecording();
            viewportRecording = false;
            viewport.setPosition(0, 0, width, height);
            int out = canvas.save();
            canvas.translate(0, offset);
            canvas.drawRenderNode(viewport);
            canvas.restoreToCount(out);
        }

        private RenderEffect edgeEffect(float amount) {
            float radius = dp(6);
            if (edgeEffect == null
                    || effectBand != band
                    || effectCore != core
                    || effectAmount != amount
                    || effectRadius != radius) {
                shader.setFloatUniform("band", band);
                shader.setFloatUniform("core", core);
                shader.setFloatUniform("amount", amount);
                shader.setFloatUniform("radius", radius);
                edgeEffect = RenderEffect.createRuntimeShaderEffect(shader, "content");
                effectBand = band;
                effectCore = core;
                effectAmount = amount;
                effectRadius = radius;
            }
            return edgeEffect;
        }

        @Override
        protected void onDetachedFromWindow() {
            releaseViewport();
            edgeEffect = null;
            super.onDetachedFromWindow();
        }
    }
}
