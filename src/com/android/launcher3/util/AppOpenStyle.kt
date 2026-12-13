/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.launcher3.util

import android.content.Context
import android.provider.Settings
import android.view.animation.Interpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import com.android.launcher3.LauncherPrefs

/**
 * Selectable app-opening and app-closing animation profiles for QuickstepTransitionManager,
 * RectFSpringAnim, and ScalingWorkspaceRevealAnim.
 *
 * Reads ZeroOne Hub's Settings.System keys (zeroone_anim_app_open, zeroone_anim_app_close,
 * system_animation_preset) live per transition, falling back to LauncherPrefs.APP_OPEN_STYLE,
 * so switching styles in either ZeroOne Hub or Launcher settings takes effect immediately.
 */
object AppOpenStyle {

    const val DEFAULT = "default"
    const val COLOROS = "coloros"
    const val IOS = "ios"
    const val HYPEROS = "hyperos"
    const val ONEUI = "oneui"
    const val ORIGINOS = "originos"
    const val PIXEL = "pixel"
    const val NOTHING = "nothing"
    const val TURBO = "turbo"

    private const val KEY_APP_OPEN = "zeroone_anim_app_open"
    private const val KEY_APP_CLOSE = "zeroone_anim_app_close"
    private const val KEY_PRESET = "system_animation_preset"

    data class Spec(
        val id: String,
        val durationMs: Long,
        /** Null means use AOSP's default R.interpolator.emphasized_interpolator. */
        val mainInterpolator: Interpolator?,
        /** Null means use AOSP's default R.interpolator.app_open_x. */
        val xInterpolator: Interpolator?,
        val iconAlphaStartDelayMs: Long,
        val iconAlphaDurationMs: Long,
        /** Negative means keep DeviceProfile's default workspaceContentScale. */
        val workspaceScale: Float,
        /** Target workspace alpha during launch (1f = no fade). */
        val workspaceAlpha: Float,
        val workspaceDurationMs: Int,
        val workspaceInterpolator: Interpolator?,
        // App closing spring multipliers (RectFSpringAnim.DefaultSpringConfig)
        val closeStiffnessGain: Float,
        val closeDampingGain: Float,
        val closeScaleStiffnessGain: Float,
        // Workspace & wallpaper reveal parameters when closing back to Home
        val closeRevealDurationMs: Long,
        val closeRevealFromScale: Float,
        val closeRevealInterpolator: Interpolator?,
    )

    private val COLOROS_MAIN: Interpolator = PathInterpolator(0.18f, 0.90f, 0.14f, 1.00f)
    private val COLOROS_X: Interpolator = PathInterpolator(0.14f, 0.95f, 0.20f, 1.00f)
    private val COLOROS_WS: Interpolator = PathInterpolator(0.20f, 0.85f, 0.20f, 1.00f)
    private val COLOROS_CLOSE: Interpolator = PathInterpolator(0.16f, 0.92f, 0.18f, 1.00f)

    private val IOS_SPRING: Interpolator = PathInterpolator(0.22f, 1.00f, 0.36f, 1.00f)
    private val IOS_WS: Interpolator = PathInterpolator(0.25f, 0.90f, 0.35f, 1.00f)

    private val HYPEROS_MAIN: Interpolator = PathInterpolator(0.12f, 0.98f, 0.16f, 1.00f)
    private val HYPEROS_X: Interpolator = PathInterpolator(0.10f, 0.98f, 0.18f, 1.00f)
    private val HYPEROS_WS: Interpolator = PathInterpolator(0.16f, 0.92f, 0.20f, 1.00f)

    private val ONEUI_MAIN: Interpolator = PathInterpolator(0.22f, 0.25f, 0.00f, 1.00f)
    private val ONEUI_X: Interpolator = PathInterpolator(0.18f, 0.35f, 0.00f, 1.00f)
    private val ONEUI_WS: Interpolator = PathInterpolator(0.22f, 0.25f, 0.00f, 1.00f)

    private val ORIGINOS_MAIN: Interpolator = OvershootInterpolator(0.75f)
    private val ORIGINOS_X: Interpolator = PathInterpolator(0.14f, 0.96f, 0.18f, 1.00f)
    private val ORIGINOS_WS: Interpolator = PathInterpolator(0.18f, 0.92f, 0.18f, 1.00f)

    private val PIXEL_MAIN: Interpolator = PathInterpolator(0.05f, 0.70f, 0.10f, 1.00f)
    private val PIXEL_X: Interpolator = PathInterpolator(0.08f, 0.82f, 0.14f, 1.00f)
    private val PIXEL_WS: Interpolator = PathInterpolator(0.10f, 0.78f, 0.15f, 1.00f)

    private val NOTHING_MAIN: Interpolator = PathInterpolator(0.20f, 0.00f, 0.00f, 1.00f)
    private val NOTHING_WS: Interpolator = PathInterpolator(0.20f, 0.00f, 0.00f, 1.00f)

