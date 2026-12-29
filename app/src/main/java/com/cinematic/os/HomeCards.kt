package com.cinematic.os

import android.app.Notification
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Quick settings and the latest notifications below the widgets. Everything shown is read from the tablet; what Android lets nobody switch opens its own page. */
@Composable
fun HomeCards(look: GlassLook, setLook: (GlassLook) -> Unit, all: () -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    if (maxWidth > 760.dp) Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(14.dp)) { QuickCard(look, setLook, Modifier.weight(1f).fillMaxHeight()); NotesCard(all, Modifier.weight(1f).fillMaxHeight()) }
    else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { QuickCard(look, setLook, Modifier.fillMaxWidth()); NotesCard(all, Modifier.fillMaxWidth()) }
}
@Composable
private fun QuickCard(look: GlassLook, setLook: (GlassLook) -> Unit, modifier: Modifier) { val t = tintOf(Tone.FOLLOW); val q = rememberQuick(); val c = LocalContext.current; val open = LocalOpenPanel.current
    var turns by remember { mutableStateOf(false) }; var asked by remember { mutableIntStateOf(0) }
    WhileVisible(asked) { while (true) { turns = Settings.System.getInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1; kotlinx.coroutines.delay(2000) } }
    Column(modifier.crystal(28.dp).padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(14.dp)) { Say(say("Quick settings", "Tetapan pantas"), 15, t.ink, weight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            @Composable fun key(icon: String, name: String, on: Boolean, click: () -> Unit) = Column(Modifier.widthIn(max = 96.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = click).padding(5.dp).semantics(mergeDescendants = true) { role = Role.Switch; toggleableState = androidx.compose.ui.state.ToggleableState(on) }, Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(if (on) Brush.verticalGradient(listOf(t.strong, t.deep)) else androidx.compose.ui.graphics.SolidColor(t.ink.copy(alpha = .13f))), Alignment.Center) { ModIcon(icon, 24.dp, if (on) Color.White else t.ink) }; Say(name, 12.5, t.ink) }
            key("wifi", "Wi-Fi", q.wifi.on, q.wifi.click); key("bluetooth", "Bluetooth", q.bluetooth.on, q.bluetooth.click); key("moon", say("Dark mode", "Mod gelap"), !t.light) { setLook(look.copy(shade = if (t.light) Shade.DARK else Shade.LIGHT)) }
            key("focus", say("Do Not Disturb", "Jangan Ganggu"), q.focus.on, q.focus.click)
            key("rotate", say("Auto-rotate", "Auto putar"), turns) { if (Settings.System.canWrite(c)) { Settings.System.putInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (turns) 0 else 1); turns = !turns; asked++ } else open("display") } } } }
@Composable
private fun NotesCard(all: () -> Unit, modifier: Modifier) { val t = tintOf(Tone.FOLLOW); val c = LocalContext.current; val sys = LocalSys.current
    val list = MediaListener.active.filter { n -> n.packageName !in sys.muted && n.notification.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) == 0 }.sortedByDescending { it.postTime }.take(2)
    Column(modifier.crystal(28.dp).padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(11.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Say(say("Notifications", "Notifikasi"), 15, t.ink, weight = FontWeight.SemiBold); Box(Modifier.clip(CircleShape).clickable(onClick = all).padding(horizontal = 8.dp)) { Say(say("All", "Semua"), 14, t.accent) } }
        if (MediaListener.service == null) Box(Modifier.clip(RoundedCornerShape(14.dp)).clickable { runCatching { c.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }) { Say(say("Press to allow notification access", "Tekan untuk benarkan akses notifikasi"), 14, t.soft, lines = 2) }
        else if (list.isEmpty()) Say(say("Nothing new", "Tiada yang baharu"), 14, t.soft)
        list.forEach { n -> val from = remember(n.key) { senderOf(c, n) }; val hide = textHidden(sys.hide, n.notification.visibility, false); val x = n.notification.extras
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { openNotification(c, n) }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { from.icon?.let { Image(it, null, Modifier.size(36.dp).clip(RoundedCornerShape(11.dp))) }
                Column(Modifier.weight(1f)) { Say(if (hide) from.name else x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().ifEmpty { from.name }, 14, t.ink, weight = FontWeight.SemiBold); Say(if (hide) say("Text hidden", "Kandungan disorok") else x.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(), 13, t.soft) }; Say(ago(n.postTime), 12, t.soft) } } } }
