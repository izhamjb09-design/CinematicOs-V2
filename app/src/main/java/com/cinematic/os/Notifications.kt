package com.cinematic.os

import android.app.ActivityOptions
import android.app.Notification
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
        /** Messages that went away while the launcher listened. In memory only, never written down. */
        var past by mutableStateOf<List<Past>>(emptyList())
            private set
        /** Follows the setting; switching it off also empties the list. */
        var keepPast = true
            set(value) { field = value; if (!value) past = emptyList() }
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
        KidsSeen.look(applicationContext)
        // A player's notification changes with every song; the song name goes to the "played" list on this tablet
        if (sbn?.notification?.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true) runCatching {
            musicSessions(this)?.find { it.packageName == sbn.packageName }?.metadata?.let { m ->
                Played.add(applicationContext, sbn.packageName, m.getString(android.media.MediaMetadata.METADATA_KEY_TITLE).orEmpty(), m.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST).orEmpty())
            }
        }
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refresh()
        val n = sbn ?: return
        // Not kept: players, running tasks and group headers. They are states, not messages.
        val skip = Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE or Notification.FLAG_GROUP_SUMMARY
        if (!keepPast || n.packageName == packageName || n.notification.flags and skip != 0 || n.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        val x = n.notification.extras
        val hidden = n.notification.visibility == Notification.VISIBILITY_SECRET
        past = (listOf(Past(n.packageName, senderOf(this, n), if (hidden) "" else x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(), if (hidden) "" else (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty().take(300), n.postTime)) + past).take(60)
    }
    override fun onDestroy() { service = null; active = emptyList(); super.onDestroy() }
}

class Past(val pkg: String, val from: Sender, val title: String, val text: String, val time: Long)
class Sender(val name: String, val icon: ImageBitmap?, val system: Boolean)
/** Name and picture per app, read once. */
private val senders = java.util.concurrent.ConcurrentHashMap<String, Sender>()
fun senderOf(context: Context, item: StatusBarNotification): Sender = senders.getOrPut(item.packageName) { sender(context, item.packageName, item) }
fun senderOf(context: Context, pkg: String): Sender = senders[pkg] ?: sender(context, pkg, null).also { if (it.icon != null) senders[pkg] = it }

private fun sender(context: Context, pkg: String, item: StatusBarNotification?): Sender {
    val pm = context.packageManager
    val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
    val icon = runCatching { (info?.loadIcon(pm) ?: item?.notification?.smallIcon?.loadDrawable(context))?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
    return Sender(info?.loadLabel(pm)?.toString() ?: pkg, icon, info == null || info.flags and ApplicationInfo.FLAG_SYSTEM != 0)
}

fun openNotification(context: Context, item: StatusBarNotification): Boolean {
    val intent = item.notification.contentIntent ?: return false
    return runCatching {
        if (Build.VERSION.SDK_INT >= 34) intent.send(context, 0, null, null, null, null, ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle())
        else intent.send()
        if (item.notification.flags and Notification.FLAG_AUTO_CANCEL != 0) MediaListener.service?.cancelNotification(item.key)
    }.isSuccess
}
