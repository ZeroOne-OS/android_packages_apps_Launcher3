/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.launcher3.util

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import androidx.core.graphics.ColorUtils
import com.android.internal.R as InternalR
import com.android.internal.graphics.drawable.BackgroundBlurDrawable
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.anim.Motion
import com.android.launcher3.dagger.ActivityContextSingleton
import com.android.launcher3.folder.Folder
import com.android.launcher3.graphics.PathWrapper
import com.android.launcher3.util.WindowBlurState.WINDOW_BLUR_STATE
import com.android.launcher3.views.ActivityContext
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import javax.inject.Inject
import javax.inject.Named

/**
 * Quickstep implementation of the helper class that creates and updates the blur drawable used
 * for folders and the homescreen popup.
 */
@ActivityContextSingleton
class QuickstepBackgroundBlurHelper
@Inject
constructor(
    private val activityContext: ActivityContext,
    @Named(WINDOW_BLUR_STATE) private val blurState: ListenableRef<Boolean>,
) : BlurBackgroundHelper() {

    private val context = activityContext.asContext()

    // Both radii follow the user's blur depth setting, which until now only reached the wallpaper
    // blur in overview. Read once per helper, like the rest of the prefs this class caches: the
    // setting restarts the launcher when it changes.
    private val blurScale = Motion.blurScale(context)

    private val folderBlurRadius =
        context.resources.getDimension(R.dimen.folder_blur_radius) * blurScale

    private val popupBlurRadius =
        (context.resources.getDimensionPixelSize(R.dimen.popup_blur_radius) * blurScale).toInt()

    private val cornerRadius = Themes.getDialogCornerRadius(context)
    private val workspaceBlurRenderNode = RenderNode("workspaceBlur")
    private val workspaceBlurRenderNodeOutline = Outline()
    private val bounds = Rect()
    // The dock and search pills this helper gave a background, so a wallpaper change can give
    // them the background that fits it (blurred static wallpaper, or the cross-window blur)
    private data class DockPill(val style: String, val cornerRadiusPx: Float)
    private val dockPills = WeakHashMap<View, DockPill>()
    private val closedFolderViews = WeakHashMap<View, Unit>()
    private val closedFolderBlurPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val closedFolderShaderMatrix = Matrix()
    private val closedFolderRect = RectF()
    private val closedFolderLocation = kotlin.IntArray(2)
    private var closedFolderShaderBitmap: Bitmap? = null
    private val closedFolderRedraw = Runnable { invalidateClosedFolders() }
    private var wallpaperCallbacksRegistered = false
    private var offsetListenerRegistered = false

    private val folderBlurDrawable: BackgroundBlurDrawable? by lazy {
        if (!isFolderBlurEnabled()) null
        else
            activityContext.dragLayer.getViewRootImpl()
                .createBackgroundBlurDrawable()?.apply {
                    setBlurRadius(effectiveFolderBlurRadius().toInt())
                    setVisible(false, false)
                }
    }

    override fun prepareToOpenFolder(folder: Folder) {
        if (!isFolderBlurEnabled()) {
            return
        }

        val folderIcon = folder.folderIcon
        val folderNameVisibility: Int = folderIcon.folderName.visibility
        val isIconVisible = folderIcon.iconVisible

        folderIcon.setTextVisible(false)
        folderIcon.setIconVisible(false)

        val dragLayer = activityContext.dragLayer

        // Exclude other folders attached to the drag layer to protect against
        // a possible RenderThread crash
        val openFolders =
            (0 until dragLayer.childCount)
                .mapNotNull { dragLayer.getChildAt(it) as? Folder }
        openFolders.forEach { it.visibility = View.INVISIBLE }

        val canvas =
            workspaceBlurRenderNode.beginRecording(dragLayer.getWidth(), dragLayer.getHeight())
        dragLayer.draw(canvas)
        workspaceBlurRenderNode.endRecording()
        workspaceBlurRenderNode.setPosition(0, 0, dragLayer.getWidth(), dragLayer.getHeight())

        openFolders.forEach { it.visibility = View.VISIBLE; it.invalidate() }

        folderIcon.folderName.visibility = folderNameVisibility
        folderIcon.setIconVisible(isIconVisible)
    }

    override fun drawFolderBlur(canvas: Canvas, pathWrapper: PathWrapper?, view: View) {
        if (!isFolderBlurEnabled()) {
            return
        }

        drawCrossWindowBlur(canvas, pathWrapper, view)
        drawWorkspaceBlur(canvas, pathWrapper?.path, view)
    }

    private fun drawWorkspaceBlur(canvas: Canvas, path: Path?, view: View) {
        if (!workspaceBlurRenderNode.hasDisplayList()) {
            return
        }
        val radius = effectiveFolderBlurRadius()
        if (radius <= 0f) {
            return
        }
        workspaceBlurRenderNode.translationX = -view.left.toFloat()
        workspaceBlurRenderNode.translationY = -view.top.toFloat()

        if (path != null && !path.isEmpty) {
            workspaceBlurRenderNodeOutline.setPath(path)
            workspaceBlurRenderNodeOutline.mPath.offset(view.left.toFloat(), view.top.toFloat())
        } else {
            workspaceBlurRenderNodeOutline.setRoundRect(
                view.left,
                view.top,
                view.right,
                view.bottom,
                cornerRadius,
            )
        }
        workspaceBlurRenderNode.setOutline(workspaceBlurRenderNodeOutline)
        workspaceBlurRenderNode.setClipToOutline(true)

        workspaceBlurRenderNode.setRenderEffect(
            RenderEffect.createBlurEffect(
                radius,
                radius,
                Shader.TileMode.CLAMP
            )
        )
        canvas.drawRenderNode(workspaceBlurRenderNode)
    }

    private fun drawCrossWindowBlur(canvas: Canvas, pathWrapper: PathWrapper?, view: View) {
        val d = folderBlurDrawable ?: return
        val radius = effectiveFolderBlurRadius().toInt()
        if (radius <= 0) {
            d.setVisible(false, false)
            return
        }

        d.setBlurRadius(radius)
        d.setVisible(true, false)
        if (pathWrapper != null) {
            pathWrapper.bounds.roundOut(bounds)
            d.bounds = bounds
            d.setCornerRadius(pathWrapper.cornerRadius)
        } else {
            d.setBounds(0, 0, view.width, view.height)
            d.setCornerRadius(cornerRadius)
        }
        d.draw(canvas)
    }

    override fun folderCloseComplete() {
        if (workspaceBlurRenderNode.hasDisplayList()) {
            workspaceBlurRenderNode.discardDisplayList()
        }
        folderBlurDrawable?.setVisible(false, false)
    }

    override fun isBlurEnabled(): Boolean = blurState.value && blurScale > 0f

    override fun isFolderBlurEnabled(): Boolean =
        blurState.value && effectiveFolderBlurRadius() > 0f

    private fun effectiveFolderBlurRadius(): Float =
        if (FolderStyle.isStyled(context)) {
            FolderStyle.blurRadiusPx(context).toFloat()
        } else {
            folderBlurRadius
        }

    override fun isPopupBlurEnabled(): Boolean = isBlurEnabled() && isHomescreen()

    private fun isHomescreen(): Boolean {
        (activityContext as? Launcher)?.let { launcher ->
            if (launcher.isInState(LauncherState.ALL_APPS)) {
                return false
            }
        }
        activityContext.appsView?.let { appsView ->
            if (appsView.isInAllApps) {
                return false
            }
        }
        return true
    }

    override fun applyPopupBlurBackground(view: View) {
        if (!isPopupBlurEnabled()) {
            return
        }
        val surfaceDrawable = view.background ?: return
        if (surfaceDrawable is LayerDrawable
            && surfaceDrawable.numberOfLayers > 1
            && surfaceDrawable.getDrawable(0) is BackgroundBlurDrawable) {
            return
        }

        val viewRoot = activityContext.dragLayer.viewRootImpl ?: return
        val surface = surfaceDrawable.mutate()
        val blurDrawable = viewRoot.createBackgroundBlurDrawable()?.apply {
            setBlurRadius(popupBlurRadius)
            getPopupCornerRadii(surface, view).applyTo(this)
            setVisible(true, false)
        } ?: return
        view.background = LayerDrawable(arrayOf(blurDrawable, surface))
        view.invalidate()
    }

    private data class PopupCornerRadii(
        val topLeft: Float,
        val topRight: Float,
        val bottomLeft: Float,
        val bottomRight: Float,
    ) {
        fun applyTo(blurDrawable: BackgroundBlurDrawable) {
            blurDrawable.setCornerRadius(topLeft, topRight, bottomLeft, bottomRight)
        }
    }

    private fun getPopupCornerRadii(drawable: Drawable, view: View): PopupCornerRadii {
        if (drawable is GradientDrawable) {
            drawable.cornerRadii?.let { radii ->
                if (radii.size >= 8) {
                    return PopupCornerRadii(
                        maxOf(radii[0], radii[1]),
                        maxOf(radii[2], radii[3]),
                        maxOf(radii[6], radii[7]),
                        maxOf(radii[4], radii[5]),
                    )
                }
            }
            val radius = drawable.cornerRadius
            if (radius > 0f) {
                return PopupCornerRadii(radius, radius, radius, radius)
            }
        }
        val fallback = Themes.getDialogCornerRadius(view.context)
        return PopupCornerRadii(fallback, fallback, fallback, fallback)
    }

    override fun getPopupBlurSurfaceColor(fallbackColor: Int): Int {
        if (!isPopupBlurEnabled() || fallbackColor == Color.TRANSPARENT) {
            return fallbackColor
        }
        return getPopupBlurSurfaceColor()
    }

    private fun getPopupBlurSurfaceColor(): Int {
        val color =
            try {
                context.getColor(InternalR.color.customColorSurfaceEffect0)
            } catch (_: Exception) {
                context.getColor(R.color.materialColorSurfaceContainer)
            }
        return if (Color.alpha(color) < 255) {
            color
        } else {
            ColorUtils.setAlphaComponent(color, (0.60f * 255).toInt())
        }
    }

    override fun applyDockPillBackground(view: View, style: String, cornerRadiusPx: Float) {
        dockPills[view] = DockPill(style, cornerRadiusPx)
        val targetRadius = scaledDockBlurRadius(style)
        val blurEnabled = isDockBlurEnabled(style)
        if (blurEnabled && BlurredWallpaper.isStatic(context)) {
            // Behind the dock there is only the wallpaper: draw it blurred here, so the launcher
            // window keeps no blur region for SurfaceFlinger to compose on the GPU every frame.
            registerWallpaperCallbacks()
            val blurDrawable = WallpaperBlurDrawable(view, targetRadius, ::wallpaperOffset)
                .apply { setCornerRadius(cornerRadiusPx) }
            val surface = DockStyle.createSurfaceDrawable(
                context = view.context,
                style = style,
                cornerRadiusPx = cornerRadiusPx,
                blurEnabled = true,
            )
            view.background = LayerDrawable(arrayOf(blurDrawable, surface))
            view.invalidate()
            return
        }
        val viewRoot = if (blurEnabled) {
            view.viewRootImpl ?: activityContext.dragLayer.viewRootImpl
        } else {
            null
        }
        val blurDrawable = viewRoot?.createBackgroundBlurDrawable()?.apply {
            setBlurRadius(targetRadius)
            setCornerRadius(cornerRadiusPx)
            setVisible(view.isShown && view.alpha > 0.02f && targetRadius > 0, false)
        }
        val surface = DockStyle.createSurfaceDrawable(
            context = view.context,
            style = style,
            cornerRadiusPx = cornerRadiusPx,
            blurEnabled = blurDrawable != null,
        )
        view.background = if (blurDrawable != null) {
            LayerDrawable(arrayOf(blurDrawable, surface))
        } else {
            surface
        }
        view.invalidate()
    }

    override fun updateDockPillBackground(
        view: View,
        style: String,
        cornerRadiusPx: Float,
        effectiveAlpha: Float,
        visible: Boolean,
    ) {
        val dockBlurEnabled = isDockBlurEnabled(style)
        val bg = view.background
        val wantWallpaperBlur = dockBlurEnabled && BlurredWallpaper.isStatic(context)
        if (bg == null) {
            applyDockPillBackground(view, style, cornerRadiusPx)
        } else if (wantWallpaperBlur && extractWallpaperBlurLayer(bg) == null) {
            applyDockPillBackground(view, style, cornerRadiusPx)
        } else if (!wantWallpaperBlur && extractWallpaperBlurLayer(bg) != null) {
            // The wallpaper became live or unreadable, or blur was turned off
            applyDockPillBackground(view, style, cornerRadiusPx)
        } else if (dockBlurEnabled && !hasBlurLayer(bg)) {
            // View may have received fallback surface before ViewRootImpl was ready; upgrade now.
            if ((view.viewRootImpl ?: activityContext.dragLayer.viewRootImpl) != null) {
                applyDockPillBackground(view, style, cornerRadiusPx)
            }
        }
        dockPills[view] = DockPill(style, cornerRadiusPx)
        val currentBg = view.background ?: return
        DockStyle.updateSurfaceCornerRadius(currentBg, cornerRadiusPx)
        val clampedAlpha = effectiveAlpha.coerceIn(0f, 1f)
        val shouldShow = visible && dockBlurEnabled && clampedAlpha > 0.02f
        extractWallpaperBlurLayer(currentBg)?.let {
            // The pill view itself carries the fade; this only hides the layer.
            it.setCornerRadius(cornerRadiusPx)
            it.alpha = if (shouldShow) 255 else 0
            return
        }
        val blurDrawable = extractBlurLayer(currentBg) ?: return
        val radius = if (shouldShow) {
            (scaledDockBlurRadius(style) * clampedAlpha).toInt()
        } else {
            0
        }
        blurDrawable.setCornerRadius(cornerRadiusPx)
        blurDrawable.setBlurRadius(radius)
        blurDrawable.setVisible(shouldShow && radius > 0, false)
    }

    private fun isDockBlurEnabled(style: String): Boolean =
        blurState.value && scaledDockBlurRadius(style) > 0

    private fun scaledDockBlurRadius(style: String): Int =
        DockStyle.blurRadiusPx(context, style)

    private fun hasBlurLayer(drawable: Drawable): Boolean =
        extractBlurLayer(drawable) != null || extractWallpaperBlurLayer(drawable) != null

    private fun extractWallpaperBlurLayer(drawable: Drawable): WallpaperBlurDrawable? {
        if (drawable is LayerDrawable && drawable.numberOfLayers > 0) {
            return drawable.getDrawable(0) as? WallpaperBlurDrawable
        }
        return null
    }

    /** The wallpaper x offset the launcher last sent; 0.5 before it has a workspace. */
    private fun wallpaperOffset(): Float =
        (activityContext as? Launcher)?.workspace?.wallpaperOffset?.appliedOffset ?: 0.5f

    private fun registerWallpaperCallbacks() {
        // Weakly held: the wallpaper callbacks outlive this activity-scoped helper
        val self = WeakReference(this)
        if (!wallpaperCallbacksRegistered) {
            wallpaperCallbacksRegistered = true
            BlurredWallpaper.addChangeCallback(context, Runnable {
                self.get()?.reapplyDockPills()
            })
        }
        if (!offsetListenerRegistered) {
            val offset = (activityContext as? Launcher)?.workspace?.wallpaperOffset ?: return
            offsetListenerRegistered = true
            offset.setOnOffsetAppliedListener { self.get()?.invalidateWallpaperPills() }
        }
    }

    override fun drawClosedFolderWallpaperBlur(
        canvas: Canvas,
        host: View,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cornerRadiusPx: Float,
    ): Boolean {
        if (!host.isAttachedToWindow || !isFolderBlurEnabled() || !BlurredWallpaper.isStatic(context)) {
            return false
        }
        val radius = effectiveFolderBlurRadius().toInt()
        if (radius <= 0) {
            return false
        }
        closedFolderViews[host] = Unit
        registerWallpaperCallbacks()
        val blurred = BlurredWallpaper.get(context, radius, closedFolderRedraw) ?: return false
        if (closedFolderShaderBitmap !== blurred.bitmap) {
            closedFolderShaderBitmap = blurred.bitmap
            closedFolderBlurPaint.shader = BitmapShader(
                blurred.bitmap,
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP,
            )
        }
        host.getLocationOnScreen(closedFolderLocation)
        val scale = blurred.downscale * blurred.screenScale
        closedFolderShaderMatrix.setScale(scale, scale)
        closedFolderShaderMatrix.postTranslate(
            blurred.screenLeft(wallpaperOffset()) - closedFolderLocation[0],
            blurred.screenTop() - closedFolderLocation[1],
        )
        closedFolderBlurPaint.shader?.setLocalMatrix(closedFolderShaderMatrix)
        closedFolderRect.set(left, top, right, bottom)
        canvas.drawRoundRect(closedFolderRect, cornerRadiusPx, cornerRadiusPx, closedFolderBlurPaint)
        return true
    }

    private fun reapplyDockPills() {
        dockPills.entries.toList().forEach { (view, pill) ->
            applyDockPillBackground(view, pill.style, pill.cornerRadiusPx)
        }
        invalidateClosedFolders()
    }

    private fun invalidateWallpaperPills() {
        dockPills.keys.toList().forEach { view ->
            view.background?.let { extractWallpaperBlurLayer(it)?.invalidateSelf() }
        }
        invalidateClosedFolders()
    }

    private fun invalidateClosedFolders() {
        closedFolderViews.keys.toList().forEach { view ->
            view.invalidate()
        }
    }

    private fun extractBlurLayer(drawable: Drawable): BackgroundBlurDrawable? {
        if (drawable is LayerDrawable && drawable.numberOfLayers > 0) {
            return drawable.getDrawable(0) as? BackgroundBlurDrawable
        }
        return null
    }
}
