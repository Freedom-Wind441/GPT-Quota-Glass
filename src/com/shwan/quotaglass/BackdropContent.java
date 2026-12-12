package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RecordingCanvas;
import android.graphics.RenderNode;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.util.IdentityHashMap;

/**
 * Single direction: ordinary page -> base -> in-page materials -> scene -> Dock. Explicit leaf
 * capture avoids cached View display lists replaying a consumer into itself.
 */
final class BackdropContent extends FrameLayout {

    final RenderNode base = new RenderNode("glass-base"), scene = new RenderNode("glass-composed");

    int backdropColor;

    boolean ready;

    private final AppearanceState appearance;

    private Drawable sceneBackground;

    private int appearanceEpoch = -1;

    private boolean samplingFailed, baseRecording, sceneRecording;

    private RenderNode recordingPage;

    final IdentityHashMap<View, RenderNode> pageSources = new IdentityHashMap<>();

    BackdropContent(Context c, int color) {
        super(c);
        backdropColor = color;
        appearance = AppearanceState.from(c);
    }

    void palette(ThemeColors colors) {
        backdropColor = colors.background;
        invalidate();
    }

    void setSceneBackground(Drawable background) {
        sceneBackground = background;
        invalidate();
    }

    private void paintSceneBackground(Canvas canvas) {
        canvas.drawColor(backdropColor);
        if (sceneBackground != null) {
            sceneBackground.setBounds(0, 0, getWidth(), getHeight());
            sceneBackground.draw(canvas);
        }
    }

    // All nodes use host coordinates, but in-page controls consume only their own page.
    RenderNode ordinary(View owner) {
        View page = owner;
        while (page.getParent() instanceof View && page.getParent() != this)
            page = (View) page.getParent();
        RenderNode node = pageSources.get(page);
        return node != null ? node : base;
    }

    @Override
    public void onViewRemoved(View child) {
        RenderNode node = pageSources.remove(child);
        if (node != null) discard(node);
        super.onViewRemoved(child);
        invalidate();
    }