    private val TURBO_MAIN: Interpolator = PathInterpolator(0.08f, 0.92f, 0.16f, 1.00f)
    private val TURBO_WS: Interpolator = PathInterpolator(0.10f, 0.90f, 0.20f, 1.00f)

    private val SPEC_DEFAULT = Spec(
        id = DEFAULT,
        durationMs = 500L,
        mainInterpolator = null,
        xInterpolator = null,
        iconAlphaStartDelayMs = 25L,
        iconAlphaDurationMs = 50L,
        workspaceScale = -1f,
        workspaceAlpha = 1f,
        workspaceDurationMs = 350,
        workspaceInterpolator = null,
        closeStiffnessGain = 1.0f,
        closeDampingGain = 1.0f,
        closeScaleStiffnessGain = 1.0f,
        closeRevealDurationMs = 1000L,
        closeRevealFromScale = 0.85f,
        closeRevealInterpolator = null,
    )

    private val SPEC_COLOROS = Spec(
        id = COLOROS,
        durationMs = 440L,
        mainInterpolator = COLOROS_MAIN,
        xInterpolator = COLOROS_X,
        iconAlphaStartDelayMs = 12L,
        iconAlphaDurationMs = 42L,
        workspaceScale = 0.85f,
        workspaceAlpha = 0.82f,
        workspaceDurationMs = 380,
        workspaceInterpolator = COLOROS_WS,
        closeStiffnessGain = 0.84f,
        closeDampingGain = 0.86f,
        closeScaleStiffnessGain = 0.88f,
        closeRevealDurationMs = 560L,
        closeRevealFromScale = 0.83f,
        closeRevealInterpolator = COLOROS_CLOSE,
    )

    private val SPEC_IOS = Spec(
        id = IOS,
        durationMs = 500L,
        mainInterpolator = IOS_SPRING,
        xInterpolator = IOS_SPRING,
        iconAlphaStartDelayMs = 18L,
        iconAlphaDurationMs = 64L,
        workspaceScale = 0.87f,
        workspaceAlpha = 0.65f,
        workspaceDurationMs = 440,
        workspaceInterpolator = IOS_WS,
        closeStiffnessGain = 0.78f,
        closeDampingGain = 0.98f,
        closeScaleStiffnessGain = 0.82f,
        closeRevealDurationMs = 650L,
        closeRevealFromScale = 0.86f,
        closeRevealInterpolator = IOS_SPRING,
    )

    private val SPEC_HYPEROS = Spec(
        id = HYPEROS,
        durationMs = 350L,
        mainInterpolator = HYPEROS_MAIN,
        xInterpolator = HYPEROS_X,
        iconAlphaStartDelayMs = 8L,
        iconAlphaDurationMs = 36L,
        workspaceScale = 0.89f,
        workspaceAlpha = 0.88f,
        workspaceDurationMs = 300,
        workspaceInterpolator = HYPEROS_WS,
        closeStiffnessGain = 1.22f,
        closeDampingGain = 0.88f,
        closeScaleStiffnessGain = 1.20f,
        closeRevealDurationMs = 420L,
        closeRevealFromScale = 0.88f,
        closeRevealInterpolator = HYPEROS_MAIN,
    )

    private val SPEC_ONEUI = Spec(
        id = ONEUI,
        durationMs = 480L,
        mainInterpolator = ONEUI_MAIN,
        xInterpolator = ONEUI_X,
        iconAlphaStartDelayMs = 24L,
        iconAlphaDurationMs = 58L,
        workspaceScale = 0.91f,
        workspaceAlpha = 0.86f,
        workspaceDurationMs = 400,
        workspaceInterpolator = ONEUI_WS,
        closeStiffnessGain = 0.88f,
        closeDampingGain = 1.02f,
        closeScaleStiffnessGain = 0.90f,
        closeRevealDurationMs = 600L,
        closeRevealFromScale = 0.89f,
        closeRevealInterpolator = ONEUI_MAIN,
    )

    private val SPEC_ORIGINOS = Spec(
        id = ORIGINOS,
        durationMs = 380L,
        mainInterpolator = ORIGINOS_MAIN,
        xInterpolator = ORIGINOS_X,
        iconAlphaStartDelayMs = 10L,
        iconAlphaDurationMs = 40L,
        workspaceScale = 0.81f,
        workspaceAlpha = 0.76f,
        workspaceDurationMs = 340,
        workspaceInterpolator = ORIGINOS_WS,
        closeStiffnessGain = 1.08f,
        closeDampingGain = 0.78f,
        closeScaleStiffnessGain = 1.12f,
        closeRevealDurationMs = 480L,
        closeRevealFromScale = 0.80f,
        closeRevealInterpolator = ORIGINOS_WS,
    )

