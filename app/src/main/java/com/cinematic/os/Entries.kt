package com.cinematic.os

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Pairs of apps, links and settings pages that stand on Home like apps. */
object Entries {
    val pages = listOf("android.settings.WIFI_SETTINGS" to "Wi-Fi", "android.settings.BLUETOOTH_SETTINGS" to "Bluetooth", "android.settings.DISPLAY_SETTINGS" to "display", "android.settings.SOUND_SETTINGS" to "sound", "android.intent.action.POWER_USAGE_SUMMARY" to "battery", "android.settings.INTERNAL_STORAGE_SETTINGS" to "storage")
    fun pageName(a: String) = when (pages.find { it.first == a }?.second) { "display" -> say("Display", "Paparan"); "sound" -> say("Sound", "Bunyi"); "battery" -> say("Battery", "Bateri"); "storage" -> say("Storage", "Storan"); null -> a; else -> pages.first { it.first == a }.second }
    /** As an app, so that the page, the dock, folders, search and the drawer need no rule of their own for it. A pair whose app is gone is left out. */
    /** The sign each own entry wears, so that it is drawn like the rest of the theme. */
    val signs = java.util.concurrent.ConcurrentHashMap<String, String>()
    fun asApp(e: Entry, by: Map<String, App>): App? { if (e.kind == EntryKind.PAIR) signs.remove(e.key) else signs[e.key] = if (e.kind == EntryKind.LINK) "globe" else "settings"; val one = by[e.a]; val two = by[e.b]; if (e.kind == EntryKind.PAIR && (one == null || two == null)) return null
        val b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val (hi, lo) = when (e.kind) { EntryKind.PAIR -> 0xFFE9ECF3.toInt() to 0xFFCDD3E0.toInt(); EntryKind.LINK -> 0xFF5E7DFF.toInt() to 0xFF3453E6.toInt(); else -> 0xFF8A93A3.toInt() to 0xFF59616F.toInt() }
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 192f, hi, lo, android.graphics.Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 192f, 192f, p); p.shader = null
        if (e.kind == EntryKind.PAIR) listOf(one!! to 14f, two!! to 100f).forEach { (a, x) -> val i = a.icon.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }; val box = RectF(x, 57f, x + 78f, 135f); c.save(); c.clipPath(android.graphics.Path().apply { addRoundRect(box, 20f, 20f, android.graphics.Path.Direction.CW) }); c.drawBitmap(i, null, box, p); c.restore() }
        else { val path = androidx.core.graphics.PathParser.createPathFromPathData(SIGNS.getValue(if (e.kind == EntryKind.LINK) "globe" else "settings")); val m = android.graphics.Matrix().apply { setScale(4.6f, 4.6f); postTranslate(41f, 41f) }; path.transform(m); p.style = Paint.Style.STROKE; p.strokeWidth = 9f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.color = -1; c.drawPath(path, p) }
        val img = b.asImageBitmap(); return App(e.key, e.name, img, -1, color = lo, logo = img, tile = true) }

    /** Whether this tablet says it can show apps in windows of free size. Most tablets do not. */
    fun windows(c: Context) = c.packageManager.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT) || runCatching { Settings.Global.getInt(c.contentResolver, "enable_freeform_support", 0) == 1 }.getOrDefault(false)
    /** Opens [pkg] in a window. [turn] moves each new one a little. */
    fun window(c: Activity, pkg: String, turn: Int): Boolean { val i = c.packageManager.getLaunchIntentForPackage(pkg) ?: return false; val v = c.window.decorView; val w = (v.width * .56f).toInt(); val h = (v.height * .66f).toInt(); val d = (turn % 5) * 44; val x = (v.width - w) / 2 - 80 + d; val y = (v.height - h) / 3 + d
        return runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), ActivityOptions.makeBasic().setLaunchBounds(Rect(x, y, x + w, y + h)).toBundle()) }.isSuccess }

    /** The last [apps] side by side: in windows where the tablet has them, otherwise the first two with its own split screen. */
    fun tile(c: Activity, how: Tiling, apps: List<App>, open: (App) -> Boolean): Boolean { val two = apps.take(how.parts.size); if (two.size < how.parts.size) return false
        if (!windows(c)) { val next = c.packageManager.getLaunchIntentForPackage(two[1].pkg) ?: return false; return pair(c, two[0], next, open) }
        val v = c.window.decorView; val w = v.width; val h = v.height; val far = c.applicationContext; val main = Handler(Looper.getMainLooper()); val bar = (28 * c.resources.displayMetrics.density).toInt(); val high = h - bar
        two.forEachIndexed { i, a -> val p = how.parts[i]; val i9 = c.packageManager.getLaunchIntentForPackage(a.pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return@forEachIndexed; val r = Rect((p[0] * w).toInt(), bar + (p[1] * high).toInt(), ((p[0] + p[2]) * w).toInt(), bar + ((p[1] + p[3]) * high).toInt()); val o = ActivityOptions.makeBasic().setLaunchBounds(r).toBundle()
            main.postDelayed({ runCatching { if (i == 0) c.startActivity(i9, o) else if (EdgeGuard.ready) EdgeGuard.start(i9, o) else far.startActivity(i9, o) } }, i * 450L) }
        return true }

    fun open(c: Activity, e: Entry, apps: List<App>, app: (App) -> Boolean): Boolean = when (e.kind) {
        EntryKind.LINK -> runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.a)).addCategory(Intent.CATEGORY_BROWSABLE)) }.isSuccess
        EntryKind.PAGE -> runCatching { c.startActivity(Intent(e.a)) }.isSuccess
        EntryKind.PAIR -> { val one = apps.find { it.pkg == e.a }; val two = c.packageManager.getLaunchIntentForPackage(e.b); if (one == null || two == null) false else pair(c, one, two, app) } }
    /**
     * Android gives no app the right to place two others side by side. What it offers: an accessibility service may press the tablet's own split-screen key, and the
     * second app may ask to stand beside the first. Whether it does so is up to the tablet; otherwise the second app simply opens over the first.
     */
    private fun pair(c: Activity, one: App, two: Intent, app: (App) -> Boolean): Boolean { if (!app(one)) return false; val main = Handler(Looper.getMainLooper()); val far = c.applicationContext; val split = EdgeGuard.ready
        two.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        if (split) { main.postDelayed({ EdgeGuard.split() }, 1300); main.postDelayed({ runCatching { EdgeGuard.start(two) } }, 2300) }
        else { Toast.makeText(far, say("For two apps side by side, allow CinematicOS in Accessibility", "Untuk dua app sebelah-menyebelah, benarkan CinematicOS dalam Kebolehcapaian"), Toast.LENGTH_LONG).show(); main.postDelayed({ runCatching { far.startActivity(two) } }, 1300) }
        return true }
}

