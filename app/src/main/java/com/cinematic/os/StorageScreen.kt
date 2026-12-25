package com.cinematic.os

import android.Manifest
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

private val mediaPermissions = if (Build.VERSION.SDK_INT >= 33)
    arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

fun hasMediaAccess(context: Context) = mediaPermissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

private const val LARGE = 50_000_000L

data class FileSize(val name: String, val size: Long)
data class Space(val total: Long, val free: Long)
data class Category(val count: Int, val bytes: Long)
data class Report(val internal: Space, val removable: List<Space>, val apps: Long?,
                  val categories: List<Pair<String, Category>>, val large: List<FileSize>)
data class FolderReport(val files: Int, val bytes: Long, val large: List<FileSize>, val partial: Boolean)

internal fun internalSpace(context: Context): Space = runCatching {
    val stats = context.getSystemService(StorageStatsManager::class.java)
    Space(stats.getTotalBytes(StorageManager.UUID_DEFAULT), stats.getFreeBytes(StorageManager.UUID_DEFAULT))
}.getOrElse { StatFs(Environment.getDataDirectory().path).let { Space(it.totalBytes, it.availableBytes) } }

private fun media(context: Context, uri: Uri, large: MutableList<FileSize>): Category {
    var count = 0
    var bytes = 0L
    context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE), null, null, null)?.use {
        while (it.moveToNext()) {
            val size = it.getLong(1)
            count++
            bytes += size
            if (size >= LARGE) large.add(FileSize(it.getString(0).orEmpty(), size))
        }
    }
    return Category(count, bytes)
}

private fun report(context: Context): Report {
    val large = ArrayList<FileSize>()
    val categories = if (!hasMediaAccess(context)) emptyList() else listOf(
        say("Images", "Gambar") to media(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, large),
        say("Videos", "Video") to media(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, large),
        say("Audio", "Audio") to media(context, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, large))
    val removable = context.getExternalFilesDirs(null).filterNotNull()
        .filter { runCatching { Environment.isExternalStorageRemovable(it) }.getOrDefault(false) }
        .map { StatFs(it.path).let { s -> Space(s.totalBytes, s.availableBytes) } }
    // Needs usage access; stays null (Not Available) without it
    val apps = if (!hasUsageAccess(context)) null else runCatching {
        context.getSystemService(StorageStatsManager::class.java)
            .queryStatsForUser(StorageManager.UUID_DEFAULT, android.os.Process.myUserHandle())
            .let { it.appBytes + it.dataBytes }
    }.getOrNull()
    return Report(internalSpace(context), removable, apps, categories, large.sortedByDescending { it.size }.take(20))
}

/** Walks only the folder the user picked. */
private suspend fun scanFolder(context: Context, tree: Uri): FolderReport {
    val pending = ArrayDeque(listOf(DocumentsContract.getTreeDocumentId(tree)))
    val large = ArrayList<FileSize>()
    var files = 0
    var bytes = 0L
    val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_MIME_TYPE)
    while (pending.isNotEmpty() && files < 20_000) {
        coroutineContext.ensureActive()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, pending.removeFirst())
        runCatching {
            context.contentResolver.query(children, columns, null, null, null)?.use {
                while (it.moveToNext()) {
                    if (it.getString(3) == DocumentsContract.Document.MIME_TYPE_DIR) pending.add(it.getString(0))
                    else {
                        val size = it.getLong(2)
                        files++
                        bytes += size
                        if (size >= LARGE) large.add(FileSize(it.getString(1).orEmpty(), size))
                    }
                }
            }
        }
    }
    return FolderReport(files, bytes, large.sortedByDescending { it.size }.take(20), pending.isNotEmpty())
}

