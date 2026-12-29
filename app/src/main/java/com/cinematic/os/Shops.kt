package com.cinematic.os

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The two app stores a tablet may come with. */
enum class Shop(val pkg: String, val label: String) { PLAY("com.android.vending", "Google Play"), GALLERY("com.huawei.appmarket", "AppGallery") }

/** Which store this tablet uses: the person's choice, the only one there is, the one most apps came from, or the maker's own. No Android code, so it can be checked by itself. */
fun pickShop(there: Set<Shop>, counts: Map<Shop, Int>, huawei: Boolean, choice: String): Shop? {
    there.find { it.name == choice }?.let { return it }
    if (there.size < 2) return there.firstOrNull()
    val play = counts[Shop.PLAY] ?: 0; val gallery = counts[Shop.GALLERY] ?: 0
    return if (play != gallery) { if (play > gallery) Shop.PLAY else Shop.GALLERY } else if (huawei) Shop.GALLERY else Shop.PLAY
}

/** Finds the store and opens it. A store that is switched off or cannot be opened does not count. */
object Shops {
    var there by mutableStateOf<Set<Shop>>(emptySet()); private set
    var now by mutableStateOf<Shop?>(null); private set
    /** True once the tablet has been looked at. */
    var known by mutableStateOf(false); private set
    private fun file(c: Context) = c.getSharedPreferences("shop", Context.MODE_PRIVATE)

    /** Google Play where it can be opened: its own app, or its shortcut from GBox or GSpace. */
    var play by mutableStateOf<App?>(null); private set
    private val away get() = play?.let { isShortcut(it.pkg) } == true
    private fun openPlay(c: Context) = play?.let { VirtualAppBridge.open(c, it.pkg, it.name) } == true

    suspend fun look(c: Context, apps: List<App>) = withContext(Dispatchers.IO) {
        val pm = c.packageManager; val behind = findPlay(apps)
        val found = Shop.entries.filter { s -> runCatching { pm.getApplicationInfo(s.pkg, 0).enabled && pm.getLaunchIntentForPackage(s.pkg) != null }.getOrDefault(false) }.toSet().let { own -> if (Shop.PLAY in own || behind == null) own else own + Shop.PLAY }
        val counts = if (found.size < 2) emptyMap() else pm.getInstalledApplications(0).filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
            .mapNotNull { a -> @Suppress("DEPRECATION") runCatching { pm.getInstallerPackageName(a.packageName) }.getOrNull() }.mapNotNull { by -> Shop.entries.find { it.pkg == by } }.groupingBy { it }.eachCount()
        val maker = (android.os.Build.MANUFACTURER + android.os.Build.BRAND).lowercase()
        val pick = pickShop(found, counts, "huawei" in maker || "honor" in maker, file(c).getString("pick", "").orEmpty())
        withContext(Dispatchers.Main) { play = if (Shop.PLAY in found) apps.find { it.pkg == Shop.PLAY.pkg } ?: behind else null; there = found; now = pick; known = true }
    }
    fun choose(c: Context, s: Shop) { now = s; file(c).edit().putString("pick", s.name).apply() }

    private fun start(c: Context, i: Intent?) = i != null && runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    private fun link(s: Shop, address: String) = Intent(Intent.ACTION_VIEW, Uri.parse(address)).setPackage(s.pkg)
    private fun sorry(c: Context) = Toast.makeText(c, say("No app store was found on this tablet", "Tiada gedung app dijumpai pada tablet ini"), Toast.LENGTH_SHORT).show()
    fun open(c: Context, s: Shop? = now) { if (s == Shop.PLAY && away) { openPlay(c); return }; if (s == null || !start(c, c.packageManager.getLaunchIntentForPackage(s.pkg))) sorry(c) }
    /** The page of a game in the store it came from. Inside a container no page can be asked for: the store opens and the name waits in the clipboard. */
    fun pageIn(c: Context, s: Shop, pkg: String, name: String) { if (s == Shop.PLAY && away || !start(c, link(s, if (s == Shop.GALLERY) "appmarket://details?id=$pkg" else "market://details?id=$pkg"))) search(c, name, s) }
    /** The page of one app. False when the store cannot show it. */
    fun page(c: Context, pkg: String): Boolean = (listOfNotNull(now) + there).distinct().any { s -> start(c, link(s, if (s == Shop.GALLERY) "appmarket://details?id=$pkg" else "market://details?id=$pkg")) }
    /** Looks a name up in the store. When the store takes no search from outside, it opens and the name is ready to paste. */
    fun search(c: Context, name: String, which: Shop? = now) {
        val s = which ?: return sorry(c)
        val q = Uri.encode(name)
        if (!(s == Shop.PLAY && away) && (if (s == Shop.GALLERY) listOf("appmarket://search?q=$q", "market://search?q=$q") else listOf("market://search?q=$q&c=apps")).any { start(c, link(s, it)) }) return
        c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("app", name))
        if (if (s == Shop.PLAY && away) openPlay(c) else start(c, c.packageManager.getLaunchIntentForPackage(s.pkg))) Toast.makeText(c, say("${s.label} is open. The name is copied; paste it in its search.", "${s.label} dibuka. Nama sudah disalin, tampal di cariannya."), Toast.LENGTH_LONG).show() else sorry(c)
    }
}
/** The store's name for buttons. */
val shopName get() = Shops.now?.label ?: say("app store", "gedung app")

