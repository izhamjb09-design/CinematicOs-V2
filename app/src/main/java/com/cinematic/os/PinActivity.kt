package com.cinematic.os

import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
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
 * Asks before a shortcut of another app is added. Android opens it at the default launcher for its own requests (pinned shortcuts);
 * the launcher opens it for a request that came by the older broadcast. Nothing is added before the person agrees.
 */
class PinActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val launcher = getSystemService(LauncherApps::class.java)
        val old = if (intent.getBooleanExtra(WAITING, false)) VirtualAppBridge.waiting.value.firstOrNull() else null
        if (old != null) {
            ask(old.name, old.icon ?: iconOf(old.owner), old.owner, appBehind(old.link, old.name), old.web, { VirtualAppBridge.answered(old) }) { VirtualAppBridge.addOld(this, old); true }
            return
        }
        val request = runCatching { launcher.getPinItemRequest(intent) }.getOrNull()
        val info = request?.takeIf { it.isValid && it.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT }?.shortcutInfo
        if (request == null || info == null) { finish(); return }
        if (info.`package` == packageName) {
            // The launcher's own test request: that it got here is the whole result
            if (info.id == VirtualAppBridge.SELF_ID) { VirtualAppBridge.selfPassed(this); Toast.makeText(this, say("Passed: shortcut requests reach CinematicOS", "Lulus: permintaan shortcut sampai ke CinematicOS"), Toast.LENGTH_LONG).show() }
            finish(); return
        }
        val name = (info.shortLabel ?: info.longLabel ?: info.id).toString()
        VirtualAppBridge.asked(this, info, name)
        val icon = runCatching { launcher.getShortcutIconDrawable(info, 480)?.toBitmap(288, 288) }.getOrNull() ?: iconOf(info.`package`)
        ask(name, icon, info.`package`, appBehind(info.id, name), false, {}) {
            runCatching { request.isValid && request.accept() }.getOrDefault(false).also { if (it) VirtualAppBridge.accepted(this, info, name, icon) }
        }
    }
    private fun iconOf(pkg: String): Bitmap? = runCatching { packageManager.getApplicationIcon(pkg).toBitmap(288, 288) }.getOrNull()

    private fun ask(name: String, icon: Bitmap?, owner: String, real: String, web: Boolean, closed: () -> Unit, add: () -> Boolean) {
        val from = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(owner, 0)).toString() }.getOrDefault(owner)
        val kids = containerOf(owner, from) != null && real == YT_KIDS && !web
        val close = { closed(); finish() }
        onBackPressedDispatcher.addCallback(this) { close() }
        setContent {
            MaterialTheme(darkColorScheme(primary = Color(0xFF8FB4FF), onPrimary = Color(0xFF0E1730), surface = Color(0xFF1B2030), onSurface = Color(0xFFEFF2F8))) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)).clickable(remember { MutableInteractionSource() }, null) { close() }, Alignment.Center) {
                    Surface(Modifier.padding(24.dp).widthIn(max = 460.dp).clickable(remember { MutableInteractionSource() }, null) {}, shape = RoundedCornerShape(30.dp), color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.padding(28.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                            icon?.let { Image(remember { it.asImageBitmap() }, null, Modifier.size(96.dp).clip(RoundedCornerShape(24.dp))) }
                            Text(say("Add $name to CinematicOS?", "Tambah $name ke CinematicOS?"), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                            Text(when {
                                web -> say("From $from. This one opens a website, not an app.", "Daripada $from. Yang ini membuka laman web, bukan app.")
                                kids -> say("From $from. The Kids tab will open this app.", "Daripada $from. Tab Kids akan membuka app ini.")
                                else -> say("From $from. It appears among your apps.", "Daripada $from. Ia akan muncul bersama app lain.")
                            }, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .8f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                TextButton({ close() }) { Text(say("Cancel", "Batal")) }
                                Button({
                                    val ok = add()
                                    Toast.makeText(this@PinActivity, if (ok) say("$name added", "$name sudah ditambah") else say("Android did not accept it. Try again.", "Android tidak menerimanya. Cuba sekali lagi."), Toast.LENGTH_SHORT).show()
                                    close()
                                }) { Text(say("Add", "Tambah")) }
                            }
                        }
                    }
                }
            }
        }
    }
    companion object { const val WAITING = "waiting" }
}
