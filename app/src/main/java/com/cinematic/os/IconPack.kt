package com.cinematic.os

import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithContent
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

val iconPacks = listOf("Original", "Glass", "Cinema Gold", "Soft Neon", "Minimal Mono", "Follow theme", "Glass and theme", "Poster tile", "Android TV", "Android TV Dark", "Android TV White", "Android TV Glass", "Liquid Glass", "Tinted Glass")
/** The card packs made for this launcher. */
fun isCardPack(pack: Int) = pack in 8..13
val LocalIconPack = compositionLocalOf { 8 }

/** [round] 0 is square and 100 fully round. [size] 0 small to 2 large. [form] is the card's proportion, [name] where the app's name goes: 0 below, 1 on the card, 2 nowhere. */
data class IconLook(val round: Int = 30, val size: Int = 1, val form: Int = 0, val name: Int = 0) {
    val scale get() = when (size) { 0 -> .8f; 2 -> 1.35f; else -> 1f }
    val ratio get() = when (form) { 1 -> 1.34f; 2 -> 1f; else -> 1.78f }
    /** Smallest grid column that fits a card. */
    val column get() = when (form) { 1 -> 116.dp; 2 -> 100.dp; else -> 144.dp }
    fun corner(height: Dp) = RoundedCornerShape(height / 2 * (round.coerceIn(0, 100) / 100f))
}
val LocalIconLook = compositionLocalOf { IconLook() }

