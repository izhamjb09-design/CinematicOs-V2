package com.cinematic.os

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.media.session.MediaController
import android.media.session.MediaSession
import android.service.notification.StatusBarNotification
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap

/*
 * Music from apps inside GBox and GSpace, in three steps, each one only when the step before gives nothing:
 *  1. the media session Android lists (picture, title, artist, time, every control);
 *  2. the session named by the app's own media notification;
 *  3. that notification itself: its title, text, picture and its own buttons. There is no song time then, so none is shown.
 */

private fun media(n: Notification) = n.category == Notification.CATEGORY_TRANSPORT || n.extras.getString(Notification.EXTRA_TEMPLATE).orEmpty().endsWith("MediaStyle") || n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
/** Media notifications of the containers. */
fun hostNotes(): List<StatusBarNotification> = MediaListener.active.filter { VirtualAppBridge.isHost(it.packageName) && media(it.notification) }

/** Step 2: sessions that only the containers' notifications point to. */
@Suppress("DEPRECATION")
fun noteSessions(c: Context, known: List<MediaController>): List<MediaController> {
    val tokens = known.map { it.sessionToken }.toSet()
    return hostNotes().mapNotNull { runCatching { it.notification.extras.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION) }.getOrNull() }.distinct().filter { it !in tokens }
        .mapNotNull { t -> runCatching { MediaController(c, t).takeIf { it.metadata != null || it.playbackState != null } }.getOrNull() }
}

/** Step 3: exactly what the notification says. */
class NoteMedia(val pkg: String, val title: String, val text: String, val art: Bitmap?, val keys: List<Notification.Action>)
@Composable
fun rememberNoteMedia(sessions: List<MediaController>?, selected: String): NoteMedia? {
    val context = LocalContext.current
    if (sessions == null) return null
    val heard = sessions.map { it.packageName }
    val n = hostNotes().firstOrNull { it.packageName !in heard && (selected.isEmpty() || VirtualAppBridge.belongs(it.packageName, selected)) } ?: return null
    return remember(n.key, n.postTime) {
        val x = n.notification.extras
        NoteMedia(n.packageName, x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(), x.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
            runCatching { n.notification.getLargeIcon()?.loadDrawable(context)?.toBitmap(360, 360) }.getOrNull(), n.notification.actions?.toList().orEmpty())
    }.takeIf { it.title.isNotEmpty() }
}

/** The notification's own buttons with its own pictures and names. */
@Composable
fun NoteKeys(note: NoteMedia, size: Dp) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        note.keys.take(5).forEach { a ->
            val icon = remember(a) { runCatching { a.getIcon()?.loadDrawable(context.createPackageContext(note.pkg, 0))?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull() }
            Box(Modifier.size(size * 1.6f).clip(CircleShape).clickable { runCatching { a.actionIntent?.send() } }.semantics { contentDescription = a.title?.toString().orEmpty() }, Alignment.Center) {
                if (icon != null) Image(icon, null, Modifier.size(size), colorFilter = ColorFilter.tint(Color.White)) else Text(a.title?.toString().orEmpty(), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun NoteCard(note: NoteMedia) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Color(0xFF1C2230)).padding(24.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
    Box(Modifier.size(150.dp).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = .12f)), Alignment.Center) {
        if (note.art != null) Image(remember(note) { note.art.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else LineIcon("music", Color.White, 48.dp)
    }
    Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
        Text(note.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
        if (note.text.isNotEmpty()) Text(note.text, color = Color.White.copy(alpha = .82f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        NoteKeys(note, 30.dp)
        Text(say("This app shares only its notification, so the song's time and lyrics cannot be followed.", "App ini hanya berkongsi notifikasinya, jadi masa lagu dan lirik tidak dapat diikuti."), color = Color.White.copy(alpha = .68f), style = MaterialTheme.typography.bodySmall)
    }
}
