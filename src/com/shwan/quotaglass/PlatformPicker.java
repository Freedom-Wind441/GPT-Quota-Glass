package com.shwan.quotaglass;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;

import com.shwan.quotaglass.core.PlatformSelection;

/** Platform choice with touch, tap and keyboard-accessible alternatives. */
final class PlatformPicker extends FrameLayout implements InteractionMotion.Owner {

    interface Choice {

        void selected(String platform);
    }

    private static final float PRESS_SCALE = 1.16f;

    private final ThemeColors colors;

    private final Choice choice;

    private final FrameLayout transitionHost;

    private final ViewGroup content;

    private final BackdropContent backdrop;

    private final Glow glow;

    private final View[] targets = new View[3];

    private final View ball;

    private final PlatformSelection.Drag drag = new PlatformSelection.Drag();

    private final SpringMotion returnMotion = new SpringMotion();

    private final SpringMotion.DragVelocity dragVelocity = new SpringMotion.DragVelocity();

    private final ObjectAnimator[] floats = new ObjectAnimator[3];

    private ValueAnimator ambient, transition;

    private View overlay;

    private float downDx, downDy;

    private int pointer = -1;

    private boolean completing;

    PlatformPicker(
            Context c,
            FrameLayout transitionHost,
            ViewGroup content,
            BackdropContent backdrop,
            Choice choice) {
        super(c);
        this.choice = choice;
        this.transitionHost = transitionHost;
        this.content = content;
        colors = new ThemeColors(c);
        setClipChildren(false);
        setClipToPadding(false);
        this.backdrop = backdrop;
        glow = new Glow(colors);
        backdrop.setSceneBackground(glow);
        targets[0] =
                target("ChatGPT", R.drawable.platform_openai, colors.fg, PlatformSelection.CODEX);
        targets[1] =
                target("Claude", R.drawable.platform_claude, 0xffcc775c, PlatformSelection.CLAUDE);
        targets[2] =
                target("Gemini", R.drawable.platform_gemini, 0xff4285f4, PlatformSelection.GEMINI);
        GlassLayout orb = new GlassLayout(c);
        orb.setContentDescription(UiStrings.t(c, "拖动玻璃选择平台"));
        GlassMaterial.attach(orb, GlassMaterial.Role.OOBE_ORB, 49);
        orb.setFocusable(false);
        ball = orb;
        int size = dp(98);
        addView(ball, new FrameLayout.LayoutParams(size, size));
        orb.setOnTouchListener((v, e) -> touchBall(e));
    }

    private int dp(int x) {
        return UiStyle.dp(getContext(), x);
    }

    private View target(String label, int icon, int color, String name) {
        ImageButton button = new ImageButton(getContext());
        button.setBackground(null);
        button.setPadding(0, 0, 0, 0);
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setImageResource(icon);
        button.setColorFilter(color);
        button.setContentDescription(label);
        button.setFocusable(true);
        button.setOnClickListener(
                v -> {
                    if (!completing) {
                        UiHaptics.select(v);
                        complete(name);
                    }
                });
        addView(button, new FrameLayout.LayoutParams(dp(112), dp(104)));
        return button;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        layoutTargets();
    }

    private void layoutTargets() {
        if (getWidth() == 0 || getHeight() == 0) return;
        int size = dp(112);
        targets[0].setX(Math.max(0, getWidth() * .22f - size / 2f));
        targets[1].setX(Math.min(getWidth() - size, getWidth() * .78f - size / 2f));
        FrameLayout.LayoutParams first = (FrameLayout.LayoutParams) targets[0].getLayoutParams(),
                second = (FrameLayout.LayoutParams) targets[1].getLayoutParams();
        first.topMargin = (int) (getHeight() * .15f);
        second.topMargin = (int) (getHeight() * .15f);
        targets[0].setLayoutParams(first);
        targets[1].setLayoutParams(second);
        targets[2].setX((getWidth() - size) / 2f);
        FrameLayout.LayoutParams third = (FrameLayout.LayoutParams) targets[2].getLayoutParams();
        third.topMargin = (int) (getHeight() * .71f);
        targets[2].setLayoutParams(third);
        if (pointer < 0 && !completing) {
            ball.setX((getWidth() - dp(98)) / 2f);
            ball.setY((getHeight() - dp(98)) * .53f);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startAmbient();
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) startAmbient();
        else {
            stopAmbient();
            if (!completing) {
                endDrag();
                resetBall(false);
            }
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) startAmbient();
        else finishMotion();
    }