// Greyscale, then multiplied by one colour. The app's own artwork is kept
private fun tint(c: Color): ColorFilter {
    fun row(v: Float) = floatArrayOf(.3f * v, .59f * v, .11f * v, 0f, 0f)
    return ColorFilter.colorMatrix(ColorMatrix(row(c.red) + row(c.green) + row(c.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

/** The app's own colour, held in a range where all cards belong together. */
private fun calmCard(color: Int): Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(color, hsl)
    when {
        hsl[2] > .8f || (hsl[1] < .1f && hsl[2] > .55f) -> { hsl[1] = hsl[1].coerceAtMost(.3f); hsl[2] = .945f }
        hsl[2] < .17f || hsl[1] < .1f -> { hsl[1] = hsl[1].coerceAtMost(.22f); hsl[2] = .155f }
        else -> { hsl[1] = hsl[1].coerceAtMost(.74f); hsl[2] = hsl[2].coerceIn(.34f, .54f) }
    }
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}

/** Shape settings with a live example; the choice is saved when the finger rests. */
@Composable
fun IconShapeSettings(samples: List<App>, look: IconLook, cards: Boolean, round: (Int) -> Unit, form: (Int) -> Unit, name: (Int) -> Unit) {
    var now by remember { mutableIntStateOf(look.round) }
    LaunchedEffect(now) { if (now != look.round) { kotlinx.coroutines.delay(250); round(now) } }
    val live = look.copy(round = now)
    CompositionLocalProvider(LocalIconLook provides live) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()).padding(14.dp), Arrangement.spacedBy(14.dp)) {
            samples.forEach { app ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppIcon(app, app.name, 66.dp * live.scale)
                    if (!cards || live.name == 0) Text(app.name, Modifier.widthIn(max = 100.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Text(say("Roundness: $now%", "Kebulatan ikon: $now%"), style = MaterialTheme.typography.titleMedium)
        FatSlider("touch", if (now == 0) say("Square", "Petak") else if (now == 100) say("Round", "Bulat penuh") else "$now%", now / 100f) { now = (it * 100).toInt().let { v -> if (v < 3) 0 else if (v > 97) 100 else v } }
    }
    val steps = listOf(0, 15, 30, 55, 100)
    PanelChoice(say("Quick shapes", "Bentuk pantas"), listOf(say("Square", "Petak"), say("Slight", "Sikit"), say("Soft", "Lembut"), say("Very soft", "Sangat lembut"), say("Round", "Bulat")), steps.indexOf(now)) { now = steps[it] }
    if (cards) {
        PanelChoice(say("Card form", "Bentuk kad"), listOf(say("Wide 16:9", "Lebar 16:9"), say("Medium 4:3", "Sederhana 4:3"), say("Equal sides 1:1", "Sama sisi 1:1")), look.form, form)
        PanelChoice(say("App name", "Nama app"), listOf(say("Below the card", "Bawah kad"), say("On the card", "Dalam kad"), say("Hidden", "Sorok")), look.name, name)
    }
}

@Composable
fun AppIcon(app: App, label: String?, size: Dp, modifier: Modifier = Modifier, /** A card also when it is small */ card: Boolean = false) {
    val worn = rememberDress(app, only = true); if (worn.picture != null) { val whole = remember(app, worn.picture) { app.copy(icon = worn.picture, logo = worn.picture, tile = true, banner = null) }; CompositionLocalProvider(LocalKit provides PLAIN_KIT) { AppIcon(whole, label, size, modifier, card) }; return }
    val pack = LocalIconPack.current
    val icon = app.icon
    val skin = CinematicThemeEngine.now; val look = LocalIconLook.current.let { if (skin == Skin.ORIGINAL) it else it.copy(round = CinematicThemeEngine.corner(it.round)) }
    val mark = if (skin == Skin.NOTHING) rememberMark(app) else null
    // Tiny icons in lists stay plain: a card with a name would be unreadable there
    if (isCardPack(pack) && (card || size >= 50.dp)) {
        // Android TV card: one calm surface, the logo always at the same visual weight
        val own = remember(app.color) { calmCard(app.color) }
        val paper = when (pack) { 9 -> Color(0xFF1D2027); 10 -> Color(0xFFF3F4F6); 11 -> Color.White.copy(alpha = .15f); 13 -> lerp(MaterialTheme.colorScheme.primary, Color(0xFF101A38), .45f); else -> own }
        val dressed = if (skin == Skin.ORIGINAL) null else remember(own, skin) { CinematicThemeEngine.card(own) }
        val ink = dressed?.second ?: if (pack != 11 && paper.luminance() > .45f) Color(0xFF22252B) else Color.White
        val width = size * look.ratio
        val shape = look.corner(size)
        if (pack == 12 && skin == Skin.ORIGINAL || skin == Skin.IOS && look.name != 1) { ClearIcon(app, width, size, size / 2 * (look.round.coerceIn(0, 100) / 100f), modifier.semantics(mergeDescendants = true) { label?.let { contentDescription = it } }); return }
        val fill = remember(paper) { if (pack == 11) SolidColor(paper) else if (pack >= 12) Brush.linearGradient(listOf(lerp(paper, Color.White, .35f).copy(alpha = .8f), paper.copy(alpha = .64f), lerp(paper, Color.White, .2f).copy(alpha = .72f))) else Brush.verticalGradient(listOf(lerp(paper, Color.White, .1f), paper, lerp(paper, Color.Black, .1f))) }
        Box(modifier.size(width, size).clip(shape).background(dressed?.first ?: fill).then(if (skin == Skin.NOTHING) Modifier.border(1.dp, Color.White.copy(alpha = .3f), shape) else if (pack >= 12 && skin == Skin.ORIGINAL || skin == Skin.IOS) Modifier.drawWithContent { drawContent(); glassEdge(look.round / 100f) } else Modifier.border(1.dp, Color.White.copy(alpha = .12f), shape))
            .semantics(mergeDescendants = true) { label?.let { contentDescription = it } }, Alignment.Center) {
            val banner = app.banner
            val art = mark ?: app.logo ?: icon
            val tile = mark == null && (app.logo == null || app.tile)
            // Equal area instead of equal height: a wide logo and a square one look the same size
            @Composable fun logo(weight: Float, widest: Dp) {
                val aspect = art.width / art.height.coerceAtLeast(1).toFloat()
                val side = size * if (tile) weight * 1.08f else weight
                val root = kotlin.math.sqrt(aspect)
                val fit = minOf(1f, widest / (side * root), size * .64f / (side / root))
                val w = side * root * fit
                val h = side / root * fit
                Image(art, null, Modifier.size(w, h).then(if (tile) Modifier.clip(RoundedCornerShape(h * .24f)) else Modifier), filterQuality = FilterQuality.Medium)
            }
            if (banner != null && pack == 8 && look.form == 0 && skin != Skin.NOTHING) Image(banner, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else if (look.name == 1 && look.form < 2) {
                // A 4:3 card has little room, so its sign and edges give some to the name
                val slim = look.form == 1; val side = if (slim) size * (.075f + look.round * .0007f) else size * (.12f + look.round * .0012f); val nook = if (slim) .42f else .5f; val gap = if (slim) .06f else .1f
                val word = app.name.split(' ').maxOf { it.length }.coerceAtLeast(1)
                val wish = minOf(size.value / 5.4f, (width - side * 2 - size * (nook + gap)).value / (word * .5f)).coerceAtLeast(size.value / 9)
                val dense = LocalDensity.current; val font = androidx.compose.material3.LocalTextStyle.current
                // The longest word is measured in the tablet's own font, and the letters shrink until it stands on one line
                val fonts = androidx.compose.ui.platform.LocalFontFamilyResolver.current; val letter = remember(app.name, wish, width, side, font, dense) { NameSizes.getOrPut(listOf(app.name, wish, width, side, dense.density, dense.fontScale, font.fontFamily)) { val measure = androidx.compose.ui.text.TextMeasurer(fonts, dense, androidx.compose.ui.unit.LayoutDirection.Ltr, 0); val longest = app.name.split(' ').maxByOrNull { it.length }.orEmpty(); val w = measure.measure(longest, font.copy(fontSize = wish.sp, fontWeight = FontWeight.Medium), softWrap = false, maxLines = 1).size.width; val room = with(dense) { (width - side * 2 - size * (nook + gap)).toPx() } - 2f; if (w <= room || w == 0) wish else maxOf(wish * room / w, 5.5f) } }
                Row(Modifier.fillMaxWidth().padding(horizontal = side), Arrangement.spacedBy(size * gap), Alignment.CenterVertically) {
                    Box(Modifier.width(size * nook), Alignment.Center) { logo(if (slim) .38f else .42f, size * nook) }
                    Text(app.name, Modifier.weight(1f), color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        fontSize = letter.sp, lineHeight = (letter * 1.2f).sp, fontWeight = FontWeight.Medium)
                }
            } else logo(if (look.form == 2) .5f else .52f, width * .66f)
        }
        return
    }
    if (skin == Skin.NOTHING) { Box(modifier.size(if (pack == 7) size * 1.5f else size, size).clip(look.corner(size)).background(Color(0xFF101010)).border(1.dp, Color.White.copy(alpha = .3f), look.corner(size)).semantics(mergeDescendants = true) { label?.let { contentDescription = it } }, Alignment.Center) { if (mark != null) Image(mark, null, Modifier.size(size * .56f)) }; return }
    val accent = MaterialTheme.colorScheme.primary
    val gold = Color(0xFFF4C95D)
    val shape = look.corner(size)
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

/** Light on the rim of a drop of glass: strong at the top left, fainter at the bottom right. */
private fun DrawScope.glassEdge(round: Float) { val r = size.height / 2 * round.coerceIn(0f, 1f); val w = 1.6.dp.toPx(); drawRect(Brush.radialGradient(listOf(Color(0x59FFFFFF), Color.Transparent), Offset(size.width * .2f, 0f), size.width * .7f))
    drawRoundRect(Brush.linearGradient(0f to Color(0xD9FFFFFF), .4f to Color(0x1FFFFFFF), .7f to Color(0x14FFFFFF), 1f to Color(0x80FFFFFF)), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius((r - w / 2).coerceAtLeast(0f)), style = Stroke(w)) }

/** Letter sizes already worked out, so that an icon that scrolls into view again is not measured again. */
private val NameSizes = HashMap<List<Any?>, Float>()

private val PLAIN_KIT = Kit()
