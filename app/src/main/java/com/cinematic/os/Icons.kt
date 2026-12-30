package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/*
 * The icon collections. The basic apps of the system (clock, camera, notes ...) get a sign drawn here in the manner of each identity. Every other app keeps its
 * own official sign, laid on a tile of the identity. Single icons can be changed, and icon packs of others are read the way their makers publish them.
 */

val LocalKit = compositionLocalOf { Kit() }

object IconPacks {
    class Pack(val pkg: String, val name: String)
    private class Index(val res: Resources, val pkg: String, val apps: Map<String, String>, val exact: Map<String, String>)
    private val asks = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme", "org.adw.launcher.icons.ACTION_PICK_ICON", "com.teslacoilsw.launcher.THEME")
    private val books = HashMap<String, Index?>(); private val made = object : LruCache<String, ImageBitmap>(12 * 1024 * 1024) { override fun sizeOf(k: String, v: ImageBitmap) = v.width * v.height * 4 }
    fun installed(c: Context): List<Pack> = asks.flatMap { a -> runCatching { c.packageManager.queryIntentActivities(Intent(a), 0) }.getOrDefault(emptyList()) }.map { it.activityInfo.packageName }.distinct().mapNotNull { p -> runCatching { Pack(p, c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(p, 0)).toString()) }.getOrNull() }.sortedBy { it.name.lowercase() }
    /** The list every icon pack carries: which app has which picture. */
    @Synchronized private fun book(c: Context, pkg: String): Index? = books.getOrPut(pkg) { runCatching { val res = c.packageManager.getResourcesForApplication(pkg); val apps = HashMap<String, String>(); val exact = HashMap<String, String>()
        @Suppress("DiscouragedApi") val id = res.getIdentifier("appfilter", "xml", pkg)
        val file = if (id == 0) res.assets.open("appfilter.xml") else null
        try { val x: XmlPullParser = if (id != 0) res.getXml(id) else XmlPullParserFactory.newInstance().newPullParser().apply { setInput(file, "UTF-8") }
            while (x.next() != XmlPullParser.END_DOCUMENT) if (x.eventType == XmlPullParser.START_TAG && x.name == "item") { val who = x.getAttributeValue(null, "component") ?: continue; val what = x.getAttributeValue(null, "drawable") ?: continue; val full = who.substringAfter('{', "").substringBefore('}'); if ('/' in full) { exact.putIfAbsent(full, what); apps.putIfAbsent(full.substringBefore('/'), what) } } } finally { file?.close() }
        Index(res, pkg, apps, exact) }.getOrNull() }
    /** All pictures of a pack, by name, for choosing one by hand. */
    fun names(c: Context, pkg: String): List<String> = book(c, pkg)?.let { it.exact.values.distinct().sorted() }.orEmpty()
    fun count(c: Context, pkg: String, apps: List<App>) = book(c, pkg)?.let { b -> apps.count { it.real in b.apps } } ?: 0
    fun peek(key: String): ImageBitmap? = made.get(key)
    private fun keep(key: String, b: ImageBitmap?) = b?.also { made.put(key, it) }
    fun drawable(c: Context, pkg: String, name: String): ImageBitmap? { val key = "$pkg/$name"; made.get(key)?.let { return it }; val b = book(c, pkg) ?: return null
        @Suppress("DiscouragedApi") val id = b.res.getIdentifier(name, "drawable", pkg).let { if (it == 0) b.res.getIdentifier(name, "mipmap", pkg) else it }; if (id == 0) return null
        return keep(key, runCatching { @Suppress("DEPRECATION") b.res.getDrawable(id, null).toBitmap(192, 192).asImageBitmap() }.getOrNull()) }
    fun forApp(c: Context, pkg: String, app: App): ImageBitmap? { val b = book(c, pkg) ?: return null; val own = runCatching { c.packageManager.getLaunchIntentForPackage(app.real)?.component?.let { it.packageName + "/" + it.className } }.getOrNull(); val name = b.exact[own] ?: b.apps[app.real] ?: return null; return drawable(c, pkg, name) }
    // ---- Pictures of the person ----
    private fun folder(c: Context) = File(c.filesDir, "icons").apply { mkdirs() }
    fun file(c: Context, name: String): ImageBitmap? { val key = "file:$name"; made.get(key)?.let { return it }; return keep(key, runCatching { val f = File(folder(c), File(name).name); ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)).asImageBitmap() }.getOrNull()) }
    /** A square of 192 points from the middle of the picture. The picture itself stays where it is. */
    fun take(c: Context, uri: Uri): String? = runCatching { val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ -> val s = minOf(info.size.width, info.size.height).coerceAtLeast(1); val k = 192f / s; val w = (info.size.width * k).toInt().coerceAtLeast(192); val h = (info.size.height * k).toInt().coerceAtLeast(192); d.setTargetSize(w, h); d.crop = android.graphics.Rect((w - 192) / 2, (h - 192) / 2, (w - 192) / 2 + 192, (h - 192) / 2 + 192); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE }
        val name = "i" + System.currentTimeMillis() + ".png"; File(folder(c), name).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; name }.getOrNull()
    fun release() = made.trimToSize(3 * 1024 * 1024)
}

