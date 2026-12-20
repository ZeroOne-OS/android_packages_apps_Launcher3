/*
 * Copyright (C) 2017 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.folder;

import static com.android.app.animation.Interpolators.ACCELERATE_DECELERATE;
import static com.android.app.animation.Interpolators.EMPHASIZED_DECELERATE;
import static com.android.launcher3.folder.ClippedFolderIconLayoutRule.ICON_OVERLAP_FACTOR;
import static com.android.launcher3.icons.GraphicsUtils.setColorAlphaBound;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Region;
import android.graphics.Shader;
import android.util.Property;
import android.view.View;
import android.view.animation.Interpolator;

import androidx.annotation.VisibleForTesting;

import com.android.launcher3.CellLayout;
import com.android.launcher3.celllayout.CellLayoutLayoutParams;
import com.android.launcher3.DeviceProfile;
import com.android.launcher3.Flags;
import com.android.launcher3.LauncherSettings;
import com.android.launcher3.R;
import com.android.launcher3.Utilities;
import com.android.launcher3.celllayout.DelegatedCellDrawing;
import com.android.launcher3.graphics.PathWrapper;
import com.android.launcher3.graphics.ShapeDelegate;
import com.android.launcher3.graphics.ThemeManager;
import com.android.launcher3.util.BlurBackgroundHelper;
import com.android.launcher3.util.FolderStyle;
import com.android.launcher3.util.Themes;
import com.android.launcher3.views.ActivityContext;

/**
 * This object represents a FolderIcon preview background. It stores drawing / measurement
 * information, handles drawing, and animation (accept state <--> rest state).
 */
public class PreviewBackground extends DelegatedCellDrawing {

    private static final boolean DRAW_SHADOW = false;
    private static final boolean DRAW_STROKE = false;

    @VisibleForTesting protected static final int CONSUMPTION_ANIMATION_DURATION = 100;

    @VisibleForTesting protected static final float HOVER_SCALE = 1.1f;
    @VisibleForTesting protected static final int HOVER_ANIMATION_DURATION = 300;

    private final Context mContext;
    private final PorterDuffXfermode mShadowPorterDuffXfermode
            = new PorterDuffXfermode(PorterDuff.Mode.DST_OUT);
    private RadialGradient mShadowShader = null;

    private final Matrix mShaderMatrix = new Matrix();
    private final PathWrapper mPath = new PathWrapper();

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    float mScale = 1f;
    private int mBgColor;
    private int mStrokeColor;
    private float mStrokeWidth;
    private int mStrokeAlpha = MAX_BG_OPACITY;
    private int mShadowAlpha = 255;
    private View mInvalidateDelegate;

    int previewSize;
    int previewWidth;
    int previewHeight;
    int basePreviewOffsetX;
    int basePreviewOffsetY;

    private CellLayout mDrawingDelegate;

    // When the PreviewBackground is drawn under an icon (for creating a folder) the border
    // should not occlude the icon
    public boolean isClipping = true;

    /** Corner radius as a fraction of full preview box size for HyperOS rounded-square folders. */
    public static final float HYPEROS_CORNER_RADIUS_RATIO = 0.20f;
    /** Matching ShapeDelegate.RoundedSquare ratio (fraction of half-size = 2 * 0.20). */
    public static final float HYPEROS_SHAPE_RADIUS_RATIO = 0.40f;

    private int mFolderStyle = LauncherSettings.Favorites.FOLDER_STYLE_QUADRANT;
    private boolean mIsHyperOsLayout;
    private boolean mIsHyperOsStyle;
    private boolean mIsEnlarged;
    private boolean mIsGlassSurface;
    private boolean mIsLightSurface;
    private BlurBackgroundHelper mBlurBackgroundHelper;

    // Drawing / animation configurations
    @VisibleForTesting protected static final float ACCEPT_SCALE_FACTOR = 1.20f;

