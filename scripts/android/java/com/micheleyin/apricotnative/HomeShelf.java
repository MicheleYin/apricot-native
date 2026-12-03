package com.micheleyin.apricotnative;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import java.util.ArrayList;
import java.util.List;

/** Selection-aware Row and Carousel strip. */
final class HomeShelf extends ViewGroup {
    interface Listener {
        void onChosen(int index);
    }

    private final boolean carousel;
    private final Listener listener;
    private final List<View> covers = new ArrayList<>();
    private final List<String> ids = new ArrayList<>();
    private final int touchSlop;
    private final int minimumFling;
    private int big;
    private int small;
    private int gap;
    private int selected;
    private float position;
    private float downX;
    private float downY;
    private float downPosition;
    private boolean dragging;
    private VelocityTracker velocityTracker;
    private ValueAnimator animator;

    HomeShelf(Context context, boolean carousel, Listener listener) {
        super(context);
        this.carousel = carousel;
        this.listener = listener;
        setClipChildren(false);
        setClipToPadding(false);
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        ViewConfiguration configuration = ViewConfiguration.get(context);
        touchSlop = configuration.getScaledTouchSlop();
        minimumFling = configuration.getScaledMinimumFlingVelocity();
    }

    void setItems(List<View> views, List<String> gameIds, int chosen, int bigPx, int smallPx,
            int gapPx) {
        removeAllViews();
        covers.clear();
        ids.clear();
        big = bigPx;
        small = smallPx;
        gap = gapPx;
        int count = Math.min(views.size(), gameIds.size());
        for (int i = 0; i < count; i++) {
            View cover = views.get(i);
            covers.add(cover);
            ids.add(gameIds.get(i));
            addView(cover, new LayoutParams(big, LayoutParams.WRAP_CONTENT));
        }
        selected = covers.isEmpty() ? 0 : Math.max(0, Math.min(covers.size() - 1, chosen));
        position = selected;
        requestLayout();
    }

    void selectById(String id, boolean animate) {
        if (id == null) return;
        for (int i = 0; i < ids.size(); i++) {
            if (id.equalsIgnoreCase(ids.get(i))) {
                moveTo(i, animate, false);
                return;
            }
        }
    }

    boolean focusAdjacent(String id, int direction) {
        int index = indexOf(id);
        if (index < 0) return false;
        int next = index + direction;
        if (next >= 0 && next < covers.size()) {
            View target = focusTarget(covers.get(next));
            if (target != null) target.requestFocus();
        }
        return true;
    }

    private int indexOf(String id) {
        if (id == null) return -1;
        for (int i = 0; i < ids.size(); i++) {
            if (id.equalsIgnoreCase(ids.get(i))) return i;
        }
        return -1;
    }

    private static View focusTarget(View view) {
        if (view.isFocusable() && view.isEnabled() && view.getVisibility() == VISIBLE) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View target = focusTarget(group.getChildAt(i));
                if (target != null) return target;
            }
        }
        return null;
    }

    private void moveTo(int index, boolean animate, boolean notify) {
        if (covers.isEmpty()) return;
        int next = Math.max(0, Math.min(covers.size() - 1, index));
        boolean changed = next != selected;
        selected = next;
        if (animator != null) animator.cancel();
        if (animate && Motion.on() && Math.abs(position - next) > 0.001f) {
            animator = ValueAnimator.ofFloat(position, next);
            animator.setDuration(carousel ? 200 : 150);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(value -> {
                position = (float) value.getAnimatedValue();
                place();
            });
            animator.start();
        } else {
            position = next;
            place();
        }
        if (changed && notify && listener != null) listener.onChosen(next);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = 0;
        int childWidth = MeasureSpec.makeMeasureSpec(big, MeasureSpec.EXACTLY);
        int childHeight = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            child.measure(childWidth, childHeight);
            height = Math.max(height, child.getMeasuredHeight());
        }
        setMeasuredDimension(resolveSize(width, widthMeasureSpec),
                resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int x = carousel ? Math.max(0, (getWidth() - big) / 2) : 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            child.layout(x, 0, x + big, child.getMeasuredHeight());
        }
        place();
    }

    private void place() {
        if (getWidth() == 0 || big == 0) return;
        for (int i = 0; i < covers.size(); i++) {
            View cover = covers.get(i);
            float distance = i - position;
            float scale = HomeViews.size(distance, big, small) / big;
            if (carousel) {
                cover.setPivotX(big / 2f);
                cover.setPivotY(cover.getMeasuredHeight() / 2f);
                cover.setTranslationX(HomeViews.carouselX(distance, big, small, gap));
            } else {
                cover.setPivotX(0);
                cover.setPivotY(big);
                cover.setTranslationX(HomeViews.rowX(distance, big, small, gap));
                cover.setAlpha(distance < 0 ? Math.max(0f, 1f + distance) : 1f);
            }
            cover.setScaleX(scale);
            cover.setScaleY(scale);
        }
        invalidate();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                downPosition = position;
                dragging = false;
                obtainVelocityTracker();
                velocityTracker.addMovement(event);
                return false;
            case MotionEvent.ACTION_MOVE:
                if (velocityTracker != null) velocityTracker.addMovement(event);
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (!dragging && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                    dragging = true;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
                return dragging;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) recycleVelocityTracker();
                return dragging;
            default:
                return dragging;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!dragging) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (velocityTracker != null) velocityTracker.addMovement(event);
                float stride = Math.max(1f, (big + small) / 2f + gap);
                position = Math.max(0f, Math.min(covers.size() - 1f,
                        downPosition - (event.getX() - downX) / stride));
                place();
                return true;
            case MotionEvent.ACTION_UP:
                if (velocityTracker != null) velocityTracker.addMovement(event);
                float velocity = 0;
                if (velocityTracker != null) {
                    velocityTracker.computeCurrentVelocity(1000);
                    float pixelsPerSecond = velocityTracker.getXVelocity();
                    if (Math.abs(pixelsPerSecond) >= minimumFling) {
                        velocity = -pixelsPerSecond
                                / Math.max(1f, (big + small) / 2f + gap);
                    }
                }
                int target = HomeViews.settle(position, velocity, covers.size());
                dragging = false;
                recycleVelocityTracker();
                moveTo(target, true, true);
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                recycleVelocityTracker();
                moveTo(Math.round(position), true, false);
                return true;
            default:
                return true;
        }
    }

    private void obtainVelocityTracker() {
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
        else velocityTracker.clear();
    }

    private void recycleVelocityTracker() {
        if (velocityTracker == null) return;
        velocityTracker.recycle();
        velocityTracker = null;
    }
}
