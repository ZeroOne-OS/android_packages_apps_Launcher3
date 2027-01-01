/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.launcher3.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import kotlin.math.roundToInt

/**
 * Presentation styles for the home screen dock and search bar.
 *
 * - [DEFAULT]: stock Pixel full-width search bar below the dock icons.
 * - [GLASS]: iOS 26 / Liquid Glass floating capsule dock + compact search pill above it,
 *   with crisp lighter live blur and a luminous specular glass rim.
 * - [BLUR]: iOS 18 frosted blur floating capsule dock + compact search pill above it,
 *   with heavier soft frosted backdrop blur and borderless frosted tint.
 */
object DockStyle {

    const val DEFAULT = "default"
    const val GLASS = "glass"
    const val BLUR = "blur"
    const val DEFAULT_BLUR_INTENSITY = 100
    const val MAX_BLUR_INTENSITY = 150

    @JvmField
    val ALL: Set<String> = setOf(DEFAULT, GLASS, BLUR)

    @JvmStatic
    fun get(context: Context): String {
        val style = try {
            LauncherPrefs.DOCK_STYLE.get(context)
        } catch (_: RuntimeException) {
            DEFAULT
        }
        return if (isSupported(style)) style else DEFAULT
    }

    @JvmStatic
    fun isSupported(style: String?): Boolean = style != null && style in ALL

    @JvmStatic
    fun isGlass(style: String?): Boolean = GLASS == style

    @JvmStatic
    fun isGlass(context: Context): Boolean = isGlass(get(context))

    @JvmStatic
    fun isBlur(style: String?): Boolean = BLUR == style

    @JvmStatic
    fun isBlur(context: Context): Boolean = isBlur(get(context))

    /** Both [GLASS] and [BLUR] use the floating capsule dock + compact top search pill layout. */
    @JvmStatic
    fun isPill(style: String?): Boolean = GLASS == style || BLUR == style

    @JvmStatic
    fun isPill(context: Context): Boolean = isPill(get(context))

    /** True when the wallpaper behind the home screen is light and needs dark text/glyphs. */
    @JvmStatic
    fun isLightWallpaper(context: Context): Boolean =
        Themes.getAttrBoolean(context, R.attr.isWorkspaceDarkText)

    /** Text and search icon color for the compact search pill. */
    @JvmStatic
    @ColorInt
    fun pillContentColor(context: Context): Int =
        if (isLightWallpaper(context)) 0xE6111318.toInt() else 0xF2FFFFFF.toInt()

    /** Base unscaled blur radius in pixels for [style]. */
    @JvmStatic
    fun baseBlurRadiusPx(context: Context, style: String): Int {
        val dimen = if (isBlur(style)) R.dimen.dock_pill_blur_radius
        else R.dimen.dock_pill_glass_blur_radius
        return context.resources.getDimensionPixelSize(dimen)
    }

    /** User-configured dock blur intensity percentage (0..[MAX_BLUR_INTENSITY], default 100). */
    @JvmStatic
    fun blurIntensity(context: Context): Int = try {
        LauncherPrefs.DOCK_BLUR_INTENSITY.get(context).coerceIn(0, MAX_BLUR_INTENSITY)
    } catch (_: RuntimeException) {
        DEFAULT_BLUR_INTENSITY
    }

    /** Effective dock & compact search pill blur radius in pixels for [style]. */
    @JvmStatic
    fun blurRadiusPx(context: Context, style: String): Int {
        val intensity = blurIntensity(context)
        if (intensity <= 0) return 0
        return (baseBlurRadiusPx(context, style) * (intensity / DEFAULT_BLUR_INTENSITY.toFloat()))
            .roundToInt()
            .coerceAtLeast(1)
    }

