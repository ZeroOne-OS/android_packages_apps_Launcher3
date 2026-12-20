/*
 * Copyright (C) 2019 The Android Open Source Project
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
package com.android.quickstep.util;

import static com.android.systemui.shared.system.QuickStepContract.getWindowCornerRadius;
import static com.android.systemui.shared.system.QuickStepContract.supportsRoundedCornersOnWindows;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.Resources;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.TypedValue;

import com.android.launcher3.R;
import com.android.launcher3.util.Themes;

public class TaskCornerRadius {

    public static final String SETTING_CORNER_STYLE = "zeroone_recents_corner_style";
    public static final String SETTING_CORNER_RADIUS = "zeroone_recents_corner_radius";

    public static final int STYLE_SYSTEM = 0;
    public static final int STYLE_IOS = 1;
    public static final int STYLE_HYPEROS = 2;
    public static final int STYLE_ONEUI = 3;
    public static final int STYLE_PIXEL = 4;
    public static final int STYLE_COMPACT = 5;
    public static final int STYLE_SHARP = 6;
    public static final int STYLE_CUSTOM = 7;

    private static final Object sLock = new Object();
    private static volatile boolean sObserved = false;
    private static volatile int sStyle = STYLE_SYSTEM;
    private static volatile int sCustomRadiusDp = 24;
    private static volatile int sGeneration = 0;

    private static void ensureObserved(Context context) {
        if (sObserved || context == null) {
            return;
        }
        synchronized (sLock) {
            if (sObserved) {
                return;
            }
            final Context appCtx = context.getApplicationContext() != null
                    ? context.getApplicationContext()
                    : context;
            final ContentResolver cr = appCtx.getContentResolver();
            if (cr == null) {
                return;
            }
            readFromSettings(cr);
            try {
                final ContentObserver observer = new ContentObserver(
                        new Handler(Looper.getMainLooper())) {
                    @Override
                    public void onChange(boolean selfChange) {
                        readFromSettings(cr);
                    }
                };
                cr.registerContentObserver(
                        Settings.System.getUriFor(SETTING_CORNER_STYLE), false, observer);
                cr.registerContentObserver(
                        Settings.System.getUriFor(SETTING_CORNER_RADIUS), false, observer);
            } catch (Throwable ignored) {
                // Unit tests / mock contexts may not support ContentObserver registration.
            }
            sObserved = true;
        }
    }

    private static void readFromSettings(ContentResolver cr) {
        int style = STYLE_SYSTEM;
        int customDp = 24;
        try {
            style = Settings.System.getInt(cr, SETTING_CORNER_STYLE, STYLE_SYSTEM);
            customDp = Settings.System.getInt(cr, SETTING_CORNER_RADIUS, 24);
        } catch (Throwable ignored) {
        }
        if (style < STYLE_SYSTEM || style > STYLE_CUSTOM) {
            style = STYLE_SYSTEM;
        }
        if (customDp < 0) {
            customDp = 0;
        } else if (customDp > 48) {
            customDp = 48;
        }
        if (style != sStyle || customDp != sCustomRadiusDp) {
            sStyle = style;
            sCustomRadiusDp = customDp;
            sGeneration++;
        }
    }

    public static int getGeneration(Context context) {
        ensureObserved(context);
        return sGeneration;
    }

    private static float dpToPx(Resources resources, float dp) {
        DisplayMetrics dm = resources.getDisplayMetrics();
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, dm);
    }

    public static float get(Context context) {
        ensureObserved(context);
        Resources resources = context.getResources();
        if (!supportsRoundedCornersOnWindows(resources)) {
            return resources.getDimension(R.dimen.task_corner_radius_small);
        }

        final int style = sStyle;
        switch (style) {
            case STYLE_IOS: {
                // Concentric iOS App Switcher card radius proportional to screen corner curvature
                float windowRadius = getWindowCornerRadius(context);
                float minPx = dpToPx(resources, 32f);
                float maxPx = dpToPx(resources, 42f);
                float concentric = windowRadius > 0f ? windowRadius * 0.82f : dpToPx(resources, 36f);
                return Math.max(minPx, Math.min(maxPx, concentric));
            }
            case STYLE_HYPEROS:
                return dpToPx(resources, 26f);
            case STYLE_ONEUI:
                return dpToPx(resources, 22f);
            case STYLE_PIXEL:
                return dpToPx(resources, 18f);
            case STYLE_COMPACT:
                return dpToPx(resources, 10f);
            case STYLE_SHARP:
                return dpToPx(resources, 4f);
            case STYLE_CUSTOM:
                return dpToPx(resources, sCustomRadiusDp);
            case STYLE_SYSTEM:
            default: {
                float overriddenRadius =
                        resources.getDimension(R.dimen.task_corner_radius_override);
                return (overriddenRadius > 0)
                        ? overriddenRadius
                        : Themes.getDialogCornerRadius(context);
            }
        }
    }
}
