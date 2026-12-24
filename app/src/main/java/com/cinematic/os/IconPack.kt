package com.cinematic.os

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*

val iconPacks = listOf("Original", "Glass", "Cinema Gold", "Soft Neon", "Minimal Mono", "Follow theme", "Glass and theme", "Poster tile", "Android TV")
val LocalIconPack = compositionLocalOf { 0 }

// Greyscale, then multiplied by one colour. The app's own artwork is kept
private fun tint(c: Color): ColorFilter {
    fun row(v: Float) = floatArrayOf(.3f * v, .59f * v, .11f * v, 0f, 0f)
    return ColorFilter.colorMatrix(ColorMatrix(row(c.red) + row(c.green) + row(c.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

@Composable
fun AppIcon(app: App, label: String?, size: Dp, modifier: Modifier = Modifier) {
    val pack = LocalIconPack.current
    val icon = app.icon
    if (pack == 8) {
        // Android TV style: the app's own TV banner if it has one, otherwise icon and name
        Box(modifier.size(size * 1.78f, size).clip(RoundedCornerShape(8.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF3C4356), Color(0xFF1C202B)))), Alignment.Center) {
            val banner = app.banner
            if (banner != null) Image(banner, label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Row(Modifier.padding(6.dp).semantics(mergeDescendants = true) { label?.let { contentDescription = it } },
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Image(icon, null, Modifier.size(size * .5f).clip(RoundedCornerShape(8.dp)))
                Text(app.name, color = Color.White, maxLines = 2, fontSize = (size.value / 6).sp)
            }
        }
        return
    }
    val accent = MaterialTheme.colorScheme.primary
    val gold = Color(0xFFF4C95D)
    val shape = RoundedCornerShape(size / 4)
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
        Image(icon, label, Modifier.size(size - inset * 2).clip(RoundedCornerShape(size / 5)), colorFilter = filter)
    }
}
