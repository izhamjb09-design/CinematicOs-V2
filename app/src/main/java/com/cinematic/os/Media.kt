package com.cinematic.os

import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

val MUSIC_APPS = setOf("com.spotify.music", "com.google.android.apps.youtube.music", "com.huawei.music",
    "com.android.mediacenter", "com.tencent.ibg.joox", "com.apple.android.music", "com.soundcloud.android")

/** Installed apps that say they can play music, so changed or renamed versions are found too. */
fun musicApps(context: Context, apps: List<App>): List<App> {
    val pm = context.packageManager
    val able = (runCatching { pm.queryIntentActivities(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH), 0).map { it.activityInfo.packageName } }.getOrDefault(emptyList()) +
        runCatching { pm.queryIntentServices(Intent("android.media.browse.MediaBrowserService"), 0).map { it.serviceInfo.packageName } }.getOrDefault(emptyList())).toSet()
    return apps.filter { !VirtualAppBridge.isHost(it.pkg) && (it.real in MUSIC_APPS || it.pkg in able || it.category == ApplicationInfo.CATEGORY_AUDIO) }.sortedByDescending { it.real in MUSIC_APPS }
}

private fun open(context: Context, intent: Intent) = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

/**
 * Plays a song in the music app. The running player is asked first; if the song does not start within a few
 * seconds the app itself is opened on that song, because some players accept the request and then ignore it.
 */
suspend fun sendSong(context: Context, app: String, title: String, artist: String) {
    val query = "$title $artist".trim()
    fun tell(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
    val wanted = plain(title.substringBefore("(").substringBefore(" - ")).ifEmpty { plain(title) }
    val player = musicSessions(context)?.firstOrNull { VirtualAppBridge.belongs(it.packageName, app) }
    if (player != null && ((player.playbackState?.actions ?: 0L) and PlaybackState.ACTION_PLAY_FROM_SEARCH) != 0L) {
        val before = player.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        runCatching { player.transportControls.playFromSearch(query, Bundle()) }
        repeat(8) {
            delay(450)
            val now = player.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
            if (plain(now).contains(wanted) || (now != before && now.isNotEmpty())) return
        }
    }
    val play = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/audio")
        .putExtra(MediaStore.EXTRA_MEDIA_TITLE, title).putExtra(MediaStore.EXTRA_MEDIA_ARTIST, artist).putExtra(SearchManager.QUERY, query)
    val web = Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(query))
    if (app.isEmpty()) {
        if (!open(context, play) && !open(context, Intent(Intent.ACTION_VIEW, web))) tell(say("No music app found", "Tiada app muzik dijumpai"))
        return
    }
    // An app inside GBox or GSpace cannot be sent a song from outside; Android only knows the container
    val tries = if (VirtualAppBridge.isHost(ownerOf(app))) emptyList() else listOfNotNull(play.setPackage(app),
        if ("spotify" in app) Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(query))).setPackage(app) else null,
        if ("youtube" in app) Intent(Intent.ACTION_VIEW, web).setPackage(app) else null,
        Intent(Intent.ACTION_SEARCH).setPackage(app).putExtra(SearchManager.QUERY, query),
        Intent(MediaStore.INTENT_ACTION_MEDIA_SEARCH).setPackage(app).putExtra(SearchManager.QUERY, query))
    if (tries.any { open(context, it) }) return
    // The last way: open the app with the song name ready to paste
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("song", query))
    if (VirtualAppBridge.launch(context, app, "").ok) tell(say("This app has no song link. The song name is copied; paste it in its search.", "App ini tiada pautan lagu. Nama lagu sudah disalin, tampal di carian app."))
    else tell(say("The music app could not be opened", "App muzik tidak dapat dibuka"))
}
