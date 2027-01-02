/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.launcher3.settings.compose

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.launcher3.R
import com.android.launcher3.util.DockStyle
import com.android.launcher3.util.FolderStyle
import java.util.Date
import java.util.Locale
import org.zeroone.support.expressive.Haptic
import org.zeroone.support.expressive.rememberHaptic

private val FRAME = 7.dp
private val WIDTH = 250.dp
private val HEIGHT = 396.dp
private val HALF = 250.dp
private val Frame = Color(0xFF08090C)

private class App(val icon: ImageVector, val name: Int)

// Names that every launcher knows; the pictures are signs, not the icons of real apps
private val APPS = listOf(
    App(Icons.Rounded.Call, R.string.zl_icons_preview_phone),
    App(Icons.Rounded.ChatBubble, R.string.zl_icons_preview_messages),
    App(Icons.Rounded.Language, R.string.zl_icons_preview_browser),
    App(Icons.Rounded.PhotoCamera, R.string.zl_app_camera),
    App(Icons.Rounded.MusicNote, R.string.zl_app_music),
    App(Icons.Rounded.Map, R.string.zl_app_maps),
    App(Icons.Rounded.Email, R.string.zl_app_mail),
    App(Icons.Rounded.Photo, R.string.zl_app_photos),
    App(Icons.Rounded.Schedule, R.string.zl_app_clock),
    App(Icons.Rounded.CalendarMonth, R.string.zl_app_calendar),
    App(Icons.Rounded.Folder, R.string.zl_app_files),
    App(Icons.Rounded.Settings, R.string.zl_app_settings),
)

/**
 * A drawn phone that wears the settings: a part of it opens the page that changes it. On a page,
 * [focus] marks the part the page is about and only the half of the phone with that part shows.
 */
@Composable
fun LauncherStage(env: SettingsEnv, scene: Scene, focus: Page?, onOpen: (Page) -> Unit) {
    val low = focus == Page.DOCK || focus == Page.BUTTONS
    val shape = RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp)
    val screen = RoundedCornerShape(topStart = 31.dp, topEnd = 31.dp)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier
                .width(WIDTH)
                .height(if (focus == null) HEIGHT else HALF)
                .background(Frame, shape)
                .padding(start = FRAME, top = FRAME, end = FRAME)
                .clip(screen),
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Box(
                    Modifier
                        .wrapContentHeight(if (low) Alignment.Bottom else Alignment.Top, unbounded = true)
                        .fillMaxWidth()
                        .height(HEIGHT - FRAME),
                ) {
                    Ground()
                    when (scene) {
                        Scene.HOME -> Home(env, focus, onOpen)
                        Scene.DRAWER -> Drawer(env, focus, onOpen)
                        Scene.RECENTS -> Recents(env, focus, onOpen)
                    }
                }
            }
        }
    }
}

/** The wallpaper of the drawing: two tones with the slash of ZeroOne between them. */
@Composable
private fun Ground() {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().background(Color(0xFF26325A)).drawBehind {
            val band = Path().apply {
                moveTo(0f, size.height * 0.78f)
                lineTo(size.width, size.height * 0.06f)
                lineTo(size.width, size.height * 0.52f)
                lineTo(0f, size.height * 1.24f)
                close()
            }
            drawRect(colors.primary.copy(alpha = 0.18f))
            drawPath(band, colors.primary.copy(alpha = 0.45f))
        },
    )
}

