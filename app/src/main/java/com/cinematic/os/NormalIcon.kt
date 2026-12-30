package com.cinematic.os

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Roundness of all icons on the Normal Home. */
private val CORNER: Float @Composable get() = iconCorner(LocalKit.current)
private val GREY = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** The app's own sign on an even square, in one of six styles. The sign is always the real one. */
@Composable
fun NormalIcon(app: App, size: Dp, style: Int) { val round = CORNER; val shape = RoundedCornerShape(size * round); val dress = rememberDress(app); val kit = LocalKit.current
    if (dress.sign != null) { SignIcon(dress.sign, size); return }
    // A picture of a pack keeps its own outline, unless a shape was chosen
    dress.picture?.let { Image(it, null, Modifier.size(size).then(if (kit.form >= 0) Modifier.clip(shape) else if (kit.own[app.pkg]?.startsWith("file:") == true) Modifier.clip(shape) else Modifier), contentScale = if (kit.form >= 0) ContentScale.Crop else ContentScale.Fit, filterQuality = FilterQuality.Medium); return }
    if (CinematicThemeEngine.now == Skin.NOTHING && style == 0) { val mark = rememberMark(app); Box(Modifier.size(size).clip(shape).background(Color(0xFF1C1C1C)).border(.7.dp, Color.White.copy(alpha = .16f), shape), Alignment.Center) { if (mark != null) Image(mark, null, Modifier.size(size * .54f), contentScale = ContentScale.Fit, filterQuality = FilterQuality.Medium) }; return }
    if (style == 4) { ClearIcon(app, size, size, size * round); return }
    // A picture that already fills its tile keeps its own ground
    val whole = app.logo == null || app.tile; val own = Color(app.color); val main = MaterialTheme.colorScheme.primary
    val ground = remember(app.color, style, main) { when (style) { 1 -> listOf(Color.White, Color(0xFFECEEF3)); 2 -> listOf(Color(0xFF2B2D33), Color(0xFF121317)); 3 -> listOf(lerp(main, Color.Black, .62f), lerp(main, Color.Black, .82f)); 5 -> { val g = own.luminance().let { Color(it, it, it) }; listOf(lerp(g, Color.White, .12f), lerp(g, Color.Black, .1f)) }; else -> listOf(lerp(own, Color.White, .12f), lerp(own, Color.Black, .08f)) } }
    val filter = remember(style, main) { when (style) { 3 -> ColorFilter.colorMatrix(ColorMatrix(FloatArray(20).also { m -> val c = lerp(main, Color.White, .35f); val l = floatArrayOf(.35f, .5f, .15f); listOf(c.red, c.green, c.blue).forEachIndexed { r, v -> l.forEachIndexed { i, x -> m[r * 5 + i] = x * v * 1.25f } }; m[18] = 1f })); 5 -> GREY; else -> null } }
    Box(Modifier.size(size).clip(shape).background(Brush.verticalGradient(ground)).border(.7.dp, Color.White.copy(alpha = .20f), shape), Alignment.Center) {
        if (whole) Image(app.logo ?: app.icon, null, if (style == 0 || style == 5) Modifier.fillMaxSize() else Modifier.fillMaxSize(.76f).clip(RoundedCornerShape(size * round * .7f)), contentScale = ContentScale.Crop, colorFilter = filter)
        // White signs would vanish on white: there a little of the app's own colour stays behind them
        else { if (style == 1 && own.luminance() < .7f) Box(Modifier.fillMaxSize(.78f).clip(RoundedCornerShape(size * round * .75f)).background(own)); Image(app.logo!!, null, Modifier.fillMaxSize(if (style == 1) .5f else .62f), contentScale = ContentScale.Fit, colorFilter = filter) }
    }
}
/** The launcher's own two signs. */
@Composable
fun NormalSign(id: String, size: Dp) { if (id == TO_SETTINGS || CinematicThemeEngine.now == Skin.NOTHING) { SignIcon(if (id == TO_CINEMA) "film" else "settings", size); return }; val shape = RoundedCornerShape(size * CORNER); val c = if (id == TO_CINEMA) listOf(Color(0xFF33415E), Color(0xFF111726)) else listOf(Color(0xFFA4ABB8), Color(0xFF626A78))
    Box(Modifier.size(size).clip(shape).background(Brush.verticalGradient(c)).border(.7.dp, Color.White.copy(alpha = .22f), shape), Alignment.Center) { LineIcon(if (id == TO_CINEMA) "film" else "settings", Color.White, size * .52f) } }
/** A folder shows its first nine apps. */
@Composable
fun NormalFolder(apps: List<App>, size: Dp, style: Int, lit: Boolean = false) { if (CinematicThemeEngine.now.let { it == Skin.ONEUI || it == Skin.NOTHING }) { OneFolder(apps, size, style, lit); return }; val part = size * .235f; val shape = RoundedCornerShape(size * CORNER)
    Box(Modifier.size(size).clip(shape).background(Color.White.copy(alpha = if (lit) .5f else .27f)).border(.7.dp, Color.White.copy(alpha = .28f), shape), Alignment.Center) { Column(verticalArrangement = Arrangement.spacedBy(size * .05f)) { repeat(3) { r -> Row(horizontalArrangement = Arrangement.spacedBy(size * .05f)) { repeat(3) { c -> Box(Modifier.size(part)) { apps.getOrNull(r * 3 + c)?.let { NormalIcon(it, part, if (style == 4) 0 else style) } } } } } } } }
fun signName(id: String) = if (id == TO_CINEMA) "Cinematic" else say("Settings", "Tetapan")

/** One UI shows four larger signs on a lighter ground. */
@Composable
private fun OneFolder(apps: List<App>, size: Dp, style: Int, lit: Boolean) { val part = size * .3f; val dot = CinematicThemeEngine.now == Skin.NOTHING; val shape = RoundedCornerShape(size * if (dot) .3f else .37f); Box(Modifier.size(size).clip(shape).background(if (dot) Color(if (lit) 0xFF3A3A3A else 0xFF161616) else Color.White.copy(alpha = if (lit) .85f else .6f)).then(if (dot) Modifier.border(1.dp, Color.White.copy(alpha = .22f), shape) else Modifier), Alignment.Center) { Column(verticalArrangement = Arrangement.spacedBy(size * .06f)) { repeat(2) { r -> Row(horizontalArrangement = Arrangement.spacedBy(size * .06f)) { repeat(2) { c -> Box(Modifier.size(part)) { apps.getOrNull(r * 2 + c)?.let { NormalIcon(it, part, if (style == 4) 0 else style) } } } } } } } }