    // Expressed on a scale from 0 to 255.
    private static final int BG_OPACITY = 255;
    private static final int MAX_BG_OPACITY = 255;
    private static final int SHADOW_OPACITY = 40;

    @VisibleForTesting protected ValueAnimator mScaleAnimator;
    private ObjectAnimator mStrokeAlphaAnimator;
    private ObjectAnimator mShadowAnimator;

    @VisibleForTesting protected boolean mIsAccepting;
    @VisibleForTesting protected boolean mIsHovered;
    @VisibleForTesting protected boolean mIsHoveredOrAnimating;

    private static final Property<PreviewBackground, Integer> STROKE_ALPHA =
            new Property<PreviewBackground, Integer>(Integer.class, "strokeAlpha") {
                @Override
                public Integer get(PreviewBackground previewBackground) {
                    return previewBackground.mStrokeAlpha;
                }

                @Override
                public void set(PreviewBackground previewBackground, Integer alpha) {
                    previewBackground.mStrokeAlpha = alpha;
                    previewBackground.invalidate();
                }
            };

    private static final Property<PreviewBackground, Integer> SHADOW_ALPHA =
            new Property<PreviewBackground, Integer>(Integer.class, "shadowAlpha") {
                @Override
                public Integer get(PreviewBackground previewBackground) {
                    return previewBackground.mShadowAlpha;
                }

                @Override
                public void set(PreviewBackground previewBackground, Integer alpha) {
                    previewBackground.mShadowAlpha = alpha;
                    previewBackground.invalidate();
                }
            };

    public PreviewBackground(Context context) {
        mContext = context;
    }

    /**
     * Draws folder background under cell layout
     */
    @Override
    public void drawUnderItem(Canvas canvas) {
        drawBackground(canvas);
        if (!isClipping) {
            drawBackgroundStroke(canvas);
        }
    }

    /**
     * Draws folder background on cell layout
     */
    @Override
    public void drawOverItem(Canvas canvas) {
        if (isClipping) {
            drawBackgroundStroke(canvas);
        }
    }

