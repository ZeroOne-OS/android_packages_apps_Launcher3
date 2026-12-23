/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.launcher3.util

import android.content.Context
import android.view.View
import com.android.launcher3.LauncherPrefs
import kotlin.math.abs

/**
 * Hardware-accelerated workspace page transition effects applied during horizontal swipes.
 * Pure View property transforms (zero per-frame allocations) to preserve 120 Hz frame pacing.
 */
object PageTransitionEffect {

    const val DEFAULT = "default"
    const val DEPTH = "depth"
    const val CUBE_OUT = "cube_out"
    const val CUBE_IN = "cube_in"
    const val STACK = "stack"
    const val ZOOM = "zoom"
    const val ACCORDION = "accordion"
    const val WINDMILL = "windmill"

    private const val CAMERA_DISTANCE_MULTIPLIER = 16f

    @JvmStatic
    fun get(context: Context): String =
        normalize(LauncherPrefs.PAGE_TRANSITION_EFFECT.get(context))

    @JvmStatic
    fun normalize(raw: String?): String = when (raw) {
        DEPTH, CUBE_OUT, CUBE_IN, STACK, ZOOM, ACCORDION, WINDMILL -> raw
        else -> DEFAULT
    }

    @JvmStatic
    fun isCustom(effect: String?): Boolean = normalize(effect) != DEFAULT

    @JvmStatic
    fun reset(page: View) {
        page.translationX = 0f
        page.translationY = 0f
        page.scaleX = 1f
        page.scaleY = 1f
        page.rotation = 0f
        page.rotationY = 0f
        page.alpha = 1f
        if (page.width > 0 && page.height > 0) {
            page.pivotX = page.width * 0.5f
            page.pivotY = page.height * 0.5f
        }
    }

    /**
     * Applies [effect] to a workspace [page] given its normalized [scrollProgress] in [-1, 1],
     * where 0 is centered, >0 is to the left of center, and <0 is to the right of center.
     */
    @JvmStatic
    fun apply(page: View, scrollProgress: Float, effect: String) {
        val w = page.measuredWidth.toFloat()
        val h = page.measuredHeight.toFloat()
        if (w <= 0f || h <= 0f) return

        if (!scrollProgress.isFinite()) {
            reset(page)
            return
        }

        val p = scrollProgress.coerceIn(-1f, 1f)
        val absP = abs(p)
        // A page that is fully off to the side is back in its own place: Depth and Stack hold it
        // back while it moves, which would leave a part of it on top of the page in front.
        if (effect == DEFAULT || absP < 0.0005f || absP > 0.9995f) {
            reset(page)
            return
        }

        val density = page.resources.displayMetrics.density
        page.cameraDistance = w * CAMERA_DISTANCE_MULTIPLIER * density

        // Reset unused properties so switching effects live never leaves stale transforms.
        page.translationX = 0f
        page.translationY = 0f
        page.scaleX = 1f
        page.scaleY = 1f
        page.rotation = 0f
        page.rotationY = 0f
        page.alpha = 1f

        when (effect) {
            DEPTH -> {
                page.pivotX = w * 0.5f
                page.pivotY = h * 0.5f
                if (p > 0f) {
                    // Outgoing page to the left recedes smoothly into depth.
                    val scale = 1f - 0.14f * p
                    page.scaleX = scale
                    page.scaleY = scale
                    page.alpha = (1f - 0.45f * p).coerceIn(0f, 1f) * fadeOut(p)
                    page.translationX = w * 0.22f * p
                } else {
                    // Incoming page from the right glides cleanly over it.
                    val scale = 1f - 0.04f * absP
                    page.scaleX = scale
                    page.scaleY = scale
                    page.alpha = (1f - 0.15f * absP).coerceIn(0f, 1f)
                }
            }

            CUBE_OUT -> {
                page.pivotX = if (p > 0f) w else 0f
                page.pivotY = h * 0.5f
                page.rotationY = -36f * p
                val scale = 1f - 0.06f * absP
                page.scaleX = scale
                page.scaleY = scale
                page.alpha = (1f - 0.25f * absP).coerceIn(0f, 1f)
            }

            CUBE_IN -> {
                page.pivotX = if (p > 0f) w else 0f
                page.pivotY = h * 0.5f
                page.rotationY = 36f * p
                val scale = 1f - 0.05f * absP
                page.scaleX = scale
                page.scaleY = scale
                page.alpha = (1f - 0.25f * absP).coerceIn(0f, 1f)
            }

            STACK -> {
                page.pivotX = w * 0.5f
                page.pivotY = h * 0.5f
                if (p > 0f) {
                    // Page stays anchored in place and gently recedes like a stacked card.
                    val scale = 1f - 0.12f * p
                    page.scaleX = scale
                    page.scaleY = scale
                    page.translationX = w * 0.55f * p
                    page.alpha = (1f - 0.55f * p).coerceIn(0f, 1f) * fadeOut(p)
                } else {
                    page.alpha = (1f - 0.1f * absP).coerceIn(0f, 1f)
                }
            }

            ZOOM -> {
                page.pivotX = w * 0.5f
                page.pivotY = h * 0.5f
                val scale = 1f - 0.16f * absP
                page.scaleX = scale
                page.scaleY = scale
                page.alpha = (1f - 0.40f * absP).coerceIn(0f, 1f)
            }

            ACCORDION -> {
                page.pivotX = if (p > 0f) w else 0f
                page.pivotY = h * 0.5f
                page.scaleX = (1f - absP).coerceAtLeast(0.01f)
                page.alpha = (1f - 0.30f * absP).coerceIn(0f, 1f)
            }

            WINDMILL -> {
                page.pivotX = w * 0.5f
                page.pivotY = h * 1.15f
                page.rotation = -16f * p
                val scale = 1f - 0.06f * absP
                page.scaleX = scale
                page.scaleY = scale
                page.alpha = (1f - 0.25f * absP).coerceIn(0f, 1f)
            }
        }
    }