    private void startAmbient() {
        if (!isAttachedToWindow()
                || !hasWindowFocus()
                || getWindowVisibility() != VISIBLE
                || !InteractionMotion.enabled()
                || InteractionMotion.reduced()
                || completing) return;
        if (ambient == null) {
            float start = glow.phase;
            ambient = ValueAnimator.ofFloat(start, start + 1);
            ambient.setDuration(16000);
            ambient.setInterpolator(new LinearInterpolator());
            ambient.setRepeatCount(ValueAnimator.INFINITE);
            ambient.addUpdateListener(
                    a -> {
                        float phase = ((int) ((float) a.getAnimatedValue() * 480) % 480) / 480f;
                        if (phase == glow.phase) return;
                        glow.moveTo(phase);
                        backdrop.invalidate();
                        ball.invalidate();
                    });
            ambient.start();
        }
        for (int i = 0; i < floats.length; i++) {
            if (floats[i] != null && floats[i].isStarted()) continue;
            floats[i] = ObjectAnimator.ofFloat(targets[i], "translationY", -dp(4), dp(4), -dp(4));
            floats[i].setDuration(3400 + i * 450);
            floats[i].setRepeatCount(ValueAnimator.INFINITE);
            floats[i].start();
        }
    }

    private void stopAmbient() {
        if (ambient != null) {
            ambient.cancel();
            ambient = null;
        }
        for (ObjectAnimator a : floats) if (a != null) a.cancel();
    }

    @Override
    protected void onDetachedFromWindow() {
        finishMotion();
        super.onDetachedFromWindow();
    }

    public void finishMotion() {
        stopAmbient();
        if (transition != null) transition.cancel();
        completing = false;
        ball.setAlpha(1);
        endDrag();
        resetBall(false);
    }

    private void showPress() {
        UiHaptics.tap(ball);
        if (!InteractionMotion.enabled() || InteractionMotion.reduced()) {
            scaleBall(PRESS_SCALE);
            return;
        }
        // Give even a very quick tap an immediate visible response.
        scaleBall(Math.max(1.10f, ball.getScaleX()));
        ball.animate()
                .scaleX(PRESS_SCALE)
                .scaleY(PRESS_SCALE)
                .setDuration(95)
                .setInterpolator(InteractionMotion.curve())
                .start();
    }