@Composable
fun StorageScreen(refresh: Int) {
    val context = LocalContext.current
    var again by remember { mutableIntStateOf(0) }
    var data by remember { mutableStateOf<Result<Report>?>(null) }
    var folder by remember { mutableStateOf<Uri?>(null) }
    var folderReport by remember { mutableStateOf<FolderReport?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        denied = !hasMediaAccess(context)
        again++
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder = it }
    WhileVisible(refresh to again) { data = withContext(Dispatchers.IO) { runCatching { report(context) } } }
    LaunchedEffect(folder, refresh) {
        val tree = folder ?: return@LaunchedEffect
        scanning = true
        folderReport = withContext(Dispatchers.IO) { scanFolder(context, tree) }
        scanning = false
    }
    val result = data
    if (result == null) { CircularProgressIndicator(); return }
    val r = result.getOrNull()
    if (r == null) { Text(say("Storage could not be read. Tap Refresh all.", "Storan gagal dibaca. Tekan Muat semula.")); return }
    val used = r.internal.total - r.internal.free
    CardGrid {
        item {
            Ring(say("Internal storage", "Storan dalaman"), if (r.internal.total > 0) used.toFloat() / r.internal.total else null,
                "${formatBytes(used)} / ${formatBytes(r.internal.total)}")
        }
        item {
            InfoCard(say("Overview", "Ringkasan"), listOf(
                Info(say("Total", "Jumlah"), formatBytes(r.internal.total)),
                Info(say("Used", "Digunakan"), formatBytes(used)),
                Info(say("Available", "Kosong"), formatBytes(r.internal.free)),
                Info(say("Apps and app data", "Aplikasi dan datanya"), r.apps?.let(::formatBytes) ?: say("Needs usage access", "Perlu akses penggunaan"))))
        }
        if (r.internal.free < r.internal.total / 10) wide {
            Text(say("Low storage: less than 10% is free.", "Storan hampir penuh: kurang 10% sahaja kosong."),
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium)
        }
        item {
            InfoCard(say("Memory card or USB", "Kad memori atau USB"), if (r.removable.isEmpty()) listOf(Info(say("Status", "Status"), say("None detected", "Tiada dikesan")))
                else r.removable.map { Info(say("Free / total", "Kosong / jumlah"), "${formatBytes(it.free)} / ${formatBytes(it.total)}") })
        }
        item {
            if (r.categories.isEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(say("Allow media access to total your images, videos and audio.", "Benarkan akses media untuk kira saiz gambar, video dan audio."))
                Button({ ask.launch(mediaPermissions) }) { Text(say("Allow media access", "Benarkan akses media")) }
                if (denied) Text(say("Access was not granted. You can change it in the app's Android settings.",
                    "Akses tidak diberi. Anda boleh ubah dalam tetapan Android untuk aplikasi ini."))
            } else InfoCard(say("File categories", "Kategori fail"),
                r.categories.map { (name, c) -> Info(name, "${formatBytes(c.bytes)} (${c.count})") })
        }
        if (r.categories.isNotEmpty()) item {
            InfoCard(say("Large media (50 MB and up)", "Media besar (50 MB ke atas)"),
                if (r.large.isEmpty()) listOf(Info(say("Result", "Hasil"), say("None found", "Tiada"))) else r.large.map { Info(it.name, formatBytes(it.size)) })
        }
        wide {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ pick.launch(null) }, enabled = !scanning) { Text(say("Scan a folder for large files", "Imbas folder untuk fail besar")) }
                Text(say("Only the folder you choose is read. Android does not allow some folders to be chosen.",
                    "Hanya folder pilihan anda dibaca. Android tidak benarkan sesetengah folder dipilih."), style = MaterialTheme.typography.bodySmall)
                if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
                folderReport?.let { f ->
                    InfoCard("${say("Folder", "Folder")}: ${f.files} ${say("files", "fail")}, ${formatBytes(f.bytes)}" + if (f.partial) say(" (partial)", " (separa)") else "",
                        if (f.large.isEmpty()) listOf(Info(say("Large files", "Fail besar"), say("None found", "Tiada"))) else f.large.map { Info(it.name, formatBytes(it.size)) })
                }
            }
        }
    }
}
