/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.launcher3.util

import android.content.Context
import android.graphics.Color
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.Utilities
import kotlin.math.roundToInt

/**
 * Presentation styles for open folders and home-screen folder preview icons, matching [DockStyle]:
 *
 * - [DEFAULT]: stock AOSP/DerpFest folder background color & system blur behavior.
 * - [GLASS]: Liquid Glass translucent Monet-tinted surface with lighter live blur and a
 *   luminous specular glass rim.
 * - [BLUR]: iOS 18 soft frosted Monet-tinted surface with heavier live backdrop blur and no rim.
 * - [HYPER_OS]: HyperOS Launcher smoked frosted rounded-square folders (2x2 large folders with
 *   3 direct-launch full-size icons + a bottom-right 2x2 mini icon cluster).
 */
object FolderStyle {

    const val DEFAULT = "default"
    const val GLASS = "glass"
    const val BLUR = "blur"
    const val HYPER_OS = "hyperos"
    const val DEFAULT_BLUR_INTENSITY = 100
    const val MAX_BLUR_INTENSITY = 150
    const val DEFAULT_OPACITY = 40

    @JvmField
    val ALL: Set<String> = setOf(DEFAULT, GLASS, BLUR, HYPER_OS)

    @JvmStatic
    fun get(context: Context): String {
        val style = try {
            LauncherPrefs.FOLDER_STYLE.get(context)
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

    @JvmStatic
    fun isHyperOs(style: String?): Boolean = HYPER_OS == style

    @JvmStatic
    fun isHyperOs(context: Context): Boolean = isHyperOs(get(context))

    /** True when [GLASS], [BLUR], or [HYPER_OS] custom folder styling is enabled. */
    @JvmStatic
    fun isStyled(style: String?): Boolean =
        GLASS == style || BLUR == style || HYPER_OS == style

    @JvmStatic
    fun isStyled(context: Context): Boolean = isStyled(get(context))

    /** User-configured folder blur intensity percentage (0..[MAX_BLUR_INTENSITY], default 100). */
    @JvmStatic
    fun blurIntensity(context: Context): Int = try {
        LauncherPrefs.FOLDER_BLUR_INTENSITY.get(context).coerceIn(0, MAX_BLUR_INTENSITY)
    } catch (_: RuntimeException) {
        DEFAULT_BLUR_INTENSITY
    }

    /** User-configured folder background opacity percentage (0..100, default 40). */
    @JvmStatic
    fun opacity(context: Context): Int = try {
        LauncherPrefs.FOLDER_OPACITY.get(context).coerceIn(0, 100)
    } catch (_: RuntimeException) {
        DEFAULT_OPACITY
    }

    /** Base unscaled blur radius in pixels for [style]. */
    @JvmStatic
    fun baseBlurRadiusPx(context: Context, style: String): Int {
        val dimen = when {
            isBlur(style) || isHyperOs(style) -> R.dimen.dock_pill_blur_radius
            isGlass(style) -> R.dimen.dock_pill_glass_blur_radius
            else -> R.dimen.folder_blur_radius
        }
        return context.resources.getDimensionPixelSize(dimen)
    }

    /** Effective open-folder blur radius in pixels for [style]. */
    @JvmStatic
    fun blurRadiusPx(context: Context, style: String = get(context)): Int {
        if (!isStyled(style)) {
            return baseBlurRadiusPx(context, style)
        }
        val intensity = blurIntensity(context)
        if (intensity <= 0) return 0
        return (baseBlurRadiusPx(context, style) * (intensity / DEFAULT_BLUR_INTENSITY.toFloat()))
            .roundToInt()
            .coerceAtLeast(1)
    }

    /**
     * Resolves the translucent fill color for an open folder. Follows system light/dark theme so
     * folder title & app labels (?attr/folderTextColor) always keep high contrast, while picking
     * up the wallpaper's Monet accent and lifting dark surfaces so they stay legible over #000000.
     */
    @JvmStatic
    @ColorInt
    fun resolveOpenFillColor(context: Context, blurEnabled: Boolean): Int {
        val style = get(context)
        val lightSurface = !Utilities.isDarkTheme(context)
        return resolveFillColor(
            context = context,
            style = style,
            lightSurface = lightSurface,
            blurEnabled = blurEnabled,
            isPreview = false,
        )
    }

    /**
     * Resolves the translucent fill color for a closed folder icon on the workspace. Follows
     * wallpaper brightness (like the dock) so the icon badge blends cleanly with the wallpaper.
     */
    @JvmStatic
    @ColorInt
    fun resolvePreviewFillColor(context: Context): Int {
        val style = get(context)
        val lightWallpaper = DockStyle.isLightWallpaper(context)
        return resolveFillColor(
            context = context,
            style = style,
            lightSurface = lightWallpaper,
            blurEnabled = false,
            isPreview = true,
        )
    }

    /** Creates the specular glass rim drawable for an open [GLASS] folder. */
    @JvmStatic
    fun createOpenGlassRim(context: Context, cornerRadiusPx: Float): DockStyle.GlassRimDrawable =
        DockStyle.GlassRimDrawable(
            strokeWidthPx = context.resources.displayMetrics.density * 1f,
            cornerRadiusPx = cornerRadiusPx,
            lightWallpaper = !Utilities.isDarkTheme(context),
        )

    @ColorInt
    private fun resolveFillColor(
        context: Context,
        style: String,
        lightSurface: Boolean,
        blurEnabled: Boolean,
        isPreview: Boolean,
    ): Int {
        val userOpacity = opacity(context)
        val baseColor: Int
        val baseAlphaPct: Int
        if (isHyperOs(style)) {
            // Authentic HyperOS 3 smoked frosted glass: neutral deep charcoal on dark surfaces
            // (lifted slightly above #000000 so it stays crisp over AMOLED black wallpapers) and
            // clean frosted ice-white on light surfaces, with zero harsh borders.
            baseColor = if (lightSurface) 0xFFF4F6FA.toInt() else 0xFF1A1C22.toInt()
            baseAlphaPct = when {
                isPreview -> (userOpacity * 0.92f).roundToInt().coerceIn(0, 100)
                blurEnabled -> userOpacity
                else -> (userOpacity * 1.40f).roundToInt().coerceIn(0, 100)
            }
        } else if (isBlur(style)) {
            baseColor = if (lightSurface) {
                DockStyle.resolveAdaptiveTint(
                    context = context,
                    neutralBase = 0xFFF4F5F8.toInt(),
                    accentRatio = 0.14f,
                    minLightness = 0.86f,
                    maxLightness = 0.97f,
                )
            } else {
                DockStyle.resolveAdaptiveTint(
                    context = context,
                    neutralBase = 0xFF5A5E66.toInt(),
                    accentRatio = 0.24f,
                    minLightness = 0.28f,
                    maxLightness = 0.44f,
                )
            }
            baseAlphaPct = when {
                isPreview -> (userOpacity * 1.15f).roundToInt().coerceIn(0, 100)
                blurEnabled -> userOpacity
                else -> (userOpacity * 1.35f).roundToInt().coerceIn(0, 100)
            }
        } else {
            baseColor = if (lightSurface) {
                DockStyle.resolveAdaptiveTint(
                    context = context,
                    neutralBase = Color.WHITE,
                    accentRatio = 0.16f,
                    minLightness = 0.88f,
                    maxLightness = 0.98f,
                )
            } else {
                DockStyle.resolveAdaptiveTint(
                    context = context,
                    neutralBase = 0xFF8C929E.toInt(),
                    accentRatio = 0.26f,
                    minLightness = 0.42f,
                    maxLightness = 0.60f,
                )
            }
            baseAlphaPct = when {
                isPreview -> (userOpacity * 0.72f).roundToInt().coerceIn(0, 100)
                blurEnabled -> (userOpacity * 0.6f).roundToInt().coerceIn(0, 100)
                else -> (userOpacity * 0.85f).roundToInt().coerceIn(0, 100)
            }
        }
        val scaledPct = Translucency.opacity(context, baseAlphaPct)
        val alpha = (scaledPct * 255f / 100f).roundToInt().coerceIn(0, 255)
        return ColorUtils.setAlphaComponent(baseColor, alpha)
    }
}