    public void setup(Context context, ActivityContext activity, View invalidateDelegate,
                      int availableSpaceX, int topPadding) {
        mInvalidateDelegate = invalidateDelegate;

        mBlurBackgroundHelper = (activity != null && activity.getActivityComponent() != null)
                ? activity.getActivityComponent().getBlurBackgroundHelper()
                : null;
        mIsHyperOsStyle = FolderStyle.isHyperOs(context);
        if (invalidateDelegate instanceof FolderIcon) {
            FolderIcon fi = (FolderIcon) invalidateDelegate;
            mFolderStyle = fi.getFolderStyle();
            mIsHyperOsLayout = fi.isHyperOsLayout();
        } else {
            mIsHyperOsLayout = mIsHyperOsStyle;
        }

        TypedArray ta = context.getTheme().obtainStyledAttributes(R.styleable.FolderIconPreview);
        mStrokeColor = ta.getColor(R.styleable.FolderIconPreview_folderIconBorderColor, 0);
        ta.recycle();
        mIsGlassSurface = FolderStyle.isGlass(context);
        mIsLightSurface = !Utilities.isDarkTheme(context);
        if (FolderStyle.isStyled(context)) {
            mBgColor = FolderStyle.resolveFillColor(context,
                    mBlurBackgroundHelper != null && mBlurBackgroundHelper.isFolderBlurEnabled());
        } else if (mIsHyperOsLayout) {
            // Per-folder HyperOS layout selected while global style is Default:
            // render HyperOS smoked frosted glass without forcing a global style change.
            mBgColor = mIsLightSurface ? 0x66F4F6FA : 0x5E1A1C22;
        } else {
            mBgColor = Themes.getAttrColor(context, R.attr.folderBackgroundColor);
        }

        DeviceProfile grid = activity.getDeviceProfile();
        previewSize = grid.getFolderProfile().getFolderIconSizePx();
        previewWidth = previewSize;
        previewHeight = previewSize;

        boolean isEnlarged = availableSpaceX > grid.getWorkspaceProfile().getIconSizePx() * 1.5;
        int infoSpanX = 0, infoSpanY = 0;
        int lpSpanX = 0, lpSpanY = 0;

        if (invalidateDelegate instanceof FolderIcon) {
            FolderIcon fi = (FolderIcon) invalidateDelegate;
            if (fi.mInfo != null) {
                infoSpanX = fi.mInfo.spanX;
                infoSpanY = fi.mInfo.spanY;
                if (infoSpanX > 1 || infoSpanY > 1) {
                    isEnlarged = true;
                }
            }
            if (!isEnlarged && fi.getLayoutParams() instanceof CellLayoutLayoutParams) {
                CellLayoutLayoutParams lp = (CellLayoutLayoutParams) fi.getLayoutParams();
                lpSpanX = lp.cellHSpan;
                lpSpanY = lp.cellVSpan;
                if (lpSpanX > 1 || lpSpanY > 1) {
                    isEnlarged = true;
                }
            }
        }
        mIsEnlarged = isEnlarged;

        if (isEnlarged) {
            if (invalidateDelegate instanceof FolderIcon fi && fi.getMeasuredHeight() > 0) {
                int[] metrics = new int[3];
                fi.computeEnlargedMetrics(availableSpaceX, fi.getMeasuredHeight(), metrics);
                previewWidth = metrics[0];
                previewHeight = metrics[1];
                previewSize = Math.min(previewWidth, previewHeight);
            } else {
                float widthFraction = mIsHyperOsLayout ? 0.91f : 0.85f;
                int targetSize = Math.max(previewSize, (int) (availableSpaceX * widthFraction));
                previewSize = targetSize;
                previewWidth = targetSize;
                previewHeight = targetSize;
            }
        }

        basePreviewOffsetX = (availableSpaceX - previewWidth) / 2;
        if (isEnlarged) {
            basePreviewOffsetY = topPadding;
        } else {
            basePreviewOffsetY = topPadding + grid.getFolderProfile().getFolderIconOffsetYPx();
        }

        // Stroke width is 1dp
        mStrokeWidth = context.getResources().getDisplayMetrics().density;

        if (DRAW_SHADOW) {
            float radius = getScaledRadius();
            float shadowRadius = radius + mStrokeWidth;
            int shadowColor = Color.argb(SHADOW_OPACITY, 0, 0, 0);
            mShadowShader = new RadialGradient(0, 0, 1,
                    new int[]{shadowColor, Color.TRANSPARENT},
                    new float[]{radius / shadowRadius, 1},
                    Shader.TileMode.MIRROR);
        }

        invalidate();
    }

    public boolean isHyperOsRoundedSquare() {
        return mIsHyperOsLayout || mIsHyperOsStyle || mIsEnlarged;
    }

    public float getRoundedCornerRadiusPx() {
        float w = (previewWidth > 0 ? previewWidth : previewSize) * mScale;
        float h = (previewHeight > 0 ? previewHeight : previewSize) * mScale;
        return Math.min(w, h) * HYPEROS_CORNER_RADIUS_RATIO;
    }

    public void updateFolderStyle(int style) {
        mFolderStyle = style;
        mIsHyperOsLayout = style == LauncherSettings.Favorites.FOLDER_STYLE_HYPEROS
                || (style == LauncherSettings.Favorites.FOLDER_STYLE_QUADRANT && mIsHyperOsStyle);
        invalidate();
    }

    public void getBounds(Rect outBounds) {
        int top = basePreviewOffsetY;
        int left = basePreviewOffsetX;
        int right = left + (previewWidth > 0 ? previewWidth : previewSize);
        int bottom = top + (previewHeight > 0 ? previewHeight : previewSize);
        outBounds.set(left, top, right, bottom);
    }

