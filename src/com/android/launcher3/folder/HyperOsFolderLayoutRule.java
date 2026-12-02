/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.launcher3.folder;

/**
 * HyperOS Launcher home-folder preview layout rule:
 *
 * Places up to 4 full-size square-grid slots inside a rounded-square container with tight,
 * balanced outer padding (~8.8%) and inner gap (~7.4%), so each slot spans 37.5% of the folder
 * container width. On an enlarged 2x2 home folder (~91% of 2 cells), each primary app icon
 * matches normal home screen app icons (~95-100% scale).
 *
 * When the folder holds 4 or fewer items, slot 3 (bottom-right) is the 4th full-size direct-launch
 * icon. When it holds more than 4 items, PreviewItemManager renders a pixel-aligned 2x2 mini icon
 * cluster of items 3..6 inside slot 3, and tapping slot 3 opens the expanded folder.
 */
public class HyperOsFolderLayoutRule extends ClippedFolderIconLayoutRule {

    public static final int MAX_NUM_ITEMS_IN_PREVIEW = 4;
    private static final int GRID_SIZE = 2;

    /** Outer margin from container edge to icon edge, as a fraction of container width. */
    private static final float PADDING_RATIO = 0.088f;
    /** Gap between the two columns / two rows, as a fraction of container width. */
    private static final float GAP_RATIO = 0.074f;
    /** Fraction of container width occupied by each primary slot: (1 - 2*0.088 - 0.074) / 2. */
    private static final float ICON_RATIO = (1f - 2f * PADDING_RATIO - GAP_RATIO) / GRID_SIZE;

    private int mAvailableWidth;
    private int mAvailableHeight;

    public void setAvailableDimensions(int width, int height) {
        mAvailableWidth = width;
        mAvailableHeight = height;
    }

    @Override
    public PreviewItemDrawingParams computePreviewItemDrawingParams(int index, int curNumItems,
            PreviewItemDrawingParams params) {
        float totalScale = scaleForItem(curNumItems, 0);
        float iconSizeScaled = mIconSize * totalScale;
        float availW = mAvailableWidth > 0 ? mAvailableWidth : mAvailableSpace;
        float availH = mAvailableHeight > 0 ? mAvailableHeight : mAvailableSpace;
        float padding = mAvailableSpace * PADDING_RATIO;
        float gapX = Math.max(0f, availW - 2f * padding - GRID_SIZE * iconSizeScaled);
        float gapY = Math.max(0f, availH - 2f * padding - GRID_SIZE * iconSizeScaled);
        float stepX = iconSizeScaled + gapX;
        float stepY = iconSizeScaled + gapY;

        int row;
        int col;
        if (index == EXIT_INDEX) {
            row = 0;
            col = 2;
        } else if (index == ENTER_INDEX) {
            row = 1;
            col = 2;
        } else if (index >= MAX_NUM_ITEMS_IN_PREVIEW) {
            // Extra items collapse toward the bottom-right mini-cluster slot.
            row = 1;
            col = 1;
        } else {
            row = index / GRID_SIZE;
            col = index % GRID_SIZE;
        }

        if (mIsRtl && index != EXIT_INDEX && index != ENTER_INDEX) {
            col = GRID_SIZE - 1 - col;
        }

        float transX = padding + col * stepX;
        float transY = padding + row * stepY;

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
        int clampedIndex = (page == 0 && index < MAX_NUM_ITEMS_IN_PREVIEW)
                ? index
                : MAX_NUM_ITEMS_IN_PREVIEW;
        return computePreviewItemDrawingParams(clampedIndex, numItemsInPage, params);
    }

    @Override
    public float scaleForItem(int numItems, int page) {
        return ICON_RATIO * mBaselineIconScale;
    }

    @Override
    public float getIconSize() {
        return mIconSize;
    }
}
