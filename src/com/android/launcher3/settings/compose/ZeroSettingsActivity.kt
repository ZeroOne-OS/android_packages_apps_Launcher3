/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.launcher3.settings.compose

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.SessionCommitReceiver
import com.android.launcher3.allapps.AppDrawerStyle
import com.android.launcher3.settings.compose.data.LayoutBackup
import com.android.launcher3.settings.compose.data.rememberBooleanPref
import com.android.launcher3.settings.compose.data.rememberIntPref
import com.android.launcher3.settings.compose.screens.AppDrawerSettingsScreen
import com.android.launcher3.settings.compose.screens.DrawerTabAppsScreen
import com.android.launcher3.settings.compose.screens.DrawerTabsScreen
import com.android.launcher3.settings.compose.screens.HomeScreenSettingsScreen
import com.android.launcher3.settings.compose.screens.HiddenAppsScreen
import com.android.launcher3.settings.compose.screens.HubScreen
import com.android.launcher3.settings.compose.screens.IconsSettingsScreen
import com.android.launcher3.settings.compose.screens.MiscSettingsScreen
import com.android.launcher3.settings.compose.screens.RecentsSettingsScreen
import com.android.launcher3.settings.compose.screens.SettingsSubscreen
import com.android.launcher3.settings.compose.screens.depth
import com.android.launcher3.settings.compose.screens.parent
import com.android.launcher3.settings.compose.theme.ZeroLauncherTheme

/**
 * Main Settings Activity for ZeroLauncher built on Material 3 Expressive & Jetpack Compose.
 * Adopts the Bento Grid modular design language from ZeroEngine on onyx.
 */
class ZeroSettingsActivity : ComponentActivity() {

    // Same side effects the legacy Settings* fragments ran on preference changes.
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        if (key == LauncherPrefs.APP_DRAWER_STYLE.sharedPrefKey &&
                AppDrawerStyle.isIos(AppDrawerStyle.get(this))) {
            // The iOS drawer only lives on the home screen, so new apps must land there.
            prefs.edit().putBoolean(SessionCommitReceiver.ADD_ICON_PREFERENCE_KEY, true).apply()
        }
        when (key) {
            in RESTART_KEYS ->
                LauncherAppState.INSTANCE.executeIfCreated { it.setNeedsRestart() }
            LauncherPrefs.DRAWER_LIST.sharedPrefKey ->
                try {
                    LauncherAppState.getInstance(this).model.rebindCallbacks("drawerListChanged")
                } catch (_: Exception) {
                    LauncherAppState.INSTANCE.executeIfCreated { it.setNeedsRestart() }
                }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LauncherPrefs.getPrefs(this).registerOnSharedPreferenceChangeListener(prefListener)

        val initialScreen = parseInitialScreen(intent?.getStringExtra("root_key"))

        setContent {
            ZeroLauncherTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    ZeroSettingsApp(
                        initialScreen = initialScreen,
                        onFinish = { finish() }
                    )
                }
            }
        }
    }

    @Deprecated("The file pickers of LayoutBackup use startActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!LayoutBackup.onActivityResult(this, requestCode, resultCode, data)) {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        LauncherPrefs.getPrefs(this).unregisterOnSharedPreferenceChangeListener(prefListener)
    }

    private fun parseInitialScreen(rootKey: String?): SettingsSubscreen {
        return when (rootKey?.lowercase()) {
            "home_screen", "homescreen" -> SettingsSubscreen.HOMESCREEN
            "icons", "theming" -> SettingsSubscreen.ICONS
            "app_drawer", "drawer" -> SettingsSubscreen.APP_DRAWER
            "recents", "overview" -> SettingsSubscreen.RECENTS
            "misc", "miscellaneous" -> SettingsSubscreen.MISC
            "hidden_apps" -> SettingsSubscreen.HIDDEN_APPS
            "drawer_tabs" -> SettingsSubscreen.DRAWER_TABS
            else -> SettingsSubscreen.HUB
        }
    }

    private companion object {
        val RESTART_KEYS = setOf(
            // SettingsHomescreen
            LauncherPrefs.SHOW_HOTSEAT_BG,
            LauncherPrefs.DOCK_STYLE,
            LauncherPrefs.DOCK_BLUR_INTENSITY,
            LauncherPrefs.DOCK_CORNER_RADIUS,
            LauncherPrefs.LABEL_PILL_BACKDROP,
            LauncherPrefs.HOTSEAT_OPACITY,
            LauncherPrefs.FOLDER_STYLE,
            LauncherPrefs.FOLDER_BLUR_INTENSITY,
            LauncherPrefs.FOLDER_OPACITY,
            LauncherPrefs.DOCK_SEARCH,
            LauncherPrefs.DOCK_THEME,
            LauncherPrefs.DOCK_MUSIC_SEARCH,
            LauncherPrefs.HOTSEAT_QSB_SPACE,
            LauncherPrefs.SHOW_STATUS_BAR,
            LauncherPrefs.SHORT_PARALLAX,
            LauncherPrefs.SINGLE_PAGE_CENTER,
            LauncherPrefs.DARK_STATUS_BAR,
            LauncherPrefs.SHOW_QUICKSPACE,
            LauncherPrefs.SHOW_QUICKSPACE_ALT,
            LauncherPrefs.SHOW_QUICKSPACE_CLOCK,
            LauncherPrefs.QUICKSPACE_CLOCK_COLOR,
            LauncherPrefs.SHOW_QUICKSPACE_PSONALITY,
            LauncherPrefs.SHOW_QUICKSPACE_NOWPLAYING,
            LauncherPrefs.SHOW_QUICKSPACE_GOOGLE,
            LauncherPrefs.SHOW_QUICKSPACE_WEATHER,
            LauncherPrefs.SHOW_QUICKSPACE_WEATHER_CITY,
            LauncherPrefs.SHOW_QUICKSPACE_WEATHER_TEXT,
            LauncherPrefs.AUTO_HIDE_DOTS,
            // SettingsAppDrawer
            LauncherPrefs.ALL_APPS_SEARCH_PLACEMENT,
            LauncherPrefs.DRAWER_SCROLLBAR,
            LauncherPrefs.DRAWER_SEARCH,
            LauncherPrefs.ALL_APPS_DARK_TEXT,
            LauncherPrefs.APP_DRAWER_STYLE,
            LauncherPrefs.APP_DRAWER_SORT_MODE,
            LauncherPrefs.APP_DRAWER_CUSTOM_COLOR_ENABLED,
            LauncherPrefs.APP_DRAWER_CUSTOM_COLOR_LIGHT,
            LauncherPrefs.APP_DRAWER_CUSTOM_COLOR_DARK,
            // SettingsRecents
            LauncherPrefs.RECENTS_MEMINFO,
            // SettingsMisc
            LauncherPrefs.BLUR_DEPTH,
            // Edge effects and the page scroller are created with the views. The motion style and
            // response live there too, because the page snap duration is baked into the scroller
            // when the workspace is constructed; everything else that reads them does so live.
            LauncherPrefs.MOTION_STYLE,
            LauncherPrefs.MOTION_RESPONSE,
            LauncherPrefs.BOUNCY_ANIMATIONS,
            LauncherPrefs.BOUNCY_STRENGTH,
            LauncherPrefs.BOUNCY_SPEED,
        ).map { it.sharedPrefKey }.toSet()
    }
}

