package com.cinematic.os

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One set of corner sizes, type weights and neutral surfaces for the whole launcher. */
object Radius {
    /** Chosen in the settings; 1 is the look the launcher always had. */
    var part by mutableFloatStateOf(1f)
    val small get() = 12.dp * part
    val medium get() = 18.dp * part
    val large get() = 26.dp * part
}

val AppShapes get() = Shapes(
    extraSmall = RoundedCornerShape(8.dp * Radius.part), small = RoundedCornerShape(Radius.small), medium = RoundedCornerShape(Radius.medium),
    large = RoundedCornerShape(Radius.medium), extraLarge = RoundedCornerShape(Radius.large))

val AppType get() = CinematicThemeEngine.type(BaseType)
private val BaseType = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-.4).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-.3).sp),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-.2).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        bodyLarge = bodyLarge.copy(letterSpacing = 0.sp), bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
        labelLarge = labelLarge.copy(letterSpacing = 0.sp))
}

/** Neutral surfaces with a light trace of the theme colour, and the theme accent as the only accent. */
fun ColorScheme.calm(top: Color): ColorScheme {
    fun tone(lift: Float) = lerp(lerp(background, top, .22f), onBackground, lift)
    return copy(
        onPrimary = if (primary.luminance() > .3f) Color(0xFF0C1018) else Color.White,
        surface = tone(.02f), surfaceVariant = tone(.10f), surfaceContainerLowest = tone(0f),
        surfaceContainerLow = tone(.04f), surfaceContainer = tone(.06f), surfaceContainerHigh = tone(.08f),
        surfaceContainerHighest = tone(.11f), secondaryContainer = tone(.14f), onSecondaryContainer = onBackground,
        outline = onBackground.copy(alpha = .22f), outlineVariant = onBackground.copy(alpha = .09f), surfaceTint = Color.Transparent)
}

