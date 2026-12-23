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

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import android.view.View.LAYER_TYPE_HARDWARE
import android.view.View.LAYER_TYPE_NONE
import android.view.ViewParent
import androidx.annotation.VisibleForTesting
import androidx.core.graphics.ColorUtils
import androidx.core.view.allViews
import com.android.internal.R as InternalR
import com.android.internal.graphics.drawable.BackgroundBlurDrawable
import com.android.launcher3.Flags.enableBlurForComposeMenus
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.anim.Motion
import com.android.launcher3.dagger.ActivityContextSingleton
import com.android.launcher3.folder.Folder
import com.android.launcher3.graphics.PathWrapper
import com.android.launcher3.popup.PopupContainer
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import com.android.launcher3.util.WindowBlurState.WINDOW_BLUR_STATE
import com.android.launcher3.views.ActivityContext
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import javax.inject.Inject
import javax.inject.Named
import kotlin.math.roundToInt

/**
 * Quickstep implementation of the helper class that creates and updates the blur drawable used for
 * folders and the homescreen popup.
 */
@ActivityContextSingleton
open class QuickstepBackgroundBlurHelper
@Inject
constructor(
    private val activityContext: ActivityContext,
    @Named(WindowBlurStateConstants.WINDOW_BLUR_STATE) private val blurState: ListenableRef<Boolean>,
) : BlurBackgroundHelper() {

    private val context = activityContext.asContext()

    // The radii follow the user's blur depth setting. Read once per helper, like the rest of the
    // prefs this class caches: the setting restarts the launcher when it changes.
    private val blurScale = Motion.blurScale(context)

    private val folderBlurRadius =
        context.resources.getDimension(R.dimen.folder_blur_radius) * blurScale
    private val folderCornerRadius = Themes.getDialogCornerRadius(context)
    private val popupBlurRadius =
        context.resources.getDimension(R.dimen.popup_blur_radius) * blurScale

    @VisibleForTesting val snapshotRendererForFolder = SnapshotRenderer("folder", activityContext)
    private val bounds = Rect()
    // The dock and search pills this helper gave a background, so a wallpaper or blur-mode change
    // can give them the background that fits it (blurred static wallpaper, or cross-window SF blur)
    private data class DockPill(
        val style: String,
        val cornerRadiusPx: Float,
        val effectiveAlpha: Float = 1f,
        val visible: Boolean = true,
    )
    private val dockPills = WeakHashMap<View, DockPill>()
    private val closedFolderViews = WeakHashMap<View, Unit>()
    private val closedFolderBlurDrawables = WeakHashMap<View, BackgroundBlurDrawable>()
    private val closedFolderAttachListeners = WeakHashMap<View, View.OnAttachStateChangeListener>()
    private val closedFolderBlurPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val closedFolderShaderMatrix = Matrix()
    private val closedFolderRect = RectF()
    private val closedFolderLocation = kotlin.IntArray(2)
    private var closedFolderShaderBitmap: Bitmap? = null
    private val closedFolderRedraw = Runnable { invalidateClosedFolders() }
    private var wallpaperCallbacksRegistered = false
    private var offsetListenerRegistered = false
    private var stateListenerRegistered = false

    @Volatile
    private var realtimeHomeBlur: Boolean = readRealtimeHomeBlur()

    private val prefChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == LauncherPrefs.REALTIME_HOME_BLUR.sharedPrefKey) {
            val next = readRealtimeHomeBlur()
            if (next != realtimeHomeBlur) {
                realtimeHomeBlur = next
                MAIN_EXECUTOR.execute { onRealtimeBlurPrefChanged() }
            }
        }
    }

    init {
        runCatching {
            LauncherPrefs.getPrefs(context).registerOnSharedPreferenceChangeListener(prefChangeListener)
        }
    }

    private fun readRealtimeHomeBlur(): Boolean = try {
        LauncherPrefs.REALTIME_HOME_BLUR.get(context)
    } catch (_: RuntimeException) {
        false
    }

    private fun onRealtimeBlurPrefChanged() {
        if (!realtimeHomeBlur && BlurredWallpaper.isStatic(context)) {
            clearClosedFolderBlurDrawables()
        }
        reapplyDockPills()
    }

    private val folderBlurDrawable: BackgroundBlurDrawable? by lazy {
        if (!isFolderBlurEnabled()) null
        else
            activityContext.dragLayer.getViewRootImpl()
                .createBackgroundBlurDrawable()?.apply {
                    setBlurRadius(effectiveFolderBlurRadius().toInt())
                    setVisible(false, false)
                }
    }

    @VisibleForTesting val snapshotRendererForMenu = SnapshotRenderer("menu", activityContext)

    override fun createBlurDrawable(
        view: View,
        blurRadius: Int,
        topCornerRadius: Float,
        bottomCornerRadius: Float,
    ): Drawable? {
        return view.viewRootImpl.createBackgroundBlurDrawable().apply {
            setBlurRadius(blurRadius)
            setCornerRadius(
                topCornerRadius,
                topCornerRadius,
                bottomCornerRadius,
                bottomCornerRadius,
            )
            setVisible(false, false)
        }
    }

    override fun prepareToOpenFolder(folder: Folder) {
        if (!isFolderBlurEnabled()) {
            return
        }
        folderCloseComplete()

        val folderIcon = folder.folderIcon
        val folderNameVisibility: Int = folderIcon.folderName.visibility
        val isIconVisible = folderIcon.iconVisible
        val openedFolder = Folder.getOpen(activityContext)
        val folderVisibility = openedFolder?.visibility ?: View.VISIBLE

        try {
            folderIcon.setTextVisible(false)
            folderIcon.setIconVisible(false)

            openedFolder?.visibility = View.INVISIBLE

            snapshotRendererForFolder.takeSnapshot()
        } finally {
            folderIcon.folderName.visibility = folderNameVisibility
            folderIcon.setIconVisible(isIconVisible)

            openedFolder?.visibility = folderVisibility
        }
    }

    override fun prepareToOpenContextualMenu() {
        if (!isBlurEnabled() || !enableBlurForComposeMenus()) {
            return
        }

        val openedFolder = Folder.getOpen(activityContext)
        val openedMenu = PopupContainer.getOpen(activityContext)
        val folderVisibility = openedFolder?.visibility ?: View.VISIBLE
        val menuVisibility = openedMenu?.visibility ?: View.VISIBLE

        try {
            openedFolder?.visibility = View.INVISIBLE
            openedMenu?.visibility = View.INVISIBLE

            snapshotRendererForMenu.takeSnapshot()
        } finally {
            openedFolder?.visibility = folderVisibility
            openedMenu?.visibility = menuVisibility
        }
    }

    override fun drawFolderBlur(canvas: Canvas, pathWrapper: PathWrapper?, view: View) {
        if (!isFolderBlurEnabled() || snapshotRendererForFolder.isTakingSnapshot) {
            return
        }

        drawCrossWindowBlur(canvas, pathWrapper, view)
        drawWorkspaceBlurForFolder(canvas, pathWrapper?.path, view)
    }

    override fun drawBlurForContextualMenu(
        drawable: Drawable?,
        canvas: Canvas,
        bounds: Rect,
        cornerRadius: Float,
    ) {
        if (
            !isBlurEnabled() ||
                !enableBlurForComposeMenus() ||
                snapshotRendererForMenu.isTakingSnapshot
        ) {
            return
        }

        drawCrossWindowBlur(drawable, bounds.width(), bounds.height(), canvas)
        drawWorkspaceBlurForMenu(canvas, bounds, cornerRadius)
    }

    private fun drawCrossWindowBlur(drawable: Drawable?, width: Int, height: Int, canvas: Canvas) {
        val d = drawable ?: return
        d.let {
            if (it is BackgroundBlurDrawable) {
                it.setVisible(true, false)
                it.setBounds(0, 0, width, height)
                it.draw(canvas)
            }
        }
    }

    private fun drawWorkspaceBlurForFolder(canvas: Canvas, path: Path?, view: View) {
        val renderNode = snapshotRendererForFolder.workspaceBlurRenderNode
        val radius = effectiveFolderBlurRadius()
        if (!renderNode.hasDisplayList() || radius <= 0f) {
            return
        }

        renderNode.translationX = -view.left.toFloat()
        // Cannot use Folder#getTranslationY() directly because we reset it to 0 before animating
        // in KeyboardInsetAnimationCallback. Each of the frame of the animation setTranslationY(),
        // but that doesn't trigger a BackgroundBlurDrawable update. The best solution here is to
        // to set the final translationY in onApplyWindowInsets and call it a day.
        renderNode.translationY = -view.top.toFloat() - folderTranslationYFromIme

        if (path != null && !path.isEmpty) {
            snapshotRendererForFolder.outline.setPath(path)
            snapshotRendererForFolder.outline.mPath.offset(view.left.toFloat(), view.top.toFloat())
        } else {
            snapshotRendererForFolder.outline.setRoundRect(
                view.left,
                view.top,
                view.right,
                view.bottom,
                folderCornerRadius,
            )
        }
        snapshotRendererForFolder.outline.offset(0, folderTranslationYFromIme.toInt())
        renderNode.setOutline(snapshotRendererForFolder.outline)
        renderNode.setClipToOutline(true)

        renderNode.setRenderEffect(
            RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
        )
        canvas.drawRenderNode(renderNode)
    }

    private fun drawWorkspaceBlurForMenu(canvas: Canvas, bounds: Rect, cornerRadius: Float) {
        val renderNode = snapshotRendererForMenu.workspaceBlurRenderNode
        if (!renderNode.hasDisplayList()) {
            return
        }

        renderNode.translationX = -bounds.left.toFloat()
        renderNode.translationY = -bounds.top.toFloat()

        snapshotRendererForMenu.outline.setRoundRect(bounds, cornerRadius)
        renderNode.setOutline(snapshotRendererForMenu.outline)
        renderNode.setClipToOutline(true)

        renderNode.setRenderEffect(
            RenderEffect.createBlurEffect(popupBlurRadius, popupBlurRadius, Shader.TileMode.CLAMP)
        )
        canvas.drawRenderNode(renderNode)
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
            d.setCornerRadius(folderCornerRadius)
        }
        d.draw(canvas)
    }

    override fun folderCloseComplete() {
        if (snapshotRendererForFolder.workspaceBlurRenderNode.hasDisplayList()) {
            snapshotRendererForFolder.workspaceBlurRenderNode.discardDisplayList()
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
            setBlurRadius(popupBlurRadius.toInt())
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
        val prev = dockPills[view]
        dockPills[view] = DockPill(
            style = style,
            cornerRadiusPx = cornerRadiusPx,
            effectiveAlpha = prev?.effectiveAlpha ?: 1f,
            visible = prev?.visible ?: (view.isShown && view.alpha > 0.02f),
        )
        // Always release any prior SF cross-window blur region before swapping view.background so
        // ViewRootImpl's Aggregator never retains a stale blur region when switching to cached mode.
        view.background?.let { extractBlurLayer(it)?.setVisible(false, false) }

        val targetRadius = scaledDockBlurRadius(style)
        val blurEnabled = isDockBlurEnabled(style)
        if (blurEnabled && !realtimeHomeBlur && BlurredWallpaper.isStatic(context)) {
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
        val wantWallpaperBlur =
            dockBlurEnabled && !realtimeHomeBlur && BlurredWallpaper.isStatic(context)
        if (bg == null) {
            applyDockPillBackground(view, style, cornerRadiusPx)
        } else if (wantWallpaperBlur && extractWallpaperBlurLayer(bg) == null) {
            applyDockPillBackground(view, style, cornerRadiusPx)
        } else if (!wantWallpaperBlur && extractWallpaperBlurLayer(bg) != null) {
            // Real-time SF blur was enabled, the wallpaper became live/unreadable, or blur is off
            applyDockPillBackground(view, style, cornerRadiusPx)
        } else if (dockBlurEnabled && !hasBlurLayer(bg)) {
            // View may have received fallback surface before ViewRootImpl was ready; upgrade now.
            if ((view.viewRootImpl ?: activityContext.dragLayer.viewRootImpl) != null) {
                applyDockPillBackground(view, style, cornerRadiusPx)
            }
        }
        dockPills[view] = DockPill(style, cornerRadiusPx, effectiveAlpha, visible)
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
        if (!host.isAttachedToWindow || !isFolderBlurEnabled()) {
            hideClosedFolderBlur(host)
            return false
        }
        val radius = effectiveFolderBlurRadius().toInt()
        if (radius <= 0) {
            hideClosedFolderBlur(host)
            return false
        }
        closedFolderViews[host] = Unit
        registerWallpaperCallbacks()

        val useStaticCached = !realtimeHomeBlur && BlurredWallpaper.isStatic(context)
        if (useStaticCached || snapshotRendererForFolder.isTakingSnapshot) {
            if (!snapshotRendererForFolder.isTakingSnapshot) {
                releaseClosedFolderBlur(host)
            }
            if (!BlurredWallpaper.isStatic(context)) {
                return false
            }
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
            canvas.drawRoundRect(
                closedFolderRect,
                cornerRadiusPx,
                cornerRadiusPx,
                closedFolderBlurPaint,
            )
            return true
        }

        // Real-time SurfaceFlinger cross-window blur (user toggle ON, or live wallpaper fallback)
        ensureStateListenerRegistered()
        if (!isCurrentWorkspaceBlurState() || !host.isShown) {
            hideClosedFolderBlur(host)
            return false
        }
        val effectiveAlpha = computeEffectiveAlpha(host)
        if (effectiveAlpha <= 0.02f) {
            hideClosedFolderBlur(host)
            return false
        }
        val blurDrawable = getOrCreateClosedFolderBlurDrawable(host) ?: return false
        val scaledRadius = (radius * effectiveAlpha).roundToInt().coerceAtLeast(1)
        val alphaInt = (effectiveAlpha * 255f).roundToInt().coerceIn(0, 255)
        blurDrawable.setBounds(
            left.roundToInt(),
            top.roundToInt(),
            right.roundToInt(),
            bottom.roundToInt(),
        )
        blurDrawable.setCornerRadius(cornerRadiusPx)
        blurDrawable.setBlurRadius(scaledRadius)
        blurDrawable.setAlpha(alphaInt)
        blurDrawable.setVisible(true, false)
        blurDrawable.draw(canvas)
        return true
    }

    override fun hideClosedFolderBlur(host: View) {
        closedFolderBlurDrawables[host]?.setVisible(false, false)
    }

    private fun releaseClosedFolderBlur(host: View) {
        closedFolderBlurDrawables.remove(host)?.setVisible(false, false)
        closedFolderAttachListeners.remove(host)?.let { host.removeOnAttachStateChangeListener(it) }
    }

    private fun hideAllClosedFolderBlurs() {
        closedFolderBlurDrawables.values.toList().forEach { it.setVisible(false, false) }
    }

    private fun clearClosedFolderBlurDrawables() {
        closedFolderBlurDrawables.values.toList().forEach { it.setVisible(false, false) }
        closedFolderBlurDrawables.clear()
        closedFolderAttachListeners.entries.toList().forEach { (view, listener) ->
            view.removeOnAttachStateChangeListener(listener)
        }
        closedFolderAttachListeners.clear()
    }

    private fun getOrCreateClosedFolderBlurDrawable(host: View): BackgroundBlurDrawable? {
        closedFolderBlurDrawables[host]?.let { return it }
        val viewRoot = host.viewRootImpl ?: activityContext.dragLayer.viewRootImpl ?: return null
        val drawable = viewRoot.createBackgroundBlurDrawable()?.apply {
            setVisible(false, false)
        } ?: return null
        closedFolderBlurDrawables[host] = drawable
        if (host !in closedFolderAttachListeners) {
            val self = WeakReference(this)
            val listener = object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) {
                    self.get()?.releaseClosedFolderBlur(v)
                }
            }
            closedFolderAttachListeners[host] = listener
            host.addOnAttachStateChangeListener(listener)
        }
        return drawable
    }

    private fun computeEffectiveAlpha(host: View): Float {
        var alpha = host.alpha
        if (alpha <= 0.02f) return 0f
        val root: View = activityContext.dragLayer
        var parent: ViewParent? = host.parent
        while (parent is View) {
            alpha *= parent.alpha
            if (alpha <= 0.02f) return 0f
            if (parent === root) break
            parent = parent.parent
        }
        return alpha.coerceIn(0f, 1f)
    }

    private fun isWorkspaceBlurState(state: LauncherState): Boolean =
        state == LauncherState.NORMAL ||
            state == LauncherState.SPRING_LOADED ||
            state == LauncherState.EDIT_MODE

    private fun isCurrentWorkspaceBlurState(): Boolean {
        val launcher = activityContext as? Launcher ?: return true
        return isWorkspaceBlurState(launcher.stateManager.state)
    }

    private fun ensureStateListenerRegistered() {
        if (stateListenerRegistered) return
        val launcher = activityContext as? Launcher ?: return
        stateListenerRegistered = true
        val self = WeakReference(this)
        launcher.stateManager.addStateListener(
            object : StateManager.StateListener<LauncherState> {
                override fun onStateTransitionStart(toState: LauncherState) {
                    val helper = self.get() ?: return
                    if (!helper.isWorkspaceBlurState(toState)) {
                        helper.hideAllClosedFolderBlurs()
                    }
                }

                override fun onStateTransitionComplete(finalState: LauncherState) {
                    val helper = self.get() ?: return
                    if (helper.isWorkspaceBlurState(finalState)) {
                        helper.invalidateClosedFolders()
                    } else {
                        helper.hideAllClosedFolderBlurs()
                    }
                }
            }
        )
    }

    private fun reapplyDockPills() {
        if (!realtimeHomeBlur && BlurredWallpaper.isStatic(context)) {
            clearClosedFolderBlurDrawables()
        }
        dockPills.entries.toList().forEach { (view, pill) ->
            applyDockPillBackground(view, pill.style, pill.cornerRadiusPx)
            updateDockPillBackground(
                view,
                pill.style,
                pill.cornerRadiusPx,
                pill.effectiveAlpha,
                pill.visible,
            )
        }
        invalidateClosedFolders()
    }

    private fun invalidateWallpaperPills() {
        if (realtimeHomeBlur || !BlurredWallpaper.isStatic(context)) return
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

    class SnapshotRenderer(name: String, private val activityContext: ActivityContext) {

        var isTakingSnapshot = false
        val workspaceBlurRenderNode = RenderNode(name)
        val outline = Outline()
        private val workspaceSnapshot = Picture()

        fun takeSnapshot() {
            var reassignedViews: List<View> = emptyList()
            try {
                val dragLayer = activityContext.dragLayer
                isTakingSnapshot = true
                // Workaround for using the Picture API to draw hardware layer content when
                // drawsWithRenderNode is false
                reassignedViews =
                    activityContext.dragLayer.allViews
                        .filter { it.layerType == LAYER_TYPE_HARDWARE }
                        .onEach { it.setLayerType(LAYER_TYPE_NONE, null) }
                        .toList()
                dragLayer.draw(
                    workspaceSnapshot.beginRecording(dragLayer.getWidth(), dragLayer.getHeight())
                )
                workspaceSnapshot.endRecording()
            } finally {
                reassignedViews.forEach { v -> v.setLayerType(LAYER_TYPE_HARDWARE, null) }
                isTakingSnapshot = false
            }

            workspaceSnapshot.draw(workspaceBlurRenderNode.beginRecording())
            workspaceBlurRenderNode.setPosition(
                0,
                0,
                workspaceSnapshot.width,
                workspaceSnapshot.height,
            )
            workspaceBlurRenderNode.endRecording()
        }
    }
}