    /**
     * Builds the translucent surface layer (fill + specular rim for [GLASS], frosted fill only
     * for [BLUR]) drawn above the cross-window blur drawable (or standalone when blur is off).
     */
    @JvmStatic
    fun createSurfaceDrawable(
        context: Context,
        style: String,
        cornerRadiusPx: Float,
        blurEnabled: Boolean,
    ): Drawable {
        val lightWallpaper = isLightWallpaper(context)
        val fillColor = resolveFillColor(context, style, lightWallpaper, blurEnabled)
        val fill = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerRadiusPx
            setColor(fillColor)
        }
        if (!isGlass(style)) {
            return fill
        }
        val rim = GlassRimDrawable(
            strokeWidthPx = context.resources.displayMetrics.density * 1f,
            cornerRadiusPx = cornerRadiusPx,
            lightWallpaper = lightWallpaper,
        )
        return LayerDrawable(arrayOf(fill, rim))
    }

    /** Updates the corner radius on a drawable returned by [createSurfaceDrawable] or a wrapper. */
    @JvmStatic
    fun updateSurfaceCornerRadius(drawable: Drawable?, cornerRadiusPx: Float) {
        when (drawable) {
            is GradientDrawable -> drawable.cornerRadius = cornerRadiusPx
            is GlassRimDrawable -> drawable.setCornerRadius(cornerRadiusPx)
            is LayerDrawable -> {
                for (i in 0 until drawable.numberOfLayers) {
                    updateSurfaceCornerRadius(drawable.getDrawable(i), cornerRadiusPx)
                }
            }
        }
    }

    @ColorInt
    private fun resolveFillColor(
        context: Context,
        style: String,
        lightWallpaper: Boolean,
        blurEnabled: Boolean,
    ): Int {
        val userOpacity = try {
            LauncherPrefs.HOTSEAT_OPACITY.get(context).coerceIn(0, 100)
        } catch (_: RuntimeException) {
            40
        }
        val baseColor: Int
        val baseAlphaPct: Int
        if (isBlur(style)) {
            // iOS 18 frosted blur: wallpaper-adaptive Monet tint with a soft lift on dark/black
            // wallpapers so the capsule stays legible even over pure #000000 backgrounds.
            baseColor = if (lightWallpaper) {
                resolveAdaptiveTint(
                    context = context,
                    neutralBase = 0xFFF4F5F8.toInt(),
                    accentRatio = 0.14f,
                    minLightness = 0.86f,
                    maxLightness = 0.97f,
                )
            } else {
                resolveAdaptiveTint(
                    context = context,
                    neutralBase = 0xFF5A5E66.toInt(),
                    accentRatio = 0.24f,
                    minLightness = 0.28f,
                    maxLightness = 0.44f,
                )
            }
            baseAlphaPct = if (blurEnabled) {
                userOpacity
            } else {
                (userOpacity * 1.3f).roundToInt().coerceIn(0, 100)
            }
        } else {
            // Liquid Glass: clearer low-opacity glass sheen tinted by Monet; lifted lightness on
            // dark/black wallpapers keeps the smoky glass surface visible over pure black.
            baseColor = if (lightWallpaper) {
                resolveAdaptiveTint(
                    context = context,
                    neutralBase = Color.WHITE,
                    accentRatio = 0.16f,
                    minLightness = 0.88f,
                    maxLightness = 0.98f,
                )
            } else {
                resolveAdaptiveTint(
                    context = context,
                    neutralBase = 0xFF8C929E.toInt(),
                    accentRatio = 0.26f,
                    minLightness = 0.42f,
                    maxLightness = 0.60f,
                )
            }
            baseAlphaPct = if (blurEnabled) {
                (userOpacity * 0.6f).roundToInt().coerceIn(0, 100)
            } else {
                (userOpacity * 0.85f).roundToInt().coerceIn(0, 100)
            }
        }
        val scaledPct = Translucency.opacity(context, baseAlphaPct)
        val alpha = (scaledPct * 255f / 100f).roundToInt().coerceIn(0, 255)
        return ColorUtils.setAlphaComponent(baseColor, alpha)
    }

    @JvmStatic
    @ColorInt
    fun resolveAdaptiveTint(
        context: Context,
        @ColorInt neutralBase: Int,
        accentRatio: Float,
        minLightness: Float,
        maxLightness: Float,
    ): Int {
        val accent = try {
            Themes.getColorAccent(context)
        } catch (_: RuntimeException) {
            return neutralBase
        }
        val opaqueAccent = ColorUtils.setAlphaComponent(accent, 255)
        val blended = ColorUtils.blendARGB(neutralBase, opaqueAccent, accentRatio)
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(blended, hsl)
        hsl[2] = hsl[2].coerceIn(minLightness, maxLightness)
        return ColorUtils.HSLToColor(hsl)
    }

    /**
     * Draws a crisp specular glass rim stroke around a capsule pill with a vertical light-catching
     * gradient cached on bounds changes (zero per-frame allocations).
     */
    class GlassRimDrawable(
        private val strokeWidthPx: Float,
        private var cornerRadiusPx: Float,
        private val lightWallpaper: Boolean,
    ) : Drawable() {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeWidthPx
        }
        private val rect = RectF()
        private var currentAlpha = 255

        fun setCornerRadius(radiusPx: Float) {
            if (cornerRadiusPx != radiusPx) {
                cornerRadiusPx = radiusPx
                invalidateSelf()
            }
        }

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            val inset = strokeWidthPx / 2f
            rect.set(
                bounds.left + inset,
                bounds.top + inset,
                bounds.right - inset,
                bounds.bottom - inset,
            )
            if (rect.height() > 0f) {
                val colors = if (lightWallpaper) {
                    intArrayOf(0xB3FFFFFF.toInt(), 0x4DFFFFFF, 0x29000000)
                } else {
                    intArrayOf(0x80FFFFFF.toInt(), 0x2BFFFFFF, 0x4DFFFFFF)
                }
                paint.shader = LinearGradient(
                    0f,
                    rect.top,
                    0f,
                    rect.bottom,
                    colors,
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
        }

        override fun draw(canvas: Canvas) {
            if (rect.width() <= 0f || rect.height() <= 0f || currentAlpha == 0) return
            val clampedRadius = cornerRadiusPx.coerceAtMost(minOf(rect.width(), rect.height()) / 2f)
            canvas.drawRoundRect(rect, clampedRadius, clampedRadius, paint)
        }

        /**
         * Strokes [path] directly while the canvas is already clipped to [path]. Drawing at twice
         * the stroke width keeps an exact [strokeWidthPx] inner rim around any morphing shape
         * (squircle, circle, teardrop, rounded rect) without subpixel clip-out during folder
         * open/close animations.
         */
        fun drawPath(canvas: Canvas, path: Path) {
            if (rect.width() <= 0f || rect.height() <= 0f || currentAlpha == 0) return
            val prevWidth = paint.strokeWidth
            paint.strokeWidth = strokeWidthPx * 2f
            canvas.drawPath(path, paint)
            paint.strokeWidth = prevWidth
        }

        override fun setAlpha(alpha: Int) {
            currentAlpha = alpha
            paint.alpha = alpha
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
