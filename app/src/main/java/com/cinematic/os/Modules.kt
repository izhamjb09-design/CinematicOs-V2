package com.cinematic.os

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.FontVariationAxis
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** What the climate control, the widgets, the live island and the lock screen have in common: fonts, icons, light or dark, and the bedroom behind them. */

val LocalMods = compositionLocalOf { ModConfig() }

// ---- Fonts ----

/** The launcher's own fonts lie in the app; a font file of the person is copied into the launcher's folder. Each weight is read once. */
object OwnFonts {
    private val files = mapOf("Inter" to "inter", "Poppins" to "poppins", "Montserrat" to "montserrat", "Quicksand" to "quicksand", "Oswald" to "oswald", "Bebas Neue" to "bebas", "Playfair Display" to "playfair", "Cormorant Garamond" to "cormorant", "Space Mono" to "spacemono", "VT323" to "vt323", "Orbitron" to "orbitron", "Doto" to "doto", "Caveat" to "caveat")
    /** Families that come as one file per weight. */
    private val steps = mapOf("Poppins" to listOf(300, 500, 700), "Space Mono" to listOf(400, 700), "Bebas Neue" to listOf(400), "VT323" to listOf(400))
    private val read = ConcurrentHashMap<String, FontFamily>()
    fun of(c: Context, name: String, weight: Int): FontFamily = read.getOrPut("$name|$weight") {
        runCatching {
            if (name.startsWith("own:")) return@runCatching FontFamily(Typeface.Builder(File(folder(c), name.drop(4))).build()!!)
            val step = steps[name]?.minByOrNull { kotlin.math.abs(it - weight) }
            val path = "fonts/" + files.getValue(name) + (if (step != null) "-$step" else "") + ".ttf"
            val b = Typeface.Builder(c.assets, path)
            if (step == null) b.setFontVariationSettings(arrayOf(FontVariationAxis("wght", weight.toFloat())))
            FontFamily(b.build()!!)
        }.getOrDefault(FontFamily.SansSerif)
    }
    private fun folder(c: Context) = File(c.filesDir, "fonts").apply { mkdirs() }
    fun own(c: Context): List<String> = folder(c).list().orEmpty().sorted().map { "own:$it" }
    fun label(name: String) = if (name.startsWith("own:")) name.drop(4).substringBeforeLast('.') else name
    /** Copies a chosen file. Null when it is no font. */
    fun add(c: Context, uri: Uri): String? = runCatching {
        val named = c.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "font.ttf"
        val name = named.replace(Regex("[^A-Za-z0-9 ._-]"), "").take(40).ifBlank { "font.ttf" }
        val file = File(folder(c), name)
        c.contentResolver.openInputStream(uri)!!.use { from -> val bytes = from.readNBytesUpTo(12_000_000) ?: return null; file.writeBytes(bytes) }
        val head = file.inputStream().use { s -> ByteArray(4).also { s.read(it) } }
        val fine = head.contentEquals(byteArrayOf(0, 1, 0, 0)) || String(head) in listOf("OTTO", "true", "ttcf")
        if (!fine || runCatching { Typeface.Builder(file).build() }.getOrNull() == null) { file.delete(); null } else "own:$name"
    }.getOrNull()
    private fun java.io.InputStream.readNBytesUpTo(max: Int): ByteArray? { val out = java.io.ByteArrayOutputStream(); val b = ByteArray(65536); while (true) { val n = read(b); if (n < 0) return out.toByteArray(); out.write(b, 0, n); if (out.size() > max) return null } }
}
@Composable
fun rememberFont(name: String, weight: Int): FontFamily { val c = LocalContext.current; return remember(name, weight) { OwnFonts.of(c, name, weight) } }

