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

import android.graphics.Canvas
import android.view.View
import com.android.launcher3.dagger.ActivityContextSingleton
import com.android.launcher3.folder.Folder
import com.android.launcher3.graphics.PathWrapper
import javax.inject.Inject

/**
 * Helper class that creates and updates the blur drawable used for folders and the homescreen
 * popup.
 */
@ActivityContextSingleton
open class BlurBackgroundHelper
@Inject
constructor() {

    open fun prepareToOpenFolder(folder: Folder) {}

    open fun drawFolderBlur(canvas: Canvas, pathWrapper: PathWrapper?, view: View) {}

    open fun folderCloseComplete() {}

    open fun isBlurEnabled() = false

    open fun isFolderBlurEnabled() = isBlurEnabled()

    open fun isPopupBlurEnabled() = isBlurEnabled()

    open fun applyPopupBlurBackground(view: View) {}

    open fun getPopupBlurSurfaceColor(fallbackColor: Int) = fallbackColor

    /** Applies the glass or frosted-blur capsule background to a dock or compact search pill. */
    open fun applyDockPillBackground(view: View, style: String, cornerRadiusPx: Float) {
        view.background = DockStyle.createSurfaceDrawable(
            context = view.context,
            style = style,
            cornerRadiusPx = cornerRadiusPx,
            blurEnabled = false,
        )
    }

    /** Updates corner radius, effective alpha, and visibility of a dock/search pill background. */
    open fun updateDockPillBackground(
        view: View,
        style: String,
        cornerRadiusPx: Float,
        effectiveAlpha: Float,
        visible: Boolean,
    ) {
        DockStyle.updateSurfaceCornerRadius(view.background, cornerRadiusPx)
    }

    /**
     * Draws blur inside the closed folder's rounded-square bounds (either cached static wallpaper
     * blur or real-time SurfaceFlinger blur depending on user preference / live wallpaper).
     * Returns true if blur was drawn.
     */
    open fun drawClosedFolderWallpaperBlur(
        canvas: Canvas,
        host: View,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cornerRadiusPx: Float,
    ): Boolean = false

    /** Hides any real-time SurfaceFlinger blur region associated with a closed folder view. */
    open fun hideClosedFolderBlur(host: View) {}
}
