package com.cinematic.os

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import java.text.DateFormat
import java.util.Date
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

private val noteColors = listOf(0xFFFFD166, 0xFF7EE0A1, 0xFF8AB4F8, 0xFFFF8FD0)
private fun stamp(time: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(time))

@Composable
fun NotesPanel(raw: String, defaultColor: Long, update: ((String) -> String) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    fun change(f: (List<Note>) -> List<Note>) = update { encodeNotes(f(notes(it))) }
    fun one(id: Long, f: (Note) -> Note) = change { all -> all.map { if (it.id == id) f(it) else it } }
    Button({
        search = ""
        val now = System.currentTimeMillis()
        change { it + Note(now, "", defaultColor, false, now) }
    }) { Text(say("+ New note", "+ Nota baharu")) }
    OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(say("Search", "Cari")) })
    val shown = notes(raw).filter { it.text.contains(search, true) }.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.id })
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (shown.isEmpty()) item { Text(say("No notes.", "Tiada nota.")) }
        items(shown, key = { it.id }) { note ->
            // Local text keeps the cursor steady while each change is saved
            var text by remember(note.id) { mutableStateOf(note.text) }
            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(note.color).copy(alpha = .22f)).padding(8.dp)) {
                OutlinedTextField(text, { typed -> text = typed; one(note.id) { it.copy(text = typed, time = System.currentTimeMillis()) } },
                    Modifier.fillMaxWidth(), placeholder = { Text(say("Write a note", "Tulis nota")) })
                Text(stamp(note.time), style = MaterialTheme.typography.labelSmall)
                Row {
                    TextButton({ one(note.id) { it.copy(pinned = !it.pinned) } }) { Text(if (note.pinned) say("Unpin", "Nyahsemat") else say("Pin", "Semat")) }
                    TextButton({ one(note.id) { it.copy(color = noteColors[(noteColors.indexOf(it.color) + 1) % noteColors.size]) } }) { Text(say("Colour", "Warna")) }
                    TextButton({ change { all -> all.filter { it.id != note.id } } }) { Text(say("Delete", "Padam")) }
                }
            }
        }
    }
}

private fun kind(text: String) = when {
    text.startsWith("http://") || text.startsWith("https://") -> say("Link", "Pautan")
    Regex("^\\S+@\\S+\\.\\S+$").matches(text) -> say("Email", "E-mel")
    Regex("^\\+?[\\d\\s()-]{7,}$").matches(text) -> say("Phone", "Telefon")
    Regex("^-?[\\d.,]+$").matches(text) -> say("Number", "Nombor")
    else -> say("Text", "Teks")
}

@Composable
fun ClipboardPanel(raw: String, update: ((String) -> String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    var search by rememberSaveable { mutableStateOf("") }
    var typed by rememberSaveable { mutableStateOf("") }
    fun change(f: (List<Clip>) -> List<Clip>) = update { encodeClips(f(clips(it))) }
    fun add(value: String) {
        val text = value.trim().take(4000)
        if (text.isEmpty()) return
        change { all ->
            val pinned = all.any { it.text == text && it.pinned }
            val next = listOf(Clip(text, pinned, System.currentTimeMillis())) + all.filter { it.text != text }
            next.filter { it.pinned } + next.filterNot { it.pinned }.take(30)
        }
    }
    Text(say("Stored on this tablet only. Nothing is read unless you press Paste.", "Disimpan dalam tablet ini sahaja. Tiada apa dibaca kecuali anda tekan Tampal."),
        style = MaterialTheme.typography.bodySmall)
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(typed, { typed = it }, Modifier.weight(1f), singleLine = true, label = { Text(say("Type text", "Taip teks")) })
        TextButton({ add(typed); typed = "" }) { Text(say("Add", "Tambah")) }
    }
    Row {
        TextButton({ clipboard.getText()?.let { add(it.text) } }) { Text(say("Paste from clipboard", "Tampal")) }
        TextButton({ change { emptyList() } }) { Text(say("Clear history", "Kosongkan")) }
    }
    OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(say("Search", "Cari")) })
    val shown = clips(raw).filter { it.text.contains(search, true) }.sortedByDescending { it.pinned }
    LazyColumn {
        if (shown.isEmpty()) item { Text(say("Nothing saved.", "Tiada apa disimpan.")) }
        items(shown, key = { it.text }) { clip ->
            Column(Modifier.padding(vertical = 6.dp)) {
                Text("${kind(clip.text)} · ${stamp(clip.time)}", style = MaterialTheme.typography.labelSmall)
                Text(clip.text, maxLines = 4)
                Row {
                    TextButton({ clipboard.setText(AnnotatedString(clip.text)) }) { Text(say("Copy", "Salin")) }
                    TextButton({ change { all -> all.map { if (it.text == clip.text) it.copy(pinned = !it.pinned) else it } } }) {
                        Text(if (clip.pinned) say("Unpin", "Nyahsemat") else say("Pin", "Semat"))
                    }
                    TextButton({ change { all -> all.filter { it.text != clip.text } } }) { Text(say("Delete", "Padam")) }
                }
            }
        }
    }
}