/** The text settings of a widget or a clock. Sizes are in dp, because the frame around them does not grow with the tablet's text size. */
class Letter(val family: FontFamily, val factor: Float, val ink: Color, val accent: Color)
val LocalLetter = compositionLocalOf { Letter(FontFamily.Default, 1f, Color.White, Color.White) }
@Composable
fun Big(size: Number, text: String, modifier: Modifier = Modifier, color: Color = LocalLetter.current.ink, lines: Int = 1, line: Float = 1.14f, align: TextAlign? = null) {
    val l = LocalLetter.current
    val s = with(LocalDensity.current) { (size.toFloat() * l.factor).dp.toSp() }
    // One line takes exactly the height asked for; several of these fonts would claim much more
    val exact = if (lines > 1) Modifier else Modifier.layout { m, k -> val p = m.measure(k.copy(minHeight = 0, maxHeight = Constraints.Infinity)); val h = (s.toPx() * line).toInt(); layout(p.width, h) { p.place(0, (h - p.height) / 2) } }
    Text(text, modifier.then(exact), color, maxLines = lines, softWrap = lines > 1, overflow = if (lines > 1 || text.length > 11) TextOverflow.Ellipsis else TextOverflow.Visible, textAlign = align,
        style = TextStyle(fontFamily = l.family, fontSize = s, lineHeight = s * line, fontFeatureSettings = "lnum, tnum", letterSpacing = 0.sp,
            // Exactly as high as asked for: some of these fonts keep a lot of room above and below
            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false), lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None)))
}

// ---- Icons that the line icons of the launcher do not have ----

