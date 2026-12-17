/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.launcher3.folder;

/**
 * HyperOS Launcher home-folder preview layout rule supporting both 1x1 compact folders and
 * freely expandable N x M home folders (e.g. 2x1, 1x2, 3x1, 2x2, 3x2, 4x2, 3x3).
 *
 * - For 1x1 folders: places up to 4 slots in a tight 2x2 square grid (8.8% padding, 7.4% gap).
 * - For expanded N x M folders (spanX > 1 || spanY > 1): lays out a grid of spanX columns by
 *   spanY rows inside the rounded-rectangle container with balanced margins and home-screen-matched
 *   icon sizing. When the folder holds more than (spanX * spanY) items, the first (spanX * spanY - 1)
 *   slots are direct-launch full-size icons and the final bottom-right slot holds a flush 2x2 mini
 *   icon cluster of the next 4 apps that opens the folder on tap.
 */
public class HyperOsFolderLayoutRule extends ClippedFolderIconLayoutRule {

    public static final int MAX_NUM_ITEMS_IN_PREVIEW = 4;
    private static final int DEFAULT_GRID_SIZE = 2;

    /** Outer margin from container edge to icon edge for 1x1 / 2x2 square folders. */
    private static final float PADDING_RATIO = 0.088f;
    /** Gap between columns / rows for 1x1 / 2x2 square folders. */
    private static final float GAP_RATIO = 0.074f;
    /** Fraction of container width occupied by each primary slot in 2x2 mode. */
    private static final float ICON_RATIO = (1f - 2f * PADDING_RATIO - GAP_RATIO) / DEFAULT_GRID_SIZE;

    /** Padding & gap ratios per cell pitch for generalized N x M expanded folders. */
    private static final float EXPANDED_SINGLE_AXIS_PAD_RATIO = 0.12f;
    private static final float EXPANDED_MULTI_AXIS_PAD_RATIO = 0.16f;
    private static final float EXPANDED_MIN_GAP_RATIO = 0.12f;

    /** Mini-cluster proportions matching PreviewItemManager.drawQuadrantMiniIcons (HyperOS). */
    private static final float MINI_CLUSTER_SPACING_RATIO = 0.10f;
    private static final float MINI_CLUSTER_ICON_RATIO = (1f - MINI_CLUSTER_SPACING_RATIO) / 2f;
    public static final int MAX_NUM_ITEMS_WITH_MINI_CLUSTER = 7;
    public static final int MINI_CLUSTER_COUNT = 4;

    private int mAvailableWidth;
    private int mAvailableHeight;
    private int mSpanX = 1;
    private int mSpanY = 1;
    private int mGridCols = DEFAULT_GRID_SIZE;
    private int mGridRows = DEFAULT_GRID_SIZE;
    private float mWorkspaceIconSizePx;

    public void setAvailableDimensions(int width, int height) {
        mAvailableWidth = width;
        mAvailableHeight = height;
    }

    public void setGridSpan(int spanX, int spanY, float workspaceIconSizePx) {
        mSpanX = Math.max(1, spanX);
        mSpanY = Math.max(1, spanY);
        mWorkspaceIconSizePx = workspaceIconSizePx;
        if (mSpanX > 1 || mSpanY > 1) {
            mGridCols = mSpanX;
            mGridRows = mSpanY;
        } else {
            mGridCols = DEFAULT_GRID_SIZE;
            mGridRows = DEFAULT_GRID_SIZE;
        }
    }

    public boolean isExpandedSpan() {
        return mSpanX > 1 || mSpanY > 1;
    }

    public int getGridCols() {
        return mGridCols;
    }

    public int getGridRows() {
        return mGridRows;
    }

    public int getMaxSlots() {
        return mGridCols * mGridRows;
    }

    private float computeExpandedSlotSize(float availW, float availH) {
        float pitchX = availW / mGridCols;
        float pitchY = availH / mGridRows;
        float minPitch = Math.min(pitchX, pitchY);
        float padRatio = (mGridCols == 1 || mGridRows == 1)
                ? EXPANDED_SINGLE_AXIS_PAD_RATIO
                : EXPANDED_MULTI_AXIS_PAD_RATIO;
        float pad = minPitch * padRatio;
        float minGap = minPitch * EXPANDED_MIN_GAP_RATIO;

        float maxSlotW = mGridCols > 1
                ? (availW - 2f * pad - (mGridCols - 1) * minGap) / mGridCols
                : (availW - 2f * pad);
        float maxSlotH = mGridRows > 1
                ? (availH - 2f * pad - (mGridRows - 1) * minGap) / mGridRows
                : (availH - 2f * pad);

        float slot = Math.max(1f, Math.min(maxSlotW, maxSlotH));
        if (mWorkspaceIconSizePx > 0f) {
            slot = Math.min(slot, mWorkspaceIconSizePx);
        }
        return slot;
    }