@Composable
fun PinPanel(raw: String, apps: List<App>, update: ((String) -> String) -> Unit, open: (App) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf("") }
    val saved = pins(raw)
    fun change(f: (List<Pin>) -> List<Pin>) = update { encodePins(f(pins(it))) }
    TextButton({ editing = !editing }) { Text(if (editing) say("Done", "Selesai") else say("Edit shortcuts", "Ubah pintasan")) }
    if (!editing) {
        val categories = saved.map { it.category }.filter { it.isNotBlank() }.distinct()
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (listOf("") + categories).forEach { FilterChip(category == it, { category = it }, { Text(it.ifEmpty { say("All", "Semua") }) }) }
        }
        val current = if (category in categories) category else ""
        LazyColumn {
            if (saved.isEmpty()) item { Text(say("No pinned apps.", "Belum ada aplikasi disemat.")) }
            items(saved.filter { current == "" || it.category == current }, key = { it.pkg }) { pin ->
                val app = apps.find { it.pkg == pin.pkg } ?: return@items
                Row(Modifier.fillMaxWidth().clickable { open(app) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppIcon(app, null, 48.dp)
                    Text(pin.label.ifBlank { app.name })
                }
            }
        }
    } else {
        // Long-press a pinned row and drag up or down to reorder
        var dragged by remember { mutableStateOf<String?>(null) }
        var offset by remember { mutableFloatStateOf(0f) }
        LazyColumn {
            items(saved, key = { it.pkg }) { pin ->
                val app = apps.find { it.pkg == pin.pkg }
                var label by remember(pin.pkg) { mutableStateOf(pin.label) }
                var group by remember(pin.pkg) { mutableStateOf(pin.category) }
                fun save() = change { all -> all.map { if (it.pkg == pin.pkg) it.copy(label = label, category = group) else it } }
                Column(Modifier.zIndex(if (dragged == pin.pkg) 1f else 0f)
                    .graphicsLayer { translationY = if (dragged == pin.pkg) offset else 0f }) {
                    Row(Modifier.fillMaxWidth().pointerInput(pin.pkg, saved.map { it.pkg }) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { dragged = pin.pkg; offset = 0f },
                            onDragCancel = { dragged = null },
                            onDragEnd = {
                                val moved = (offset / 130.dp.toPx()).roundToInt()
                                if (moved != 0) change { all ->
                                    val next = all.toMutableList()
                                    val from = next.indexOfFirst { it.pkg == pin.pkg }
                                    if (from >= 0) next.add((from + moved).coerceIn(0, next.size - 1), next.removeAt(from))
                                    next
                                }
                                dragged = null
                            }) { c, d -> c.consume(); offset += d.y }
                    }.padding(8.dp)) {
                        Text("≡  ${app?.name ?: pin.pkg}", Modifier.weight(1f))
                        TextButton({ change { all -> all.filter { it.pkg != pin.pkg } } }) { Text(say("Unpin", "Nyahsemat")) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(label, { label = it; save() }, Modifier.weight(1f), singleLine = true, label = { Text("Label") })
                        OutlinedTextField(group, { group = it; save() }, Modifier.weight(1f), singleLine = true, label = { Text(say("Category", "Kategori")) })
                    }
                }
            }
            item { Text(say("Add an app", "Tambah aplikasi"), style = MaterialTheme.typography.titleMedium) }
            items(apps.filter { a -> saved.none { it.pkg == a.pkg } }, key = { "add" + it.pkg }) { app ->
                Row(Modifier.fillMaxWidth().clickable { change { it + Pin(app.pkg, "", "") } }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppIcon(app, null, 32.dp); Text("+ ${app.name}")
                }
            }
        }
    }
}

@Composable
fun TaskSwitcher(recent: List<App>, depth: Int, open: (App) -> Unit, remove: (String) -> Unit, clear: () -> Unit, close: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = .76f), contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(say("3D Task Switcher", "Penukar Tugas 3D"), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                TextButton(clear) { Text(say("Clear all", "Padam semua")) }
                TextButton(close) { Text(tr("Close")) }
            }
            if (recent.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(say("No recent apps. Open an app first.", "Tiada aplikasi terkini. Buka aplikasi dahulu."))
            } else {
                val pager = rememberPagerState { recent.size }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val card = if (maxWidth < 420.dp) maxWidth * .75f else 300.dp
                    HorizontalPager(pager, Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = (maxWidth - card) / 2),
                        pageSize = PageSize.Fixed(card), verticalAlignment = Alignment.CenterVertically) { page ->
                        val app = recent[page]
                        Card(Modifier.fillMaxWidth().padding(8.dp).heightIn(max = 260.dp).graphicsLayer {
                            val off = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            rotationY = off.coerceIn(-1f, 1f) * depth * .7f
                            val s = 1f - off.absoluteValue.coerceAtMost(2f) * depth / 500f
                            scaleX = s; scaleY = s
                            alpha = 1f - off.absoluteValue.coerceAtMost(3f) * .2f
                            cameraDistance = 14f * density
                        }.clickable { open(app) }) {
                            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                AppIcon(app, null, 72.dp)
                                Text(app.name, style = MaterialTheme.typography.titleMedium)
                                TextButton({ remove(app.pkg) }) { Text(say("Remove card", "Buang kad")) }
                            }
                        }
                    }
                }
            }
            Text(say("Shows apps opened from this launcher. Android does not let a launcher close other apps.",
                "Aplikasi yang dibuka dari launcher ini. Android tidak benarkan launcher menutup aplikasi lain."), style = MaterialTheme.typography.bodySmall)
        }
    }
}