    private boolean touchBall(MotionEvent e) {
        if (completing) return true;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            returnMotion.cancel();
            ball.animate().cancel();
            drag.cancel();
            pointer = e.getPointerId(0);
            int[] pos = new int[2];
            getLocationOnScreen(pos);
            downDx = e.getRawX() - pos[0] - ball.getX();
            downDy = e.getRawY() - pos[1] - ball.getY();
            dragVelocity.begin(ball.getX(), ball.getY(), e.getEventTime());
            getParent().requestDisallowInterceptTouchEvent(true);
            showPress();
            return true;
        }
        if (pointer < 0) return true;
        if (action == MotionEvent.ACTION_POINTER_DOWN
                || action == MotionEvent.ACTION_CANCEL
                || e.findPointerIndex(pointer) < 0) {
            endDrag();
            resetBall(true);
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            int[] pos = new int[2];
            getLocationOnScreen(pos);
            float x = e.getRawX() - pos[0] - downDx, y = e.getRawY() - pos[1] - downDy;
            ball.setX(dragPosition(x, getWidth(), ball.getWidth()));
            ball.setY(dragPosition(y, getHeight(), ball.getHeight()));
            dragVelocity.move(ball.getX(), ball.getY(), e.getEventTime());
            float cx = ball.getX() + ball.getWidth() / 2f, cy = ball.getY() + ball.getHeight() / 2f;
            int entered =
                    drag.move(
                            cx,
                            cy,
                            targets[0].getX() + targets[0].getWidth() / 2f,
                            targets[0].getY() + targets[0].getHeight() / 2f,
                            targets[1].getX() + targets[1].getWidth() / 2f,
                            targets[1].getY() + targets[1].getHeight() / 2f,
                            targets[2].getX() + targets[2].getWidth() / 2f,
                            targets[2].getY() + targets[2].getHeight() / 2f,
                            dp(75));
            if (entered >= 0) UiHaptics.select(ball);
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            int target = drag.release();
            endDrag();
            if (target >= 0)
                complete(
                        target == 0
                                ? PlatformSelection.CODEX
                                : target == 1
                                        ? PlatformSelection.CLAUDE
                                        : PlatformSelection.GEMINI);
            else returnBall(dragVelocity.x(e.getEventTime()), dragVelocity.y(e.getEventTime()));
        }
        return true;
    }

    private float dragPosition(float requested, int span, int size) {
        float travel = Math.max(0, span - size);
        float inset = Math.min(travel / 2, size * (PRESS_SCALE - 1) / 2);
        return Math.max(inset, Math.min(travel - inset, requested));
    }

    private void endDrag() {
        drag.cancel();
        if (pointer >= 0 && getParent() != null)
            getParent().requestDisallowInterceptTouchEvent(false);
        pointer = -1;
    }

    private void resetBall(boolean animate) {
        returnMotion.cancel();
        float x = (getWidth() - ball.getWidth()) / 2f, y = (getHeight() - ball.getHeight()) * .53f;
        ball.animate().cancel();
        if (animate && InteractionMotion.enabled() && !InteractionMotion.reduced()) {
            returnBall(0, 0);
        } else {
            ball.setX(x);
            ball.setY(y);
            scaleBall(1);
        }
    }

    private void returnBall(float vx, float vy) {
        if (!InteractionMotion.enabled() || InteractionMotion.reduced()) {
            resetBall(false);
            return;
        }
        float unit = Math.max(1, ball.getWidth());
        float homeX = (getWidth() - ball.getWidth()) / 2f;
        float homeY = (getHeight() - ball.getHeight()) * .53f;
        ball.animate().cancel();
        ball.animate()
                .scaleX(1)
                .scaleY(1)
                .setDuration(200)
                .setInterpolator(InteractionMotion.curve())
                .start();
        returnMotion.start(
                ball.getX() / unit,
                ball.getY() / unit,
                vx / unit,
                vy / unit,
                homeX / unit,
                homeY / unit,
                .36f,
                .90f,
                (x, y) -> {
                    ball.setX(dragPosition(x * unit, getWidth(), ball.getWidth()));
                    ball.setY(dragPosition(y * unit, getHeight(), ball.getHeight()));
                },
                () -> {
                    ball.setX(homeX);
                    ball.setY(homeY);
                });
    }

    private void scaleBall(float scale) {
        ball.setScaleX(scale);
        ball.setScaleY(scale);
    }

    private void complete(String platform) {
        completing = true;
        endDrag();
        stopAmbient();
        returnMotion.cancel();
        ball.animate().cancel();
        if (!InteractionMotion.enabled() || InteractionMotion.reduced()) {
            choice.selected(platform);
            return;
        }
        int[] bp = new int[2], hp = new int[2];
        ball.getLocationOnScreen(bp);
        transitionHost.getLocationOnScreen(hp);
        float startScale = ball.getScaleX();
        final float x = bp[0] - hp[0] + ball.getWidth() * startScale / 2f,
                y = bp[1] - hp[1] + ball.getHeight() * startScale / 2f;
        Ripple view = new Ripple(getContext(), x, y, colors);
        overlay = view;
        transitionHost.addView(view, new FrameLayout.LayoutParams(-1, -1));
        transition = ValueAnimator.ofFloat(0, 1);
        transition.setDuration(620);
        transition.setInterpolator(InteractionMotion.curve());
        transition.addUpdateListener(
                a -> {
                    float p = (Float) a.getAnimatedValue();
                    view.progress = p;
                    view.invalidate();
                    scaleBall(startScale + (3 - startScale) * p);
                    ball.setAlpha(1 - p);
                    float blur = 1 + 12 * p;
                    content.setRenderEffect(
                            RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP));
                });
        transition.addListener(
                new AnimatorListenerAdapter() {

                    boolean canceled;

                    @Override
                    public void onAnimationCancel(Animator a) {
                        canceled = true;
                    }

                    @Override
                    public void onAnimationEnd(Animator a) {
                        transition = null;
                        removeOverlay();
                        if (!canceled && isAttachedToWindow()) choice.selected(platform);
                    }
                });
        transition.start();
    }

    private void removeOverlay() {
        content.setRenderEffect(null);
        if (overlay != null && overlay.getParent() instanceof ViewGroup)
            ((ViewGroup) overlay.getParent()).removeView(overlay);
        overlay = null;
    }

    private static final class Glow extends Drawable {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final RadialGradient primary, secondary;
        private float phase, sin, cos = 1;

        Glow(ThemeColors colors) {
            int accent = colors.accent & 0x00ffffff;
            int soft = ThemeColors.blend(colors.accent, colors.background, .35f) & 0x00ffffff;
            primary =
                    new RadialGradient(
                            0,
                            0,
                            1,
                            new int[] {accent | 0x26000000, accent},
                            null,
                            Shader.TileMode.CLAMP);
            secondary =
                    new RadialGradient(
                            0,
                            0,
                            1,
                            new int[] {soft | 0x1a000000, soft},
                            null,
                            Shader.TileMode.CLAMP);
        }

        void moveTo(float phase) {
            this.phase = phase;
            double angle = phase * Math.PI * 2;
            sin = (float) Math.sin(angle);
            cos = (float) Math.cos(angle);
        }

        @Override
        public void draw(Canvas canvas) {
            lobe(canvas, primary, .31f + .18f * cos, .35f + .11f * sin, .91f, .68f);
            lobe(canvas, secondary, .74f - .17f * sin, .67f + .12f * cos, .85f, .65f);
        }

        private void lobe(Canvas canvas, Shader shader, float x, float y, float rx, float ry) {
            float w = getBounds().width(), h = getBounds().height();
            if (w <= 0 || h <= 0) return;
            int save = canvas.save();
            canvas.translate(getBounds().left + w * x, getBounds().top + h * y);
            canvas.scale(w * rx, h * ry);
            paint.setShader(shader);
            canvas.drawCircle(0, 0, 1, paint);
            canvas.restoreToCount(save);
        }

        @Override
        public void setAlpha(int alpha) {}

        @Override
        public void setColorFilter(ColorFilter filter) {}

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static final class Ripple extends View {

        final float x, y;

        final ThemeColors colors;

        final Paint p = new Paint(3);

        float progress;

        Ripple(Context c, float x, float y, ThemeColors colors) {
            super(c);
            this.x = x;
            this.y = y;
            this.colors = colors;
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            float max =
                    (float) Math.hypot(Math.max(x, getWidth() - x), Math.max(y, getHeight() - y));
            float radius = dpLocal(48) + progress * (max + dpLocal(70));
            p.setStyle(Paint.Style.FILL);
            p.setShader(
                    new RadialGradient(
                            x,
                            y,
                            Math.max(1, radius),
                            new int[] {colors.background, colors.background, colors.tint},
                            new float[] {0, .78f, 1},
                            Shader.TileMode.CLAMP));
            c.drawCircle(x, y, radius, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dpLocal(3));
            p.setColor(colors.accent);
            p.setAlpha((int) (55 * (1 - progress)));
            c.drawCircle(x, y, radius * .86f, p);
            p.setStyle(Paint.Style.FILL);
        }

        private float dpLocal(int n) {
            return UiStyle.dp(getContext(), n);
        }
    }
}