/** A part of the phone. Outside of a page it can be tapped; on its page it is only marked. */
@Composable
private fun Part(
    page: Page,
    focus: Page?,
    onOpen: (Page) -> Unit,
    modifier: Modifier,
    corner: Dp = 16.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val haptic = rememberHaptic()
    val name = stringResource(page.title)
    val touch = if (focus == null) {
        Modifier
            .clickable(role = Role.Button) {
                haptic(Haptic.CLICK)
                onOpen(page)
            }
            .semantics { contentDescription = name }
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .then(touch)
            .drawBehind {
                if (page == focus) {
                    val width = 3.dp.toPx()
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(width / 2, width / 2),
                        size = Size(size.width - width, size.height - width),
                        cornerRadius = CornerRadius(corner.toPx()),
                        style = Stroke(width),
                    )
                }
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Text of the drawing, which does not grow with the font size of the phone. */
@Composable
private fun Small(
    text: String,
    size: Dp,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Medium,
    color: Color = Color.Unspecified,
) {
    val sp = with(LocalDensity.current) { size.toSp() }
    val line = with(LocalDensity.current) { (size * 1.2f).toSp() }
    Text(
        text, modifier, color = color, fontSize = sp, lineHeight = line, fontWeight = weight,
        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
    )
}

@Composable
private fun AppSign(app: Int, size: Dp, shape: Shape, themed: Boolean) {
    val colors = MaterialTheme.colorScheme
    val grounds = listOf(
        colors.primaryContainer to colors.onPrimaryContainer,
        colors.tertiaryContainer to colors.onTertiaryContainer,
        Color.White to Color(0xFF26325A),
        colors.primary to colors.onPrimary,
        colors.secondaryContainer to colors.onSecondaryContainer,
    )
    val (ground, ink) = if (themed) {
        colors.surfaceContainerHighest to colors.primary
    } else {
        grounds[(app * 3 + app / 4) % grounds.size]
    }
    Box(Modifier.size(size).clip(shape).background(ground), contentAlignment = Alignment.Center) {
        Icon(APPS[app].icon, contentDescription = null, tint = ink, modifier = Modifier.size(size * 0.5f))
    }
}

/** What the drawing needs to know about icons, read once for all of them. */
private class Look(val shape: Shape, val scale: Float, val themed: Boolean, val labels: Boolean, val label: Float, val pill: Boolean)

@Composable
private fun homeLook(env: SettingsEnv): Look {
    val key = env.prefs.text(ICON_SHAPE_KEY, "")
    val shape = remember(key) { iconShapeForKey(key) }
    return Look(
        shape = shape,
        scale = (env.prefs.int("pref_custom_icon_size", 100) / 100f).coerceIn(0.6f, 1.25f),
        themed = env.themedIcons,
        labels = env.prefs.bool("pref_desktop_show_labels", true),
        label = (env.prefs.int("pref_custom_font_size", 100) / 100f).coerceIn(0.7f, 1.3f),
        pill = env.prefs.bool("pref_label_pill_backdrop", false),
    )
}

@Composable
private fun AppWithName(app: Int, look: Look, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        AppSign(app, 36.dp * look.scale, look.shape, look.themed)
        if (look.labels) {
            Small(
                stringResource(APPS[app].name),
                8.5.dp * look.label,
                if (look.pill) {
                    Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape).padding(horizontal = 5.dp, vertical = 1.dp)
                } else {
                    Modifier
                },
            )
        }
    }
}

@Composable
private fun BoxScope.Home(env: SettingsEnv, focus: Page?, onOpen: (Page) -> Unit) {
    val context = LocalContext.current
    val prefs = env.prefs
    val look = homeLook(env)
    val time = remember { DateFormat.getTimeFormat(context).format(Date()) }
    val day = remember {
        DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM"), Date()).toString()
    }
    if (prefs.bool("pref_show_statusbar", true)) {
        Small(
            time, 11.dp, Modifier.padding(start = 18.dp, top = 10.dp), FontWeight.SemiBold,
            if (prefs.bool("pref_dark_status_bar", false)) Color.Black else Color.White,
        )
    }
    Part(Page.GLANCE, focus, onOpen, Modifier.offset(8.dp, 36.dp).size(220.dp, 60.dp)) {
        if (prefs.bool("pref_quickspace", true)) {
            val clock = prefs.bool("pref_quickspace_clock", true)
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Small(if (clock) time else day, if (prefs.bool("pref_quickspace_alt", false)) 24.dp else 19.dp, weight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (clock) Small(day, 11.dp)
                    if (prefs.bool("pref_quickspace_weather", true)) {
                        Icon(Icons.Rounded.WbSunny, contentDescription = null, modifier = Modifier.size(12.dp))
                    }
                }
            }
        }
    }
    Part(Page.ICONS, focus, onOpen, Modifier.offset(8.dp, 106.dp).size(162.dp, 158.dp)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
            for (line in 0..1) {
                Row(Modifier.fillMaxWidth()) {
                    for (i in 0..2) AppWithName(line * 3 + i, look, Modifier.weight(1f))
                }
            }
        }
    }
    Part(Page.FOLDERS, focus, onOpen, Modifier.offset(172.dp, 106.dp).size(56.dp, 80.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            FolderSign(prefs.text("pref_folder_style", FolderStyle.DEFAULT))
            if (look.labels) Small(stringResource(R.string.zl_home_folder), 8.5.dp * look.label)
        }
    }
    Row(
        Modifier.align(Alignment.TopCenter).offset(y = 270.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        repeat(3) { Box(Modifier.size(5.dp).background(Color.White.copy(alpha = if (it == 0) 1f else 0.4f), CircleShape)) }
    }
    Part(
        Page.DOCK, focus, onOpen,
        Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(224.dp, 104.dp),
        corner = 22.dp,
    ) { DockSign(env, look) }
}