    private val SPEC_PIXEL = Spec(
        id = PIXEL,
        durationMs = 420L,
        mainInterpolator = PIXEL_MAIN,
        xInterpolator = PIXEL_X,
        iconAlphaStartDelayMs = 14L,
        iconAlphaDurationMs = 46L,
        workspaceScale = 0.86f,
        workspaceAlpha = 0.80f,
        workspaceDurationMs = 360,
        workspaceInterpolator = PIXEL_WS,
        closeStiffnessGain = 0.95f,
        closeDampingGain = 0.85f,
        closeScaleStiffnessGain = 0.98f,
        closeRevealDurationMs = 520L,
        closeRevealFromScale = 0.85f,
        closeRevealInterpolator = PIXEL_MAIN,
    )

    private val SPEC_NOTHING = Spec(
        id = NOTHING,
        durationMs = 240L,
        mainInterpolator = NOTHING_MAIN,
        xInterpolator = NOTHING_MAIN,
        iconAlphaStartDelayMs = 4L,
        iconAlphaDurationMs = 24L,
        workspaceScale = 0.95f,
        workspaceAlpha = 0.94f,
        workspaceDurationMs = 200,
        workspaceInterpolator = NOTHING_WS,
        closeStiffnessGain = 1.65f,
        closeDampingGain = 1.00f,
        closeScaleStiffnessGain = 1.60f,
        closeRevealDurationMs = 260L,
        closeRevealFromScale = 0.94f,
        closeRevealInterpolator = NOTHING_MAIN,
    )

    private val SPEC_TURBO = Spec(
        id = TURBO,
        durationMs = 280L,
        mainInterpolator = TURBO_MAIN,
        xInterpolator = TURBO_MAIN,
        iconAlphaStartDelayMs = 6L,
        iconAlphaDurationMs = 28L,
        workspaceScale = 0.94f,
        workspaceAlpha = 0.94f,
        workspaceDurationMs = 220,
        workspaceInterpolator = TURBO_WS,
        closeStiffnessGain = 1.55f,
        closeDampingGain = 0.98f,
        closeScaleStiffnessGain = 1.50f,
        closeRevealDurationMs = 300L,
        closeRevealFromScale = 0.93f,
        closeRevealInterpolator = TURBO_MAIN,
    )

    private fun intStyleToId(style: Int): String? = when (style) {
        1 -> COLOROS
        2 -> IOS
        3 -> HYPEROS
        4 -> ONEUI
        5 -> ORIGINOS
        6 -> PIXEL
        7 -> NOTHING
        8 -> COLOROS   // Slide Up / Down fallback if launcher handles gesture
        9 -> HYPEROS   // Slide Left / Right fallback
        10 -> ORIGINOS // Pop Bounce / Shrink Fade
        11 -> IOS      // Depth Rise / Sink
        else -> null
    }

    private fun readSystemInt(context: Context, key: String): Int = runCatching {
        Settings.System.getInt(context.contentResolver, key, 0)
    }.getOrDefault(0)

    private fun readSystemPreset(context: Context): String? = runCatching {
        Settings.System.getString(context.contentResolver, KEY_PRESET)
    }.getOrNull()?.takeIf { it.isNotBlank() && it != DEFAULT }

    /**
     * Styles 8..11 (Slide Up, Slide Left, Pop Bounce, Depth Rise) are full-window transitions
     * rather than icon-to-window morphs: bypass Launcher's remote icon animation so WMShell's
     * DefaultTransitionHandler executes the chosen full-window transition cleanly.
     */
    @JvmStatic
    fun useSystemWindowOpen(context: Context): Boolean = readSystemInt(context, KEY_APP_OPEN) >= 8

    @JvmStatic
    fun get(context: Context): String {
        val openInt = readSystemInt(context, KEY_APP_OPEN)
        intStyleToId(openInt)?.let { return it }
        readSystemPreset(context)?.let { return normalize(it) }
        return normalize(LauncherPrefs.APP_OPEN_STYLE.get(context))
    }

    @JvmStatic
    fun getClose(context: Context): String {
        val closeInt = readSystemInt(context, KEY_APP_CLOSE)
        intStyleToId(closeInt)?.let { return it }
        readSystemPreset(context)?.let { return normalize(it) }
        return normalize(LauncherPrefs.APP_OPEN_STYLE.get(context))
    }

    @JvmStatic
    fun normalize(raw: String?): String = when (raw) {
        COLOROS, IOS, HYPEROS, ONEUI, ORIGINOS, PIXEL, NOTHING, TURBO -> raw
        else -> DEFAULT
    }

    private fun specForId(id: String): Spec = when (id) {
        COLOROS -> SPEC_COLOROS
        IOS -> SPEC_IOS
        HYPEROS -> SPEC_HYPEROS
        ONEUI -> SPEC_ONEUI
        ORIGINOS -> SPEC_ORIGINOS
        PIXEL -> SPEC_PIXEL
        NOTHING -> SPEC_NOTHING
        TURBO -> SPEC_TURBO
        else -> SPEC_DEFAULT
    }

    @JvmStatic
    fun spec(context: Context): Spec = specForId(get(context))

    @JvmStatic
    fun closeSpec(context: Context): Spec = specForId(getClose(context))
}
