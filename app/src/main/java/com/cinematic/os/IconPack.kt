package com.cinematic.os

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

val iconPacks = listOf("Original", "Glass", "Cinema Gold", "Soft Neon", "Minimal Mono", "Follow theme", "Glass and theme", "Poster tile", "Android TV", "Android TV Dark", "Android TV White", "Android TV Glass")
/** The card packs made for this launcher. */
fun isCardPack(pack: Int) = pack in 8..11
val LocalIconPack = compositionLocalOf { 8 }

/** Shape: 0 square, 1 rounded, 2 round. Size: 0 small, 1 medium, 2 large. */
data class IconLook(val shape: Int = 1, val size: Int = 1) {
    val scale get() = when (size) { 0 -> .8f; 2 -> 1.35f; else -> 1f }
    fun corner(height: Dp, icon: Boolean = false) = RoundedCornerShape(when (shape) {
        0 -> 0.dp; 2 -> height / 2; else -> if (icon) height / 4 else height * .1f
    })
}
val LocalIconLook = compositionLocalOf { IconLook() }

// Greyscale, then multiplied by one colour. The app's own artwork is kept
private fun tint(c: Color): ColorFilter {
    fun row(v: Float) = floatArrayOf(.3f * v, .59f * v, .11f * v, 0f, 0f)
    return ColorFilter.colorMatrix(ColorMatrix(row(c.red) + row(c.green) + row(c.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

@Composable
fun AppIcon(app: App, label: String?, size: Dp, modifier: Modifier = Modifier) {
    val pack = LocalIconPack.current
    val icon = app.icon
    val look = LocalIconLook.current
    // Tiny icons in lists stay plain: a card with a name would be unreadable there
    if (isCardPack(pack) && size >= 50.dp) {
        // Android TV card: the app's own TV banner if it has one, otherwise its logo and name on its own colour
        // Pure black would disappear on the dark home screen
        val own = Color(app.color).let { if (it.luminance() < .012f) Color(0xFF1B1E25) else it }
        val card = when (pack) { 9 -> Color(0xFF1B1D23); 10 -> Color(0xFFF4F5F7); 11 -> Color.White.copy(alpha = .14f); else -> own }
        val ink = if (pack != 11 && card.luminance() > .45f) Color(0xFF22252B) else Color.White
        Box(modifier.size(size * 1.78f, size).clip(look.corner(size)).background(card)
            .border(1.dp, Color.White.copy(alpha = .08f), look.corner(size)), Alignment.Center) {
            val banner = app.banner
            val side = size * (if (look.shape == 2) .2f else .11f)
            // The longest word has to fit on one line
            val word = app.name.split(' ').maxOf { it.length }.coerceAtLeast(1)
            val letter = minOf(size.value / 5.4f, (size * 1.78f - side * 2 - size * .65f).value / (word * .6f)).coerceAtLeast(size.value / 9)
            if (banner != null && pack == 8) Image(banner, label ?: app.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Row(Modifier.fillMaxWidth().padding(horizontal = side).semantics(mergeDescendants = true) { label?.let { contentDescription = it } },
                Arrangement.spacedBy(size * .09f), Alignment.CenterVertically) {
                // On the plain cards the logo keeps a small tile in the app's own colour
                if (pack != 8) Box(Modifier.size(size * .54f).clip(RoundedCornerShape(size * .14f)).background(own), Alignment.Center) {
                    Image(app.logo ?: icon, null, Modifier.size(size * if (app.logo == null || app.tile) .54f else .38f))
                } else Image(app.logo ?: icon, null, Modifier.size(size * .56f).then(if (app.logo == null || app.tile) Modifier.clip(RoundedCornerShape(size * .13f)) else Modifier))
                Text(app.name, Modifier.weight(1f), color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    fontSize = letter.sp, lineHeight = (letter * 1.2f).sp, fontWeight = FontWeight.Medium)
            }
        }
        return
    }
    val accent = MaterialTheme.colorScheme.primary
    val gold = Color(0xFFF4C95D)
    val shape = look.corner(size, true)
    val wide = pack == 7
    val fill: Brush? = when (pack) {
        1 -> Brush.linearGradient(listOf(Color(0x66FFFFFF), Color(0x1AFFFFFF)))
        2, 3 -> SolidColor(Color(0xFF0D0D14))
        6 -> Brush.linearGradient(listOf(accent.copy(alpha = .65f), accent.copy(alpha = .15f)))
        7 -> Brush.linearGradient(listOf(accent.copy(alpha = .5f), Color(0xFF141A2E)))
        else -> null
    }
    val edge = when (pack) { 1, 6 -> Color(0x80FFFFFF); 2 -> gold; 3 -> accent; else -> null }
    val filter = when (pack) {
        2 -> tint(gold)
        4 -> tint(Color.White)
        5 -> tint(accent)
        else -> null
    }
    var box = modifier.size(if (wide) size * 1.5f else size, size).clip(shape)
    if (fill != null) box = box.background(fill)
    if (edge != null) box = box.border(if (pack == 3) 2.dp else 1.dp, edge, shape)
    Box(box, Alignment.Center) {
        val inset = if (fill != null) size * .14f else 0.dp
        Image(icon, label, Modifier.size(size - inset * 2).clip(if (fill != null) RoundedCornerShape(size / 5) else shape), colorFilter = filter)
    }
}

/** Style, shape and size of every app icon, with a live sample made from the person's own apps. */
@Composable
fun IconSettings(samples: List<App>, pack: Int, look: IconLook, setPack: (Int) -> Unit, setShape: (Int) -> Unit, setSize: (Int) -> Unit, close: () -> Unit) {
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        KeepFullScreen()
        Surface(Modifier.padding(24.dp).widthIn(max = 720.dp).fillMaxWidth(), shape = RoundedCornerShape(Radius.large),
            color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(tr("Icons"), style = MaterialTheme.typography.titleLarge)
                    TextButton(close) { Text(tr("Close")) }
                }
                Row(Modifier.fillMaxWidth().height(112.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    samples.take(3).forEach { AppIcon(it, it.name, 72.dp * look.scale) }
                }
                @Composable fun choice(title: String, names: List<String>, chosen: Int, pick: (Int) -> Unit) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        names.forEachIndexed { i, name -> FilterChip(i == chosen, { pick(i) }, { Text(name) }) }
                    }
                }
                choice(say("Shape", "Bentuk"), listOf(say("Square", "Petak"), say("Rounded", "Bulat sikit"), say("Round", "Bulat")), look.shape, setShape)
                choice(say("Size", "Saiz"), listOf(say("Small", "Kecil"), say("Medium", "Sederhana"), say("Large", "Besar")), look.size, setSize)
                val order = (8..11) + (0..7)
                choice(say("Icon pack", "Pek ikon"), order.map { iconPacks[it] }, order.indexOf(pack)) { setPack(order[it]) }
            }
        }
    }
}
