package com.shwan.quotaglass;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Layout;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.IntPredicate;

/** Interactive two-stop slider. Reuses Dock's lens, spring and clear sibling-label capture. */
class GlassSegmentedControl extends GlassLayout implements InteractionMotion.Owner {

    private final TextView[] labels;

    private final GlassMaterial capsule = new GlassMaterial(this, GlassMaterial.Role.SELECTION);

    private final RectF bounds = new RectF(), clipBounds = new RectF();

    private final Path selectionClip = new Path();

    private final GlassMaterial.Overlay overlay = this::drawActiveLabels;

    private final DockSpring spring = new DockSpring();

    private final IntPredicate change;

    private final int slop;

    private ThemeColors colors;

    private int selected, hapticSlot, activeForeground;
    private float position, stretch, pressProgress, scaleProgress;
    private float downX, downY, touchX, touchY;
    private boolean scrubbing, vertical, canceled;

    private ValueAnimator pressAnimation;

    private final SpringMotion animation = new SpringMotion();

    private final SpringMotion.DragVelocity dragVelocity = new SpringMotion.DragVelocity();

    GlassSegmentedControl(Context context, String[] names, int initial, IntPredicate change) {
        super(context);
        if (names.length < 2 || names.length > 3)
            throw new IllegalArgumentException("Two or three choices required");
        this.change = change;
        labels = new TextView[names.length];
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        selected = Math.max(0, Math.min(names.length - 1, initial));
        position = selected;
        colors = new ThemeColors(context);
        setOrientation(HORIZONTAL);
        setPadding(dp(4), dp(4), dp(4), dp(4));
        setClipChildren(false);
        setClipToPadding(false);
        GlassMaterial.attach(this, GlassMaterial.Role.FLOATING, 28);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView label = new GlassText(context);
            UiStyle.font(label);
            label.setText(UiStrings.t(context, names[i]));
            label.setTextSize(15);
            label.setIncludeFontPadding(true);
            label.setGravity(Gravity.CENTER);
            label.setPadding(dp(8), dp(8), dp(8), dp(8));
            label.setMinHeight(dp(48));
            label.setFocusable(true);
            label.setAccessibilityDelegate(
                    new View.AccessibilityDelegate() {

                        @Override
                        public void onInitializeAccessibilityNodeInfo(
                                View host, AccessibilityNodeInfo info) {
                            super.onInitializeAccessibilityNodeInfo(host, info);
                            info.setClassName("android.widget.Button");
                        }
                    });
            label.setOnClickListener(
                    v -> {
                        commit(index, true);
                    });
            addView(label, new LinearLayout.LayoutParams(0, -1, 1));
            labels[i] = label;
        }
        capsule.selectionTintChanged = this::updateLabels;
        updateLabels();
    }

    private int dp(int value) {
        return UiStyle.dp(getContext(), value);
    }

    void palette(ThemeColors value) {
        colors = value;
        GlassMaterial.palette(this, value);
        capsule.palette(value);
        updateLabels();
        invalidate();
    }

    void selectValue(int value) {
        int next = Math.max(0, Math.min(labels.length - 1, value));
        if (selected == next) {
            updateLabels();
            return;
        }
        selected = next;
        updateLabels();
        select(selected);
    }

    private void updateLabels() {
        activeForeground = capsule.selectionAppearance().foreground;
        for (int i = 0; i < labels.length; i++) {
            labels[i].setTextColor(
                    labels[i].isEnabled() || selected == i ? colors.fg : colors.muted);
            labels[i].setSelected(selected == i);
            labels[i].setStateDescription(UiStrings.t(getContext(), selected == i ? "已选中" : "未选中"));
        }
    }

    private void commit(int index, boolean tick) {
        if (index != selected) {
            if (!change.test(index)) {
                select(selected);
                return;
            }
            if (selected != index) {
                selected = index;
                select(selected);
            }
            if (tick) UiHaptics.select(this);
            updateLabels();
        } else select(selected);
    }

    private void select(int index) {
        select(index, animation.velocityX());
    }

    private void select(int index, float velocity) {
        float from = position, initialStretch = stretch;
        if (!InteractionMotion.enabled() || InteractionMotion.reduced()) {
            animation.cancel();
            position = index;
            stretch = 0;
            invalidate();
            return;
        }
        float distance = Math.abs(index - from);
        animation.start(
                from,
                initialStretch,
                velocity,
                0,
                index,
                0,
                .34f,
                1f,
                (x, y) -> {
                    position = Math.max(0, Math.min(labels.length - 1, x));
                    float p =
                            distance > 0
                                    ? Math.max(0, Math.min(1, (position - from) / (index - from)))
                                    : 1;
                    stretch = y + (float) Math.sin(Math.PI * p) * distance * .14f;
                    invalidate();
                },
                () -> {
                    stretch = 0;
                    invalidate();
                });
    }

    private void press(boolean down) {
        if (pressAnimation != null) {
            pressAnimation.cancel();
            pressAnimation = null;
        }
        if (!InteractionMotion.enabled() || InteractionMotion.reduced()) {
            spring.snap(InteractionMotion.reduced() ? 0 : down ? 1 : 0);
            pressProgress = spring.optical();
            scaleProgress = spring.scale();
            invalidate();
            return;
        }
        // Same velocity-preserving spring and finite playback used by GlassDock.
        spring.target(down);
        final long[] previous = {0};
        pressAnimation = ValueAnimator.ofFloat(0, 1);
        pressAnimation.setDuration(1400);
        pressAnimation.addUpdateListener(
                a -> {
                    long time = a.getCurrentPlayTime();
                    spring.step(Math.min(.032f, (time - previous[0]) / 1000f));
                    previous[0] = time;
                    if (spring.settled() || time >= 1400) {
                        spring.snap(spring.target);
                        a.cancel();
                    }
                    pressProgress = spring.optical();
                    scaleProgress = spring.scale();
                    invalidate();
                });
        pressAnimation.start();
    }

    private void selectionBounds() {
        float pad = dp(4), cell = Math.max(1, (getWidth() - 2 * pad) / labels.length);
        float flex = 1 + .055f * scaleProgress;
        float width = cell * flex + stretch * cell;
        float height = (getHeight() - 2 * pad) * flex;
        float center = pad + (position + .5f) * cell;
        bounds.set(
                Math.max(pad, center - width / 2),
                Math.max(dp(1), (getHeight() - height) / 2),
                Math.min(getWidth() - pad, center + width / 2),
                Math.min(getHeight() - dp(1), (getHeight() + height) / 2));
    }

    // Native Layout owns alignment, padding, shaping and font metrics; no per-frame View mutation.
    private void drawActiveLabels(Canvas canvas) {
        for (TextView label : labels) {
            Layout layout = label.getLayout();
            if (layout == null) continue;
            int save = canvas.save(), oldColor = label.getPaint().getColor();
            canvas.translate(
                    label.getLeft() + label.getCompoundPaddingLeft() - label.getScrollX(),
                    label.getTop() + label.getTotalPaddingTop() - label.getScrollY());
            label.getPaint().setColor(activeForeground);
            layout.draw(canvas);
            label.getPaint().setColor(oldColor);
            canvas.restoreToCount(save);
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (GlassMaterial.capturing) return;
        selectionBounds();
        capsule.state(pressProgress, touchX, touchY);
        selectionClip.reset();
        clipBounds.set(bounds);
        float flex = dp(1) * .6f * pressProgress;
        clipBounds.inset(-flex, -flex);
        selectionClip.addRoundRect(
                clipBounds, clipBounds.height() / 2, clipBounds.height() / 2, Path.Direction.CW);
        boolean composite =
                UiStyle.mode(getContext()) == 0
                        && canvas.isHardwareAccelerated()
                        && capsule.supportsLens();
        if (!composite) capsule.draw(canvas, bounds, bounds.height() / 2, null, false, null);
        int save = canvas.save();
        canvas.clipOutPath(selectionClip);
        super.dispatchDraw(canvas);
        canvas.restoreToCount(save);
        if (composite) capsule.draw(canvas, bounds, bounds.height() / 2, null, false, overlay);
        else {
            save = canvas.save();
            canvas.clipPath(selectionClip);
            drawActiveLabels(canvas);
            canvas.restoreToCount(save);
        }
    }

    private void cancelChild(MotionEvent event) {
        MotionEvent cancel = MotionEvent.obtain(event);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        touchX = event.getX();
        touchY = event.getY();
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) canceled = vertical = false;
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            cancelChild(event);
            cancelGesture();
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            super.dispatchTouchEvent(event);
            cancelGesture();
            return true;
        }
        if ((canceled || vertical) && action != MotionEvent.ACTION_DOWN) {
            if (action == MotionEvent.ACTION_UP) {
                canceled = vertical = false;
                press(false);
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP) press(false);
        boolean handled = super.dispatchTouchEvent(event);
        if (vertical && action == MotionEvent.ACTION_MOVE) cancelChild(event);
        return handled;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            dragVelocity.begin(position, 0, event.getEventTime());
            downY = event.getY();
            scrubbing = vertical = canceled = false;
            hapticSlot = selected;
            selectionBounds();
            press(bounds.contains(downX, downY));
            return false;
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_CANCEL) {
            cancelGesture();
            return scrubbing;
        }
        if (canceled || vertical) return false;
        if (action == MotionEvent.ACTION_MOVE && !scrubbing) {
            float dx = Math.abs(event.getX() - downX), dy = Math.abs(event.getY() - downY);
            if (dy > slop && dy >= dx) {
                vertical = true;
                press(false);
                return false;
            }
            if (dx > slop && dx > dy * 1.25f) {
                animation.cancel();
                scrubbing = true;
                press(true);
                getParent().requestDisallowInterceptTouchEvent(true);
            }
        }
        return scrubbing;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (canceled) return true;
        if (!scrubbing) return super.onTouchEvent(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_MOVE) {
            float pad = dp(4), cell = Math.max(1, (getWidth() - 2 * pad) / labels.length);
            float next =
                    Math.max(0, Math.min(labels.length - 1, (event.getX() - pad) / cell - .5f));
            stretch =
                    InteractionMotion.reduced()
                            ? 0
                            : Math.min(.08f, Math.abs(next - position) * .4f);
            position = next;
            dragVelocity.move(position, 0, event.getEventTime());
            int slot = Math.round(position);
            if (slot != hapticSlot) {
                hapticSlot = slot;
                UiHaptics.select(this);
            }
            invalidate();
        }
        if (action == MotionEvent.ACTION_UP) {
            scrubbing = false;
            commit(Math.round(position), false);
            select(selected, dragVelocity.x(event.getEventTime()));
            press(false);
            getParent().requestDisallowInterceptTouchEvent(false);
            performClick();
        }
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN)
            cancelGesture();
        return true;
    }

    private void cancelGesture() {
        canceled = true;
        scrubbing = false;
        select(selected, 0);
        press(false);
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    public void finishMotion() {
        capsule.finishTint();
        animation.cancel();
        if (pressAnimation != null) {
            pressAnimation.cancel();
            pressAnimation = null;
        }
        spring.snap(0);
        pressProgress = scaleProgress = stretch = 0;
        position = selected;
        scrubbing = false;
        canceled = true;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        capsule.observe();
    }

    @Override
    protected void onDetachedFromWindow() {
        finishMotion();
        capsule.release();
        super.onDetachedFromWindow();
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) finishMotion();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) finishMotion();
    }
}