/** What an app wears now: a whole picture, a sign of the collection, or neither for its own official sign. */
class Dress(val picture: ImageBitmap? = null, val sign: String? = null)
private val PLAIN = Dress()
@Composable
fun rememberDress(app: App, /** Without the signs of the collection */ only: Boolean = false): Dress { val kit = LocalKit.current; val c = LocalContext.current; val own = kit.own[app.pkg]
    val sign = when { own?.startsWith("sign:") == true -> own.drop(5); own != null || only || kit.pack != THEME_PACK -> null; else -> remember(app.real, app.pkg) { Entries.signs[app.pkg] ?: signOf(app.real) } }
    if (sign != null && sign in SIGNS) return remember(sign) { Dress(sign = sign) }
    if (own == OWN_ICONS || own == null && kit.pack == OWN_ICONS && !only) return remember(app.icon) { Dress(app.icon) }
    val key = when { own != null -> own; kit.pack == THEME_PACK || kit.pack == OWN_ICONS -> null; else -> "for:" + kit.pack + ":" + app.pkg } ?: return PLAIN
    val at = when { key.startsWith("pack:") -> key.drop(5); else -> key }
    val got by produceState(Found9.peek(at), at) { if (value == null) value = withContext(Dispatchers.IO) { val b = when { key.startsWith("file:") -> IconPacks.file(c, key.drop(5)); key.startsWith("pack:") -> IconPacks.drawable(c, at.substringBefore('/'), at.substringAfter('/')); else -> IconPacks.forApp(c, kit.pack, app) }; Found9.keep(at, b) } }
    return remember(got) { got?.b?.let { Dress(it) } ?: PLAIN } }
/** Also remembers that a pack has nothing for an app, so that it is asked once only. */
private object Found9 { class It(val b: ImageBitmap?); private val all = LruCache<String, It>(400); fun peek(k: String): It? = all.get(k); fun keep(k: String, b: ImageBitmap?) = It(b).also { all.put(k, it) } }

/** Roundness of icons as a part of their size. */
fun iconCorner(kit: Kit): Float = when (kit.form) { 0 -> .5f; 1 -> .37f; 2 -> .235f; 3 -> .08f; else -> when (CinematicThemeEngine.now) { Skin.ONEUI -> .37f; Skin.NOTHING -> .5f; Skin.IOS -> .235f; else -> .3f } }

// ---- The signs ----

