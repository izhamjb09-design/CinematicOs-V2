package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The way into the real YouTube Kids app: on Android itself, or inside GBox or GSpace. A press on the Kids tab opens it straight
 * away; this page is what is seen on the way back, or when the app was not found. There is no website, browser or web view here.
 */

/** [list]: the older Kids Zone list stays below, when the parent wants it. */
class KidsEntry(val target: App?, val list: Boolean, val open: () -> Unit, val choose: () -> Unit)

private fun start(c: Context, i: Intent, sorry: String) { if (runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) Toast.makeText(c, sorry, Toast.LENGTH_LONG).show() }
/** Only Huawei's own store app, no web page. */
fun openStore(c: Context, pkg: String) = start(c, Intent(Intent.ACTION_VIEW, Uri.parse("appmarket://details?id=$pkg")).setPackage("com.huawei.appmarket"), say("AppGallery could not open. Search for the app there yourself.", "AppGallery tidak dapat dibuka. Cari app itu sendiri di sana."))
fun openHomeSetting(c: Context) = start(c, Intent(Settings.ACTION_HOME_SETTINGS), say("Not available on this device", "Tidak tersedia pada peranti ini"))

/** Apps the person may point at. Browsers, and shortcuts made by them, are left out: those would open a website. */
fun kidsChoices(c: Context, apps: List<App>): List<App> {
    val browsers = takers(c, "https://example.com/").map { it.packageName }.toSet()
    // A helper such as Shortcut Maker owns the shortcuts it makes, so those of other apps count as well; only the containers themselves do not
    return apps.filter { a -> val owner = ownerOf(a.pkg); owner !in browsers && (isShortcut(a.pkg) || !VirtualAppBridge.isHost(owner)) }
        .sortedByDescending { if (it.real == YT_KIDS) 2 else if (it.name.contains("kids", true)) 1 else 0 }
}

@Composable
fun KidsDoor(entry: KidsEntry, tall: Dp, guard: () -> Unit) {
    val context = LocalContext.current
    val app = entry.target
    val hosts = VirtualAppBridge.hosts
    val native = remember(app, hosts) { runCatching { context.packageManager.getApplicationInfo(YT_KIDS, 0) }.getOrNull() }
    Box(Modifier.fillMaxWidth().height(tall).clip(RoundedCornerShape(32.dp))) {
        KidsSky(Modifier.fillMaxSize())
        Column(Modifier.fillMaxHeight().fillMaxWidth(.66f).padding(start = 36.dp, top = 20.dp, bottom = 20.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
            if (app != null) {
                val icon by produceState(app.icon, app) { value = withContext(Dispatchers.IO) { VirtualAppBridge.largeIcon(context, app) } }
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(icon, null, Modifier.size(108.dp).clip(RoundedCornerShape(26.dp)))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(app.name, color = Color.White, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(say("Opens the app itself. Its profiles and parental controls stay as they are.", "Membuka app sebenar. Profil dan kawalan ibu bapanya kekal seperti asal."), color = Color.White.copy(alpha = .9f), maxLines = 2, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                    KidsButton(say("Open ", "Buka ") + app.name, true, entry.open)
                    KidsButton(say("Parent", "Penjaga"), false, guard)
                    KidsButton(say("Other app", "Tukar app"), false, entry.choose)
                }
            } else {
                Text(say("YouTube Kids not found yet", "YouTube Kids belum dijumpai"), color = Color.White, fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                val names = hosts.joinToString(say(" or ", " atau ")) { it.name }
                Text(when {
                    native?.enabled == false -> say("The app is on this tablet, but it is switched off in Android's settings.", "App ini ada dalam tablet, tetapi dinyahaktifkan dalam tetapan Android.")
                    hosts.isEmpty() -> say("The app is not on this tablet, and neither is GBox or GSpace.", "App ini tiada dalam tablet, dan GBox atau GSpace juga belum dipasang.")
                    !VirtualAppBridge.home -> say("If it is in $names, first make CinematicOS the default launcher. Android lets only that one receive shortcuts.", "Jika ia ada dalam $names, jadikan CinematicOS launcher utama dahulu. Android hanya membenarkan launcher utama menerima shortcut.")
                    else -> say("If it is in $names, its shortcut has to be made once. Android cannot see inside.", "Jika ia ada dalam $names, buat shortcutnya sekali sahaja. Android tidak dapat melihat ke dalamnya.")
                }, color = Color.White.copy(alpha = .92f), maxLines = 4, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                    if (native?.enabled == false) KidsButton(say("Open its settings", "Buka tetapannya"), true) { start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$YT_KIDS")), "") }
                    if (hosts.isNotEmpty() && !VirtualAppBridge.home) KidsButton(say("Set default launcher", "Tetapkan launcher utama"), true) { openHomeSetting(context) }
                    hosts.forEach { h -> KidsButton(say("Open ", "Buka ") + h.name, VirtualAppBridge.home) { VirtualAppBridge.open(context, h.pkg, h.name) } }
                    if (hosts.isEmpty()) KidsButton(say("Find GBox in AppGallery", "Cari GBox di AppGallery"), native?.enabled != false) { openStore(context, GBOX) }
                    KidsButton(say("Choose the app", "Pilih app sendiri"), false, entry.choose)
                }
            }
        }
    }
}

/** How a shortcut gets from GBox or GSpace to the launcher. The words on their buttons differ a little per version. */
@Composable
fun ShortcutSteps(name: String) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    listOf(say("Open GBox or GSpace and make sure $name is installed in it.", "Buka GBox atau GSpace dan pastikan $name sudah dipasang di dalamnya."),
        say("Hold its icon there, then choose \"Create shortcut\" or \"Add to Home Screen\".", "Tekan lama ikonnya di situ, kemudian pilih \"Create shortcut\" atau \"Add to Home Screen\"."),
        say("CinematicOS asks whether to add it. Press \"Add\".", "CinematicOS akan bertanya. Tekan \"Tambah\"."),
        say("Come back here. $name is then opened directly.", "Kembali ke sini. Selepas itu $name dibuka terus.")).forEachIndexed { i, text ->
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.primary, CircleShape), Alignment.Center) { Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold) }
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
@Composable
fun KidsSteps() = Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = .8f), contentColor = MaterialTheme.colorScheme.onBackground) {
    Column(Modifier.padding(24.dp), Arrangement.spacedBy(14.dp)) {
        Text(say("From GBox or GSpace, once only", "Dari GBox atau GSpace, sekali sahaja"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
        ShortcutSteps("YouTube Kids")
    }
}
