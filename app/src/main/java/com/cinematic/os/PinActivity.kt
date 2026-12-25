package com.cinematic.os

import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap

/**
 * Android opens this small question at the default launcher when another app, such as GBox, asks to put a shortcut on the Home Screen.
 * Without it Android tells those apps that the launcher takes no shortcuts. Nothing is added before the person agrees.
 */
class PinActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val launcher = getSystemService(LauncherApps::class.java)
        val request = runCatching { launcher.getPinItemRequest(intent) }.getOrNull()
        val info = request?.takeIf { it.isValid && it.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT }?.shortcutInfo
        if (request == null || info == null) { finish(); return }
        val name = (info.shortLabel ?: info.longLabel ?: info.id).toString()
        val icon = runCatching { launcher.getShortcutIconDrawable(info, 480) }.getOrNull() ?: runCatching { packageManager.getApplicationIcon(info.`package`) }.getOrNull()
        val from = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(info.`package`, 0)).toString() }.getOrDefault("")
        val kids = containerOf(info.`package`, from) != null && appBehind(info.id, name) == YT_KIDS
        setContent {
            MaterialTheme(darkColorScheme(primary = Color(0xFF8FB4FF), onPrimary = Color(0xFF0E1730), surface = Color(0xFF1B2030), onSurface = Color(0xFFEFF2F8))) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)).clickable(remember { MutableInteractionSource() }, null) { finish() }, Alignment.Center) {
                    Surface(Modifier.padding(24.dp).widthIn(max = 460.dp).clickable(remember { MutableInteractionSource() }, null) {}, shape = RoundedCornerShape(30.dp), color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.padding(28.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                            icon?.let { Image(remember { it.toBitmap(288, 288).asImageBitmap() }, null, Modifier.size(96.dp).clip(RoundedCornerShape(24.dp))) }
                            Text(say("Add $name to CinematicOS?", "Tambah $name ke CinematicOS?"), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                            Text(if (kids) say("From $from. The Kids tab will open this app.", "Daripada $from. Tab Kids akan membuka app ini.") else say("From $from. It appears among your apps.", "Daripada $from. Ia akan muncul bersama app lain."),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = .8f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                TextButton({ finish() }) { Text(say("Cancel", "Batal")) }
                                Button({
                                    val ok = runCatching { request.isValid && request.accept() }.getOrDefault(false)
                                    if (ok) VirtualAppBridge.changed()
                                    Toast.makeText(this@PinActivity, if (ok) say("$name added", "$name sudah ditambah") else say("Android did not accept it. Try again.", "Android tidak menerimanya. Cuba sekali lagi."), Toast.LENGTH_SHORT).show()
                                    finish()
                                }) { Text(say("Add", "Tambah")) }
                            }
                        }
                    }
                }
            }
        }
    }
}