val SIGNS: Map<String, String> = mapOf(
    "phone" to "M6.500 3.500h3l1.500 4-2 1.500a11 11 0 0 0 6 6l1.500-2 4 1.500v3a2 2 0 0 1-2.200 2A17 17 0 0 1 4.500 5.700a2 2 0 0 1 2-2.200z", "chat" to "M4 6.500a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-6.500l-4.500 3.500v-3.500H6a2 2 0 0 1-2-2zM8.500 10.500h.01M12 10.500h.01M15.500 10.500h.01",
    "mail" to "M3.500 6.500h17v11h-17zM4 7l8 6 8-6", "contact" to "M12 12a3.500 3.500 0 1 0 0-7 3.500 3.500 0 0 0 0 7zM5 19.500a7 7 0 0 1 14 0", "calendar" to "M4.500 6h15v13.500h-15zM4.500 10h15M8.500 3.500V7M15.500 3.500V7", "clock" to "M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM12 7.500V12l3 2",
    "calc" to "M6.500 3.500h11v17h-11zM9.300 7.300h5.400M9.500 11.500h.01M12 11.500h.01M14.500 11.500h.01M9.500 14.500h.01M12 14.500h.01M14.500 14.500h.01M9.500 17.500h.01M12 17.500h.01M14.500 17.500h.01", "camera" to "M4 8h3.500l1.500-2.500h6L16.500 8H20v11H4zM12 10a3.300 3.300 0 1 0 0 6.600 3.300 3.300 0 0 0 0-6.600z",
    "gallery" to "M4 5h16v14H4zM4 16l4.500-4.500 4 4 2.500-2.500 5 5M15.500 8.500h.01", "folder" to "M3.500 6.500h6l2 2.500h9v10h-17z", "note" to "M6 3.500h12v17H6zM9 8h6M9 12h6M9 16h3.500", "mic" to "M12 3.500a2.500 2.500 0 0 0-2.500 2.500v5a2.500 2.500 0 0 0 5 0V6A2.500 2.500 0 0 0 12 3.500zM6.500 11a5.500 5.500 0 0 0 11 0M12 16.500v4",
    "record" to "M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z", "weather" to "M7 18a4 4 0 0 1 .300-8A5.500 5.500 0 0 1 17.800 11 3.500 3.500 0 0 1 17 18z", "globe" to "M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM4 12h16M12 4c2.500 2.300 3.500 5 3.500 8s-1 5.700-3.500 8c-2.500-2.300-3.500-5-3.500-8s1-5.700 3.500-8z",
    "compass" to "M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM15 9l-2 4-4 2 2-4z", "torch" to "M8.500 3.500h7v4l-1.500 2.500v10.500h-4V10L8.500 7.500zM12 13v1.500", "scan" to "M4 8V4.500h3.500M16.500 4.500H20V8M20 16v3.500h-3.500M7.500 19.500H4V16M4 12h16", "heart" to "M12 20S4 15 4 9.500A4 4 0 0 1 12 8a4 4 0 0 1 8 1.500C20 15 12 20 12 20z",
    "bulb" to "M9.500 17.500h5M10.500 20.500h3M12 3.500a6 6 0 0 0-3.500 10.800c.700.600 1 1.300 1 2.200h5c0-.900.300-1.600 1-2.200A6 6 0 0 0 12 3.500z", "bag" to "M5.500 8h13l1 12h-15zM8.500 8V7a3.500 3.500 0 0 1 7 0v1", "map" to "M12 21s6.500-6 6.500-11a6.500 6.500 0 0 0-13 0c0 5 6.500 11 6.500 11zM12 7.500a2.500 2.500 0 1 0 0 5 2.500 2.500 0 0 0 0-5z",
    "book" to "M12 6.500C9.500 4.800 6.500 4.500 4 5v13c2.500-.500 5.500-.200 8 1.500 2.500-1.700 5.500-2 8-1.500V5c-2.500-.500-5.500-.200-8 1.500zM12 6.500v13", "music" to "M9 17.500V6l10-2v11.500M9 17.500a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0zM19 15.500a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0z", "video" to "M4 5.500h16v13H4zM10 9.500v5l4.500-2.500z",
    "search" to "M10.500 4.500a6 6 0 1 0 0 12 6 6 0 0 0 0-12zM15 15l5 5", "mirror" to "M12 3.500a6 7 0 1 0 0 14 6 7 0 0 0 0-14zM12 17.500v3M8.500 20.500h7", "theme" to "M12 3.500S5.500 10 5.500 14.500a6.500 6.500 0 0 0 13 0C18.500 10 12 3.500 12 3.500z", "shield" to "M12 3.500l7 2.500v5.500c0 4.500-3 7.500-7 9-4-1.500-7-4.500-7-9V6zM9 12l2.200 2.200L15 10",
    "settings" to "M12 8.500a3.500 3.500 0 1 0 0 7 3.500 3.500 0 0 0 0-7zM12 3.500v2.500M12 18v2.500M3.500 12H6M18 12h2.500M6 6l1.800 1.800M16.200 16.200L18 18M6 18l1.800-1.800M16.200 7.800L18 6", "game" to "M7.500 7.500h9a4.500 4.500 0 0 1 4.300 5.700l-1 3.300a2 2 0 0 1-3.600.300L14.500 15h-5l-1.700 1.800a2 2 0 0 1-3.600-.300l-1-3.300A4.500 4.500 0 0 1 7.500 7.500zM8 10v3M6.500 11.500h3M15.500 11.500h.01",
    "film" to "M4 5h16v14H4zM8 5v14M16 5v14M4 9.500h4M4 14.500h4M16 9.500h4M16 14.500h4", "star" to "M12 4l2.400 5 5.600.700-4.100 3.800 1.100 5.500-5-2.700-5 2.700 1.100-5.500L4 9.700 9.600 9z", "home" to "M4.500 11L12 4.500 19.500 11v8.500h-5v-5h-5v5h-5z", "cart" to "M3.500 5h2.500l2 10h9.500l2-7H7M9.500 19h.01M16 19h.01", "bank" to "M4 9.500L12 4.500l8 5zM6 9.500v7M10 9.500v7M14 9.500v7M18 9.500v7M4 19.500h16")