    int getContentOffsetX() {
        if (mIsHyperOsLayout || mIsEnlarged) {
            return basePreviewOffsetX;
        }
        int w = previewWidth > 0 ? previewWidth : previewSize;
        return basePreviewOffsetX + (w - previewSize) / 2;
    }

    int getContentOffsetY() {
        if (mIsHyperOsLayout || mIsEnlarged) {
            return basePreviewOffsetY;
        }
        int h = previewHeight > 0 ? previewHeight : previewSize;
        return basePreviewOffsetY + (h - previewSize) / 2;
    }

    public int getRadius() {
        return previewSize / 2;
    }

    int getScaledRadius() {
        return (int) (mScale * getRadius());
    }

    int getScaledWidth() {
        int w = previewWidth > 0 ? previewWidth : previewSize;
        if (isHyperOsRoundedSquare() || mFolderStyle == LauncherSettings.Favorites.FOLDER_STYLE_GRID) {
            return Math.round(w * mScale);
        }
        return getScaledRadius() * 2;
    }

    int getScaledHeight() {
        int h = previewHeight > 0 ? previewHeight : previewSize;
        if (isHyperOsRoundedSquare() || mFolderStyle == LauncherSettings.Favorites.FOLDER_STYLE_GRID) {
            return Math.round(h * mScale);
        }
        return getScaledRadius() * 2;
    }

    int getOffsetX() {
        int w = previewWidth > 0 ? previewWidth : previewSize;
        if (isHyperOsRoundedSquare() || mFolderStyle == LauncherSettings.Favorites.FOLDER_STYLE_GRID) {
            return Math.round(basePreviewOffsetX - (w * mScale - w) / 2f);
        }
        return basePreviewOffsetX + (w - previewSize) / 2 - (getScaledRadius() - getRadius());
    }

    int getOffsetY() {
        int h = previewHeight > 0 ? previewHeight : previewSize;
        if (isHyperOsRoundedSquare() || mFolderStyle == LauncherSettings.Favorites.FOLDER_STYLE_GRID) {
            return Math.round(basePreviewOffsetY - (h * mScale - h) / 2f);
        }
        return basePreviewOffsetY + (h - previewSize) / 2 - (getScaledRadius() - getRadius());
    }

    /**
     * Returns the progress of the scale animation to accept state, where 0 means the scale is at
     * 1f and 1 means the scale is at ACCEPT_SCALE_FACTOR. Returns 0 when scaled due to hover.
     */
    float getAcceptScaleProgress() {
        return mIsHoveredOrAnimating ? 0 : (mScale - 1f) / (ACCEPT_SCALE_FACTOR - 1f);
    }

    void invalidate() {
        if (mInvalidateDelegate != null) {
            mInvalidateDelegate.invalidate();
        }

        if (mDrawingDelegate != null) {
            mDrawingDelegate.invalidate();
        }
    }

    void setInvalidateDelegate(View invalidateDelegate) {
        mInvalidateDelegate = invalidateDelegate;
        invalidate();
    }

    public int getBgColor() {
        return mBgColor;
    }

    public void hideClosedFolderBlur() {
        if (mBlurBackgroundHelper != null && mInvalidateDelegate != null) {
            mBlurBackgroundHelper.hideClosedFolderBlur(mInvalidateDelegate);
        }
    }