private class Ico(val d: String, val turns: Int = 1, val fill: Boolean = false, val more: String = "")
private val MOD_ICONS = mapOf(
    "sv" to Ico("M12 3.5v17M8.5 7L12 3.5L15.5 7M8.5 17l3.5 3.5l3.5-3.5"), "sh" to Ico("M3.5 12h17M7 8.5L3.5 12L7 15.5M17 8.5l3.5 3.5l-3.5 3.5"), "swu" to Ico("M5 6h13M5 6l10 7M19.5 9a11 11 0 0 1-1.5 5"), "swd" to Ico("M5 6l10 8M5 6l3 13M15 18a11 11 0 0 1-4 2"),
    "d1" to Ico("M5 6h3M8 6l11-1.5M16 2.5L19 4.5L16.5 7.5"), "d2" to Ico("M5 6l13 4M14.5 6.3L18 10l-4.7 1.8"), "d3" to Ico("M5 6l10 9M14.5 10L15 15l-5-.3"), "d4" to Ico("M5 6l5.5 12.5M6.7 15.6l3.8 2.9l1.5-4.8"), "d5" to Ico("M6 5v14M2.5 15.5L6 19l3.5-3.5"),
    "h1" to Ico("M12 5L5 17M4.5 12.5L5 17l4.3-1.7"), "h2" to Ico("M12 5L8.5 18M5.7 14.8L8.5 18l4-1.7"), "h3" to Ico("M12 5v14M8.5 15.5L12 19l3.500-3.500"), "h4" to Ico("M12 5l3.5 13M11.5 16.3l4 1.7l2.8-3.200"), "h5" to Ico("M12 5l7 12M14.7 15.3L19 17l.5-4.500"), "wide" to Ico("M12 5v14M12 5l6.500 12M12 5L5.500 17M12 5l3.300 13.500M12 5L8.700 18.500"),
    "four" to Ico("M7 3.4a3.6 3.6 0 1 0 .01 0zM17 3.400a3.600 3.600 0 1 0 .01 0zM7 13.400a3.600 3.600 0 1 0 .01 0zM17 13.400a3.600 3.600 0 1 0 .01 0z", 1, true), "plug" to Ico("M9 3v5M15 3v5M6.500 8h11v3.500a5.500 5.500 0 0 1-11 0zM12 17v4"), "shield" to Ico("M12 3l7.500 3v5.500c0 4.500-3 7.700-7.500 9.500c-4.500-1.800-7.500-5-7.500-9.500V6zM8.800 12l2.300 2.300l4.200-4.600"),
    "glass" to Ico("M8.500 5h7a5 5 0 0 1 5 5v4a5 5 0 0 1-5 5h-7a5 5 0 0 1-5-5v-4a5 5 0 0 1 5-5zM7 9.500q2-2 5-2"), "star4" to Ico("M12 3.500l2 6.500l6.500 2l-6.500 2l-2 6.500l-2-6.500L3.500 12L10 10z"), "layers" to Ico("M12 4l8.500 4.500L12 13L3.500 8.500zM4.500 12.500L12 16.500l7.500-4M4.500 16.300L12 20.300l7.500-4"),
    "brush" to Ico("M20 4c-6 1-11 5.500-12.500 9.500l3 3C14.500 15 19 10 20 4zM7.500 13.500c-2.500 0-3.500 1.800-3.500 3.500c0 1.500-.7 2.300-1.500 2.800c3 .9 7.500.2 8-3.300"), "info" to Ico("M12 3a9 9 0 1 0 .01 0M12 11v5.500M12 7.600v.1"),
    "eye" to Ico("M2.5 12S6 5.500 12 5.500S21.500 12 21.500 12S18 18.500 12 18.500S2.500 12 2.500 12zM12 9.200a2.800 2.800 0 1 0 .01 0"), "heart" to Ico("M12 20S4 15 4 9.300A4.300 4.300 0 0 1 12 7a4.300 4.300 0 0 1 8 2.300C20 15 12 20 12 20z"), "heartf" to Ico("M12 20S4 15 4 9.300A4.300 4.300 0 0 1 12 7a4.300 4.300 0 0 1 8 2.300C20 15 12 20 12 20z", 1, true), "words" to Ico("M4 7h16M4 12h11M4 17h14"),
    "snow" to Ico("M12 12V2.6M9.5 4.3L12 6.7l2.5-2.4", 6), "autoa" to Ico("M4.2 9.6A8.3 8.3 0 0 1 19.3 8M19.8 14.4A8.3 8.3 0 0 1 4.7 16M20.6 4.900l-1 3.700l-3.500-1.200M3.400 19.100l1-3.700l3.500 1.200M9 15.500l3-7.500l3 7.500M10 13.100h4"),
    "drop" to Ico("M12 3c3.700 4.500 6 7.500 6 10.700a6 6 0 0 1-12 0C6 10.500 8.300 7.500 12 3z"), "fan" to Ico("M12.6 11.2C9.7 9.8 8.3 5 11.5 2.7c2.8-2 6.9.2 6.7 3.900c-.2 2.900-2.700 4.400-5.600 4.600z", 4, true),
    "swing" to Ico("M12 2.8v18.4M2.8 12h18.4M9.2 5.6L12 2.8l2.8 2.8M9.2 18.400l2.800 2.800l2.800-2.800M5.600 9.200L2.800 12l2.800 2.800M18.400 9.200l2.800 2.800l-2.800 2.800"),
    "leaf" to Ico("M20.7 3C11 2.900 4 6.300 4 13.600c0 1.600.4 3 1.100 4.100l-2 2.700l1.200 1l2.200-2.400c1.200.7 2.500 1 4 1C17.700 20 21.300 13 20.700 3z", 1, true, "M6.6 17.700L15.800 8M10.200 13.900V10.200M10.200 13.900h4"),
    "gauge" to Ico("M5.4 18.700a9.200 9.200 0 1 1 13.200 0M12 13.800l2-5.800M3.700 11.800h1.800M18.500 11.800h1.800M6.300 6.300l1.200 1.200M17.700 6.300l-1.200 1.200M12 3.600v1.600"), "moon" to Ico("M20.3 14.600A8.800 8.800 0 1 1 9.800 3.700a7 7 0 0 0 10.500 10.900z"),
    "clock" to Ico("M12 3a9 9 0 1 0 .01 0M12 7v5.200h4"), "wind" to Ico("M2.8 7.500q3-2.800 6.100 0t6.100 0t6.200 0M2.800 12.500q3-2.800 6.100 0t6.100 0t6.200 0M2.800 17.500q3-2.800 6.100 0t6.100 0t6.200 0"),
    "screen" to Ico("M3 5h18v12H3zM8.500 20.500h7M12 17v3.500M17.800 13.700v.1"), "feel" to Ico("M8.500 2.800a2.800 2.800 0 1 0 .01 0M3 17v-2a5 5 0 0 1 5-5h1.500M3 21h4M15.200 14.300V9a1.900 1.900 0 0 1 3.800 0v5.300a3.500 3.500 0 1 1-3.800 0zM17.100 13v4"),
    "quiet" to Ico("M3.500 9.300v5.400h3.700l5 4V5.300l-5 4zM15.500 9.300a3.900 3.900 0 0 1 0 5.400M18.200 6.800a7.500 7.500 0 0 1 0 10.400"), "spark" to Ico("M10.500 3.500q1.400 6.600 8 8q-6.600 1.400-8 8q-1.400-6.600-8-8q6.600-1.400 8-8zM18.800 16.300v4.400M16.600 18.500h4.400"),
    "tree" to Ico("M12 21v-9.500M12 17l3-2.700M12 14.500l-2.600-2.200M8.500 17.500a4 4 0 0 1-3.300-6.500a3.900 3.900 0 0 1 2.600-5.700a4.500 4.500 0 0 1 8.400 0a3.900 3.900 0 0 1 2.600 5.700a4 4 0 0 1-3.300 6.500"),
    "power" to Ico("M12 3.500v8M7.200 6.500a7.800 7.800 0 1 0 9.600 0"), "ban" to Ico("M12 3a9 9 0 1 0 .01 0M8.300 8.300l7.400 7.400M15.700 8.300l-7.400 7.400"), "unlock" to Ico("M6 11h12v9H6zM8.500 11V8a3.500 3.500 0 0 1 6.800-1.200"), "locked" to Ico("M6 11h12v9H6zM8.500 11V8a3.500 3.500 0 0 1 7 0v3"),
    "sun" to Ico("M12 2.500v2.200", 8, false, "M12 7.800a4.200 4.200 0 1 0 .01 0"), "part" to Ico("M9 4.500v-2M4.200 6.300L2.800 4.900M14 6.300l1.400-1.400M2.300 11.200h2M5.300 9.300A4.200 4.200 0 0 1 12.600 7M9 19.500a3.500 3.500 0 0 1-.3-7a4.800 4.800 0 0 1 9.200-1A4 4 0 0 1 18 19.500z"),
    "partnight" to Ico("M13 3.200a4.600 4.600 0 0 0 6.300 5.400M9 19.500a3.500 3.500 0 0 1-.3-7a4.800 4.800 0 0 1 9.200-1A4 4 0 0 1 18 19.500z"), "clouds" to Ico("M7 18.500a4 4 0 0 1-.4-8a5.500 5.500 0 0 1 10.600-1.200A4.700 4.700 0 0 1 17 18.500z"),
    "wet" to Ico("M7 15a4 4 0 0 1-.4-7.900A5.500 5.500 0 0 1 17.200 6A4.600 4.600 0 0 1 17 15zM8.500 18l-1 2.500M12.500 18l-1 2.500M16.500 18l-1 2.500"), "storm" to Ico("M7 14.500a4 4 0 0 1-.4-7.900a5.500 5.500 0 0 1 10.600-1.100A4.600 4.600 0 0 1 17 14.500M12.800 11.500l-2.600 4.300h3.400L11 20.500"),
    "buds" to Ico("M8 4a3.500 3.500 0 0 0-1 6.800V19a1.500 1.500 0 0 0 3 0V7.500M16 4a3.500 3.500 0 0 1 1 6.800V19a1.500 1.500 0 0 1-3 0V7.500"), "keys" to Ico("M2.500 7h19v11h-19zM6 10.500h.1M9 10.500h.1M12 10.500h.1M15 10.500h.1M18 10.500h.1M8 14.500h8"), "down" to Ico("M12 4v11M7.500 10.500L12 15l4.500-4.500M5 20h14"),
    "isle" to Ico("M7 8h10a4 4 0 0 1 0 8H7a4 4 0 0 1 0-8zM7 12h.1"), "camera" to Ico("M4 8h3.500L9 5.500h6L16.500 8H20v11H4zM12 9.700a3.300 3.300 0 1 0 .01 0"), "undo" to Ico("M8 6L4 10l4 4M4.500 10H15a4.700 4.700 0 0 1 0 9.400h-3"))