private val paths = HashMap<String, Path>()
private fun signPath(name: String) = paths.getOrPut(name) { PathParser().parsePathString(SIGNS.getValue(name)).toPath() }
/** Two colours of each sign, from above to below. */
private val HUES: Map<String, Pair<Long, Long>> = mapOf("phone" to (0xFF35C76A to 0xFF1BA750), "chat" to (0xFF4A9BFF to 0xFF1F74F0), "mail" to (0xFF58A8FF to 0xFF2C7BEA), "contact" to (0xFFFF9A5A to 0xFFF0703A), "clock" to (0xFF6C70F5 to 0xFF4548D0), "calc" to (0xFF42BE84 to 0xFF239963), "camera" to (0xFF7C8596 to 0xFF4A5263), "gallery" to (0xFFF565A2 to 0xFFDD3C80), "folder" to (0xFFFFC445 to 0xFFF59E12), "note" to (0xFFFF9E4D to 0xFFF2741A),
    "mic" to (0xFFF06C62 to 0xFFCF3F36), "record" to (0xFFEF5A72 to 0xFFC92D49), "weather" to (0xFF56B6FA to 0xFF1E86E4), "globe" to (0xFF5E7DFF to 0xFF3453E6), "compass" to (0xFF5C6B84 to 0xFF39465C), "torch" to (0xFFFFB648 to 0xFFEE8A15), "scan" to (0xFF4F5A6E to 0xFF2A3242), "heart" to (0xFFFF6B7D to 0xFFE23A55), "bulb" to (0xFFFFC23D to 0xFFF29A10), "bag" to (0xFFF4586A to 0xFFD32F4F), "map" to (0xFF3CC58A to 0xFF149A66),
    "book" to (0xFFCB8650 to 0xFFA3602E), "music" to (0xFF9A62F5 to 0xFF6B34D6), "video" to (0xFFFF7A45 to 0xFFE54A22), "search" to (0xFF7F8CA3 to 0xFF515E76), "mirror" to (0xFF6FC3D6 to 0xFF3A97AE), "theme" to (0xFFC765F2 to 0xFF9632CF), "shield" to (0xFF2DB6A3 to 0xFF0E8D7C), "settings" to (0xFF8A93A3 to 0xFF59616F), "game" to (0xFF7A72FF to 0xFF4B43E0), "film" to (0xFF39425F to 0xFF1B2138), "star" to (0xFFFFB93A to 0xFFF08E0C), "home" to (0xFF4C97FF to 0xFF2568E4), "cart" to (0xFF2FB9C9 to 0xFF0F8FA3), "bank" to (0xFF31A07F to 0xFF14775B), "calendar" to (0xFF21B08B to 0xFF0E8A6A))