    public void drawBackground(Canvas canvas) {
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(getBgColor());

        if (isHyperOsRoundedSquare()) {
            float w = (previewWidth > 0 ? previewWidth : previewSize) * mScale;
            float h = (previewHeight > 0 ? previewHeight : previewSize) * mScale;
            float radius = Math.min(w, h) * HYPEROS_CORNER_RADIUS_RATIO;
            float left = getOffsetX();
            float top = getOffsetY();
            if (mBlurBackgroundHelper != null && mInvalidateDelegate != null
                    && !drawingDelegated()) {
                mBlurBackgroundHelper.drawClosedFolderWallpaperBlur(
                        canvas, mInvalidateDelegate, left, top, left + w, top + h, radius);
            }
            canvas.drawRoundRect(left, top, left + w, top + h, radius, radius, mPaint);
            if (mIsGlassSurface) {
                float inset = mStrokeWidth * 0.5f;
                mPaint.setStyle(Paint.Style.STROKE);
                mPaint.setStrokeWidth(mStrokeWidth);
                mPaint.setColor(mIsLightSurface ? 0x99FFFFFF : 0x73FFFFFF);
                canvas.drawRoundRect(
                        left + inset, top + inset,
                        left + w - inset, top + h - inset,
                        radius, radius, mPaint);
            }
        } else if (mFolderStyle == LauncherSettings.Favorites.FOLDER_STYLE_GRID) {
            float w = (previewWidth > 0 ? previewWidth : previewSize) * mScale;
            float h = (previewHeight > 0 ? previewHeight : previewSize) * mScale;
            float radius = Math.min(w, h) * 0.15f;
            float left = getOffsetX();
            float top = getOffsetY();
            if (mBlurBackgroundHelper != null && mInvalidateDelegate != null
                    && !drawingDelegated() && FolderStyle.isStyled(mContext)) {
                mBlurBackgroundHelper.drawClosedFolderWallpaperBlur(
                        canvas, mInvalidateDelegate, left, top, left + w, top + h, radius);
            }
            canvas.drawRoundRect(left, top, left + w, top + h, radius, radius, mPaint);
            if (mIsGlassSurface) {
                float inset = mStrokeWidth * 0.5f;
                mPaint.setStyle(Paint.Style.STROKE);
                mPaint.setStrokeWidth(mStrokeWidth);
                mPaint.setColor(mIsLightSurface ? 0x99FFFFFF : 0x73FFFFFF);
                canvas.drawRoundRect(
                        left + inset, top + inset,
                        left + w - inset, top + h - inset,
                        radius, radius, mPaint);
            }
        } else {
            hideClosedFolderBlur();
            getShape().drawShape(canvas, getOffsetX(), getOffsetY(), getScaledRadius(), mPaint);
            if (mIsGlassSurface) {
                float inset = mStrokeWidth * 0.5f;
                mPaint.setStyle(Paint.Style.STROKE);
                mPaint.setStrokeWidth(mStrokeWidth);
                mPaint.setColor(mIsLightSurface ? 0x99FFFFFF : 0x73FFFFFF);
                getShape().drawShape(canvas,
                        getOffsetX() + inset, getOffsetY() + inset,
                        getScaledRadius() - inset, mPaint);
            }
        }
        drawShadow(canvas);
    }

    private ShapeDelegate getShape() {
        return ThemeManager.INSTANCE.get(mContext).getFolderShape();
    }

    public void drawShadow(Canvas canvas) {
        if (!DRAW_SHADOW) {
            return;
        }
        if (mShadowShader == null) {
            return;
        }

        float radius = getScaledRadius();
        float shadowRadius = radius + mStrokeWidth;
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(Color.BLACK);
        int offsetX = getOffsetX();
        int offsetY = getOffsetY();
        final int saveCount;
        if (canvas.isHardwareAccelerated()) {
            saveCount = canvas.saveLayer(offsetX - mStrokeWidth, offsetY,
                    offsetX + radius + shadowRadius, offsetY + shadowRadius + shadowRadius, null);

        } else {
            saveCount = canvas.save();
            canvas.clipPath(getClipPath().getPath(), Region.Op.DIFFERENCE);
        }

        mShaderMatrix.setScale(shadowRadius, shadowRadius);
        mShaderMatrix.postTranslate(radius + offsetX, shadowRadius + offsetY);
        mShadowShader.setLocalMatrix(mShaderMatrix);
        mPaint.setAlpha(mShadowAlpha);
        mPaint.setShader(mShadowShader);
        canvas.drawPaint(mPaint);
        mPaint.setAlpha(255);
        mPaint.setShader(null);
        if (canvas.isHardwareAccelerated()) {
            mPaint.setXfermode(mShadowPorterDuffXfermode);
            getShape().drawShape(canvas, offsetX, offsetY, radius, mPaint);
            mPaint.setXfermode(null);
        }

        canvas.restoreToCount(saveCount);
    }

