/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.launcher3.dragndrop;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.ImageView;

import androidx.annotation.Nullable;

import com.android.app.animation.Interpolators;
import com.android.launcher3.AbstractFloatingView;
import com.android.launcher3.BubbleTextView;
import com.android.launcher3.CellLayout;
import com.android.launcher3.DropTarget.DragObject;
import com.android.launcher3.Hotseat;
import com.android.launcher3.Launcher;
import com.android.launcher3.LauncherState;
import com.android.launcher3.ShortcutAndWidgetContainer;
import com.android.launcher3.Workspace;
import com.android.launcher3.model.data.AppInfo;
import com.android.launcher3.model.data.ItemInfo;
import com.android.launcher3.model.data.WorkspaceItemInfo;
import com.android.launcher3.views.BaseDragLayer;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * iOS-style multi-touch drag assistant for Zero Launcher:
 * 1. While holding and dragging an item with finger #1, swiping left/right with finger #2
 *    smoothly switches Home workspace pages (creating an extra page at the end when needed).
 * 2. While holding and dragging an app icon with finger #1, tapping other Home/Hotseat app
 *    icons with finger #2 stacks them into the active drag with a fly-in animation and count badge.
 */
public class MultiDragHelper {

    private static final float SWIPE_TRIGGER_DP = 46f;
    private static final float FLING_VELOCITY_DP_PER_SEC = 280f;
    private static final long TAP_MAX_DURATION_MS = 340L;
    private static final long FLY_IN_DURATION_MS = 220L;
    private static final int MAX_STACK_ITEMS = 24;

    /** Snapshot of a Home/Hotseat icon stacked onto an active drag. */
    public static final class MultiDragItem {
        public final BubbleTextView view;
        public final WorkspaceItemInfo info;
        @Nullable public final Drawable iconDrawable;
        public final int originalContainer;
        public final int originalScreenId;
        public final int originalCellX;
        public final int originalCellY;

        public MultiDragItem(
                BubbleTextView view,
                WorkspaceItemInfo info,
                @Nullable Drawable iconDrawable) {
            this.view = view;
            this.info = info;
            this.iconDrawable = iconDrawable;
            this.originalContainer = info.container;
            this.originalScreenId = info.screenId;
            this.originalCellX = info.cellX;
            this.originalCellY = info.cellY;
        }
    }

    private final Launcher mLauncher;
    private final LauncherDragController mDragController;
    private final float mTouchSlop;
    private final float mSwipeTriggerPx;
    private final float mFlingVelocityPx;
    private final Rect mTmpRect = new Rect();

    private boolean mSecondaryActive = false;
    private float mSecDownX;
    private float mSecDownY;
    private float mSecAnchorX;
    private long mSecDownTime;
    private boolean mSecSwiping = false;
    private boolean mSnappedInGesture = false;
    @Nullable private VelocityTracker mSecVelocityTracker;

    public MultiDragHelper(Launcher launcher, LauncherDragController dragController) {
        mLauncher = launcher;
        mDragController = dragController;
        Context ctx = launcher;
        float density = ctx.getResources().getDisplayMetrics().density;
        mTouchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        mSwipeTriggerPx = SWIPE_TRIGGER_DP * density;
        mFlingVelocityPx = FLING_VELOCITY_DP_PER_SEC * density;
    }

    private boolean isWorkspaceMultiTouchEligible() {
        if (!mDragController.isDragging() || mDragController.isInPreDrag()) {
            return false;
        }
        LauncherState state = mLauncher.getStateManager().getState();
        if (state != LauncherState.NORMAL
                && state != LauncherState.SPRING_LOADED
                && state != LauncherState.EDIT_MODE) {
            return false;
        }
        return AbstractFloatingView.getTopOpenView(mLauncher) == null;
    }

    private boolean isPrimaryStackableApp() {
        DragObject d = mDragController.mDragObject;
        if (d == null || d.dragInfo == null) return false;
        return (d.dragInfo instanceof WorkspaceItemInfo) || (d.dragInfo instanceof AppInfo);
    }

    public void onSecondaryPointerDown(float x, float y, long eventTime) {
        if (!isWorkspaceMultiTouchEligible()) {
            resetSecondaryGesture();
            return;
        }
        mSecondaryActive = true;
        mSecDownX = x;
        mSecDownY = y;
        mSecAnchorX = x;
        mSecDownTime = eventTime;
        mSecSwiping = false;
        mSnappedInGesture = false;
        releaseVelocityTracker();
        mSecVelocityTracker = VelocityTracker.obtain();
        recordSecondaryPoint(x, y, eventTime, MotionEvent.ACTION_DOWN);
    }