/** One sign in the manner of the identity that is on. The calendar shows today. */
@Composable
fun SignIcon(name: String, size: Dp, modifier: Modifier = Modifier) { val kit = LocalKit.current; val skin = CinematicThemeEngine.now; val r = size * iconCorner(kit); val shape = RoundedCornerShape(r); val (a, b) = HUES[name] ?: (0xFF6F7787 to 0xFF4A515F)
    val dot = skin == Skin.NOTHING; val white = name == "calendar"; val main = androidx.compose.material3.MaterialTheme.colorScheme.primary
    val ground = remember(name, skin, kit.tint, main) { val x = Color(a); val y = Color(b); when { dot -> if (white) listOf(Color.White, Color(0xFFF0F0F0)) else listOf(Color(0xFF242424), Color(0xFF1A1A1A)); kit.tint == 1 -> listOf(Color.White, Color(0xFFECEEF3)); kit.tint == 2 -> listOf(Color(0xFF2B2D33), Color(0xFF121317)); kit.tint == 3 -> listOf(lerp(main, Color.Black, .62f), lerp(main, Color.Black, .82f)); kit.tint == 5 -> x.luminance().let { l -> listOf(Color(l, l, l), Color(l * .7f, l * .7f, l * .7f)) }; kit.tint == 4 -> listOf(Color(0x4DFFFFFF), Color(0x26FFFFFF)); white -> listOf(Color.White, Color(0xFFF3F4F8)); skin == Skin.ORIGINAL -> listOf(lerp(x, Color(0xFF1C2130), .28f), lerp(y, Color(0xFF10131D), .42f)); else -> listOf(x, y) } }
    val ink = when { dot -> if (white) Color(0xFF111111) else Color.White; kit.tint == 1 -> Color(b); kit.tint == 2 -> lerp(Color(a), Color.White, .25f); kit.tint == 3 -> lerp(main, Color.White, .45f); else -> Color.White }
    Box(modifier.size(size).clip(shape).background(Brush.verticalGradient(ground)).border(.7.dp, Color.White.copy(alpha = if (dot) .16f else .2f), shape), Alignment.Center) {
        if (white) { val day = LocalDate.now(); val px = with(LocalDensity.current) { size.toPx().toSp() }; val bright = dot || kit.tint in listOf(0, 1); Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (!dot) Text(day.format(java.time.format.DateTimeFormatter.ofPattern("EEE", if (malay) java.util.Locale("ms", "MY") else java.util.Locale.ENGLISH)).uppercase(), color = if (bright) (if (skin == Skin.ONEUI) Color(0xFF169A78) else Color(0xFFE5484D)) else ink, fontSize = px * .17f, lineHeight = px * .2f, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("${day.dayOfMonth}", color = if (bright) Color(0xFF17181C) else ink, fontSize = px * if (dot) .5f else .46f, lineHeight = px * .48f, fontFamily = CinematicThemeEngine.dots, fontWeight = if (dot) FontWeight.Black else FontWeight.SemiBold, maxLines = 1) } }
        // The clock tells the time, the weather its degrees; both stand still on small pictures
        else if (name == "clock" && size >= 40.dp) { val n = rememberTime(); Canvas(Modifier.size(size * .62f)) { val r = this.size.minDimension / 2; val m = center; drawCircle(ink, r * .92f, m, style = Stroke(r * .13f)); fun hand(a: Float, l: Float, w: Float) { val q = Math.toRadians(a - 90.0); drawLine(ink, m, androidx.compose.ui.geometry.Offset(m.x + (kotlin.math.cos(q) * r * l).toFloat(), m.y + (kotlin.math.sin(q) * r * l).toFloat()), r * w, StrokeCap.Round) }; hand((n.hour % 12 + n.minute / 60f) * 30f, .44f, .15f); hand(n.minute * 6f, .64f, .11f); if (dot) drawCircle(Color(0xFFD81921), r * .11f, m) } }
        else if (name == "weather" && size >= 40.dp && currentWeather != null) Text("${currentWeather!!.temperature.toInt()}°", color = ink, fontSize = with(LocalDensity.current) { (size * .4f).toSp() }, fontFamily = CinematicThemeEngine.dots, fontWeight = FontWeight.SemiBold, maxLines = 1)
        else Canvas(Modifier.size(size * if (dot) .5f else .56f)) { scale(this.size.width / 24f, androidx.compose.ui.geometry.Offset.Zero) { drawPath(signPath(name), ink, style = Stroke(if (dot) 1.7f else if (skin == Skin.ONEUI) 2.2f else 1.95f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } } } }
