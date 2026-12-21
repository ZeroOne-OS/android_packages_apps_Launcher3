/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.launcher3.settings.compose.screens

import android.content.ComponentName
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Feed
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwipeRight
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.qsb.QsbLayout
import com.android.launcher3.util.AppOpenStyle
import com.android.launcher3.util.DockStyle
import com.android.launcher3.util.FolderStyle
import com.android.launcher3.util.PageTransitionEffect
import com.android.launcher3.touch.HomeGestureActions
import com.android.launcher3.settings.compose.components.ChoiceItem
import com.android.launcher3.settings.compose.components.ChoiceList
import com.android.launcher3.settings.compose.components.ColorSettingRow
import com.android.launcher3.settings.compose.components.CompactChoiceGrid
import com.android.launcher3.settings.compose.components.NavRow
import com.android.launcher3.settings.compose.components.ScreenScaffold
import com.android.launcher3.settings.compose.components.SettingSlider
import com.android.launcher3.settings.compose.components.SettingSwitch
import com.android.launcher3.settings.compose.components.SettingsCard
import com.android.launcher3.settings.compose.data.rememberBooleanPref
import com.android.launcher3.settings.compose.data.rememberIntPref
import com.android.launcher3.settings.compose.data.rememberStringPref
import com.android.systemui.shared.system.BlurUtils

private const val OMNIJAWS_PACKAGE = "org.omnirom.omnijaws"