/** Icons with fine lines; names unknown here come from the launcher's own set. */
@Composable
fun ModIcon(name: String, size: Dp, color: Color = LocalContentColor.current, line: Float = 1.8f) {
    val ico = MOD_ICONS[name] ?: return LineIcon(name, color, size)
    val (main, more) = remember(name) {
        val one = PathParser().parsePathString(ico.d).toPath().asAndroidPath()
        val all = android.graphics.Path()
        repeat(ico.turns) { i -> val m = android.graphics.Matrix().apply { setRotate(i * 360f / ico.turns, 12f, 12f) }; all.addPath(one, m) }
        all.asComposePath() to ico.more.takeIf { it.isNotEmpty() }?.let { PathParser().parsePathString(it).toPath() }
    }
    Canvas(Modifier.size(size)) { scale(this.size.width / 24f, Offset.Zero) {
        val s = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (ico.fill) { drawPath(main, color); if (more != null) drawPath(more, Color.Black.copy(alpha = .35f), style = Stroke(1.5f, cap = StrokeCap.Round)) }
        else { drawPath(main, color, style = s); if (more != null) drawPath(more, color, style = s) }
    } }
}

// ---- Light or dark, and the accent ----

class Tint(val light: Boolean, val ink: Color, val accent: Color, val strong: Color, val deep: Color) {
    val soft get() = ink.copy(alpha = .72f); val faint get() = ink.copy(alpha = if (light) .16f else .19f); val tile get() = ink.copy(alpha = if (light) .07f else .08f)
    val sheet get() = if (light) Color(0xF7FBFAF8) else Color(0xF7171A24)
}
/** Every module takes the launcher's own theme, unless the person asks for light or dark. */
@Composable
fun tintOf(tone: Tone): Tint {
    val scheme = MaterialTheme.colorScheme
    return remember(tone, scheme) {
        val light = when (tone) { Tone.LIGHT -> true; Tone.DARK -> false; else -> scheme.background.luminance() > .5f }
        val hsl = FloatArray(3); androidx.core.graphics.ColorUtils.colorToHSL(scheme.primary.toArgb(), hsl)
        fun at(l: Float) = Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1].coerceAtMost(.88f), l)))
        Tint(light, if (light) Color(0xFF171B26) else Color.White, if (light) at(.42f) else at(hsl[2].coerceAtLeast(.72f)), at(.60f), at(.49f))
    }
}

