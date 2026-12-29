package com.cinematic.os

import android.os.Build
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

data class Theme(val name: String, val top: Color, val accent: Color, val light: Boolean = false)

private fun t(n: String, top: Long, accent: Long, light: Boolean = false) = Theme(n, Color(top), Color(accent), light)

val themes = listOf(
    t("Google TV", 0xFF17294A, 0xFF8AB4F8), t("Midnight Blue", 0xFF0D1B4C, 0xFF7C9CFF),
    t("AMOLED Black", 0xFF000000, 0xFFFFFFFF), t("Cyber Purple", 0xFF2A0E4F, 0xFFC58CFF),
    t("Neon Tokyo", 0xFF2B0A3D, 0xFFFF5FC4), t("Emerald Night", 0xFF063B2E, 0xFF4FE3A8),
    t("Crimson Red", 0xFF4A0B14, 0xFFFF7A85), t("Sunset Orange", 0xFF5A230B, 0xFFFFA35C),
    t("Ocean Breeze", 0xFF07394D, 0xFF6FD6F5), t("Aurora", 0xFF103F45, 0xFFA5F3C4),
    t("Forest Green", 0xFF16351C, 0xFF9CD67C), t("Desert Sand", 0xFF4A3A22, 0xFFE8C88A),
    t("Arctic White", 0xFFE3EEF8, 0xFF1F5C99, true), t("Minimal Grey", 0xFF2C2F33, 0xFFC4C9D0),
    t("Rose Gold", 0xFF4A2A2E, 0xFFF2B5A7), t("Lavender Dream", 0xFF332B52, 0xFFC9B8FF),
    t("Material You", 0xFF202631, 0xFFA8C7FA), t("Retro 80s", 0xFF2D1152, 0xFF4DF0E0),
    t("Cinema Gold", 0xFF2E230A, 0xFFF4C95D), t("Stealth Titanium", 0xFF23272B, 0xFF9FB0BC)
)

/** Neutral colours of the Classic theme with the accent that is chosen anyway. */
fun ColorScheme.classic(scheme: Scheme, bright: Boolean): ColorScheme { val (a, b, e) = scheme.of(bright).map { Color(it or (0xFF shl 24)) }; val ink = if (bright) Color(0xFF1B1E24) else Color(0xFFF1F2F4)
    return copy(background = a, onBackground = ink, surface = b, onSurface = ink, surfaceVariant = e, onSurfaceVariant = ink.copy(alpha = .75f), surfaceContainerLowest = a, surfaceContainerLow = b, surfaceContainer = b, surfaceContainerHigh = b, surfaceContainerHighest = e, secondaryContainer = e, onSecondaryContainer = ink, outline = e, outlineVariant = e) }
/** The same theme in light or in dark, whichever is wanted now. */
@Composable
fun Theme.shaded(bright: Boolean): ColorScheme {
    if (bright == light) return scheme().calm(top)
    val hsl = FloatArray(3); androidx.core.graphics.ColorUtils.colorToHSL(android.graphics.Color.rgb((accent.red * 255).toInt(), (accent.green * 255).toInt(), (accent.blue * 255).toInt()), hsl)
    val main = Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1].coerceAtMost(.8f), if (bright) .42f else .76f)))
    return (if (bright) lightColorScheme(primary = main, background = Color(0xFFF4F2F0), onBackground = Color(0xFF171B26), onSurface = Color(0xFF171B26)) else darkColorScheme(primary = main, background = Color(0xFF080B12))).calm(ground(bright))
}
fun Theme.ground(bright: Boolean) = if (bright == light) top else if (bright) androidx.compose.ui.graphics.lerp(Color.White, top, .14f) else Color(0xFF17294A)
@Composable
fun Theme.scheme(): ColorScheme = when {
    name == "Material You" && Build.VERSION.SDK_INT >= 31 -> dynamicDarkColorScheme(LocalContext.current)
    light -> lightColorScheme(primary = accent, background = Color(0xFFF8FBFF))
    else -> darkColorScheme(primary = accent, background = Color(if (name == "AMOLED Black") 0xFF000000 else 0xFF080B12))
}
