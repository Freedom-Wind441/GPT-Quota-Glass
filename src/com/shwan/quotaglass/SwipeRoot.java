package com.shwan.quotaglass;

import android.content.Context;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import android.widget.Switch;

/** Locks axis before intercepting; controls and system edges retain their gestures. */
final class SwipeRoot extends FrameLayout {

    interface Listener {

        boolean enabled();

        void drag(float dx);

        void release(float dx, float velocity, boolean canceled);
    }

    final Listener listener;

    final int slop;

    float x, y;
    boolean horizontal, vertical, allowed;

    VelocityTracker velocity;

    SwipeRoot(Context c, Listener l) {
        super(c);
        listener = l;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        GlassTouch.trackRoot(this, e);
        return super.dispatchTouchEvent(e);
    }

    boolean controlAt(View v, int rawX, int rawY) {
        Rect r = new Rect();
        if (!v.getGlobalVisibleRect(r) || !r.contains(rawX, rawY)) return false;
        if (v instanceof QuotaHistoryChart) {
            int[] location = new int[2];
            v.getLocationOnScreen(location);
            return ((QuotaHistoryChart) v).ownsGesture(rawX - location[0], rawY - location[1]);
        }
        if (v instanceof QuotaAnalysisChart) {
            int[] location = new int[2];
            v.getLocationOnScreen(location);
            return ((QuotaAnalysisChart) v).ownsGesture(rawX - location[0], rawY - location[1]);
        }
        if (v instanceof ActivityUsageChart) {
            int[] location = new int[2];
            v.getLocationOnScreen(location);
            return ((ActivityUsageChart) v).ownsGesture(rawX - location[0], rawY - location[1]);
        }
        if ("analysis:date-navigation".equals(v.getTag())) return true;
        if (v instanceof GlassSegmentedControl || v instanceof PlatformPicker) return true;
        if (v instanceof RecordsRangeSelector) return true;
        if (v instanceof SeekBar
                || v instanceof Switch
                || v instanceof EditText
                || v instanceof GlassDock
                || v instanceof ColorWheel) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--)
                if (controlAt(g.getChildAt(i), rawX, rawY)) return true;
        }
        return false;
    }

    void clear() {
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            clear();
            x = e.getX();
            y = e.getY();
            horizontal = vertical = false;
            allowed =
                    listener.enabled()
                            && x > UiStyle.dp(getContext(), 24)
                            && x < getWidth() - UiStyle.dp(getContext(), 24)
                            && !controlAt(this, (int) e.getRawX(), (int) e.getRawY());
            if (allowed) {
                velocity = VelocityTracker.obtain();
                velocity.addMovement(e);
            }
            return false;
        }
        if (horizontal) return true;
        if (!allowed) return false;
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            allowed = false;
            clear();
            return false;
        }
        if (velocity != null) velocity.addMovement(e);
        float dx = e.getX() - x, dy = e.getY() - y;
        if (action == MotionEvent.ACTION_MOVE && !vertical) {
            if (Math.abs(dy) > slop && Math.abs(dy) >= Math.abs(dx)) vertical = true;
            else if (SwipePolicy.horizontal(dx, dy, slop)) {
                horizontal = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                listener.drag(dx);
                return true;
            }
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) clear();
        return horizontal;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!horizontal) return super.onTouchEvent(e);
        if (velocity != null) velocity.addMovement(e);
        float dx = e.getX() - x;
        if (e.getActionMasked() == MotionEvent.ACTION_MOVE) listener.drag(dx);
        if (e.getActionMasked() == MotionEvent.ACTION_UP
                || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            float vx = 0;
            if (velocity != null) {
                velocity.computeCurrentVelocity(1000);
                vx = velocity.getXVelocity();
            }
            boolean cancel = e.getActionMasked() == MotionEvent.ACTION_CANCEL;
            horizontal = false;
            clear();
            listener.release(dx, vx, cancel);
        } else if (e.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) {
            horizontal = false;
            clear();
            listener.release(dx, 0, true);
        }
        return true;
    }

    @Override
    protected void onDetachedFromWindow() {
        clear();
        super.onDetachedFromWindow();
    }
}