/** Line icons on a 24 x 24 grid with one stroke weight. The browser preview uses the same paths. */
private val LINE_ICONS = mapOf(
    "text" to "M4 6h16M4 12h16M4 18h10",
    "mic" to "M12 15a3 3 0 0 0 3-3V7a3 3 0 0 0-6 0v5a3 3 0 0 0 3 3M6 12a6 6 0 0 0 12 0M12 18v3", "book" to "M5 4h12a2 2 0 0 1 2 2v14H7a2 2 0 0 1-2-2zM5 17h14", "eye" to "M2.5 12S6 5.5 12 5.5S21.5 12 21.5 12S18 18.5 12 18.5S2.5 12 2.5 12M12 9.5a2.5 2.5 0 1 0 .01 0", "brush" to "M4 20c3 0 5-1 5-3.500a2.500 2.500 0 0 0-5 0zM9 14L19 4l2 2L11 16", "layers" to "M12 4l9 5-9 5-9-5zM4 13l8 4.500 8-4.500",
    "wifi" to "M3 9a13 13 0 0 1 18 0M6 12.5a8.5 8.5 0 0 1 12 0M9 16a4 4 0 0 1 6 0M12 19.5h.01",
    "bluetooth" to "M7 7l10 10-5 4V3l5 4L7 17",
    "plane" to "M12 3v7l9 5v2l-9-3v4l3 2v1l-3-1-3 1v-1l3-2v-4l-9 3v-2l9-5V3z",
    "auto" to "M7 17l5-11 5 11M9 13h6",
    "dark" to "M12 4a8 8 0 1 0 .01 0M12 4v16M12 8h7M12 12h8M12 16h7",
    "rotate" to "M20 12a8 8 0 1 1-2.5-5.8M20 3v4h-4",
    "out" to "M4 8h14M15 5l3 3-3 3M20 16H6M9 13l-3 3 3 3",
    "eq" to "M6 4v16M12 4v16M18 4v16M4 14h4M10 8h4M16 16h4",
    "music" to "M9 18V5l11-2v13M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0M20 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0",
    "focus" to "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z",
    "record" to "M12 4a8 8 0 1 0 .01 0M12 9a3 3 0 1 0 .01 0",
    "screenshot" to "M4 8V4h4M16 4h4v4M20 16v4h-4M8 20H4v-4",
    "cast" to "M3 8V5h18v14h-7M3 12a7 7 0 0 1 7 7M3 16a3 3 0 0 1 3 3",
    "torch" to "M7 3h10v4l-2 3v11H9V10L7 7zM12 13v2",
    "battery" to "M3 8h15v8H3zM21 11v2M7 11v2M10 11v2",
    "prev" to "M6 6v12M18 6l-9 6 9 6z", "next" to "M18 6v12M6 6l9 6-9 6z",
    "play" to "M8 5l11 7-11 7z", "pause" to "M8 5v14M16 5v14",
    "qr" to "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h2v2M20 14v6h-6v-2",
    "nearby" to "M12 12h.01M8 8a6 6 0 0 0 0 8M16 8a6 6 0 0 1 0 8M5 5a10 10 0 0 0 0 14M19 5a10 10 0 0 1 0 14",
    "files" to "M8 20V5M4 9l4-4 4 4M16 4v15M12 15l4 4 4-4",
    "clipboard" to "M8 8h12v13H8zM16 8V3H4v13h4",
    "more" to "M5 12h.01M12 12h.01M19 12h.01",
    "calendar" to "M4 6h16v14H4zM4 10h16M8 3v5M16 3v5", "timer" to "M12 7a7 7 0 1 0 .01 0M12 14V10M9 3h6", "game" to "M7 8h10a5 5 0 0 1 4.500 7l-1 2.500a2 2 0 0 1-3.500.3L15.500 16h-7L7 17.800a2 2 0 0 1-3.500-.3L2.500 15A5 5 0 0 1 7 8zM8 10.500v3M6.500 12h3M15.500 12h2", "bell" to "M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15zM10 21h4",
    "cloud" to "M7 18a4 4 0 0 1 0-8 6 6 0 0 1 11.500 1.500A3.500 3.500 0 0 1 18 18z",
    "rain" to "M7 14a4 4 0 0 1 0-8 6 6 0 0 1 11.500 1.500A3.300 3.300 0 0 1 18 14zM8 18l-1 3M12 18l-1 3M16 18l-1 3",
    "volume" to "M4 9v6h4l5 4V5L8 9zM17 9a4 4 0 0 1 0 6",
    "search" to "M11 4a7 7 0 1 0 .01 0M16 16l4 4",
    "sliders" to "M4 8h10M18 8h2M16 6v4M4 16h2M10 16h10M8 14v4",
    "settings" to "M12 9a3 3 0 1 0 .01 0M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1",
    "theme" to "M12 3c4 5 6 8 6 11a6 6 0 0 1-12 0c0-3 2-6 6-11z",
    "icons" to "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM17 14a3 3 0 1 0 .01 0",
    "wallpaper" to "M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4M15 8.5h.01",
    "restore" to "M4 12a8 8 0 1 0 2.5-5.8M4 3v4h4",
    "visual" to "M4 5h16v11H4zM9 20h6M12 16v4",
    "touch" to "M12 12h.01M12 7a5 5 0 1 0 .01 0M12 3a9 9 0 1 0 .01 0",
    "system" to "M7 7h10v10H7zM10 3v4M14 3v4M10 17v4M14 17v4M3 10h4M3 14h4M17 10h4M17 14h4",
    "pw" to "M12 3v8M7 6.2a8 8 0 1 0 10 0",
    "hub" to "M12 5h.01M5 18h.01M19 18h.01M11 7l-5 9M13 7l5 9M8 18h8",
    "perf" to "M4 18a8 8 0 1 1 16 0M12 16l4-5",
    "voice" to "M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3M6 11a6 6 0 0 0 12 0M12 17v4",
    "disk" to "M5 5.5h14v5.5H5ZM5 13h14v5.500H5ZM8 8.200v.1M8 15.700v.1", "info" to "M12 4a8 8 0 1 0 0 16a8 8 0 0 0 0 -16M12 11v5M12 8v.1", "tablet" to "M4 5.500h16v13H4ZM11 16h2", "open" to "M8.500 15.500l7 -7M10 8.500h5.500V14",
    "lock" to "M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3M12 15v2",
    "language" to "M12 3a9 9 0 1 0 .01 0M3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18",
    "home" to "M4 11l8-7 8 7M6 10v10h12V10",
    "move" to "M12 3v18M3 12h18M9 6l3-3 3 3M9 18l3 3 3-3M6 9l-3 3 3 3M18 9l3 3-3 3",
    "hide" to "M6 9l6 6 6-6",
    "show" to "M6 15l6-6 6 6",
    "left" to "M15 6l-6 6 6 6", "right" to "M9 6l6 6-6 6",
    "plus" to "M12 5v14M5 12h14", "down" to "M6 9.5l6 6 6-6", "minus" to "M5 12h14",
    "film" to "M4 5h16v14H4zM8 5v14M16 5v14M4 9.7h4M4 14.300h4M16 9.700h4M16 14.300h4", "kid" to "M12 3.500a8.500 8.500 0 1 0 .01 0M8.500 14.200q3.500 3.400 7 0M9 9.700v.4M15 9.700v.4", "apps" to "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z", "full" to "M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5", "small" to "M9 4v5H4M20 9h-5V4M15 20v-5h5M4 15h5v5", "check" to "M5 12.5l5 5 9-10", "close" to "M6 6l12 12M18 6L6 18",
    "shuffle" to "M4 7h3l9 10h4M4 17h3l3-3.3M13 10.3L16 7h4M18 4l3 3-3 3M18 14l3 3-3 3",
    "repeat" to "M5 11V9a3 3 0 0 1 3-3h11M16 3l3 3-3 3M19 13v2a3 3 0 0 1-3 3H5M8 21l-3-3 3-3")

@Composable
fun LineIcon(name: String, tint: Color = LocalContentColor.current, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    val path = remember(name) { PathParser().parsePathString(LINE_ICONS[name] ?: LINE_ICONS.getValue("icons")).toPath() }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, tint, style = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