    public void fadeInBackgroundShadow() {
        if (!DRAW_SHADOW) {
            return;
        }
        if (mShadowAnimator != null) {
            mShadowAnimator.cancel();
        }
        mShadowAnimator = ObjectAnimator
                .ofInt(this, SHADOW_ALPHA, 0, 255)
                .setDuration(100);
        mShadowAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                mShadowAnimator = null;
            }
        });
        mShadowAnimator.start();
    }

    public void animateBackgroundStroke() {
        if (!DRAW_STROKE) {
            return;
        }

        if (mStrokeAlphaAnimator != null) {
            mStrokeAlphaAnimator.cancel();
        }
        mStrokeAlphaAnimator = ObjectAnimator
                .ofInt(this, STROKE_ALPHA, MAX_BG_OPACITY / 2, MAX_BG_OPACITY)
                .setDuration(100);
        mStrokeAlphaAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                mStrokeAlphaAnimator = null;
            }
        });
        mStrokeAlphaAnimator.start();
    }

    public void drawBackgroundStroke(Canvas canvas) {
        if (!DRAW_STROKE) {
            return;
        }
        mPaint.setColor(setColorAlphaBound(mStrokeColor, mStrokeAlpha));
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(mStrokeWidth);

        float inset = 1f;
        getShape().drawShape(canvas,
                getOffsetX() + inset, getOffsetY() + inset, getScaledRadius() - inset, mPaint);
    }

    /**
     * Draws the leave-behind circle on the given canvas and in the given color.
     */
    public void drawLeaveBehind(Canvas canvas, int color) {
        float originalScale = mScale;
        mScale = 0.5f;

        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(color);
        if (isHyperOsRoundedSquare()) {
            float w = (previewWidth > 0 ? previewWidth : previewSize) * mScale;
            float h = (previewHeight > 0 ? previewHeight : previewSize) * mScale;
            float radius = Math.min(w, h) * HYPEROS_CORNER_RADIUS_RATIO;
            float left = getOffsetX();
            float top = getOffsetY();
            canvas.drawRoundRect(left, top, left + w, top + h, radius, radius, mPaint);
        } else {
            getShape().drawShape(canvas, getOffsetX(), getOffsetY(), getScaledRadius(), mPaint);
        }

        mScale = originalScale;
    }

    public PathWrapper getClipPath() {
        mPath.reset();
        if (isHyperOsRoundedSquare()) {
            float baseW = previewWidth > 0 ? previewWidth : previewSize;
            float baseH = previewHeight > 0 ? previewHeight : previewSize;
            float w = baseW * mScale * ICON_OVERLAP_FACTOR;
            float h = baseH * mScale * ICON_OVERLAP_FACTOR;
            float radius = Math.min(w, h) * HYPEROS_CORNER_RADIUS_RATIO;
            float left = basePreviewOffsetX + (baseW - w) / 2f;
            float top = basePreviewOffsetY + (baseH - h) / 2f;
            mPath.getPath().addRoundRect(
                    left, top, left + w, top + h, radius, radius, Path.Direction.CW);
            mPath.setBounds(left, top, left + w, top + h);
            mPath.setCornerRadius(radius);
        } else if (mFolderStyle == LauncherSettings.Favorites.FOLDER_STYLE_GRID) {
            float baseW = previewWidth > 0 ? previewWidth : previewSize;
            float baseH = previewHeight > 0 ? previewHeight : previewSize;
            float w = baseW * mScale * ICON_OVERLAP_FACTOR;
            float h = baseH * mScale * ICON_OVERLAP_FACTOR;
            float radius = Math.min(w, h) * 0.15f;
            float left = basePreviewOffsetX + (baseW - w) / 2f;
            float top = basePreviewOffsetY + (baseH - h) / 2f;
            mPath.getPath().addRoundRect(
                    left, top, left + w, top + h, radius, radius, Path.Direction.CW);
            mPath.setBounds(left, top, left + w, top + h);
            mPath.setCornerRadius(radius);
        } else {
            float radius = getScaledRadius();
            if (!Flags.enableLauncherIconShapes()) {
                radius = radius * ICON_OVERLAP_FACTOR;
            }
            // Find the difference in radius so that the clip path remains centered.
            float radiusDifference = radius - getRadius();
            float baseW = previewWidth > 0 ? previewWidth : previewSize;
            float baseH = previewHeight > 0 ? previewHeight : previewSize;
            float offsetX = basePreviewOffsetX + (baseW - previewSize) / 2f - radiusDifference;
            float offsetY = basePreviewOffsetY + (baseH - previewSize) / 2f - radiusDifference;
            getShape().addToPath(mPath, offsetX, offsetY, radius);
        }
        return mPath;
    }

    private void delegateDrawing(CellLayout delegate, int cellX, int cellY) {
        hideClosedFolderBlur();
        if (mDrawingDelegate != delegate) {
            delegate.addDelegatedCellDrawing(this);
        }

        mDrawingDelegate = delegate;
        mDelegateCellX = cellX;
        mDelegateCellY = cellY;

        invalidate();
    }

    private void clearDrawingDelegate() {
        if (mDrawingDelegate != null) {
            mDrawingDelegate.removeDelegatedCellDrawing(this);
        }

        mDrawingDelegate = null;
        isClipping = false;
        invalidate();
    }

    boolean drawingDelegated() {
        return mDrawingDelegate != null;
    }

    protected void animateScale(boolean isAccepting, boolean isHovered) {
        if (mScaleAnimator != null) {
            mScaleAnimator.cancel();
        }

        final float startScale = mScale;
        final float endScale = isAccepting ? ACCEPT_SCALE_FACTOR : (isHovered ? HOVER_SCALE : 1f);
        Interpolator interpolator =
                isAccepting != mIsAccepting ? ACCELERATE_DECELERATE : EMPHASIZED_DECELERATE;
        int duration = isAccepting != mIsAccepting ? CONSUMPTION_ANIMATION_DURATION
                : HOVER_ANIMATION_DURATION;
        mIsAccepting = isAccepting;
        mIsHovered = isHovered;
        if (startScale == endScale) {
            if (!mIsAccepting) {
                clearDrawingDelegate();
            }
            mIsHoveredOrAnimating = mIsHovered;
            return;
        }


        mScaleAnimator = ValueAnimator.ofFloat(0f, 1.0f);
        mScaleAnimator.addUpdateListener(animation -> {
            float prog = animation.getAnimatedFraction();
            mScale = prog * endScale + (1 - prog) * startScale;
            invalidate();
        });
        mScaleAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationStart(Animator animation) {
                if (mIsHovered) {
                    mIsHoveredOrAnimating = true;
                }
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (!mIsAccepting) {
                    clearDrawingDelegate();
                }
                mIsHoveredOrAnimating = mIsHovered;
                mScaleAnimator = null;
            }
        });
        mScaleAnimator.setInterpolator(interpolator);
        mScaleAnimator.setDuration(duration);
        mScaleAnimator.start();
    }

    public void animateToAccept(CellLayout cl, int cellX, int cellY) {
        delegateDrawing(cl, cellX, cellY);
        animateScale(/* isAccepting= */ true, mIsHovered);
    }

    public void animateToRest() {
        animateScale(/* isAccepting= */ false, mIsHovered);
    }

    public float getStrokeWidth() {
        return mStrokeWidth;
    }

    protected void setHovered(boolean hovered) {
        animateScale(mIsAccepting, /* isHovered= */ hovered);
    }
}