    public void onSecondaryPointerMove(float x, float y, long eventTime) {
        if (!mSecondaryActive) return;
        if (!isWorkspaceMultiTouchEligible()) {
            resetSecondaryGesture();
            return;
        }
        recordSecondaryPoint(x, y, eventTime, MotionEvent.ACTION_MOVE);

        float totalDx = x - mSecDownX;
        float totalDy = y - mSecDownY;
        if (!mSecSwiping
                && Math.abs(totalDx) > mTouchSlop
                && Math.abs(totalDx) > Math.abs(totalDy) * 1.15f) {
            mSecSwiping = true;
        }

        if (mSecSwiping) {
            float stepDx = x - mSecAnchorX;
            if (Math.abs(stepDx) >= mSwipeTriggerPx) {
                boolean snapped = snapWorkspacePage(stepDx < 0f ? 1 : -1);
                if (snapped) {
                    mSnappedInGesture = true;
                }
                mSecAnchorX = x;
            }
        }
    }

    public void onSecondaryPointerUp(float x, float y, long eventTime) {
        if (!mSecondaryActive) return;
        recordSecondaryPoint(x, y, eventTime, MotionEvent.ACTION_UP);

        float totalDx = x - mSecDownX;
        float totalDy = y - mSecDownY;
        long duration = eventTime - mSecDownTime;
        float vx = 0f;
        if (mSecVelocityTracker != null) {
            mSecVelocityTracker.computeCurrentVelocity(1000);
            vx = mSecVelocityTracker.getXVelocity();
        }

        if (mSecSwiping) {
            if (!mSnappedInGesture
                    && (Math.abs(vx) >= mFlingVelocityPx || Math.abs(totalDx) >= mTouchSlop * 1.8f)) {
                snapWorkspacePage(totalDx < 0f ? 1 : -1);
            }
        } else {
            double dist = Math.hypot(totalDx, totalDy);
            if (dist <= mTouchSlop * 1.6f && duration <= TAP_MAX_DURATION_MS) {
                tryStackIconAt(x, y);
            }
        }
        resetSecondaryGesture();
    }

    public void onSecondaryPointerCancel() {
        resetSecondaryGesture();
    }

    private void recordSecondaryPoint(float x, float y, long eventTime, int action) {
        if (mSecVelocityTracker == null) return;
        MotionEvent synth = MotionEvent.obtain(mSecDownTime, eventTime, action, x, y, 0);
        mSecVelocityTracker.addMovement(synth);
        synth.recycle();
    }

    private void resetSecondaryGesture() {
        mSecondaryActive = false;
        mSecSwiping = false;
        mSnappedInGesture = false;
        releaseVelocityTracker();
    }

    private void releaseVelocityTracker() {
        if (mSecVelocityTracker != null) {
            mSecVelocityTracker.recycle();
            mSecVelocityTracker = null;
        }
    }

    private boolean snapWorkspacePage(int delta) {
        Workspace<?> workspace = mLauncher.getWorkspace();
        if (workspace == null) return false;

        int current = workspace.getNextPage();
        int target = current + delta;
        if (target < 0) {
            return false;
        }
        if (target >= workspace.getPageCount()) {
            workspace.addExtraEmptyScreens();
            if (target >= workspace.getPageCount()) {
                return false;
            }
        }
        workspace.snapToPage(target);
        mLauncher.getDragLayer().performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        // Refresh drop target layout under finger #1 after switching pages
        workspace.post(mDragController::refreshDragPosition);
        return true;
    }

    private void tryStackIconAt(float dragLayerX, float dragLayerY) {
        if (!isPrimaryStackableApp()) return;
        DragObject d = mDragController.mDragObject;
        if (d == null || d.dragView == null) return;
        if (d.stackedItems.size() >= MAX_STACK_ITEMS) return;

        BubbleTextView hit = findStackableIconAt(dragLayerX, dragLayerY, d);
        if (hit == null) return;

        Object tag = hit.getTag();
        if (!(tag instanceof WorkspaceItemInfo info)) return;

        Drawable iconDrawable = hit.getIcon();
        Drawable copyDrawable = null;
        if (iconDrawable != null) {
            Drawable.ConstantState cs = iconDrawable.getConstantState();
            copyDrawable = cs != null
                    ? cs.newDrawable(mLauncher.getResources()).mutate()
                    : iconDrawable;
        }

        // Capture source screen rect before hiding the original view
        Rect sourceRect = new Rect();
        mLauncher.getDragLayer().getDescendantRectRelativeToSelf(hit, sourceRect);

        MultiDragItem item = new MultiDragItem(hit, info, copyDrawable);
        d.stackedItems.add(item);
        hit.setVisibility(View.INVISIBLE);

        mLauncher.getDragLayer().performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
        animateFlyIntoDragView(copyDrawable, sourceRect, d.dragView);
        updateDragViewStackBadge(d);
    }

    @Nullable
    private BubbleTextView findStackableIconAt(float x, float y, DragObject d) {
        Workspace<?> workspace = mLauncher.getWorkspace();
        DragLayer dragLayer = mLauncher.getDragLayer();
        if (workspace == null || dragLayer == null) return null;

        int ix = Math.round(x);
        int iy = Math.round(y);

        // 1. Check current visible workspace page (and second panel if two-panel)
        int currentPage = workspace.getNextPage();
        View pageView = workspace.getPageAt(currentPage);
        if (pageView instanceof CellLayout cl) {
            BubbleTextView hit = hitTestCellLayout(cl, dragLayer, ix, iy, d);
            if (hit != null) return hit;
        }

        // 2. Check Hotseat
        Hotseat hotseat = mLauncher.getHotseat();
        if (hotseat != null && hotseat.getVisibility() == View.VISIBLE) {
            BubbleTextView hit = hitTestCellLayout(hotseat, dragLayer, ix, iy, d);
            if (hit != null) return hit;
        }
        return null;
    }

