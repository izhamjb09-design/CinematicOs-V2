package com.cinematic.os

import android.app.ActivityOptions
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap

/**
 * Android shares notifications and media sessions only with a listener the person has switched on.
 * Notifications stay in memory here: nothing is stored or sent anywhere.
 */
class MediaListener : NotificationListenerService() {
    companion object {
        var service by mutableStateOf<MediaListener?>(null)
            private set
        var active by mutableStateOf<List<StatusBarNotification>>(emptyList())
            private set
    }

    private fun refresh() {
        val all = runCatching { activeNotifications?.toList() }.getOrNull().orEmpty()
        // A group header repeats its children, so it is only shown when it stands alone
        val children = all.filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }.map { it.groupKey }.toSet()
        active = all.filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 || it.groupKey !in children }
            .sortedByDescending { it.postTime }
    }

    override fun onListenerConnected() { service = this; refresh() }
    override fun onListenerDisconnected() { service = null; active = emptyList() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refresh()
        // A player's notification changes with every song; the song name goes to the "played" list on this tablet
        if (sbn?.notification?.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true) runCatching {
            musicSessions(this)?.find { it.packageName == sbn.packageName }?.metadata?.let { m ->
                Played.add(applicationContext, sbn.packageName, m.getString(android.media.MediaMetadata.METADATA_KEY_TITLE).orEmpty(), m.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST).orEmpty())
            }
        }
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()
    override fun onDestroy() { service = null; active = emptyList(); super.onDestroy() }
}

private class Sender(val name: String, val icon: ImageBitmap?, val system: Boolean)

private fun sender(context: Context, item: StatusBarNotification): Sender {
    val pm = context.packageManager
    val info = runCatching { pm.getApplicationInfo(item.packageName, 0) }.getOrNull()
    val icon = runCatching { (info?.loadIcon(pm) ?: item.notification.smallIcon.loadDrawable(context))?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
    return Sender(info?.loadLabel(pm)?.toString() ?: item.packageName, icon, info == null || info.flags and ApplicationInfo.FLAG_SYSTEM != 0)
}

private fun openNotification(context: Context, item: StatusBarNotification): Boolean {
    val intent = item.notification.contentIntent ?: return false
    return runCatching {
        if (Build.VERSION.SDK_INT >= 34) intent.send(context, 0, null, null, null, null, ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle())
        else intent.send()
        if (item.notification.flags and Notification.FLAG_AUTO_CANCEL != 0) MediaListener.service?.cancelNotification(item.key)
    }.isSuccess
}

/** Every current notification from apps and the system, opened by swiping down on the top left. */
@Composable
fun NotificationPanel(close: () -> Unit) {
    val context = LocalContext.current
    val connected = MediaListener.service != null
    val all = MediaListener.active
    var filter by remember { mutableStateOf("all") }
    val senders = remember(all) { all.associate { it.key to sender(context, it) } }
    val list = all.filter { n -> filter == "all" || (senders.getValue(n.key).system == (filter == "system")) }
    BackHandler { close() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)).clickable(remember { MutableInteractionSource() }, null) { close() }) {
        Surface(Modifier.align(Alignment.TopStart).padding(16.dp).widthIn(max = 480.dp).fillMaxWidth().fillMaxHeight()
            .clickable(remember { MutableInteractionSource() }, null) {},
            shape = RoundedCornerShape(Radius.large), color = MaterialTheme.colorScheme.surface.copy(alpha = .97f),
            contentColor = MaterialTheme.colorScheme.onBackground, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                var pull by remember { mutableFloatStateOf(0f) }
                Row(Modifier.fillMaxWidth().pointerInput(Unit) {
                    detectVerticalDragGestures(onDragStart = { pull = 0f }, onDragEnd = { if (pull < -60f) close() }) { _, dy -> pull += dy }
                }, Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(tr("Notifications"), style = MaterialTheme.typography.titleLarge)
                    Row {
                        if (all.any { it.isClearable }) TextButton({ MediaListener.service?.cancelAllNotifications() }) { Text(tr("Clear all")) }
                        TextButton(close) { Text(tr("Close")) }
                    }
                }
                if (!connected) {
                    Text(say("Allow notification access for Cinematic OS so they can be shown here. They stay on this tablet.",
                        "Benarkan akses notifikasi untuk Cinematic OS supaya ia boleh dipaparkan di sini. Ia kekal dalam tablet ini."))
                    Button({ runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                        .onFailure { Toast.makeText(context, say("Open Android settings and search for notification access", "Buka tetapan Android dan cari akses notifikasi"), Toast.LENGTH_LONG).show() }
                    }) { Text(tr("Allow access")) }
                    return@Column
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("all" to tr("All"), "apps" to tr("Apps"), "system" to say("System", "Sistem")).forEach { (key, name) ->
                        FilterChip(filter == key, { filter = key }, { Text(name) })
                    }
                }
                if (list.isEmpty()) Text(tr("No notifications."), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.key }) { item ->
                        val from = senders.getValue(item.key)
                        val extras = item.notification.extras
                        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
                        Surface({ if (openNotification(context, item)) close() }, shape = RoundedCornerShape(Radius.medium), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.Top) {
                                if (from.icon != null) Image(from.icon, null, Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(from.name + " · " + DateUtils.getRelativeTimeSpanString(item.postTime), style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                }
                                if (item.isClearable) IconButton({ MediaListener.service?.cancelNotification(item.key) },
                                    Modifier.size(32.dp).semantics { contentDescription = tr("Remove") }) { LineIcon("close", size = 16.dp) }
                            }
                        }
                    }
                }
            }
        }
    }
}