@Composable
private fun FolderSign(style: String) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (FolderStyle.isHyperOs(style)) 14.dp else 18.dp)
    val ground = when {
        FolderStyle.isGlass(style) -> Color.White.copy(alpha = 0.2f)
        FolderStyle.isBlur(style) -> Color.White.copy(alpha = 0.36f)
        FolderStyle.isHyperOs(style) -> Color(0xA81D2333)
        else -> colors.secondaryContainer
    }
    Column(
        Modifier
            .size(48.dp)
            .clip(shape)
            .background(ground)
            .then(if (FolderStyle.isGlass(style)) Modifier.border(1.dp, Color.White.copy(alpha = 0.6f), shape) else Modifier),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        repeat(2) { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(2) { i ->
                    Box(
                        Modifier.size(16.dp).background(
                            if ((line + i) % 2 == 0) colors.primary else colors.tertiary, RoundedCornerShape(5.dp),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun DockSign(env: SettingsEnv, look: Look) {
    val prefs = env.prefs
    val colors = MaterialTheme.colorScheme
    val style = prefs.text("pref_dock_style", DockStyle.DEFAULT)
    val pill = DockStyle.isPill(style)
    val glass = DockStyle.isGlass(style)
    val radius = 26.dp * (prefs.int("pref_dock_corner_radius", 100) / 100f)
    val surface = Color.White.copy(alpha = if (glass) 0.18f else 0.36f)
    fun ground(shape: Shape): Modifier = when {
        glass -> Modifier.background(surface, shape).border(1.dp, Color.White.copy(alpha = 0.6f), shape)
        pill -> Modifier.background(surface, shape)
        else -> Modifier
    }
    val panel = !pill && prefs.bool("pref_show_hotseat_bg", false)
    val qsbGap = ((prefs.int("pref_hotseat_qsb_space", 22) - 10) / 90f * 15f + 3f)
        .coerceIn(3f, 18f).dp
    val showSearch = env.google && prefs.bool("pref_dock_search", true)
    val iconsRow: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .then(ground(RoundedCornerShape(radius)))
                .then(
                    if (panel) {
                        Modifier.background(
                            Color.White.copy(alpha = prefs.int("pref_hotseat_opacity", 40) / 160f), RoundedCornerShape(16.dp),
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            for (app in 6..9) AppSign(app, 34.dp * look.scale.coerceAtMost(1.1f), look.shape, look.themed)
        }
    }
    val searchBar: @Composable () -> Unit = {
        if (showSearch) {
            Row(
                Modifier
                    .fillMaxWidth(if (pill) 0.56f else 1f)
                    .height(30.dp)
                    .then(
                        if (pill) ground(CircleShape)
                        else Modifier.background(colors.surfaceContainerHighest, CircleShape),
                    )
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (pill) Arrangement.Center else Arrangement.Start,
            ) {
                val ink = if (pill) Color.White else colors.onSurfaceVariant
                Icon(Icons.Rounded.Search, contentDescription = null, tint = ink, modifier = Modifier.size(15.dp))
                if (!pill && prefs.bool("pref_dock_music_search", false)) {
                    Box(Modifier.weight(1f))
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = ink, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(qsbGap, Alignment.Bottom),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (pill) {
            searchBar()
            iconsRow()
        } else {
            iconsRow()
            searchBar()
        }
    }
}

@Composable
private fun BoxScope.Drawer(env: SettingsEnv, focus: Page?, onOpen: (Page) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val prefs = env.prefs
    val style = prefs.text("pref_app_drawer_style", "normal")
    val whole = style != "normal" && style != "horizontal_list"
    val top = if (whole) 0.dp else 42.dp
    val placement = prefs.text("pref_allapps_search_placement", "top")
    val bottom = placement == "bottom"
    val base = homeLook(env)
    val look = Look(
        base.shape, 0.92f, base.themed && prefs.bool("pref_allapps_icon_customization", true),
        prefs.bool("pref_drawer_show_labels", true), 1f, false,
    )
    val sheet = if (whole) RectangleShape else RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    Box(
        Modifier
            .padding(top = top)
            .fillMaxSize()
            .background(
                colors.surfaceContainer.copy(alpha = prefs.int("pref_app_drawer_opacity", 100) / 100f), sheet,
            ),
    )
    CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
        val first = if (whole) 30.dp else top + 12.dp
        val searchAt = if (bottom) 332.dp else first
        val tabsAt = if (bottom) first else first + 48.dp
        val tabsOn = prefs.bool("pref_drawer_tabs", false) && !env.iosDrawer
        Part(Page.DRAWER, focus, onOpen, Modifier.offset(8.dp, searchAt).size(220.dp, 44.dp)) {
            if (placement == "hidden" || env.iosDrawer) {
                Small(stringResource(R.string.zl_drawer_no_search), 11.dp, Modifier.padding(horizontal = 8.dp))
            } else {
                Row(
                    Modifier.padding(horizontal = 6.dp).fillMaxWidth().height(30.dp)
                        .background(colors.surfaceContainerHighest, CircleShape).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(15.dp))
                    Small(stringResource(R.string.all_apps_search_bar_hint), 11.dp)
                }
            }
        }
        Part(Page.TABS, focus, onOpen, Modifier.offset(8.dp, tabsAt).size(220.dp, 44.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp).alpha(if (tabsOn) 1f else 0.35f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val names = listOf(stringResource(R.string.zl_tab_all)) +
                    (env.tabs.map { it.name } + listOf(stringResource(R.string.zl_tab_games), stringResource(R.string.zl_tab_tools))).take(2)
                names.forEachIndexed { i, name ->
                    Box(
                        Modifier.weight(1f).height(26.dp).background(
                            if (i == 0) colors.primary else colors.surfaceContainerHighest, CircleShape,
                        ).padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) { Small(name, 10.dp, color = if (i == 0) colors.onPrimary else colors.onSurface) }
                }
            }
        }
        Part(Page.DRAWER_LOOK, focus, onOpen, Modifier.offset(8.dp, tabsAt + 48.dp).size(220.dp, 212.dp)) {
            if (style == "horizontal_list") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    for (app in 0..5) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AppSign(app, 26.dp, look.shape, look.themed)
                            if (look.labels) Small(stringResource(APPS[app].name), 11.dp)
                        }
                    }
                }
            } else {
                val gap = 10.dp * (prefs.int("pref_row_height", 100) / 100f)
                Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
                    for (line in 0..2) {
                        Row(Modifier.fillMaxWidth()) {
                            for (i in 0..3) AppWithName(line * 4 + i, look, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/** Where the cards of a Recents style stand: x, y, width, height and how solid they are. */
private class Card(val x: Int, val y: Int, val w: Int, val h: Int, val solid: Float)

private fun cards(style: String): List<Card> = when (style) {
    "stock" -> listOf(Card(-34, 40, 54, 156, 0.5f), Card(40, 10, 156, 216, 1f), Card(216, 40, 54, 156, 0.5f))
    "staple" -> listOf(Card(14, 8, 100, 104, 1f), Card(122, 8, 100, 104, 0.85f), Card(14, 120, 100, 104, 0.85f))
    "ios" -> listOf(Card(8, 30, 120, 186, 0.55f), Card(42, 22, 130, 200, 0.8f), Card(86, 12, 138, 214, 1f))
    "oxygen" -> listOf(Card(-30, 34, 60, 168, 0.6f), Card(50, 14, 136, 208, 1f), Card(206, 34, 60, 168, 0.6f))
    else -> listOf(Card(-40, 20, 60, 196, 0.5f), Card(40, 10, 156, 216, 1f), Card(216, 20, 60, 196, 0.5f))
}

@Composable
private fun BoxScope.Recents(env: SettingsEnv, focus: Page?, onOpen: (Page) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val prefs = env.prefs
    val grounds = listOf(colors.primaryContainer, colors.surfaceContainerLowest, colors.tertiaryContainer)
    Part(Page.RECENTS, focus, onOpen, Modifier.offset(0.dp, 34.dp).size(236.dp, 236.dp), corner = 22.dp) {
        cards(prefs.text("pref_recents_style", "default")).forEachIndexed { i, card ->
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset(card.x.dp, card.y.dp)
                    .size(card.w.dp, card.h.dp)
                    .alpha(card.solid)
                    .background(grounds[i], RoundedCornerShape(20.dp)),
            )
        }
    }
    Part(
        Page.BUTTONS, focus, onOpen,
        Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp).size(224.dp, 60.dp),
    ) {
        val names = env.recentsButtons()
        if (names.isEmpty()) {
            Small(stringResource(R.string.zl_buttons_none), 11.dp)
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                names.forEach { name ->
                    Box(
                        Modifier.weight(1f).height(32.dp)
                            .background(Color.White.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) { Small(name, 9.5.dp) }
                }
            }
        }
    }
    if (prefs.bool("pref_recents_meminfo", false)) {
        Small(
            stringResource(R.string.recents_meminfo_title), 11.dp,
            Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
        )
    }
}