@Composable
fun HomeScreenSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // Feed, dock search and its options only work with Google installed as a system app.
    val gsaEnabled = remember { Utilities.isGSAEnabled(context) }
    val weatherIntent = remember {
        Intent(Intent.ACTION_MAIN).setComponent(
            ComponentName(OMNIJAWS_PACKAGE, "$OMNIJAWS_PACKAGE.SettingsActivity")
        ).takeIf { intent ->
            val info = context.packageManager.resolveActivity(intent, 0)?.activityInfo
            info != null && info.exported
        }
    }

    var lockLayout by rememberBooleanPref("pref_workspace_lock", false)
    var fixedLandscape by rememberBooleanPref("pref_fixed_landscape_mode", false)
    var addIconToHome by rememberBooleanPref("pref_add_icon_to_home", true)
    var showStatusBar by rememberBooleanPref("pref_show_statusbar", true)
    var darkStatusBar by rememberBooleanPref("pref_dark_status_bar", false)
    var topShadow by rememberBooleanPref("pref_show_top_shadow", true)
    var desktopLabels by rememberBooleanPref("pref_desktop_show_labels", true)
    var autoHideDots by rememberBooleanPref("pref_auto_hide_dots", true)
    val drawerStyle by rememberStringPref("pref_app_drawer_style", "normal")
    val iosDrawer = drawerStyle == "ios"

    var sleepGesture by rememberBooleanPref("pref_sleep_gesture", true)
    var sleepGestureHaptic by rememberBooleanPref("pref_sleep_gesture_haptic", true)
    var doubleTapAction by rememberStringPref("pref_double_tap_action", "sleep")
    var pinchAction by rememberStringPref("pref_pinch_action", "none")
    var iconTapHaptic by rememberBooleanPref("pref_icon_tap_haptic", true)
    var drawerOpenHaptic by rememberBooleanPref("pref_drawer_open_haptic", true)

    var wallpaperCarousel by rememberBooleanPref("pref_wallpaper_carousel", true)
    var carouselLockscreen by rememberBooleanPref("pref_wallpaper_carousel_lockscreen", true)
    var wallpaperScrolling by rememberBooleanPref("pref_allow_wallpaper_scrolling", false)
    var wallpaperZooming by rememberBooleanPref("pref_allow_wallpaper_zooming", true)
    var shortParallax by rememberBooleanPref("pref_short_parallax", false)
    var singlePageCenter by rememberBooleanPref("pref_single_page_center", false)

    var quickspace by rememberBooleanPref("pref_quickspace", true)
    var quickspaceAlt by rememberBooleanPref("pref_quickspace_alt", false)
    var quickspaceClock by rememberBooleanPref("pref_quickspace_clock", true)
    var quickspaceClockColor by rememberIntPref("pref_quickspace_clock_color", 0xFFFF0000.toInt())
    var quickspacePsa by rememberBooleanPref("pref_quickspace_psonality", true)
    var quickspaceNowPlaying by rememberBooleanPref("pref_quickspace_np", true)
    var quickspaceGoogle by rememberBooleanPref("pref_quickspace_google", true)
    var weather by rememberBooleanPref("pref_quickspace_weather", true)
    var weatherCity by rememberBooleanPref("pref_quickspace_weather_city", false)
    var weatherText by rememberBooleanPref("pref_quickspace_weather_text", true)

    var minusOne by rememberBooleanPref("pref_enable_minus_one", true)
    var dockSearch by rememberBooleanPref("pref_dock_search", true)
    var dockSearchLauncher by rememberBooleanPref(
        QsbLayout.PREF_DOCK_SEARCH_LAUNCHER,
        QsbLayout.PREF_DOCK_SEARCH_LAUNCHER_DEFAULT,
    )
    var qsbOpacity by rememberIntPref("pref_qsb_outer_opacity", 50)
    var qsbSpace by rememberIntPref("pref_hotseat_qsb_space", 22)
    var musicSearch by rememberBooleanPref("pref_dock_music_search", false)
    var dockTheme by rememberBooleanPref("pref_dock_theme", false)
    var dockStyle by rememberStringPref("pref_dock_style", DockStyle.DEFAULT)
    val isPillDock = DockStyle.isPill(dockStyle)
    var dockBlurIntensity by rememberIntPref(
        "pref_dock_blur_intensity",
        DockStyle.DEFAULT_BLUR_INTENSITY
    )
    var dockCornerRadius by rememberIntPref("pref_dock_corner_radius", 100)
    var labelPillBackdrop by rememberBooleanPref("pref_label_pill_backdrop", false)
    val blurSupported = remember { BlurUtils.supportsBlursOnWindows() }
    var realtimeHomeBlur by rememberBooleanPref("pref_realtime_home_blur", false)
    var hotseatBg by rememberBooleanPref("pref_show_hotseat_bg", false)
    var hotseatOpacity by rememberIntPref("pref_hotseat_opacity", 40)
    var folderStyle by rememberStringPref("pref_folder_style", FolderStyle.DEFAULT)
    val isStyledFolder = FolderStyle.isStyled(folderStyle)
    var folderBlurIntensity by rememberIntPref(
        "pref_folder_blur_intensity",
        FolderStyle.DEFAULT_BLUR_INTENSITY
    )
    var folderOpacity by rememberIntPref("pref_folder_opacity", FolderStyle.DEFAULT_OPACITY)
    var pageTransitionEffect by rememberStringPref(
        "pref_page_transition_effect",
        PageTransitionEffect.DEFAULT
    )
    val hubAppOpenIndex = remember {
        runCatching {
            android.provider.Settings.System.getInt(context.contentResolver, "zeroone_anim_app_open", 0)
        }.getOrDefault(0)
    }
    var appOpenStyle by rememberStringPref(
        "pref_app_open_style",
        AppOpenStyle.DEFAULT
    )
    val effectiveAppOpenStyle = when (hubAppOpenIndex) {
        1 -> AppOpenStyle.COLOROS
        2 -> AppOpenStyle.IOS
        3 -> AppOpenStyle.HYPEROS
        4 -> AppOpenStyle.ONEUI
        0 -> appOpenStyle
        else -> appOpenStyle
    }
    var displayedAppOpenStyle by remember(effectiveAppOpenStyle) {
        mutableStateOf(effectiveAppOpenStyle)
    }

    val appOpenStyleChoices = listOf(
        ChoiceItem(
            value = AppOpenStyle.DEFAULT,
            title = stringResource(R.string.zl_app_open_default),
            summary = stringResource(R.string.zl_app_open_default_summary),
            icon = Icons.Rounded.OpenInFull
        ),
        ChoiceItem(
            value = AppOpenStyle.COLOROS,
            title = stringResource(R.string.zl_app_open_coloros),
            summary = stringResource(R.string.zl_app_open_coloros_summary),
            icon = Icons.Rounded.AutoAwesome
        ),
        ChoiceItem(
            value = AppOpenStyle.IOS,
            title = stringResource(R.string.zl_app_open_ios),
            summary = stringResource(R.string.zl_app_open_ios_summary),
            icon = Icons.Rounded.PhoneIphone
        ),
        ChoiceItem(
            value = AppOpenStyle.HYPEROS,
            title = stringResource(R.string.zl_app_open_hyperos),
            summary = stringResource(R.string.zl_app_open_hyperos_summary),
            icon = Icons.Rounded.RocketLaunch
        ),
        ChoiceItem(
            value = AppOpenStyle.ONEUI,
            title = stringResource(R.string.zl_app_open_oneui),
            summary = stringResource(R.string.zl_app_open_oneui_summary),
            icon = Icons.Rounded.Speed
        ),
        ChoiceItem(
            value = AppOpenStyle.TURBO,
            title = stringResource(R.string.zl_app_open_turbo),
            summary = stringResource(R.string.zl_app_open_turbo_summary),
            icon = Icons.Rounded.Bolt
        )
    )

    val pageTransitionChoices = listOf(
        ChoiceItem(
            value = PageTransitionEffect.DEFAULT,
            title = stringResource(R.string.zl_page_effect_default),
            summary = stringResource(R.string.zl_page_effect_default_summary),
            icon = Icons.Rounded.SwipeRight
        ),
        ChoiceItem(
            value = PageTransitionEffect.DEPTH,
            title = stringResource(R.string.zl_page_effect_depth),
            summary = stringResource(R.string.zl_page_effect_depth_summary),
            icon = Icons.Rounded.Layers
        ),
        ChoiceItem(
            value = PageTransitionEffect.CUBE_OUT,
            title = stringResource(R.string.zl_page_effect_cube_out),
            summary = stringResource(R.string.zl_page_effect_cube_out_summary),
            icon = Icons.Rounded.ViewInAr
        ),
        ChoiceItem(
            value = PageTransitionEffect.CUBE_IN,
            title = stringResource(R.string.zl_page_effect_cube_in),
            summary = stringResource(R.string.zl_page_effect_cube_in_summary),
            icon = Icons.Rounded.ViewCarousel
        ),
        ChoiceItem(
            value = PageTransitionEffect.STACK,
            title = stringResource(R.string.zl_page_effect_stack),
            summary = stringResource(R.string.zl_page_effect_stack_summary),
            icon = Icons.Rounded.FilterNone
        ),
        ChoiceItem(
            value = PageTransitionEffect.ZOOM,
            title = stringResource(R.string.zl_page_effect_zoom),
            summary = stringResource(R.string.zl_page_effect_zoom_summary),
            icon = Icons.Rounded.ZoomOutMap
        ),
        ChoiceItem(
            value = PageTransitionEffect.ACCORDION,
            title = stringResource(R.string.zl_page_effect_accordion),
            summary = stringResource(R.string.zl_page_effect_accordion_summary),
            icon = Icons.Rounded.CompareArrows
        ),
        ChoiceItem(
            value = PageTransitionEffect.WINDMILL,
            title = stringResource(R.string.zl_page_effect_windmill),
            summary = stringResource(R.string.zl_page_effect_windmill_summary),
            icon = Icons.Rounded.RotateRight
        )
    )

    val dockStyleChoices = listOf(
        ChoiceItem(
            value = DockStyle.DEFAULT,
            title = stringResource(R.string.zl_home_dock_style_default),
            summary = stringResource(R.string.zl_home_dock_style_default_summary),
            icon = Icons.Rounded.Dashboard
        ),
        ChoiceItem(
            value = DockStyle.GLASS,
            title = stringResource(R.string.zl_home_dock_style_glass),
            summary = stringResource(R.string.zl_home_dock_style_glass_summary),
            icon = Icons.Rounded.Layers
        ),
        ChoiceItem(
            value = DockStyle.BLUR,
            title = stringResource(R.string.zl_home_dock_style_blur),
            summary = stringResource(R.string.zl_home_dock_style_blur_summary),
            icon = Icons.Rounded.BlurOn
        )
    )

    val folderStyleChoices = listOf(
        ChoiceItem(
            value = FolderStyle.DEFAULT,
            title = stringResource(R.string.zl_home_folder_style_default),
            summary = stringResource(R.string.zl_home_folder_style_default_summary),
            icon = Icons.Rounded.Folder
        ),
        ChoiceItem(
            value = FolderStyle.GLASS,
            title = stringResource(R.string.zl_home_folder_style_glass),
            summary = stringResource(R.string.zl_home_folder_style_glass_summary),
            icon = Icons.Rounded.Layers
        ),
        ChoiceItem(
            value = FolderStyle.BLUR,
            title = stringResource(R.string.zl_home_folder_style_blur),
            summary = stringResource(R.string.zl_home_folder_style_blur_summary),
            icon = Icons.Rounded.BlurOn
        ),
        ChoiceItem(
            value = FolderStyle.HYPER_OS,
            title = stringResource(R.string.zl_home_folder_style_hyperos),
            summary = stringResource(R.string.zl_home_folder_style_hyperos_summary),
            icon = Icons.Rounded.GridView
        )
    )

    val notSystemSummary = stringResource(R.string.google_app_not_system_summary)

    ScreenScaffold(
        title = stringResource(R.string.zl_settings_homescreen),
        onBack = onBack
    ) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SettingsCard(
                title = stringResource(R.string.zl_home_desktop_layout),
                icon = Icons.Rounded.Dashboard
            ) {
                SettingSwitch(
                    title = stringResource(R.string.zl_home_lock_layout),
                    subtitle = stringResource(R.string.zl_home_lock_layout_summary),
                    checked = lockLayout,
                    onCheckedChange = { lockLayout = it },
                    icon = Icons.Rounded.Lock
                )
                // AOSP's fixed landscape mode: its own 8 x 3 grid, and the portrait grid comes
                // back when it is turned off (InvariantDeviceProfile keeps its name)
                SettingSwitch(
                    title = stringResource(R.string.landscape_mode_title),
                    subtitle = stringResource(R.string.zl_home_landscape_summary),
                    checked = fixedLandscape,
                    onCheckedChange = { fixedLandscape = it },
                    icon = Icons.Rounded.ScreenRotation
                )
                SettingSwitch(
                    title = stringResource(R.string.auto_add_shortcuts_label),
                    subtitle = stringResource(
                        if (iosDrawer) R.string.auto_add_shortcuts_forced_ios_summary
                        else R.string.auto_add_shortcuts_description
                    ),
                    checked = addIconToHome || iosDrawer,
                    onCheckedChange = { addIconToHome = it },
                    enabled = !iosDrawer
                )
                SettingSwitch(
                    title = stringResource(R.string.zl_home_status_bar),
                    subtitle = stringResource(R.string.zl_home_status_bar_summary),
                    checked = showStatusBar,
                    onCheckedChange = { showStatusBar = it },
                    icon = Icons.Rounded.Visibility
                )
                SettingSwitch(
                    title = stringResource(R.string.zl_home_dark_status_bar),
                    subtitle = stringResource(R.string.zl_home_dark_status_bar_summary),
                    checked = darkStatusBar,
                    onCheckedChange = { darkStatusBar = it },
                    enabled = showStatusBar
                )
                SettingSwitch(
                    title = stringResource(R.string.show_top_shadow),
                    subtitle = null,
                    checked = topShadow,
                    onCheckedChange = { topShadow = it }
                )
                SettingSwitch(
                    title = stringResource(R.string.zl_home_icon_labels),
                    subtitle = stringResource(R.string.zl_home_icon_labels_summary),
                    checked = desktopLabels,
                    onCheckedChange = { desktopLabels = it }
                )
                SettingSwitch(
                    title = stringResource(R.string.zl_home_label_pill),
                    subtitle = stringResource(R.string.zl_home_label_pill_summary),
                    checked = labelPillBackdrop,
                    onCheckedChange = { labelPillBackdrop = it },
                    enabled = desktopLabels
                )
                SettingSwitch(
                    title = stringResource(R.string.auto_hide_dots),
                    subtitle = stringResource(R.string.auto_hide_dots_summary),
                    checked = autoHideDots,
                    onCheckedChange = { autoHideDots = it }
                )
            }

            SettingsCard(
                title = stringResource(R.string.zl_home_page_transition),
                icon = Icons.Rounded.Animation
            ) {
                CompactChoiceGrid(
                    choices = pageTransitionChoices,
                    selected = pageTransitionEffect,
                    onSelect = { pageTransitionEffect = it }
                )
            }

            SettingsCard(
                title = stringResource(R.string.zl_home_app_open_style),
                icon = Icons.Rounded.OpenInFull
            ) {
                CompactChoiceGrid(
                    choices = appOpenStyleChoices,
                    selected = displayedAppOpenStyle,
                    onSelect = { chosen ->
                        displayedAppOpenStyle = chosen
                        appOpenStyle = chosen
                        val hubIdx = when (chosen) {
                            AppOpenStyle.COLOROS -> 1
                            AppOpenStyle.IOS -> 2
                            AppOpenStyle.HYPEROS -> 3
                            AppOpenStyle.ONEUI -> 4
                            else -> 0
                        }
                        runCatching {
                            android.provider.Settings.System.putInt(
                                context.contentResolver,
                                "zeroone_anim_app_open",
                                hubIdx
                            )
                            android.provider.Settings.System.putInt(
                                context.contentResolver,
                                "zeroone_anim_app_close",
                                hubIdx
                            )
                        }
                    }
                )
                SettingSwitch(
                    title = stringResource(R.string.zl_home_app_open_wallpaper_zoom),
                    subtitle = stringResource(R.string.zl_home_app_open_wallpaper_zoom_summary),
                    checked = wallpaperZooming,
                    onCheckedChange = { wallpaperZooming = it },
                    icon = Icons.Rounded.Wallpaper
                )
            }

            SettingsCard(
                title = stringResource(R.string.zl_home_gestures),
                icon = Icons.Rounded.TouchApp
            ) {
                SettingSwitch(
                    title = stringResource(R.string.zl_gesture_double_tap),
                    subtitle = stringResource(R.string.zl_home_double_tap_summary),
                    checked = sleepGesture,
                    onCheckedChange = { sleepGesture = it }
                )
                ChoiceList(
                    choices = homeGestureChoices(withNone = false, withDrawer = !iosDrawer),
                    selected = doubleTapAction,
                    onSelect = { doubleTapAction = it },
                    enabled = sleepGesture
                )
                SettingSwitch(
                    title = stringResource(R.string.zl_home_double_tap_haptic),
                    subtitle = stringResource(R.string.zl_home_double_tap_haptic_summary),
                    checked = sleepGestureHaptic,
                    onCheckedChange = { sleepGestureHaptic = it },
                    enabled = sleepGesture
                )
                SettingSwitch(
                    title = stringResource(R.string.zl_home_icon_tap_haptic),
                    subtitle = stringResource(R.string.zl_home_icon_tap_haptic_summary),
                    checked = iconTapHaptic,
                    onCheckedChange = { iconTapHaptic = it }
                )
                SettingSwitch(
                    title = stringResource(R.string.zl_drawer_open_haptic_title),
                    subtitle = stringResource(R.string.zl_drawer_open_haptic_summary),
                    checked = drawerOpenHaptic,
                    onCheckedChange = { drawerOpenHaptic = it }
                )
            }

            SettingsCard(
                title = stringResource(R.string.zl_home_pinch_in),
                icon = Icons.Rounded.TouchApp
            ) {
                ChoiceList(
                    choices = homeGestureChoices(withNone = true, withDrawer = !iosDrawer),
                    selected = pinchAction,
                    onSelect = { pinchAction = it }
                )
            }

            SettingsCard(
                title = stringResource(R.string.zl_home_wallpaper),
                icon = Icons.Rounded.Wallpaper
            ) {
                SettingSwitch(
                    title = stringResource(R.string.wallpaper_carousel_title),
                    subtitle = stringResource(R.string.wallpaper_carousel_summary),
                    checked = wallpaperCarousel,
                    onCheckedChange = { wallpaperCarousel = it }
                )
                SettingSwitch(
                    title = stringResource(R.string.wallpaper_carousel_lockscreen_title),
                    subtitle = stringResource(R.string.wallpaper_carousel_lockscreen_summary),
                    checked = carouselLockscreen,
                    onCheckedChange = { carouselLockscreen = it },
                    enabled = wallpaperCarousel
                )
                SettingSwitch(
                    title = stringResource(R.string.allow_wallpaper_scrolling),
                    subtitle = stringResource(R.string.allow_wallpaper_scrolling_summary),
                    checked = wallpaperScrolling,
                    onCheckedChange = { wallpaperScrolling = it }
                )
                SettingSwitch(
                    title = stringResource(R.string.allow_wallpaper_zooming),
                    subtitle = stringResource(R.string.allow_wallpaper_zooming_summary),
                    checked = wallpaperZooming,
                    onCheckedChange = { wallpaperZooming = it }
                )
                SettingSwitch(
                    title = stringResource(R.string.short_parallax_title),
                    subtitle = stringResource(R.string.short_parallax_summary),
                    checked = shortParallax,
                    onCheckedChange = { shortParallax = it }
                )
                SettingSwitch(
                    title = stringResource(R.string.single_page_center_title),
                    subtitle = stringResource(R.string.single_page_center_summary),
                    checked = singlePageCenter,
                    onCheckedChange = { singlePageCenter = it }
                )
            }

            SettingsCard(
                title = stringResource(R.string.quickspace_category_title),
                icon = Icons.Rounded.ViewDay
            ) {
                SettingSwitch(
                    title = stringResource(R.string.show_quickspace_title),
                    subtitle = stringResource(R.string.show_quickspace_summary),
                    checked = quickspace,
                    onCheckedChange = { quickspace = it }
                )
                SettingSwitch(
                    title = stringResource(R.string.quickspace_alternate_style_title),
                    subtitle = stringResource(R.string.quickspace_alternate_style_summary),
                    checked = quickspaceAlt,
                    onCheckedChange = { quickspaceAlt = it },
                    enabled = quickspace
                )
                SettingSwitch(
                    title = stringResource(R.string.quickspace_clock_title),
                    subtitle = stringResource(R.string.quickspace_clock_summary),
                    checked = quickspaceClock,
                    onCheckedChange = { quickspaceClock = it },
                    enabled = quickspace
                )
                ColorSettingRow(
                    title = stringResource(R.string.quickspace_clock_color_title),
                    subtitle = stringResource(R.string.quickspace_clock_color_summary),
                    color = quickspaceClockColor,
                    onColorChange = { quickspaceClockColor = it },
                    enabled = quickspace && quickspaceClock
                )
                SettingSwitch(
                    title = stringResource(R.string.quickspace_psa_title),
                    subtitle = stringResource(R.string.quickspace_psa_summary),
                    checked = quickspacePsa,
                    onCheckedChange = { quickspacePsa = it },
                    enabled = quickspace
                )
                SettingSwitch(
                    title = stringResource(R.string.quickspace_now_playing_title),
                    subtitle = stringResource(R.string.quickspace_now_playing_summary),
                    checked = quickspaceNowPlaying,
                    onCheckedChange = { quickspaceNowPlaying = it },
                    enabled = quickspace
                )
                SettingSwitch(
                    title = stringResource(R.string.zl_home_glance_google),
                    subtitle = stringResource(R.string.zl_home_glance_google_summary),
                    checked = quickspaceGoogle,
                    onCheckedChange = { quickspaceGoogle = it },
                    enabled = quickspace
                )
                weatherIntent?.let { intent ->
                    NavRow(
                        title = stringResource(R.string.weather_settings_title),
                        summary = stringResource(R.string.weather_settings_summary),
                        icon = Icons.Rounded.Cloud,
                        onClick = { runCatching { context.startActivity(intent) } }
                    )
                }
                SettingSwitch(
                    title = stringResource(R.string.quick_event_ambient_weather_title),
                    subtitle = stringResource(R.string.quick_event_ambient_weather_summary),
                    checked = weather,
                    onCheckedChange = { weather = it },
                    enabled = quickspace,
                    icon = Icons.Rounded.WbSunny
                )
                SettingSwitch(
                    title = stringResource(R.string.quick_event_weather_city_title),
                    subtitle = stringResource(R.string.quick_event_weather_city_summary),
                    checked = weatherCity,
                    onCheckedChange = { weatherCity = it },
                    enabled = quickspace && weather
                )
                SettingSwitch(
                    title = stringResource(R.string.quick_event_weather_text_title),
                    subtitle = stringResource(R.string.quick_event_weather_text_summary),
                    checked = weatherText,
                    onCheckedChange = { weatherText = it },
                    enabled = quickspace && weather
                )
            }

            SettingsCard(
                title = stringResource(R.string.zl_home_search_feed),
                icon = Icons.Rounded.Search
            ) {
                SettingSwitch(
                    title = stringResource(R.string.zl_home_google_feed),
                    subtitle = if (gsaEnabled) stringResource(R.string.zl_home_google_feed_summary)
                    else notSystemSummary,
                    checked = minusOne,
                    onCheckedChange = { minusOne = it },
                    enabled = gsaEnabled,
                    icon = Icons.Rounded.Feed
                )
                SettingSwitch(
                    title = stringResource(R.string.zl_home_dock_search),
                    subtitle = if (gsaEnabled) stringResource(R.string.zl_home_dock_search_summary)
                    else notSystemSummary,
                    checked = dockSearch,
                    onCheckedChange = { dockSearch = it },
                    enabled = gsaEnabled
                )
                SettingSwitch(
                    title = stringResource(R.string.zl_home_search_opens_drawer),
                    subtitle = stringResource(
                        if (iosDrawer) R.string.zl_home_search_opens_drawer_ios
                        else if (dockSearchLauncher) R.string.zl_home_search_opens_drawer_on
                        else R.string.zl_home_search_opens_drawer_off
                    ),
                    checked = dockSearchLauncher && !iosDrawer,
                    onCheckedChange = { dockSearchLauncher = it },
                    enabled = dockSearch && !iosDrawer
                )
                SettingSlider(
                    title = stringResource(R.string.zl_home_search_opacity),
                    value = qsbOpacity,
                    min = 0,
                    max = 100,
                    step = 5,
                    unit = "%",
                    onValueChange = { qsbOpacity = it },
                    enabled = dockSearch && !isPillDock
                )
                SettingSlider(
                    title = stringResource(R.string.hotseat_qsb_space_title),
                    value = qsbSpace,
                    min = 10,
                    max = 100,
                    onValueChange = { qsbSpace = it },
                    enabled = dockSearch
                )
                SettingSwitch(
                    title = stringResource(R.string.zl_home_music_search),
                    subtitle = stringResource(R.string.zl_home_music_search_summary),
                    checked = musicSearch,
                    onCheckedChange = { musicSearch = it },
                    enabled = gsaEnabled && dockSearch && !isPillDock
                )
                SettingSwitch(
                    title = stringResource(R.string.dock_theme_title),
                    subtitle = stringResource(R.string.dock_theme_summary),
                    checked = dockTheme,
                    onCheckedChange = { dockTheme = it },
                    enabled = gsaEnabled && !isPillDock
                )
            }

            SettingsCard(
                title = stringResource(R.string.zl_home_dock),
                icon = Icons.Rounded.Dashboard
            ) {
                ChoiceList(
                    choices = dockStyleChoices,
                    selected = dockStyle,
                    onSelect = { dockStyle = it }
                )
                if (blurSupported) {
                    SettingSlider(
                        title = stringResource(R.string.zl_home_dock_blur_intensity),
                        value = dockBlurIntensity,
                        min = 0,
                        max = DockStyle.MAX_BLUR_INTENSITY,
                        step = 5,
                        unit = "%",
                        onValueChange = { dockBlurIntensity = it },
                        enabled = isPillDock
                    )
                }
                SettingSlider(
                    title = stringResource(R.string.zl_home_dock_corner_radius),
                    value = dockCornerRadius,
                    min = 0,
                    max = 100,
                    step = 5,
                    unit = "%",
                    onValueChange = { dockCornerRadius = it },
                    enabled = isPillDock
                )
                SettingSwitch(
                    title = stringResource(R.string.hotseat_bg_title),
                    subtitle = stringResource(R.string.hotseat_bg_summary),
                    checked = hotseatBg,
                    onCheckedChange = { hotseatBg = it },
                    enabled = !isPillDock
                )
                SettingSlider(
                    title = stringResource(R.string.background_opacity_title),
                    value = hotseatOpacity,
                    min = 0,
                    max = 100,
                    step = 5,
                    unit = "%",
                    onValueChange = { hotseatOpacity = it },
                    enabled = hotseatBg || isPillDock
                )
            }

            SettingsCard(
                title = stringResource(R.string.zl_home_folder),
                icon = Icons.Rounded.Folder
            ) {
                ChoiceList(
                    choices = folderStyleChoices,
                    selected = folderStyle,
                    onSelect = { folderStyle = it }
                )
                if (blurSupported) {
                    SettingSlider(
                        title = stringResource(R.string.zl_home_folder_blur_intensity),
                        value = folderBlurIntensity,
                        min = 0,
                        max = FolderStyle.MAX_BLUR_INTENSITY,
                        step = 5,
                        unit = "%",
                        onValueChange = { folderBlurIntensity = it },
                        enabled = isStyledFolder
                    )
                }
                SettingSlider(
                    title = stringResource(R.string.background_opacity_title),
                    value = folderOpacity,
                    min = 0,
                    max = 100,
                    step = 5,
                    unit = "%",
                    onValueChange = { folderOpacity = it },
                    enabled = isStyledFolder
                )
            }

            if (blurSupported) {
                SettingsCard(
                    title = stringResource(R.string.zl_home_blur_engine_category),
                    icon = Icons.Rounded.BlurOn
                ) {
                    SettingSwitch(
                        title = stringResource(R.string.zl_home_realtime_blur_title),
                        subtitle = stringResource(R.string.zl_home_realtime_blur_summary),
                        checked = realtimeHomeBlur,
                        onCheckedChange = { realtimeHomeBlur = it },
                        icon = Icons.Rounded.BlurOn
                    )
                }
            }
        }
    }
}

