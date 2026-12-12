package com.shwan.quotaglass;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A single functional layer. Captures only the content beneath it, never itself. */
final class GlassDock extends FrameLayout implements InteractionMotion.Owner {

    private final Material material;

    private ThemeColors colors;

    private final TextView[] labels = new TextView[NavigationTabs.COUNT];

    private final ImageView[] icons = new ImageView[NavigationTabs.COUNT];

    private final LinearLayout items;

    private int selected;

    private int hapticSlot;

    private float position;

    private boolean currentTabPage = true;

    private ValueAnimator pressAnimation;

    private final SpringMotion selection = new SpringMotion();

    private final SpringMotion.DragVelocity dragVelocity = new SpringMotion.DragVelocity();

    private float pressProgress, scaleProgress;

    private final DockSpring spring = new DockSpring();

    private float downX;

    private boolean scrubbing;

    private final Listener listener;

    interface Listener {

        void select(int index);
    }

    GlassDock(Context context, View content, int from, int selected, Listener listener) {
        super(context);
        this.listener = listener;
        colors = new ThemeColors(context);
        this.selected = selected;
        position = from;
        setElevation(0);
        setBackground(UiStyle.round(0x01ffffff, UiStyle.dp(context, 34)));
        updateClipping();
        material = new Material(context, content);
        addView(material, new LayoutParams(-1, -1));
        items = new LinearLayout(context);
        items.setPadding(
                UiStyle.dp(context, 6),
                UiStyle.dp(context, 6),
                UiStyle.dp(context, 6),
                UiStyle.dp(context, 6));
        String[] titles = NavigationTabs.TITLES;
        int[] art = {
            R.drawable.nav_quota,
            R.drawable.nav_history,
            R.drawable.nav_analysis,
            R.drawable.nav_settings
        };
        for (int i = 0; i < NavigationTabs.COUNT; i++) {
            final int index = i;
            LinearLayout item = new LinearLayout(context);
            item.setOrientation(1);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(UiStyle.dp(context, 58));
            item.setContentDescription(UiStrings.t(context, titles[i]));
            item.setFocusable(true);
            ImageView icon = new ImageView(context);
            icon.setImageResource(art[i]);
            icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            item.addView(
                    icon,
                    new LinearLayout.LayoutParams(
                            UiStyle.dp(context, 21), UiStyle.dp(context, 21)));
            icons[i] = icon;
            TextView label = new TextView(context);
            UiStyle.font(label);
            label.setIncludeFontPadding(true);
            label.setText(UiStrings.t(context, titles[i]));
            label.setTextSize(12);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, UiStyle.dp(context, 3), 0, 0);
            item.addView(label);
            labels[i] = label;
            item.setTag("interaction:dock");
            UiHaptics.bind(item, v -> listener.select(index));
            items.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
        }
        addView(items, new LayoutParams(-1, -1));
        material.selectedLens.selectionTintChanged = this::refreshLabels;
        refreshLabels();
        animateSelection(selected, 0);
    }

    private void updateClipping() {
        boolean liquid = UiStyle.mode(getContext()) == 0;
        setClipToOutline(!liquid);
        setClipChildren(!liquid);
        setClipToPadding(!liquid);
    }

    void palette(ThemeColors value) {
        colors = value;
        material.selectedLens.palette(value);
        updateClipping();
        refreshLabels();
        material.invalidate();
        invalidate();
    }

    private void refreshLabels() {
        DockAppearance.Selection appearance = material.selectedLens.selectionAppearance();
        for (int i = 0; i < NavigationTabs.COUNT; i++) {
            labels[i].setTextColor(i == selected ? appearance.foreground : colors.fg);
            labels[i].setShadowLayer(
                    i == selected ? 0 : UiStyle.dp(getContext(), 1), 0, 0, colors.card);
            labels[i].setTypeface(UiStyle.typeface(getContext(), i == selected));
            icons[i].setColorFilter(i == selected ? appearance.foreground : colors.fg);
            items.getChildAt(i).setSelected(i == selected);
            items.getChildAt(i)
                    .setStateDescription(UiStrings.t(getContext(), i == selected ? "已选中" : "未选中"));
        }
    }

    private void animateSelection(float to, float velocity) {
        if (!InteractionMotion.enabled() || InteractionMotion.reduced()) {
            selection.cancel();
            position = to;
            redraw();
            return;
        }
        selection.start(
                position,
                0,
                velocity,
                0,
                to,
                0,
                .34f,
                1f,
                (x, y) -> {
                    position = clampPosition(x);
                    redraw();
                },
                () -> {});
    }

    private void redraw() {
        material.invalidate();
        invalidate();
    }

    private void moveSelection(float index) {
        selection.cancel();
        position = clampPosition(index);
        redraw();
    }

    private float clampPosition(float index) {
        return Math.max(0, Math.min(NavigationTabs.COUNT - 1, index));
    }

    void currentTabPage(boolean value) {
        currentTabPage = value;
        if (!value && UiStyle.mode(getContext()) == 0) resetPress();
    }

    // Page swipes preview the position but never acquire the direct capsule press.
    void preview(float index) {
        if (UiStyle.mode(getContext()) == 0) resetPress();
        moveSelection(index);
    }

    void select(int index) {
        select(index, selection.velocityX());
    }

    void select(int index, float velocity) {
        selected = index;
        refreshLabels();
        animateSelection(index, velocity);
    }

    private void resetPress() {
        if (pressAnimation != null) {
            pressAnimation.cancel();
            pressAnimation = null;
        }
        spring.snap(0);
        pressProgress = scaleProgress = 0;
        redraw();
    }

    public void finishMotion() {
        material.selectedLens.finishTint();
        selection.cancel();
        position = selected;
        resetPress();
        invalidate();
    }

    private void press(boolean down) {
        if (pressAnimation != null) {
            pressAnimation.cancel();
            pressAnimation = null;
        }
        if (!InteractionMotion.enabled() || InteractionMotion.reduced()) {
            spring.snap(InteractionMotion.reduced() ? 0 : down ? 1 : 0);
            pressProgress = scaleProgress = spring.value;
            redraw();
            return;
        }
        if (UiStyle.mode(getContext()) != 0) {
            // Preserve the existing motion of the two non-liquid materials.
            pressAnimation = ValueAnimator.ofFloat(pressProgress, down ? 1 : 0);
            pressAnimation.setDuration(down ? 110 : 260);
            pressAnimation.setInterpolator(new PathInterpolator(.2f, .8f, .2f, 1));
            pressAnimation.addUpdateListener(
                    a -> {
                        pressProgress = scaleProgress = (Float) a.getAnimatedValue();
                        redraw();
                    });
            pressAnimation.start();
            return;
        }
        spring.target(down);
        if (spring.settled()) {
            spring.snap(spring.target);
            pressProgress = spring.optical();
            scaleProgress = spring.scale();
            redraw();
            return;
        }
        final long[] previous = {0};
        pressAnimation = ValueAnimator.ofFloat(0, 1);
        pressAnimation.setDuration(1400);
        pressAnimation.setInterpolator(new LinearInterpolator());
        pressAnimation.addUpdateListener(
                a -> {
                    long time = a.getCurrentPlayTime();
                    spring.step(Math.max(0, time - previous[0]) / 1000f);
                    previous[0] = time;
                    boolean finished = spring.settled() || time >= 1400;
                    if (finished) spring.snap(spring.target);
                    pressProgress = spring.optical();
                    scaleProgress = spring.scale();
                    redraw();
                    if (finished) {
                        a.cancel();
                        if (pressAnimation == a) pressAnimation = null;
                    }
                });
        pressAnimation.start();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int labelWidth =
                Math.max(
                        1,
                        (MeasureSpec.getSize(widthSpec) - UiStyle.dp(getContext(), 12))
                                / NavigationTabs.COUNT);
        int labelHeight = 0;
        for (TextView label : labels) {
            label.measure(
                    MeasureSpec.makeMeasureSpec(labelWidth, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            labelHeight = Math.max(labelHeight, label.getMeasuredHeight());
        }
        int minimum =
                UiStyle.dp(
                        getContext(), getResources().getConfiguration().fontScale > 1.3f ? 80 : 68);
        int height = Math.max(minimum, labelHeight + UiStyle.dp(getContext(), 36));
        super.onMeasure(
                widthSpec,
                MeasureSpec.makeMeasureSpec(resolveSize(height, heightSpec), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        setBackground(UiStyle.round(0x01ffffff, h / 2));
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        material.touchX = event.getX();
        material.touchY = event.getY();
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (UiStyle.mode(getContext()) != 0) press(true);
            else {
                material.selectionBounds(false);
                if (currentTabPage
                        && Math.abs(position - selected) < .001f
                        && material.selectedBounds.contains(event.getX(), event.getY()))
                    press(true);
                else resetPress();
            }
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) press(false);
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            dragVelocity.begin(position, 0, e.getEventTime());
            hapticSlot = selected;
            scrubbing = false;
            return false;
        }
        if (e.getActionMasked() == MotionEvent.ACTION_MOVE
                && Math.abs(e.getX() - downX)
                        > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
            if (!scrubbing && UiStyle.mode(getContext()) == 0) press(true);
            scrubbing = true;
            getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        }
        return scrubbing;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!scrubbing) return super.onTouchEvent(e);
        float pad = UiStyle.dp(getContext(), 6),
                cell = Math.max(1, (getWidth() - 2 * pad) / NavigationTabs.COUNT);
        if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            moveSelection((e.getX() - pad) / cell - .5f);
            dragVelocity.move(position, 0, e.getEventTime());
            int slot = Math.round(position);
            if (slot != hapticSlot) {
                hapticSlot = slot;
                UiHaptics.dock(this);
            }
        }
        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
            int target = Math.max(0, Math.min(NavigationTabs.COUNT - 1, Math.round(position)));
            float velocity = dragVelocity.x(e.getEventTime());
            scrubbing = false;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            if (target == selected) UiHaptics.dock(this);
            listener.select(target);
            if (selected == target) animateSelection(target, velocity);
            performClick();
        }
        if (e.getActionMasked() == MotionEvent.ACTION_CANCEL
                || e.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) {
            scrubbing = false;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            press(false);
            select(selected, 0);
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void finishHiddenMotion() {
        // Visibility callbacks can arrive during View construction.
        if (material == null) return;
        material.selectedLens.finishTint();
        selection.cancel();
        position = selected;
        resetPress();
        scrubbing = false;
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) finishHiddenMotion();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (isAttachedToWindow() && !isShown()) finishHiddenMotion();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (material != null) material.selectedLens.finishTint();
        selection.cancel();
        resetPress();
        scrubbing = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        // Freeze this frame's route: child drawing may initialize the lens.
        boolean composed = material.composite(canvas);
        if (material.compositingTabs != composed) {
            material.compositingTabs = composed;
            // The child's cached display list belongs to the previous route.
            material.invalidate();
        }
        if (!composed) {
            super.dispatchDraw(canvas);
            return;
        }
        // The source row is a sibling of the lens, not the Dock or the lens itself.
        // Draw each original pixel once: normal tabs outside, sampled tabs inside.
        drawChild(canvas, material, getDrawingTime());
        material.selectionBounds(true);
        material.selectionClip.reset();
        RectF glass = material.clipBounds;
        glass.set(material.selectedBounds);
        float flex = material.selectedLens.dp(.6f) * pressProgress;
        glass.inset(-flex, -flex);
        material.selectionClip.addRoundRect(
                glass, glass.height() / 2, glass.height() / 2, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipOutPath(material.selectionClip);
        drawChild(canvas, items, getDrawingTime());
        canvas.restoreToCount(save);
        material.drawSelection(canvas, true);
    }

    private final class Material extends View {

        final BackdropContent content;

        final GlassMaterial outer, selectedLens;
        final RectF bounds = new RectF(), selectedBounds = new RectF();

        final RectF clipBounds = new RectF();

        final Path selectionClip = new Path();

        final GlassMaterial.Overlay tabsOverlay =
                canvas -> {
                    int save = canvas.save();
                    // Keep captions at their native size; only the capsule geometry expands.
                    canvas.translate(items.getLeft(), items.getTop());
                    items.draw(canvas);
                    canvas.restoreToCount(save);
                };

        float touchX, touchY;

        boolean compositingTabs;

        Material(Context c, View content) {
            super(c);
            this.content = (BackdropContent) content;
            outer = new GlassMaterial(this, GlassMaterial.Role.NAVIGATION);
            selectedLens = new GlassMaterial(this, GlassMaterial.Role.SELECTION);
        }

        boolean composite(Canvas canvas) {
            return UiStyle.mode(getContext()) == 0
                    && canvas.isHardwareAccelerated()
                    && selectedLens.supportsLens();
        }

        void selectionBounds(boolean enlarge) {
            float pad = UiStyle.dp(getContext(), 7),
                    cell = (getWidth() - 2 * pad) / NavigationTabs.COUNT,
                    selectedInset = UiStyle.dp(getContext(), 2);
            selectedBounds.set(
                    pad + position * cell + selectedInset,
                    pad + selectedInset,
                    pad + (position + 1) * cell - selectedInset,
                    getHeight() - pad - selectedInset);
            if (enlarge) {
                float scale = 1f + (78f / 56f - 1f) * scaleProgress;
                selectedBounds.inset(
                        -selectedBounds.width() * (scale - 1f) / 2,
                        -selectedBounds.height() * (scale - 1f) / 2);
            }
        }

        void drawSelection(Canvas canvas, boolean sampledTabs) {
            selectedLens.paletteSilent(colors);
            selectedLens.state(pressProgress, touchX, touchY);
            selectionBounds(sampledTabs);
            selectedLens.draw(
                    canvas,
                    selectedBounds,
                    selectedBounds.height() / 2,
                    content,
                    true,
                    sampledTabs ? tabsOverlay : null);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            outer.paletteSilent(colors);
            selectedLens.paletteSilent(colors);
            outer.state(pressProgress, touchX, touchY);
            selectedLens.state(pressProgress, touchX, touchY);
            float inset = UiStyle.dp(getContext(), 3), w = getWidth(), h = getHeight();
            bounds.set(inset, inset, w - inset, h - inset);
            outer.draw(canvas, bounds, (h - 2 * inset) / 2, content, true, null);
            if (!compositingTabs) drawSelection(canvas, false);
        }

        @Override
        protected void onDetachedFromWindow() {
            outer.release();
            selectedLens.release();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            outer.observe();
            selectedLens.observe();
        }
    }
}