    private void capture(Canvas c, View view) {
        if (view.getVisibility() != VISIBLE || view.getAlpha() == 0) return;
        if (view instanceof GlassText || view instanceof GlassLayout) return;
        int save = c.save();
        c.translate(
                view.getLeft() - ((View) view.getParent()).getScrollX(),
                view.getTop() - ((View) view.getParent()).getScrollY());
        c.concat(view.getMatrix());
        int alpha =
                view.getAlpha() < 1
                        ? c.saveLayerAlpha(
                                0,
                                0,
                                view.getWidth(),
                                view.getHeight(),
                                Math.round(255 * view.getAlpha()))
                        : -1;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            if (group.getClipChildren()) c.clipRect(0, 0, view.getWidth(), view.getHeight());
            if (view.getBackground() != null
                    && !(view.getBackground() instanceof GlassMaterial.Surface)) {
                view.getBackground().setBounds(0, 0, view.getWidth(), view.getHeight());
                view.getBackground().draw(c);
            }
            Runnable children =
                    () -> {
                        for (int i = 0; i < group.getChildCount(); i++)
                            capture(c, group.getChildAt(i));
                    };
            if (view.getParent() instanceof FrameLayout
                    && view.getParent().getParent() instanceof ChromeScrollView)
                ((ChromeScrollView) view.getParent().getParent()).captureScene(view, c, children);
            else children.run();
        } else view.draw(c);
        if (alpha >= 0) c.restoreToCount(alpha);
        c.restoreToCount(save);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (appearance != null && appearanceEpoch != appearance.epoch) {
            appearanceEpoch = appearance.epoch;
            samplingFailed = appearance.config.path == AppearancePolicy.CLEAR;
        }
        if (samplingFailed
                || !canvas.isHardwareAccelerated()
                || getWidth() == 0
                || getHeight() == 0) {
            ready = false;
            if (sceneBackground != null) paintSceneBackground(canvas);
            super.dispatchDraw(canvas);
            return;
        }
        int save = canvas.save();
        try {
            drawBackdrop(canvas);
        } catch (CaptureFailure failure) {
            samplingFailed = true;
            ready = false;
            if (appearance != null) appearance.failed(appearanceEpoch, true);
            finishRecordings();
            discardNodes();
            Log.w("QuotaGlass", "Using direct backdrop fallback", failure);
            canvas.restoreToCount(save);
            save = canvas.save();
            if (sceneBackground != null) paintSceneBackground(canvas);
            super.dispatchDraw(canvas);
        } finally {
            GlassMaterial.capturing = false;
            finishRecordings();
            canvas.restoreToCount(save);
        }
    }

    // Only failures from these graphics API boundaries are classified as sampling failures.
    // Exceptions from ordinary child drawing still propagate after recording cleanup.
    private static final class CaptureFailure extends RuntimeException {

        private static final long serialVersionUID = 1L;

        CaptureFailure(RuntimeException cause) {
            super(cause);
        }
    }

    private RecordingCanvas begin(RenderNode node) {
        try {
            return node.beginRecording(getWidth(), getHeight());
        } catch (RuntimeException failure) {
            throw new CaptureFailure(failure);
        }
    }

    private void end(RenderNode node) {
        try {
            node.endRecording();
        } catch (RuntimeException failure) {
            throw new CaptureFailure(failure);
        }
    }

    private void position(RenderNode node) {
        try {
            node.setPosition(0, 0, getWidth(), getHeight());
        } catch (RuntimeException failure) {
            throw new CaptureFailure(failure);
        }
    }

    private void finish(RenderNode node) {
        try {
            node.endRecording();
        } catch (RuntimeException failure) {
            Log.w("QuotaGlass", "Backdrop recording cleanup failed", failure);
        }
    }

    private void finishRecordings() {
        if (baseRecording) finish(base);
        if (sceneRecording) finish(scene);
        if (recordingPage != null) finish(recordingPage);
        baseRecording = sceneRecording = false;
        recordingPage = null;
    }

    private void discard(RenderNode node) {
        try {
            node.discardDisplayList();
        } catch (RuntimeException failure) {
            Log.w("QuotaGlass", "Backdrop node cleanup failed", failure);
        }
    }

    private void discardNodes() {
        discard(base);
        discard(scene);
        for (RenderNode node : pageSources.values()) discard(node);
        pageSources.clear();
    }

    private void drawBackdrop(Canvas canvas) {
        RecordingCanvas ordinary = begin(base);
        baseRecording = true;
        paintSceneBackground(ordinary);
        GlassMaterial.capturing = true;
        try {
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                capture(ordinary, child);
                if (getChildCount() > 1) {
                    RenderNode node = pageSources.get(child);
                    if (node == null) {
                        node = new RenderNode("glass-page");
                        pageSources.put(child, node);
                    }
                    RecordingCanvas page = begin(node);
                    recordingPage = node;
                    paintSceneBackground(page);
                    capture(page, child);
                    end(node);
                    recordingPage = null;
                    position(node);
                }
            }
            if (getChildCount() <= 1) {
                for (RenderNode node : pageSources.values()) discard(node);
                pageSources.clear();
            }
        } finally {
            GlassMaterial.capturing = false;
        }
        end(base);
        baseRecording = false;
        position(base);
        ready = true;
        RecordingCanvas recording = begin(scene);
        sceneRecording = true;
        paintSceneBackground(recording);
        super.dispatchDraw(recording);
        end(scene);
        sceneRecording = false;
        position(scene);
        try {
            canvas.drawRenderNode(scene);
        } catch (RuntimeException failure) {
            throw new CaptureFailure(failure);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        ready = false;
        discardNodes();
        super.onDetachedFromWindow();
    }
}