/** The name of a HomeGestureActions action, for the settings. */
@StringRes
internal fun homeGestureLabel(action: String): Int = when (action) {
    HomeGestureActions.NONE -> R.string.zl_gesture_none
    HomeGestureActions.NOTIFICATIONS -> R.string.zl_gesture_notifications
    HomeGestureActions.QUICK_SETTINGS -> R.string.zl_gesture_quick_settings
    HomeGestureActions.APP_DRAWER -> R.string.zl_gesture_app_drawer
    HomeGestureActions.RECENTS -> R.string.zl_gesture_recents
    else -> R.string.zl_gesture_sleep
}

/**
 * Actions of HomeGestureActions, for the double tap and the pinch. The iOS drawer style has no
 * app drawer to open, so [withDrawer] is false for it.
 */
@Composable
private fun homeGestureChoices(withNone: Boolean, withDrawer: Boolean): List<ChoiceItem<String>> {
    val choices = ArrayList<ChoiceItem<String>>()
    if (withNone) {
        choices.add(ChoiceItem(HomeGestureActions.NONE,
            stringResource(R.string.zl_gesture_none), icon = Icons.Rounded.Block))
    }
    choices.add(ChoiceItem(HomeGestureActions.SLEEP, stringResource(R.string.zl_gesture_sleep),
        stringResource(R.string.zl_gesture_sleep_summary), Icons.Rounded.Bedtime))
    choices.add(ChoiceItem(HomeGestureActions.NOTIFICATIONS,
        stringResource(R.string.zl_gesture_notifications), icon = Icons.Rounded.Notifications))
    choices.add(ChoiceItem(HomeGestureActions.QUICK_SETTINGS,
        stringResource(R.string.zl_gesture_quick_settings), icon = Icons.Rounded.Tune))
    if (withDrawer) {
        choices.add(ChoiceItem(HomeGestureActions.APP_DRAWER,
            stringResource(R.string.zl_gesture_app_drawer), icon = Icons.Rounded.Apps))
    }
    choices.add(ChoiceItem(HomeGestureActions.RECENTS,
        stringResource(R.string.zl_gesture_recents), icon = Icons.Rounded.Layers))
    return choices
}