// ---- The bedroom ----

/** Where the Home page stands, read only while drawing. */
object Room {
    var scroll: () -> Float = { 0f }
    /** Whether the picture is behind the page, so that glass can show it blurred. */
    var on by mutableStateOf(false)
    fun part(density: Float) = (scroll() / (520 * density)).coerceIn(0f, 1f)
    /** Size and place of the picture on a screen, which it fills. */
    fun place(iw: Int, ih: Int, w: Float, h: Float): FloatArray {
        // It follows the tilt of the tablet, and the glass shows the same place because it asks here too
        val s = maxOf(w / iw, h / ih) * Tilt.room
        return floatArrayOf((w - iw * s) * (if (h > w) .38f else .5f) + w * Tilt.dx, (h - ih * s) * .5f + h * Tilt.dy, iw * s, ih * s)
    }
}
/** The bedroom of Home at full size; for the first moment a soft one. */
@Composable
fun roomPicture(id: String = LocalLook.current.home): ImageBitmap { val room = if (isRoom(id)) id else "room"; return rememberPaper(room, Part.FULL) ?: roomSoft(room) }
/** The bedroom small and blurred, for glass that shows what lies behind it. */
@Composable
fun roomSoft(id: String): ImageBitmap { val c = LocalContext.current; val first = ImageBitmap.imageResource(R.drawable.room_soft)
    return if (id == "room" || !isRoom(id)) first else remember(id) { runCatching { c.assets.open("walls/b_$id.jpg").use { android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap() }.getOrDefault(first) } }
/** The light of the aircond on any bedroom: blue for cold, amber for warm. The same picture is drawn once more in these colours. */
val ROOM_COLD = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(-0.066f, 0.96f, -0.103f, 0f, 9.43f, -0.17f, 1.175f, -0.044f, 0f, 11.98f, 0.563f, -0.216f, 0.699f, 0f, 17.85f, 0f, 0f, 0f, 1f, 0f)))
val ROOM_HOT = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(0.215f, 0.5f, 0.201f, 0f, 56.61f, -0.472f, 1.255f, 0.023f, 0f, 25.5f, -0.13f, 0.346f, 0.337f, 0f, 4.84f, 0f, 0f, 0f, 1f, 0f)))
@Composable
fun RoomBackdrop() {
    val picture = roomPicture()
    val ground = MaterialTheme.colorScheme.background
    val light = ground.luminance() > .5f
    DisposableEffect(Unit) { Room.on = true; onDispose { Room.on = false } }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(ground)
        val at = Room.place(picture.width, picture.height, size.width, size.height)
        val p = Room.part(density); val up = Room.scroll().coerceAtMost(size.height * 3) * .3f
        drawImage(picture, dstOffset = IntOffset(at[0].toInt(), (at[1] - up).toInt()), dstSize = IntSize(at[2].toInt() + 1, at[3].toInt() + 1), alpha = 1f - p * .86f, filterQuality = FilterQuality.Medium)
        listOf(ROOM_COLD to Climate.chill, ROOM_HOT to Climate.warm).forEach { (shade, k) -> if (k > 0f && p < 1f) drawImage(picture, colorFilter = shade, dstOffset = IntOffset(at[0].toInt(), (at[1] - up).toInt()), dstSize = IntSize(at[2].toInt() + 1, at[3].toInt() + 1), alpha = k * (1f - p * .86f), filterQuality = FilterQuality.Medium) }
        val end = size.height - up
        val fade = p * .62f
        if (fade > 0f) drawRect(Brush.verticalGradient(listOf(Color.Transparent, ground), end - size.height * fade, end))
        if (end < size.height) drawRect(ground, Offset(0f, end), androidx.compose.ui.geometry.Size(size.width, size.height - end))
        // The words of the tabs stay readable
        drawRect(Brush.verticalGradient(0f to ground.copy(alpha = if (light) .72f else .62f), .12f to ground.copy(alpha = if (light) .34f else .24f), .26f to Color.Transparent))
        if (light) drawRect(Brush.verticalGradient(.7f to Color.Transparent, 1f to ground.copy(alpha = .5f)))
    }
}
/** Frosted glass: the part of the bedroom behind it, blurred beforehand, under a tint. Nothing has to be blurred while the page moves. */
fun Modifier.frost(tint: Tint, radius: Dp, fixed: Boolean = false): Modifier = composed {
    val look = LocalLook.current; if (look.classic) return@composed plainCard(look, tint.light, radius)
    val soft = roomSoft(if (fixed) "room" else look.home)
    val screen = androidx.compose.ui.platform.LocalView.current.rootView
    val shape = RoundedCornerShape(radius); val pane = rememberPane(tint); val brush = remember(pane) { pane.brush() }; val behind = LocalBehind.current
    var where by remember { mutableStateOf(Offset.Zero) }
    val ground = MaterialTheme.colorScheme.background
    onGloballyPositioned { where = it.positionInRoot() }.softShadow(look.shadow, radius).clip(shape).drawBehind {
        val w = screen.width.toFloat(); val h = screen.height.toFloat()
        if (Room.on && !pane.blurred) drawRect(brush)
        else if (!Room.on && !fixed && behind != null) { if (pane.blurred) screenPicture(behind, where, w, h); drawRect(brush) }
        else if ((Room.on || fixed) && w > 0 && h > 0) {
            val at = Room.place(soft.width, soft.height, w, h); val up = if (fixed) 0f else Room.scroll().coerceAtMost(h * 3) * .3f
            drawRect(ground)
            drawImage(soft, dstOffset = IntOffset((at[0] - where.x).toInt(), (at[1] - up - where.y).toInt()), dstSize = IntSize(at[2].toInt() + 1, at[3].toInt() + 1), alpha = if (fixed) 1f else 1f - Room.part(density) * .86f, filterQuality = FilterQuality.Medium)
            if (!fixed) listOf(ROOM_COLD to Climate.chill, ROOM_HOT to Climate.warm).forEach { (shade, k) -> if (k > 0f) drawImage(soft, colorFilter = shade, dstOffset = IntOffset((at[0] - where.x).toInt(), (at[1] - up - where.y).toInt()), dstSize = IntSize(at[2].toInt() + 1, at[3].toInt() + 1), alpha = k * (1f - Room.part(density) * .86f), filterQuality = FilterQuality.Medium) }
            drawRect(brush)
        } else drawRect(if (tint.light) Brush.linearGradient(listOf(Color(0xE6FFFFFF), Color(0xCCF4EFE8))) else Brush.linearGradient(listOf(Color(0xC2595663), Color(0xCC34313D), Color(0xD126242F))))
    }.drawWithContent { drawContent(); rim(pane, radius.toPx()) }
}

/** One line of text in the ordinary font of the launcher, in dp. */
@Composable
fun Say(text: String, size: Number, color: Color, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Medium, lines: Int = 1, align: TextAlign? = null) {
    val s = with(LocalDensity.current) { size.toFloat().dp.toSp() }
    Text(text, modifier, color, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align, style = TextStyle(fontSize = s, lineHeight = s * 1.24f, fontWeight = weight))
}
