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

    suspend fun look(c: Context) = withContext(Dispatchers.IO) {
        val pm = c.packageManager
        val found = Shop.entries.filter { s -> runCatching { pm.getApplicationInfo(s.pkg, 0).enabled && pm.getLaunchIntentForPackage(s.pkg) != null }.getOrDefault(false) }.toSet()
        val counts = if (found.size < 2) emptyMap() else pm.getInstalledApplications(0).filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
            .mapNotNull { a -> @Suppress("DEPRECATION") runCatching { pm.getInstallerPackageName(a.packageName) }.getOrNull() }.mapNotNull { by -> Shop.entries.find { it.pkg == by } }.groupingBy { it }.eachCount()
        val maker = (android.os.Build.MANUFACTURER + android.os.Build.BRAND).lowercase()
        val pick = pickShop(found, counts, "huawei" in maker || "honor" in maker, file(c).getString("pick", "").orEmpty())
        withContext(Dispatchers.Main) { there = found; now = pick; known = true }
    }
    fun choose(c: Context, s: Shop) { now = s; file(c).edit().putString("pick", s.name).apply() }

    private fun start(c: Context, i: Intent?) = i != null && runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    private fun link(s: Shop, address: String) = Intent(Intent.ACTION_VIEW, Uri.parse(address)).setPackage(s.pkg)
    private fun sorry(c: Context) = Toast.makeText(c, say("No app store was found on this tablet", "Tiada gedung app dijumpai pada tablet ini"), Toast.LENGTH_SHORT).show()
    fun open(c: Context) { val s = now; if (s == null || !start(c, c.packageManager.getLaunchIntentForPackage(s.pkg))) sorry(c) }
    /** The page of one app. False when the store cannot show it. */
    fun page(c: Context, pkg: String): Boolean = (listOfNotNull(now) + there).distinct().any { s -> start(c, link(s, if (s == Shop.GALLERY) "appmarket://details?id=$pkg" else "market://details?id=$pkg")) }
    /** Looks a name up in the store. When the store takes no search from outside, it opens and the name is ready to paste. */
    fun search(c: Context, name: String) {
        val s = now ?: return sorry(c)
        val q = Uri.encode(name)
        if ((if (s == Shop.GALLERY) listOf("appmarket://search?q=$q", "market://search?q=$q") else listOf("market://search?q=$q&c=apps")).any { start(c, link(s, it)) }) return
        c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("app", name))
        if (start(c, c.packageManager.getLaunchIntentForPackage(s.pkg))) Toast.makeText(c, say("${s.label} is open. The name is copied; paste it in its search.", "${s.label} dibuka. Nama sudah disalin, tampal di cariannya."), Toast.LENGTH_LONG).show() else sorry(c)
    }
}
/** The store's name for buttons. */
val shopName get() = Shops.now?.label ?: say("app store", "gedung app")

/** Shows the store that was found. With both on the tablet, a press changes to the other. */
@Composable
fun ShopBadge() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Shops.look(context) }
    val shop = Shops.now
    if (!Shops.known) return
    val colors = MaterialTheme.colorScheme
    val icon by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, shop) { value = shop?.let { s -> withContext(Dispatchers.IO) { runCatching { context.packageManager.getApplicationIcon(s.pkg).toBitmap(128, 128).asImageBitmap() }.getOrNull() } } }
    val other = Shops.there.firstOrNull { it != shop }
    Row(Modifier.clip(RoundedCornerShape(Radius.medium)).background(colors.surface.copy(alpha = .62f)).clickable(enabled = shop != null) { Shops.open(context) }.padding(start = 10.dp, top = 9.dp, bottom = 9.dp, end = if (other != null) 6.dp else 18.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        icon?.let { Image(it, null, Modifier.size(42.dp).clip(RoundedCornerShape(11.dp))) }
        Column {
            Text(shop?.label ?: say("No app store found", "Tiada gedung app dijumpai"), color = colors.onBackground, style = MaterialTheme.typography.titleSmall)
            Text(if (shop == null) say("Neither Google Play nor AppGallery can be opened here", "Google Play dan AppGallery tidak dapat dibuka di sini") else say("Found on this tablet", "Dikesan sendiri pada tablet ini"), color = colors.onBackground.copy(alpha = .68f), style = MaterialTheme.typography.bodySmall)
        }
        if (other != null) TextButton({ Shops.choose(context, other) }) { Text(say("Use ", "Guna ") + other.label) }
    }
}
