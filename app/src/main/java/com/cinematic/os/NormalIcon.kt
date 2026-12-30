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
private val CORNER get() = if (CinematicThemeEngine.now == Skin.ONEUI) .37f else .235f
private val GREY = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** The app's own sign on an even square, in one of six styles. The sign is always the real one. */
@Composable
fun NormalIcon(app: App, size: Dp, style: Int) { val shape = RoundedCornerShape(size * CORNER)
    if (style == 4) { ClearIcon(app, size, size, size * CORNER); return }
    // A picture that already fills its tile keeps its own ground
    val whole = app.logo == null || app.tile; val own = Color(app.color); val main = MaterialTheme.colorScheme.primary
    val ground = remember(app.color, style, main) { when (style) { 1 -> listOf(Color.White, Color(0xFFECEEF3)); 2 -> listOf(Color(0xFF2B2D33), Color(0xFF121317)); 3 -> listOf(lerp(main, Color.Black, .62f), lerp(main, Color.Black, .82f)); 5 -> { val g = own.luminance().let { Color(it, it, it) }; listOf(lerp(g, Color.White, .12f), lerp(g, Color.Black, .1f)) }; else -> listOf(lerp(own, Color.White, .12f), lerp(own, Color.Black, .08f)) } }
    val filter = remember(style, main) { when (style) { 3 -> ColorFilter.colorMatrix(ColorMatrix(FloatArray(20).also { m -> val c = lerp(main, Color.White, .35f); val l = floatArrayOf(.35f, .5f, .15f); listOf(c.red, c.green, c.blue).forEachIndexed { r, v -> l.forEachIndexed { i, x -> m[r * 5 + i] = x * v * 1.25f } }; m[18] = 1f })); 5 -> GREY; else -> null } }
    Box(Modifier.size(size).clip(shape).background(Brush.verticalGradient(ground)).border(.7.dp, Color.White.copy(alpha = .20f), shape), Alignment.Center) {
        if (whole) Image(app.logo ?: app.icon, null, if (style == 0 || style == 5) Modifier.fillMaxSize() else Modifier.fillMaxSize(.76f).clip(RoundedCornerShape(size * CORNER * .7f)), contentScale = ContentScale.Crop, colorFilter = filter)
        // White signs would vanish on white: there a little of the app's own colour stays behind them
        else { if (style == 1 && own.luminance() < .7f) Box(Modifier.fillMaxSize(.78f).clip(RoundedCornerShape(size * CORNER * .75f)).background(own)); Image(app.logo!!, null, Modifier.fillMaxSize(if (style == 1) .5f else .62f), contentScale = ContentScale.Fit, colorFilter = filter) }
    }
}
/** The launcher's own two signs. */
@Composable
fun NormalSign(id: String, size: Dp) { val shape = RoundedCornerShape(size * CORNER); val c = if (id == TO_CINEMA) listOf(Color(0xFF33415E), Color(0xFF111726)) else listOf(Color(0xFFA4ABB8), Color(0xFF626A78))
    Box(Modifier.size(size).clip(shape).background(Brush.verticalGradient(c)).border(.7.dp, Color.White.copy(alpha = .22f), shape), Alignment.Center) { LineIcon(if (id == TO_CINEMA) "film" else "settings", Color.White, size * .52f) } }
/** A folder shows its first nine apps. */
@Composable
fun NormalFolder(apps: List<App>, size: Dp, style: Int, lit: Boolean = false) { if (CinematicThemeEngine.now == Skin.ONEUI) { OneFolder(apps, size, style, lit); return }; val part = size * .235f; val shape = RoundedCornerShape(size * CORNER)
    Box(Modifier.size(size).clip(shape).background(Color.White.copy(alpha = if (lit) .5f else .27f)).border(.7.dp, Color.White.copy(alpha = .28f), shape), Alignment.Center) { Column(verticalArrangement = Arrangement.spacedBy(size * .05f)) { repeat(3) { r -> Row(horizontalArrangement = Arrangement.spacedBy(size * .05f)) { repeat(3) { c -> Box(Modifier.size(part)) { apps.getOrNull(r * 3 + c)?.let { NormalIcon(it, part, if (style == 4) 0 else style) } } } } } } } }
fun signName(id: String) = if (id == TO_CINEMA) "Cinematic" else say("Settings", "Tetapan")

/** One UI shows four larger signs on a lighter ground. */
@Composable
private fun OneFolder(apps: List<App>, size: Dp, style: Int, lit: Boolean) { val part = size * .3f; Box(Modifier.size(size).clip(RoundedCornerShape(size * .37f)).background(Color.White.copy(alpha = if (lit) .85f else .6f)), Alignment.Center) { Column(verticalArrangement = Arrangement.spacedBy(size * .06f)) { repeat(2) { r -> Row(horizontalArrangement = Arrangement.spacedBy(size * .06f)) { repeat(2) { c -> Box(Modifier.size(part)) { apps.getOrNull(r * 2 + c)?.let { NormalIcon(it, part, if (style == 4) 0 else style) } } } } } } } }