    /** Fades a page that is held back to nothing over the last third of its way out. */
    private fun fadeOut(progress: Float): Float = ((1f - progress) * 3f).coerceIn(0f, 1f)

    /**
     * Companion transform for page 0 while swiping right into the -1 Google Feed overlay.
     * Avoids translationX so it never competes with DragLayer's own overlay slide.
     */
    @JvmStatic
    fun applyOverlay(page: View, overlayProgress: Float, effect: String) {
        val w = page.measuredWidth.toFloat()
        val h = page.measuredHeight.toFloat()
        if (w <= 0f || h <= 0f) return

        if (!overlayProgress.isFinite()) {
            reset(page)
            return
        }

        val p = overlayProgress.coerceIn(0f, 1f)
        if (effect == DEFAULT || p < 0.0005f) {
            reset(page)
            return
        }

        val density = page.resources.displayMetrics.density
        page.cameraDistance = w * CAMERA_DISTANCE_MULTIPLIER * density
        page.translationX = 0f
        page.translationY = 0f
        page.scaleX = 1f
        page.scaleY = 1f
        page.rotation = 0f
        page.rotationY = 0f
        page.alpha = 1f

        when (effect) {
            DEPTH, STACK, ZOOM -> {
                page.pivotX = w * 0.5f
                page.pivotY = h * 0.5f
                val scale = 1f - 0.12f * p
                page.scaleX = scale
                page.scaleY = scale
            }
            CUBE_OUT -> {
                page.pivotX = 0f
                page.pivotY = h * 0.5f
                page.rotationY = 28f * p
            }
            CUBE_IN -> {
                page.pivotX = 0f
                page.pivotY = h * 0.5f
                page.rotationY = -28f * p
            }
            ACCORDION -> {
                page.pivotX = 0f
                page.pivotY = h * 0.5f
                page.scaleX = (1f - 0.45f * p).coerceAtLeast(0.55f)
            }
            WINDMILL -> {
                page.pivotX = w * 0.5f
                page.pivotY = h * 1.15f
                page.rotation = 12f * p
                val scale = 1f - 0.05f * p
                page.scaleX = scale
                page.scaleY = scale
            }
        }
    }
}