    @Nullable
    private BubbleTextView hitTestCellLayout(
            CellLayout cellLayout, DragLayer dragLayer, int x, int y, DragObject d) {
        ShortcutAndWidgetContainer container = cellLayout.getShortcutsAndWidgets();
        if (container == null) return null;

        for (int i = container.getChildCount() - 1; i >= 0; i--) {
            View child = container.getChildAt(i);
            if (!(child instanceof BubbleTextView btv)) continue;
            if (btv.getVisibility() != View.VISIBLE) continue;
            if (btv == d.originalView) continue;
            if (!(btv.getTag() instanceof WorkspaceItemInfo)) continue;
            if (isAlreadyStacked(d, btv)) continue;

            dragLayer.getDescendantRectRelativeToSelf(btv, mTmpRect);
            if (mTmpRect.contains(x, y)) {
                return btv;
            }
        }
        return null;
    }

    private boolean isAlreadyStacked(DragObject d, View candidate) {
        for (int i = 0; i < d.stackedItems.size(); i++) {
            if (d.stackedItems.get(i).view == candidate) {
                return true;
            }
        }
        return false;
    }

    private void animateFlyIntoDragView(
            @Nullable Drawable drawable, Rect sourceRect, DragView targetDragView) {
        if (drawable == null || sourceRect.isEmpty()) return;
        DragLayer dragLayer = mLauncher.getDragLayer();
        if (dragLayer == null) return;

        int iconSize = Math.min(sourceRect.width(), sourceRect.height());
        if (iconSize <= 0) iconSize = targetDragView.getWidth();
        if (iconSize <= 0) return;

        ImageView ghost = new ImageView(mLauncher);
        ghost.setImageDrawable(drawable);
        ghost.setScaleType(ImageView.ScaleType.FIT_CENTER);

        BaseDragLayer.LayoutParams lp = new BaseDragLayer.LayoutParams(iconSize, iconSize);
        lp.customPosition = true;
        lp.x = sourceRect.centerX() - iconSize / 2;
        lp.y = sourceRect.centerY() - iconSize / 2;
        dragLayer.addView(ghost, lp);

        float targetX = targetDragView.getTranslationX() + (targetDragView.getWidth() - iconSize) * 0.5f;
        float targetY = targetDragView.getTranslationY() + (targetDragView.getHeight() - iconSize) * 0.5f;

        ghost.animate()
                .translationX(targetX - lp.x)
                .translationY(targetY - lp.y)
                .scaleX(0.86f)
                .scaleY(0.86f)
                .alpha(0.15f)
                .setDuration(FLY_IN_DURATION_MS)
                .setInterpolator(Interpolators.EMPHASIZED)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        dragLayer.removeView(ghost);
                    }

                    @Override
                    public void onAnimationCancel(Animator animation) {
                        dragLayer.removeView(ghost);
                    }
                })
                .start();
    }

    public void updateDragViewStackBadge(@Nullable DragObject d) {
        if (d == null || d.dragView == null) return;
        int totalCount = 1 + d.stackedItems.size();
        List<Drawable> peeks = new ArrayList<>(2);
        for (int i = d.stackedItems.size() - 1; i >= 0 && peeks.size() < 2; i--) {
            Drawable dr = d.stackedItems.get(i).iconDrawable;
            if (dr != null) peeks.add(dr);
        }
        d.dragView.setMultiDragStack(totalCount, peeks);
    }

    public void onAppsRemoved(@Nullable DragObject d, Predicate<ItemInfo> matcher) {
        if (d == null || d.stackedItems.isEmpty()) return;
        boolean changed = false;
        for (int i = d.stackedItems.size() - 1; i >= 0; i--) {
            MultiDragItem item = d.stackedItems.get(i);
            if (matcher.test(item.info)) {
                item.view.setVisibility(View.VISIBLE);
                d.stackedItems.remove(i);
                changed = true;
            }
        }
        if (changed) {
            updateDragViewStackBadge(d);
        }
    }

    /** Restores any stacked items that were not dropped/consumed (e.g. cancelled or invalid drop). */
    public void cleanupOnDragEnd(@Nullable DragObject d) {
        resetSecondaryGesture();
        if (d == null) return;
        if (!d.stackedItemsConsumed && !d.stackedItems.isEmpty()) {
            for (int i = 0; i < d.stackedItems.size(); i++) {
                BubbleTextView v = d.stackedItems.get(i).view;
                v.setVisibility(View.VISIBLE);
                v.setAlpha(0f);
                v.setScaleX(0.82f);
                v.setScaleY(0.82f);
                v.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(160)
                        .setInterpolator(Interpolators.EMPHASIZED)
                        .start();
            }
        }
        d.stackedItems.clear();
        d.stackedItemsConsumed = false;
    }
}
