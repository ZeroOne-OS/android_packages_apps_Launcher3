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

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.View
import android.view.WindowManager
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import com.android.launcher3.util.Executors.THREAD_POOL_EXECUTOR
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Background of the dock and compact search pills in the glass and blur dock styles: the blurred
 * static wallpaper under the pill, drawn by the launcher itself.
 *
 * The cross-window blur (BackgroundBlurDrawable) kept two blur regions on the launcher window for
 * as long as the home screen showed, so SurfaceFlinger composed every frame that changed anything
 * on screen (a heads-up notification sliding in, the status bar) on the GPU, two blur passes
 * included: with notifications coming in, it missed its GPU deadline about every 300 ms. Behind
 * the dock there is only the wallpaper, and a static one does not change, so it is blurred once
 * here, in a small bitmap, and the pill draws its part of it. A live wallpaper keeps the
 * cross-window blur ([BlurredWallpaper.isStatic] is false for it).
 *
 * @param offset the wallpaper x offset the launcher last sent, see [WallpaperOffsetInterpolator]
 */
class WallpaperBlurDrawable(
    private val host: View,
    private val radiusPx: Int,
    private val offset: () -> Float,
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shaderMatrix = Matrix()
    private val rect = RectF()
    private val location = kotlin.IntArray(2)
    private var cornerRadius = 0f
    private var shaderBitmap: Bitmap? = null
    // One instance, so a draw while the bitmap is being built does not queue another callback
    private val redraw = Runnable { invalidateSelf() }

    fun setCornerRadius(radius: Float) {
        if (radius != cornerRadius) {
            cornerRadius = radius
            invalidateSelf()
        }
    }

    override fun draw(canvas: Canvas) {
        // Null while it is being built; redraw runs on the main thread once it is ready
        val blurred = BlurredWallpaper.get(host.context, radiusPx, redraw) ?: return
        if (shaderBitmap !== blurred.bitmap) {
            shaderBitmap = blurred.bitmap
            paint.shader = BitmapShader(blurred.bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        host.getLocationOnScreen(location)
        // Small bitmap -> wallpaper bitmap -> screen -> this view's coordinates
        val scale = blurred.downscale * blurred.screenScale
        shaderMatrix.setScale(scale, scale)
        shaderMatrix.postTranslate(
            blurred.screenLeft(offset()) - location[0],
            blurred.screenTop() - location[1],
        )
        paint.shader.setLocalMatrix(shaderMatrix)
        rect.set(bounds)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)
    }

    override fun setAlpha(alpha: Int) {
        if (paint.alpha != alpha) {
            paint.alpha = alpha
            invalidateSelf()
        }
    }

    override fun getAlpha(): Int = paint.alpha

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * The static system wallpaper, blurred into a small bitmap, with where it sits on screen. Built on
 * a background thread and kept until the wallpaper or the display size changes.
 */
class BlurredWallpaper private constructor(
    val bitmap: Bitmap,
    /** Wallpaper bitmap pixels per pixel of [bitmap]. */
    val downscale: Float,
    /** Screen pixels per wallpaper bitmap pixel. */
    val screenScale: Float,
    private val crop: Rect,
    private val overflowX: Float,
    private val overflowY: Float,
    private val radiusPx: Int,
    private val orientation: Int,
) {

    /** Screen x of the wallpaper bitmap's left edge, as WindowManager places the wallpaper. */
    fun screenLeft(offset: Float): Float = -crop.left * screenScale - offset * overflowX

    /** Screen y of its top edge; the launcher always sends a y offset of 0.5. */
    fun screenTop(): Float = -crop.top * screenScale - 0.5f * overflowY

    companion object {
        private const val TAG = "BlurredWallpaper"
        // The box blur radius used in the small bitmap; the downscale follows from it
        private const val SMALL_BLUR_RADIUS = 8

        private val cache = HashMap<Int, BlurredWallpaper>()
        private val pending = HashSet<Int>()
        private val waiting = HashMap<Int, MutableList<Runnable>>()
        private var cachedOrientation: Int = 0
        private var staticWallpaper: Boolean? = null
        private var listening = false
        private val changeCallbacks = mutableListOf<Runnable>()

        /**
         * Whether the wallpaper is a static image (not a live wallpaper) that could be read;
         * main thread.
         */
        @JvmStatic
        fun isStatic(context: Context): Boolean {
            staticWallpaper?.let { return it }
            listen(context)
            val manager = WallpaperManager.getInstance(context)
            return (manager.wallpaperInfo == null).also { staticWallpaper = it }
        }

        /** Runs [callback] on the main thread whenever the wallpaper changes. */
        @JvmStatic
        fun addChangeCallback(context: Context, callback: Runnable) {
            listen(context)
            if (callback !in changeCallbacks) changeCallbacks.add(callback)
        }

        /**
         * The wallpaper blurred for [radiusPx] screen pixels, or null while it is being built, in
         * which case [onReady] runs on the main thread once it is; main thread. Called on every
         * draw of a pill or closed folder, so it only reads fields: a wallpaper change drops the
         * cached bitmaps. Keyed by [radiusPx] so dock pills and home folders can blur cleanly
         * without thrashing each other's cache slot.
         */
        fun get(context: Context, radiusPx: Int, onReady: Runnable): BlurredWallpaper? {
            listen(context)
            val orientation = context.resources.configuration.orientation
            if (cachedOrientation != orientation) {
                cache.clear()
                cachedOrientation = orientation
            }
            cache[radiusPx]?.let {
                if (it.orientation == orientation) return it
            }
            val waiters = waiting.getOrPut(radiusPx) { mutableListOf() }
            if (onReady !in waiters) waiters.add(onReady)
            if (!pending.add(radiusPx)) return null
            val appContext = context.applicationContext
            val displaySize = displaySize(context)
            THREAD_POOL_EXECUTOR.execute {
                val built = build(appContext, radiusPx, orientation, displaySize)
                MAIN_EXECUTOR.execute {
                    pending.remove(radiusPx)
                    val toRun = waiting.remove(radiusPx)?.toList().orEmpty()
                    if (built != null) {
                        if (cachedOrientation == orientation) {
                            cache[radiusPx] = built
                        }
                        toRun.forEach { it.run() }
                    } else {
                        // Unreadable: the pills go back to the cross-window blur until the
                        // wallpaper changes, instead of trying again on every draw.
                        staticWallpaper = false
                        changeCallbacks.toList().forEach { it.run() }
                    }
                }
            }
            return null
        }

        private fun listen(context: Context) {
            if (listening) return
            listening = true
            WallpaperManager.getInstance(context).addOnColorsChangedListener(
                { _: WallpaperColors?, which: Int ->
                    if (which and WallpaperManager.FLAG_SYSTEM != 0) {
                        cache.clear()
                        staticWallpaper = null
                        changeCallbacks.toList().forEach { it.run() }
                    }
                },
                MAIN_EXECUTOR.handler,
            )
        }

        private fun displaySize(context: Context): Point {
            val bounds = context.getSystemService(WindowManager::class.java)!!
                .maximumWindowMetrics.bounds
            return Point(bounds.width(), bounds.height())
        }

        private fun build(
            context: Context,
            radiusPx: Int,
            orientation: Int,
            displaySize: Point,
        ): BlurredWallpaper? {
            val manager = WallpaperManager.getInstance(context)
            // The cropped wallpaper file, the bitmap ImageWallpaper draws; the bounds first, so the
            // decode can skip pixels the blur does not need instead of holding the full image.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (!decodeWallpaper(manager, bounds) || bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null
            }
            val fullW = bounds.outWidth
            val fullH = bounds.outHeight
            // The part of that bitmap WindowManager fits to this display, parallax room included
            // (what the wallpaper surface is placed with). Without them, the centre.
            val crop = try {
                manager.getBitmapCrops(listOf(displaySize), WallpaperManager.FLAG_SYSTEM, false)
                    .firstOrNull()
            } catch (e: RuntimeException) {
                Log.w(TAG, "Cannot read the wallpaper crops", e)
                null
            } ?: centreCrop(fullW, fullH, displaySize)

            val screenScale = max(
                displaySize.x / crop.width().toFloat(),
                displaySize.y / crop.height().toFloat(),
            )
            val overflowX = max(0f, crop.width() * screenScale - displaySize.x)
            val overflowY = max(0f, crop.height() * screenScale - displaySize.y)

            // SurfaceFlinger's blur (Kawase passes) looks like a gaussian of about half its radius;
            // three box passes of radius r come to about r, so aim the box radius at half of it.
            // Downscale so that, in wallpaper pixels, it becomes SMALL_BLUR_RADIUS.
            val radiusInWallpaper = radiusPx / screenScale / 2f
            val downscale = max(1f, radiusInWallpaper / SMALL_BLUR_RADIUS)
            val smallW = max(1, (fullW / downscale).roundToInt())
            val smallH = max(1, (fullH / downscale).roundToInt())
            var sample = 1
            while (fullW / (sample * 2) >= smallW && fullH / (sample * 2) >= smallH) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val sampled = decodeWallpaperBitmap(manager, options) ?: return null
            val small = Bitmap.createScaledBitmap(sampled, smallW, smallH, true)
                .let { if (it.isMutable) it else it.copy(Bitmap.Config.ARGB_8888, true) }
            if (sampled !== small) sampled.recycle()
            val smallRadius = max(1, (radiusInWallpaper / downscale).roundToInt())
            boxBlur(small, smallRadius)
            return BlurredWallpaper(
                bitmap = small,
                downscale = fullW / smallW.toFloat(),
                screenScale = screenScale,
                crop = crop,
                overflowX = overflowX,
                overflowY = overflowY,
                radiusPx = radiusPx,
                orientation = orientation,
            )
        }

        private fun decodeWallpaper(manager: WallpaperManager, options: BitmapFactory.Options) =
            decodeWallpaperBitmap(manager, options) != null || options.outWidth > 0

        private fun decodeWallpaperBitmap(
            manager: WallpaperManager,
            options: BitmapFactory.Options,
        ): Bitmap? = try {
            manager.getWallpaperFile(WallpaperManager.FLAG_SYSTEM, true)?.use {
                BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, options)
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot read the wallpaper", e)
            null
        }

        private fun centreCrop(width: Int, height: Int, display: Point): Rect {
            val scale = max(display.x / width.toFloat(), display.y / height.toFloat())
            val cropW = (display.x / scale).roundToInt().coerceAtMost(width)
            val cropH = (display.y / scale).roundToInt().coerceAtMost(height)
            val left = (width - cropW) / 2
            val top = (height - cropH) / 2
            return Rect(left, top, left + cropW, top + cropH)
        }

        /** Three box blur passes per direction, close to a gaussian of the same radius. */
        private fun boxBlur(bitmap: Bitmap, radius: Int) {
            val w = bitmap.width
            val h = bitmap.height
            val a = kotlin.IntArray(w * h)
            val b = kotlin.IntArray(w * h)
            bitmap.getPixels(a, 0, w, 0, 0, w, h)
            repeat(3) {
                boxPass(a, b, w, h, radius, horizontal = true)
                boxPass(b, a, w, h, radius, horizontal = false)
            }
            bitmap.setPixels(a, 0, w, 0, 0, w, h)
        }

        private fun boxPass(
            src: kotlin.IntArray,
            dst: kotlin.IntArray,
            w: Int,
            h: Int,
            r: Int,
            horizontal: Boolean,
        ) {
            val lines = if (horizontal) h else w
            val len = if (horizontal) w else h
            val window = 2 * r + 1
            for (line in 0 until lines) {
                fun index(i: Int): Int {
                    val c = i.coerceIn(0, len - 1)
                    return if (horizontal) line * w + c else c * w + line
                }
                var sa = 0
                var sr = 0
                var sg = 0
                var sb = 0
                for (i in -r..r) {
                    val p = src[index(i)]
                    sa += p ushr 24
                    sr += (p shr 16) and 0xFF
                    sg += (p shr 8) and 0xFF
                    sb += p and 0xFF
                }
                for (i in 0 until len) {
                    dst[index(i)] = ((sa / window) shl 24) or ((sr / window) shl 16) or
                        ((sg / window) shl 8) or (sb / window)
                    val out = src[index(i - r)]
                    val inn = src[index(i + r + 1)]
                    sa += (inn ushr 24) - (out ushr 24)
                    sr += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                    sg += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                    sb += (inn and 0xFF) - (out and 0xFF)
                }
            }
        }
    }
}
