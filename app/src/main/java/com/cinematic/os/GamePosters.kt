package com.cinematic.os

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private const val SEP = "\u001F"

// AppGallery has no public list of games, so new games come from the App Store chart and are looked up in AppGallery
@Composable
fun GamePosters(games: List<App>, saved: Set<String>, toggle: (String) -> Unit, open: (App) -> Unit) {
    val context = LocalContext.current
    val own = saved.sorted().map { it to it.split(SEP) }.filter { it.second.size == 3 }
    var adding by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            image = uri.toString()
        }
    }
    fun start(intent: Intent?) = runCatching { context.startActivity(intent!!) }
    fun view(url: String) {
        start(if (url.isEmpty()) context.packageManager.getLaunchIntentForPackage("com.huawei.appmarket") else Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            .onFailure { Toast.makeText(context, say("Can't open this on this device", "Tidak boleh dibuka pada peranti ini"), Toast.LENGTH_SHORT).show() }
    }
    fun findInStore(title: String) {
        if (start(Intent(Intent.ACTION_VIEW, Uri.parse("appmarket://search?q=" + Uri.encode(title))).setPackage("com.huawei.appmarket")).isFailure)
            view("https://appgallery.huawei.com/search/" + Uri.encode(title))
    }
    val ads = rememberFeed(Unit) { Feeds.games(context) }
    val slides = own.map { (raw, p) ->
        Slide(raw, p[1], tr("Your poster"), p[0], actions = listOf(tr("View in AppGallery") to { if (p[2].isEmpty()) findInStore(p[1]) else view(p[2]) }, tr("Remove") to { toggle(raw) }))
    } + ads.data.orEmpty().map { g ->
        Slide(g.id, g.name, "${g.maker} · " + say("Released ", "Dikeluarkan ") + g.released, g.shots.first(), true, credit = say("Popular new games · App Store Malaysia", "Permainan baharu popular · App Store Malaysia"),
            actions = listOf(say("Search in AppGallery", "Cari di AppGallery") to { findInStore(g.name) }), facts = g.facts(), about = g.about)
    } + games.map { Slide(it.pkg, it.name, say("Installed", "Sudah dipasang"), null, icon = it.icon, actions = listOf(tr("Play") to { open(it) })) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Banner(slides, listOf(tr("Add poster") to { image = ""; name = ""; link = ""; adding = true }),
            if (ads.failed) say("New games could not load", "Permainan baharu tidak dapat dimuatkan") else say("Loading new games…", "Memuatkan permainan baharu…"))
        if (ads.failed) TextButton(ads.retry) { Text(say("New games could not load. Try again", "Permainan baharu tidak dapat dimuatkan. Cuba lagi")) }
        if (!ads.data.isNullOrEmpty()) {
            Text(say("Popular new games", "Permainan baharu popular"), Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)
            androidx.compose.foundation.lazy.LazyRow(Modifier.reveal().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ads.data.orEmpty().size) { i ->
                    val g = ads.data.orEmpty()[i]
                    Surface({ findInStore(g.name) }, Modifier.width(290.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(Radius.medium), color = MaterialTheme.colorScheme.surface.copy(alpha = .58f), contentColor = MaterialTheme.colorScheme.onBackground) {
                        Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp), androidx.compose.ui.Alignment.CenterVertically) {
                            coil.compose.AsyncImage(g.icon, null, Modifier.size(68.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)))
                            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                                Text(g.name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                Text(g.maker, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                                Text(g.facts().take(3).joinToString(" · "), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                                Text(say("Released ", "Dikeluarkan ") + g.released, maxLines = 1, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .62f), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
    if (adding) {
        val valid = link.isBlank() || link.startsWith("https://") || link.startsWith("appmarket://")
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(tr("Add poster")) },
            text = {
                KeepFullScreen()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ pick.launch(arrayOf("image/*")) }) { Text(if (image.isEmpty()) say("Choose image", "Pilih gambar") else say("Image selected", "Gambar dipilih")) }
                    OutlinedTextField(name, { name = it }, label = { Text(say("Game name", "Nama permainan")) }, singleLine = true)
                    OutlinedTextField(link, { link = it }, label = { Text(say("AppGallery link (optional)", "Pautan AppGallery (pilihan)")) },
                        isError = !valid, singleLine = true)
                }
            },
            confirmButton = {
                TextButton({ toggle(listOf(image, name.trim(), link.trim()).joinToString(SEP)); adding = false },
                    enabled = image.isNotEmpty() && name.isNotBlank() && valid) { Text(say("Save", "Simpan")) }
            },
            dismissButton = { TextButton({ adding = false }) { Text(say("Cancel", "Batal")) } }
        )
    }
}
