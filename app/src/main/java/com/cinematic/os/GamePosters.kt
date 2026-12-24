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

// Posters come from the user's own images and installed games; AppGallery is opened by link
@Composable
fun GamePosters(games: List<App>, saved: Set<String>, toggle: (String) -> Unit, open: (App) -> Unit) {
    val context = LocalContext.current
    val own = saved.sorted().map { it to it.split(SEP) }.filter { it.second.size == 3 }
    val count = own.size + games.size
    var index by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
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
    val perf = LocalPerf.current
    if (perf.level != AnimLevel.LOW && !perf.reducedMotion) WhileVisible(listOf(count, paused, adding, index)) {
        if (count > 1 && !paused && !adding) { delay(6000); index = (index + 1) % count }
    }
    fun view(url: String) {
        val intent = if (url.isEmpty()) context.packageManager.getLaunchIntentForPackage("com.huawei.appmarket")
            else Intent(Intent.ACTION_VIEW, Uri.parse(url))
        runCatching { context.startActivity(intent!!) }
            .onFailure { Toast.makeText(context, "Can't open this on this device", Toast.LENGTH_SHORT).show() }
    }

    val i = if (count == 0) 0 else index.mod(count)
    val poster = own.getOrNull(i)
    val game = games.getOrNull(i - own.size)
    Box(Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(28.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF0D5C63), Color(0xFF221A55))))) {
        if (poster != null) Wallpaper(poster.second[0])
        if (game != null) Image(game.icon, null, Modifier.align(Alignment.CenterEnd).padding(48.dp).size(200.dp)
            .clip(RoundedCornerShape(40.dp)))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)
            .background(Color(0xB3000000), RoundedCornerShape(20.dp)).padding(16.dp)) {
            Text(poster?.second?.get(1) ?: game?.name ?: "Add your first game poster",
                color = Color.White, style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (poster != null) Button({ view(poster.second[2]) }) { Text(tr("View in AppGallery")) }
                if (game != null) Button({ open(game) }) { Text(tr("Play")) }
                FilledTonalButton({ image = ""; name = ""; link = ""; adding = true }) { Text(tr("Add poster")) }
                if (poster != null) FilledTonalButton({ toggle(poster.first) }) { Text(tr("Remove")) }
            }
        }
        if (count > 1) Row(Modifier.align(Alignment.TopEnd).padding(12.dp), Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ index = (i - 1).mod(count) }) { Text("‹") }
            FilledTonalButton({ paused = !paused }) { Text(if (paused) "Resume" else "Pause") }
            FilledTonalButton({ index = (i + 1) % count }) { Text("›") }
        }
    }
    if (adding) {
        val valid = link.isBlank() || link.startsWith("https://") || link.startsWith("appmarket://")
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add game poster") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ pick.launch(arrayOf("image/*")) }) { Text(if (image.isEmpty()) "Choose image" else "Image selected") }
                    OutlinedTextField(name, { name = it }, label = { Text("Game name") }, singleLine = true)
                    OutlinedTextField(link, { link = it }, label = { Text("AppGallery link (optional)") },
                        isError = !valid, singleLine = true)
                }
            },
            confirmButton = {
                TextButton({ toggle(listOf(image, name.trim(), link.trim()).joinToString(SEP)); adding = false },
                    enabled = image.isNotEmpty() && name.isNotBlank() && valid) { Text("Save") }
            },
            dismissButton = { TextButton({ adding = false }) { Text("Cancel") } }
        )
    }
}