/** Making and removing pairs, links and settings pages. */
@Composable
fun EntriesPage(h: SetHost) { val list = remember(h.prefs.entries) { entriesOf(h.prefs.entries) }; val t = tintOf(Tone.FOLLOW); val c = LocalContext.current; val apps = remember(h.apps) { h.apps.filter { !it.pkg.startsWith(OWN_ENTRY) && !isShortcut(it.pkg) }.sortedBy { it.name.lowercase() } }
    var a by remember { mutableStateOf<App?>(null) }; var b by remember { mutableStateOf<App?>(null) }; var link by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }
    fun add(k: EntryKind, n: String, x: String, y: String = "") { h.entries(list + Entry(list.next(), k, n.take(30), x, y)); SoundEngine.play(Fx.PLACE); Toast.makeText(c, say("Added to Home", "Ditambah ke Home"), Toast.LENGTH_SHORT).show() }
    @Composable fun pick(now: App?, set: (App) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp)) { apps.forEach { x -> key(x.pkg) { Column(Modifier.width(66.dp).clickable { set(x) }.semantics { contentDescription = x.name }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) { Box { NormalIcon(x, 46.dp, LocalKit.current.tint); if (now?.pkg == x.pkg) Box(Modifier.align(Alignment.BottomEnd).size(19.dp).clip(CircleShape).background(t.accent), Alignment.Center) { LineIcon("check", androidx.compose.ui.graphics.Color.White, 12.dp) } }; Say(x.name, 11, t.ink) } } } }
    @Composable fun field(v: String, hint: String, set: (String) -> Unit) = Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(46.dp).clip(CircleShape).background(t.ink.copy(alpha = .08f)).padding(horizontal = 18.dp), Alignment.CenterStart) { if (v.isEmpty()) Say(hint, 15, t.soft); BasicTextField(v, set, Modifier.fillMaxWidth().semantics { contentDescription = hint }, textStyle = TextStyle(t.ink, 15.sp), singleLine = true, cursorBrush = SolidColor(t.ink)) }
    SetGroup(say("App pair", "Pasangan app"), SetKind.OWN, say("One press opens both. Side by side only where the tablet allows it, and with CinematicOS in Accessibility; otherwise the second opens over the first.", "Sekali tekan buka kedua-duanya. Sebelah-menyebelah hanya jika tablet benarkan dan CinematicOS ada dalam Kebolehcapaian; jika tidak, app kedua dibuka di atas yang pertama.")) {
        pick(a) { a = it }; pick(b) { b = it }; val x = a; val y = b
        PanelRow(if (x != null && y != null) "${x.name} + ${y.name}" else say("Choose one app in each row", "Pilih satu app dalam setiap baris"), if (x != null && y != null && x.pkg != y.pkg) say("Press to add the pair", "Tekan untuk tambah pasangan") else "") { if (x != null && y != null && x.pkg != y.pkg) { add(EntryKind.PAIR, x.name + " + " + y.name, x.pkg, y.pkg); a = null; b = null } } }
    SetGroup(say("Link to a website", "Pintasan laman web"), SetKind.OWN) { field(link, "contoh.com") { link = it }; field(name, say("Name", "Nama")) { name = it }
        PanelRow(say("Add to Home", "Tambah ke Home"), webAddress(link) ?: say("Type an address first", "Taip alamat dahulu")) { val u = webAddress(link); if (u != null) { add(EntryKind.LINK, name.ifBlank { u.substringAfter("://").substringBefore('/').removePrefix("www.") }, u); link = ""; name = "" } } }
    SetGroup(say("Page of the tablet's settings", "Halaman tetapan tablet"), SetKind.OWN) { Entries.pages.forEach { (act, _) -> val there = list.any { it.kind == EntryKind.PAGE && it.a == act }; PanelSwitch(Entries.pageName(act), "", there) { on -> if (on) add(EntryKind.PAGE, Entries.pageName(act), act) else h.entries(list.filterNot { it.kind == EntryKind.PAGE && it.a == act }) } } }
    val made = list.filter { it.kind != EntryKind.PAGE }; if (made.isNotEmpty()) SetGroup(say("Yours", "Milik awak"), SetKind.OWN) { made.forEach { e -> PanelRow(e.name, if (e.kind == EntryKind.LINK) e.a else say("App pair", "Pasangan app"), end = { LineIcon("close", t.soft, 18.dp) }) { h.entries(list - e) } } }
}