    @Override
    public PreviewItemDrawingParams computePreviewItemDrawingParams(int index, int curNumItems,
            PreviewItemDrawingParams params) {
        float availW = mAvailableWidth > 0 ? mAvailableWidth : mAvailableSpace;
        float availH = mAvailableHeight > 0 ? mAvailableHeight : mAvailableSpace;
        float totalScale = scaleForItem(curNumItems, 0);
        float iconSizeScaled = mIconSize * totalScale;

        int cols = mGridCols;
        int rows = mGridRows;
        int maxSlots = cols * rows;

        float startX;
        float startY;
        float stepX;
        float stepY;

        if (!isExpandedSpan() || (mSpanX == 2 && mSpanY == 2)) {
            // Preserve pixel-exact 1x1 & 2x2 HyperOS proportions.
            float padding = mAvailableSpace * PADDING_RATIO;
            float gapX = cols > 1 ? Math.max(0f, (availW - 2f * padding - cols * iconSizeScaled) / (cols - 1)) : 0f;
            float gapY = rows > 1 ? Math.max(0f, (availH - 2f * padding - rows * iconSizeScaled) / (rows - 1)) : 0f;
            startX = padding;
            startY = padding;
            stepX = iconSizeScaled + gapX;
            stepY = iconSizeScaled + gapY;
        } else {
            float minPitch = Math.min(availW / cols, availH / rows);
            float padRatio = (cols == 1 || rows == 1)
                    ? EXPANDED_SINGLE_AXIS_PAD_RATIO
                    : EXPANDED_MULTI_AXIS_PAD_RATIO;
            float pad = minPitch * padRatio;
            if (cols == 1) {
                startX = (availW - iconSizeScaled) / 2f;
                stepX = 0f;
            } else {
                startX = pad;
                float gapX = Math.max(0f, (availW - 2f * pad - cols * iconSizeScaled) / (cols - 1));
                stepX = iconSizeScaled + gapX;
            }
            if (rows == 1) {
                startY = (availH - iconSizeScaled) / 2f;
                stepY = 0f;
            } else {
                startY = pad;
                float gapY = Math.max(0f, (availH - 2f * pad - rows * iconSizeScaled) / (rows - 1));
                stepY = iconSizeScaled + gapY;
            }
        }

        int row;
        int col;
        if (index == EXIT_INDEX) {
            row = 0;
            col = cols;
        } else if (index == ENTER_INDEX) {
            row = rows - 1;
            col = cols;
        } else if (index >= maxSlots) {
            // Extra items collapse toward the bottom-right mini-cluster slot.
            row = rows - 1;
            col = cols - 1;
        } else {
            row = index / cols;
            col = index % cols;
        }

        if (mIsRtl && index != EXIT_INDEX && index != ENTER_INDEX) {
            col = cols - 1 - col;
        }

        float transX = startX + col * stepX;
        float transY = startY + row * stepY;

        if (params == null) {
            params = new PreviewItemDrawingParams(transX, transY, totalScale);
        } else {
            params.update(transX, transY, totalScale);
        }
        return params;
    }

    @Override
    public PreviewItemDrawingParams computeSpringAnimationItemParams(int index, int numItemsInPage,
            int page, int numFolderColumns, PreviewItemDrawingParams params) {
        int maxSlots = getMaxSlots();
        int miniClusterStart = maxSlots - 1;
        if (page == 0 && (numItemsInPage <= maxSlots || index < miniClusterStart)) {
            return computePreviewItemDrawingParams(index, numItemsInPage, params);
        }

        // Last slot (bottom-right) holds the 2x2 mini-cluster for the next 4 items when > maxSlots.
        params = computePreviewItemDrawingParams(miniClusterStart, numItemsInPage, params);
        float slotX = params.transX;
        float slotY = params.transY;
        float slotScale = params.scale;
        float slotSize = mIconSize * slotScale;
        float miniScale = slotScale * MINI_CLUSTER_ICON_RATIO;
        float miniSize = slotSize * MINI_CLUSTER_ICON_RATIO;

        if (page == 0 && index < miniClusterStart + MINI_CLUSTER_COUNT) {
            int subIndex = index - miniClusterStart;
            int subRow = subIndex / DEFAULT_GRID_SIZE;
            int subCol = subIndex % DEFAULT_GRID_SIZE;
            if (mIsRtl) {
                subCol = DEFAULT_GRID_SIZE - 1 - subCol;
            }
            float step = slotSize * (MINI_CLUSTER_ICON_RATIO + MINI_CLUSTER_SPACING_RATIO);
            params.update(slotX + subCol * step, slotY + subRow * step, miniScale);
        } else {
            // Extra icons beyond the 4 mini-cluster slots dissolve into the mini-cluster center.
            params.update(
                    slotX + (slotSize - miniSize) / 2f,
                    slotY + (slotSize - miniSize) / 2f,
                    miniScale);
        }
        return params;
    }

    @Override
    public float scaleForItem(int numItems, int page) {
        if (isExpandedSpan() && !(mSpanX == 2 && mSpanY == 2) && mIconSize > 0f) {
            float availW = mAvailableWidth > 0 ? mAvailableWidth : mAvailableSpace;
            float availH = mAvailableHeight > 0 ? mAvailableHeight : mAvailableSpace;
            return computeExpandedSlotSize(availW, availH) / mIconSize;
        }
        return ICON_RATIO * mBaselineIconScale;
    }

    @Override
    public float getIconSize() {
        return mIconSize;
    }
}
