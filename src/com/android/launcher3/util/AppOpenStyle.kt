/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.launcher3.util

import android.content.Context
import android.view.animation.Interpolator
import android.view.animation.PathInterpolator
import com.android.launcher3.LauncherPrefs

/**
 * Selectable app-opening and app-closing animation profiles for QuickstepTransitionManager,
 * RectFSpringAnim, and ScalingWorkspaceRevealAnim.
 * Read live per transition so switching styles in settings requires no launcher restart.
 */
object AppOpenStyle {

    const val DEFAULT = "default"
    const val COLOROS = "coloros"
    const val IOS = "ios"
    const val HYPEROS = "hyperos"
    const val ONEUI = "oneui"
    const val TURBO = "turbo"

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

    private val HYPEROS_MAIN: Interpolator = PathInterpolator(0.12f, 0.96f, 0.16f, 1.00f)
    private val HYPEROS_X: Interpolator = PathInterpolator(0.10f, 0.98f, 0.18f, 1.00f)
    private val HYPEROS_WS: Interpolator = PathInterpolator(0.16f, 0.92f, 0.20f, 1.00f)

    private val ONEUI_MAIN: Interpolator = PathInterpolator(0.22f, 0.25f, 0.00f, 1.00f)
    private val ONEUI_X: Interpolator = PathInterpolator(0.18f, 0.35f, 0.00f, 1.00f)
    private val ONEUI_WS: Interpolator = PathInterpolator(0.22f, 0.25f, 0.00f, 1.00f)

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
        workspaceScale = 0.86f,
        workspaceAlpha = 0.84f,
        workspaceDurationMs = 380,
        workspaceInterpolator = COLOROS_WS,
        closeStiffnessGain = 0.86f,
        closeDampingGain = 0.88f,
        closeScaleStiffnessGain = 0.90f,
        closeRevealDurationMs = 560L,
        closeRevealFromScale = 0.84f,
        closeRevealInterpolator = COLOROS_CLOSE,
    )

    private val SPEC_IOS = Spec(
        id = IOS,
        durationMs = 480L,
        mainInterpolator = IOS_SPRING,
        xInterpolator = IOS_SPRING,
        iconAlphaStartDelayMs = 18L,
        iconAlphaDurationMs = 64L,
        workspaceScale = 0.88f,
        workspaceAlpha = 0.72f,
        workspaceDurationMs = 420,
        workspaceInterpolator = IOS_WS,
        closeStiffnessGain = 0.82f,
        closeDampingGain = 0.96f,
        closeScaleStiffnessGain = 0.85f,
        closeRevealDurationMs = 620L,
        closeRevealFromScale = 0.86f,
        closeRevealInterpolator = IOS_SPRING,
    )

    private val SPEC_HYPEROS = Spec(
        id = HYPEROS,
        durationMs = 390L,
        mainInterpolator = HYPEROS_MAIN,
        xInterpolator = HYPEROS_X,
        iconAlphaStartDelayMs = 10L,
        iconAlphaDurationMs = 38L,
        workspaceScale = 0.89f,
        workspaceAlpha = 0.88f,
        workspaceDurationMs = 320,
        workspaceInterpolator = HYPEROS_WS,
        closeStiffnessGain = 1.18f,
        closeDampingGain = 0.90f,
        closeScaleStiffnessGain = 1.16f,
        closeRevealDurationMs = 460L,
        closeRevealFromScale = 0.88f,
        closeRevealInterpolator = HYPEROS_MAIN,
    )

    private val SPEC_ONEUI = Spec(
        id = ONEUI,
        durationMs = 460L,
        mainInterpolator = ONEUI_MAIN,
        xInterpolator = ONEUI_X,
        iconAlphaStartDelayMs = 22L,
        iconAlphaDurationMs = 56L,
        workspaceScale = 0.90f,
        workspaceAlpha = 0.86f,
        workspaceDurationMs = 380,
        workspaceInterpolator = ONEUI_WS,
        closeStiffnessGain = 0.90f,
        closeDampingGain = 1.00f,
        closeScaleStiffnessGain = 0.92f,
        closeRevealDurationMs = 580L,
        closeRevealFromScale = 0.88f,
        closeRevealInterpolator = ONEUI_MAIN,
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

    @JvmStatic
    fun get(context: Context): String = normalize(LauncherPrefs.APP_OPEN_STYLE.get(context))

    @JvmStatic
    fun normalize(raw: String?): String = when (raw) {
        COLOROS, IOS, HYPEROS, ONEUI, TURBO -> raw
        else -> DEFAULT
    }

    @JvmStatic
    fun spec(context: Context): Spec = when (get(context)) {
        COLOROS -> SPEC_COLOROS
        IOS -> SPEC_IOS
        HYPEROS -> SPEC_HYPEROS
        ONEUI -> SPEC_ONEUI
        TURBO -> SPEC_TURBO
        else -> SPEC_DEFAULT
    }
}
