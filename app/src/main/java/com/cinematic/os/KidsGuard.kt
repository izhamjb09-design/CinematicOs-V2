package com.cinematic.os

import android.content.Context
import android.net.Uri
import android.webkit.WebView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/* The parent's PIN and the settings of the Kids tab. */

object KidsGuard {
    private var file: android.content.SharedPreferences? = null
    var hasPin by mutableStateOf(false); private set

    fun open(c: Context) {
        if (file != null) return
        val f = c.applicationContext.getSharedPreferences("kids", Context.MODE_PRIVATE); file = f
        hasPin = f.contains("pin")
    }
    private fun edit(change: android.content.SharedPreferences.Editor.() -> Unit) { file?.edit()?.apply(change)?.apply() }

    private fun hash(pin: String, salt: String) = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt.toByteArray(), 30_000, 256)).encoded.joinToString("") { "%02x".format(it) }
    suspend fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val h = withContext(Dispatchers.Default) { hash(pin, salt) }
        edit { putString("salt", salt); putString("pin", h) }; hasPin = true
    }
    private var misses = 0
    /** Seconds to wait after five wrong tries. */
    fun left() = ((file?.getLong("until", 0L) ?: 0L) - System.currentTimeMillis()).let { if (it > 0) (it / 1000 + 1).toInt() else 0 }
    suspend fun check(pin: String): Boolean {
        val f = file ?: return false
        if (left() > 0) return false
        val right = withContext(Dispatchers.Default) { hash(pin, f.getString("salt", "").orEmpty()) == f.getString("pin", "") }
        if (right) misses = 0 else if (++misses >= 5) { misses = 0; edit { putLong("until", System.currentTimeMillis() + 60_000) } }
        return right
    }
    /** For a forgotten PIN. */
    fun reset(c: Context) { file?.edit()?.clear()?.apply(); file = null; open(c) }
}

@Composable
fun PinField(value: String, label: String, change: (String) -> Unit) = OutlinedTextField(value, { t -> change(t.filter(Char::isDigit).take(8)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), shape = RoundedCornerShape(16.dp))

/** Asks for the parent's PIN before something children should not do alone. */
@Composable
fun PinDialog(title: String, note: String, close: () -> Unit, done: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) { WindowSound()
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    KeepFullScreen()
    Surface(Modifier.padding(24.dp).widthIn(max = 460.dp), shape = RoundedCornerShape(30.dp), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.padding(26.dp), Arrangement.spacedBy(14.dp)) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
            Text(note, maxLines = 4, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            PinField(pin, say("Parent's PIN", "PIN penjaga")) { pin = it; wrong = "" }
            if (wrong.isNotEmpty()) Text(wrong, color = MaterialTheme.colorScheme.error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ scope.launch { if (KidsGuard.check(pin)) { close(); done() } else { pin = ""; wrong = wrongPin() } } }, enabled = pin.length >= 4) { Text(say("Continue", "Teruskan")) }
                TextButton(close) { Text(say("Cancel", "Batal")) }
            }
        }
    }
}
private fun wrongPin() = KidsGuard.left().let { if (it > 0) say("Too many tries. Wait $it seconds.", "Terlalu banyak cubaan. Tunggu $it saat.") else say("Wrong PIN.", "PIN salah.") }

@Composable
private fun Note(text: String, color: Color = MaterialTheme.colorScheme.onBackground.copy(alpha = .75f)) = Text(text, Modifier.padding(horizontal = 0.dp, vertical = 4.dp), color = color, style = MaterialTheme.typography.bodyMedium)

/** Settings of the Kids tab. They need the PIN; the profiles and controls inside YouTube Kids are its own and are not touched. */
@Composable
fun ColumnScope.KidsGuardPage(tabOn: Boolean, tab: (Boolean) -> Unit, directOn: Boolean, direct: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    remember { KidsGuard.open(context); KidsSeen.open(context); true }
    var inside by remember { mutableStateOf(false) }
    if (!inside) {
        var pin by remember { mutableStateOf("") }
        var again by remember { mutableStateOf("") }
        var wrong by remember { mutableStateOf("") }
        var forget by remember { mutableStateOf(false) }
        val fresh = !KidsGuard.hasPin
        Note(if (fresh) say("Choose a PIN of 4 to 8 digits. It locks the settings of the Kids tab.", "Pilih PIN 4 hingga 8 digit. PIN ini mengunci tetapan tab Kids.") else say("Enter the PIN to change the Kids tab.", "Masukkan PIN untuk mengubah tab Kids."))
        Column(Modifier.padding(horizontal = 0.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
            PinField(pin, if (fresh) say("New PIN", "PIN baharu") else say("PIN", "PIN")) { pin = it; wrong = "" }
            if (fresh) PinField(again, say("Repeat PIN", "Ulang PIN")) { again = it; wrong = "" }
            if (wrong.isNotEmpty()) Text(wrong, color = colors.error)
            Button({ scope.launch {
                if (fresh) { if (pin == again) { KidsGuard.setPin(pin); inside = true } else wrong = say("The two PINs differ.", "Kedua-dua PIN tidak sama.") }
                else if (KidsGuard.check(pin)) inside = true else { pin = ""; wrong = wrongPin() }
            } }, enabled = pin.length >= 4) { Text(if (fresh) say("Save PIN", "Simpan PIN") else say("Open", "Buka")) }
            if (!fresh) {
                if (!forget) TextButton({ forget = true }) { Text(say("Forgot the PIN?", "Lupa PIN?")) }
                else {
                    Text(say("Resetting removes the PIN and the list of what was watched.", "Set semula memadam PIN dan senarai yang ditonton."))
                    OutlinedButton({ KidsGuard.reset(context); KidsSeen.clear(context); forget = false; pin = ""; wrong = "" }) { Text(say("Reset", "Set semula")) }
                }
            }
        }
    } else {
        SetGroup("YouTube Kids", SetKind.OWN) {
            PanelSwitch(say("Show the Kids tab", "Papar tab Kids"), say("Beside Movies", "Di sebelah Filem"), tabOn, tab)
            PanelSwitch(say("Open YouTube Kids at once", "Buka YouTube Kids terus"), say("When the Kids tab is pressed, without the preview", "Bila tab Kids ditekan, tanpa preview"), directOn, direct)
        }
        SetGroup(say("Watched lately", "Baru ditonton"), SetKind.OWN, say("Title, channel and picture come from YouTube Kids itself, when it shares them with Android. They stay on this tablet.", "Tajuk, saluran dan gambar datang daripada YouTube Kids sendiri, apabila ia berkongsi dengan Android. Semuanya kekal dalam tablet ini.")) {
            PanelSwitch(say("Keep what was watched", "Simpan yang ditonton"), say("Shown in the Kids tab", "Dipapar dalam tab Kids"), KidsSeen.on) { KidsSeen.keep(context, it) }
            PanelRow(say("Clear the list", "Kosongkan senarai"), "${KidsSeen.list.size}", "restore", Color(0xFF7A7F8A)) { KidsSeen.clear(context) }
        }
        Note(say("The PIN locks these settings, not the tablet and not YouTube Kids. Its own profiles, timer and content settings are changed inside YouTube Kids.",
            "PIN mengunci tetapan ini, bukan tablet dan bukan YouTube Kids. Profil, pemasa dan tetapan kandungannya diubah di dalam YouTube Kids sendiri."))
    }
    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime))
}