@Composable
fun ZeroSettingsApp(
    initialScreen: SettingsSubscreen,
    onFinish: () -> Unit
) {
    var currentScreen by remember { mutableStateOf(initialScreen) }
    // Kept here, not in the hub, so it is still there after opening a result and coming back
    var searchQuery by remember { mutableStateOf("") }
    // The drawer tab DRAWER_TAB_APPS shows
    var editingTabId by remember { mutableStateOf("") }
    val bouncy by rememberBooleanPref("pref_bouncy_animations", false)
    val bouncyStrength by rememberIntPref("pref_bouncy_strength", 100)
    val bouncySpeed by rememberIntPref("pref_bouncy_speed", 100)
    // Mirrors BouncyAnimations, read live so the sliders preview on this screen.
    val speed = bouncySpeed / 100f
    val slideSpec = spring(
        dampingRatio = if (bouncy) (1f - 0.3f * bouncyStrength / 100f).coerceIn(0.4f, 1f)
        else Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow * if (bouncy) speed * speed else 1f,
        visibilityThreshold = IntOffset.VisibilityThreshold
    )

    BackHandler {
        if (currentScreen != SettingsSubscreen.HUB) {
            currentScreen = currentScreen.parent
        } else if (searchQuery.isNotEmpty()) {
            searchQuery = ""
        } else {
            onFinish()
        }
    }

    AnimatedContent(
        targetState = currentScreen,
        transitionSpec = {
            if (targetState.depth > initialState.depth) {
                // Navigate forward
                (slideInHorizontally(slideSpec) { width -> width / 3 } + fadeIn())
                    .togetherWith(slideOutHorizontally(slideSpec) { width -> -width / 3 } + fadeOut())
            } else {
                // Navigate back
                (slideInHorizontally(slideSpec) { width -> -width / 3 } + fadeIn())
                    .togetherWith(slideOutHorizontally(slideSpec) { width -> width / 3 } + fadeOut())
            }
        },
        label = "settings_navigation"
    ) { screen ->
        when (screen) {
            SettingsSubscreen.HUB -> {
                HubScreen(
                    onNavigate = { currentScreen = it },
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    modifier = Modifier
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            SettingsSubscreen.HOMESCREEN -> {
                HomeScreenSettingsScreen(
                    onBack = { currentScreen = SettingsSubscreen.HUB }
                )
            }
            SettingsSubscreen.ICONS -> {
                IconsSettingsScreen(
                    onBack = { currentScreen = SettingsSubscreen.HUB }
                )
            }
            SettingsSubscreen.APP_DRAWER -> {
                AppDrawerSettingsScreen(
                    onBack = { currentScreen = SettingsSubscreen.HUB },
                    onOpenHiddenApps = { currentScreen = SettingsSubscreen.HIDDEN_APPS },
                    onOpenDrawerTabs = { currentScreen = SettingsSubscreen.DRAWER_TABS }
                )
            }
            SettingsSubscreen.DRAWER_TABS -> {
                DrawerTabsScreen(
                    onBack = { currentScreen = SettingsSubscreen.APP_DRAWER },
                    onEditTab = { id ->
                        editingTabId = id
                        currentScreen = SettingsSubscreen.DRAWER_TAB_APPS
                    }
                )
            }
            SettingsSubscreen.DRAWER_TAB_APPS -> {
                DrawerTabAppsScreen(
                    tabId = editingTabId,
                    onBack = { currentScreen = SettingsSubscreen.DRAWER_TABS }
                )
            }
            SettingsSubscreen.HIDDEN_APPS -> {
                HiddenAppsScreen(
                    onBack = { currentScreen = SettingsSubscreen.APP_DRAWER }
                )
            }
            SettingsSubscreen.RECENTS -> {
                RecentsSettingsScreen(
                    onBack = { currentScreen = SettingsSubscreen.HUB }
                )
            }
            SettingsSubscreen.MISC -> {
                MiscSettingsScreen(
                    onBack = { currentScreen = SettingsSubscreen.HUB }
                )
            }
        }
    }
}