/** The Play Store among the shortcuts of a container, by the name it is known under. */
fun findPlay(apps: List<App>): App? = apps.firstOrNull { a -> isShortcut(a.pkg) && VirtualAppBridge.isHost(ownerOf(a.pkg)) && isPlayName(a.name) }
fun isPlayName(name: String) = name.lowercase().filter { it.isLetterOrDigit() }.let { it in setOf("playstore", "googleplay", "googleplaystore", "gedungplay", "gedunggoogleplay") }
/** Which store an app came from. Games of a container come from the Google Play inside it. Null for everything else. */
fun shopOf(c: Context, a: App): Shop? = if (isShortcut(a.pkg)) Shop.PLAY.takeIf { VirtualAppBridge.isHost(ownerOf(a.pkg)) } else @Suppress("DEPRECATION") runCatching { c.packageManager.getInstallerPackageName(a.pkg) }.getOrNull().let { by -> Shop.entries.find { it.pkg == by } }

/** AppGallery and Google Play side by side. A press opens the store; Google Play from GBox has to be connected once. */
@Composable
fun ShopCards(apps: List<App>) { val c = LocalContext.current; val t = tintOf(Tone.FOLLOW); var ask by remember { mutableStateOf(false) }
    LaunchedEffect(apps) { Shops.look(c, apps) }; if (!Shops.known) { Spacer(Modifier.fillMaxWidth().height(76.dp)); return }
    LaunchedEffect(Shops.play) { if (Shops.play != null) ask = false }
    @Composable fun card(s: Shop, size: Modifier) { val here = s in Shops.there; val play = Shops.play.takeIf { s == Shop.PLAY }
        val icon by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, s, here, play) { value = play?.icon ?: withContext(Dispatchers.IO) { runCatching { c.packageManager.getApplicationIcon(s.pkg).toBitmap(128, 128).asImageBitmap() }.getOrNull() } }
        val told = when { play != null && isShortcut(play.pkg) -> say("In ", "Dalam ") + (VirtualAppBridge.hosts.find { it.pkg == VirtualAppBridge.mainOf(ownerOf(play.pkg)) }?.name ?: "GBox"); here -> say("On this tablet", "Dalam tablet ini"); s == Shop.PLAY -> say("Not connected yet, press to connect", "Belum disambung, tekan untuk sambung"); else -> say("Not on this tablet", "Tiada dalam tablet ini") }
        Row(size.heightIn(min = 76.dp).crystal(26.dp).clickable(enabled = here || s == Shop.PLAY) { if (here) Shops.open(c, s) else ask = true }.semantics(mergeDescendants = true) { contentDescription = s.label + ", " + told }.padding(start = 11.dp, end = 12.dp, top = 11.dp, bottom = 11.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            icon.let { b -> if (b != null) Image(b, null, Modifier.size(54.dp).clip(RoundedCornerShape(16.dp))) else Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(t.ink.copy(alpha = .14f)), Alignment.Center) { LineIcon("apps", t.ink, 24.dp) } }
            Column(Modifier.weight(1f)) { Say(s.label, 18, t.ink, weight = androidx.compose.ui.text.font.FontWeight.SemiBold); Say(told, 14, t.soft, lines = 2) }
            if (Shops.there.size > 1) { if (Shops.now == s) Row(Modifier.padding(end = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { LineIcon("check", t.ink, 15.dp); Say(say("Default", "Utama"), 14, t.ink) } else Box(Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(t.ink.copy(alpha = .13f)).clickable { Shops.choose(c, s) }.padding(horizontal = 16.dp), Alignment.Center) { Say(say("Make default", "Jadikan utama"), 14, t.ink) } }
        } }
    val both = listOf(Shop.GALLERY, Shop.PLAY)
    if (onPhone()) Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { both.forEach { card(it, Modifier.fillMaxWidth()) } } else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) { both.forEach { card(it, Modifier.weight(1f)) } }
    if (ask) PlaySteps { ask = false }
}
@Composable
private fun PlaySteps(close: () -> Unit) = androidx.compose.ui.window.Dialog(close) { KeepFullScreen(); val c = LocalContext.current; val hosts = VirtualAppBridge.hosts
    Column(Modifier.widthIn(max = 520.dp).clip(RoundedCornerShape(32.dp)).background(Color(0xFA1D2030)).padding(26.dp), Arrangement.spacedBy(18.dp)) { CompositionLocalProvider(LocalContentColor provides Color.White) {
        Text(say("Connect Google Play", "Sambungkan Google Play"), style = MaterialTheme.typography.headlineSmall)
        if (hosts.isEmpty()) Text(say("GBox is not on this tablet. Install it first, then add Google Play in it.", "GBox tiada dalam tablet ini. Pasang dahulu, kemudian tambah Google Play di dalamnya."))
        else { ShortcutSteps("Play Store"); if (!VirtualAppBridge.home) Text(say("CinematicOS has to be the default launcher first. Android lets only that one receive shortcuts.", "CinematicOS perlu jadi launcher utama dahulu. Android hanya membenarkan launcher utama menerima shortcut."), color = Color.White.copy(alpha = .8f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { KidsButton(say("Not now", "Nanti dulu"), false, close); if (hosts.isEmpty()) KidsButton(say("Find GBox", "Cari GBox"), true) { close(); openStore(c, GBOX) } else hosts.take(2).forEach { h -> KidsButton(say("Open ", "Buka ") + h.name, true) { close(); VirtualAppBridge.open(c, h.pkg, h.name) } } }
    } } }
