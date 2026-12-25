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

/*
 * What the parent decides about Kids Zone, kept on this tablet behind a PIN.
 *
 * YouTube's rules for apps made for children ask two things that only the owner of a Google account can do: every embedded
 * video must be looked up for its "Made for Kids" mark (needs a YouTube Data API key), and the place that shows the player
 * must be reported to Google as child-directed (done for a web page in Search Console). The player stays off until both
 * are there. Nothing here pretends to be YouTube Kids' own filter.
 */

private const val API = "https://www.googleapis.com/youtube/v3/"
private const val SECURE = "https://"
private const val KEY_HELP = "https://console.cloud.google.com/apis/library/youtube.googleapis.com"
private const val TAG_HELP = "https://support.google.com/webmasters/answer/3221080"
private const val DAY = 86_400_000L

/** A video ([list] false) or a playlist that the parent added. */
class Own(val id: String, val title: String, val list: Boolean)

object KidsGuard {
    private var file: android.content.SharedPreferences? = null
    var hasPin by mutableStateOf(false); private set
    var key by mutableStateOf(""); private set
    var page by mutableStateOf(""); private set
    var tagged by mutableStateOf(false); private set
    var onlyOwn by mutableStateOf(false); private set
    var off by mutableStateOf(setOf<String>()); private set
    var hidden by mutableStateOf(setOf<String>()); private set
    var own by mutableStateOf(listOf<Own>()); private set
    /** The built-in player may run. */
    val ready get() = key.isNotEmpty() && page.isNotEmpty() && tagged

    fun open(c: Context) {
        if (file != null) return
        val f = c.applicationContext.getSharedPreferences("kids", Context.MODE_PRIVATE); file = f
        hasPin = f.contains("pin"); key = f.getString("key", "").orEmpty(); page = f.getString("page", "").orEmpty(); tagged = f.getBoolean("tagged", false); onlyOwn = f.getBoolean("only", false)
        off = f.getStringSet("off", null).orEmpty().toSet(); hidden = f.getStringSet("hidden", null).orEmpty().toSet()
        own = runCatching { val a = JSONArray(f.getString("own", "[]")); List(a.length()) { a.getJSONObject(it) }.map { Own(it.getString("i"), it.getString("t"), it.getBoolean("l")) } }.getOrDefault(emptyList())
    }
    private fun edit(change: android.content.SharedPreferences.Editor.() -> Unit) { file?.edit()?.apply(change)?.apply() }
    fun key(v: String) { key = v; edit { putString("key", v) } }
    /** Another page needs its own mark. */
    fun page(v: String) { if (v != page) tag(false); page = v; edit { putString("page", v) } }
    fun tag(v: Boolean) { tagged = v; edit { putBoolean("tagged", v) } }
    fun only(v: Boolean) { onlyOwn = v; edit { putBoolean("only", v) } }
    fun channel(id: String, on: Boolean) { off = if (on) off - id else off + id; edit { putStringSet("off", off) } }
    fun hide(id: String) { hidden = hidden + id; edit { putStringSet("hidden", hidden) } }
    fun showAll() { hidden = emptySet(); edit { remove("hidden") } }
    fun add(o: Own) { own = listOf(o) + own.filter { it.id != o.id }; saveOwn() }
    fun drop(o: Own) { own = own.filter { it.id != o.id }; saveOwn() }
    private fun saveOwn() = edit { putString("own", JSONArray(own.map { JSONObject().put("i", it.id).put("t", it.title).put("l", it.list) }).toString()) }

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
    /** For a forgotten PIN. The key and the page go too, so this switches the player off and cannot be used to get round the PIN. */
    fun reset(c: Context) { file?.edit()?.clear()?.apply(); file = null; open(c) }
}

/** What YouTube itself says about a video. */
class KidStatus(val id: String, val title: String, val channel: String, val kids: Boolean, val plays: Boolean, val at: Long) { val allowed get() = kids && plays }
class KidsRefused(val reason: String, message: String) : IOException(message)

object KidsApi {
    private suspend fun ask(key: String, path: String, vararg values: Pair<String, String>): JSONObject = withContext(Dispatchers.IO) {
        val c = URL(API + path + "?" + values.joinToString("&") { "${it.first}=${Uri.encode(it.second)}" }).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        // In a header, so the key never shows up in an address
        c.setRequestProperty("X-goog-api-key", key)
        try {
            val code = c.responseCode
            if (code < 400) return@withContext JSONObject(c.inputStream.use { it.readBytes().decodeToString() })
            val e = runCatching { JSONObject(c.errorStream.use { it.readBytes().decodeToString() }).getJSONObject("error") }.getOrNull()
            throw KidsRefused(e?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason").orEmpty().ifEmpty { "$code" }, e?.optString("message").orEmpty())
        } finally { c.disconnect() }
    }

    private val lock = Mutex()
    private fun file(c: Context) = c.getSharedPreferences("kids_status", Context.MODE_PRIVATE)
    private fun read(c: Context, id: String): KidStatus? = file(c).getString(id, null)?.let { t -> runCatching { JSONObject(t).run { KidStatus(id, getString("t"), getString("c"), getBoolean("k"), getBoolean("p"), getLong("a")) } }.getOrNull() }

    /** Marks of the given videos; answers are kept for a week. A video YouTube does not know counts as not allowed. */
    suspend fun status(c: Context, key: String, ids: List<String>, fresh: Boolean = false): Map<String, KidStatus> {
        val now = System.currentTimeMillis()
        val known = if (fresh) emptyMap() else ids.mapNotNull { read(c, it) }.filter { now - it.at < 7 * DAY }.associateBy { it.id }
        val got = HashMap(known)
        for (part in ids.distinct().filter { it !in known }.chunked(50)) {
            val items = ask(key, "videos", "part" to "snippet,status", "id" to part.joinToString(","), "maxResults" to "50").optJSONArray("items") ?: JSONArray()
            val found = List(items.length()) { items.getJSONObject(it) }.associateBy { it.getString("id") }
            val news = part.map { id ->
                val snippet = found[id]?.optJSONObject("snippet"); val status = found[id]?.optJSONObject("status")
                KidStatus(id, snippet?.optString("title").orEmpty(), snippet?.optString("channelTitle").orEmpty(), status?.optBoolean("madeForKids") == true,
                    status?.optBoolean("embeddable") == true && status.optString("privacyStatus") != "private", now)
            }
            lock.withLock {
                val e = file(c).edit()
                news.forEach { s -> got[s.id] = s; e.putString(s.id, JSONObject().put("t", s.title).put("c", s.channel).put("k", s.kids).put("p", s.plays).put("a", s.at).toString()) }
                if (file(c).all.size > 1500) e.clear()
                e.apply()
            }
        }
        return got
    }
    /** Name and first 50 videos of a playlist, or null when YouTube does not know it. */
    suspend fun playlist(key: String, id: String): Pair<String, List<String>>? {
        val name = ask(key, "playlists", "part" to "snippet", "id" to id).optJSONArray("items")?.optJSONObject(0)?.optJSONObject("snippet")?.optString("title") ?: return null
        val items = ask(key, "playlistItems", "part" to "contentDetails", "playlistId" to id, "maxResults" to "50").optJSONArray("items") ?: JSONArray()
        return name to List(items.length()) { items.getJSONObject(it).getJSONObject("contentDetails").getString("videoId") }
    }
    /** True when the address really holds the launcher's player page. */
    suspend fun page(address: String): Boolean = withContext(Dispatchers.IO) {
        val c = URL(address).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        try { c.responseCode == 200 && c.inputStream.use { it.readBytes().decodeToString() }.contains("name=\"cinematicos\" content=\"kids-player") } finally { c.disconnect() }
    }
}

/** Plain words for a refusal by YouTube. */
fun refusal(e: Exception): String = when {
    e !is KidsRefused -> say("YouTube could not be reached. Check the internet connection.", "YouTube tidak dapat dihubungi. Semak sambungan internet.")
    "key not valid" in e.message.orEmpty() || e.reason == "keyInvalid" -> say("This API key is not valid.", "Kunci API ini tidak sah.")
    e.reason == "accessNotConfigured" || "has not been used" in e.message.orEmpty() -> say("YouTube Data API v3 is not switched on in the key's project.", "YouTube Data API v3 belum dihidupkan dalam projek kunci ini.")
    e.reason == "quotaExceeded" || e.reason == "dailyLimitExceeded" -> say("The key's daily limit is used up. Try again tomorrow.", "Had harian kunci ini sudah habis. Cuba esok.")
    else -> say("YouTube refused: ", "YouTube menolak: ") + e.reason
}

private val VIDEO = Regex("(?:[?&]v=|youtu\\.be/|/embed/|/shorts/|/live/)([\\w-]{11})")
private val LIST = Regex("[?&]list=([\\w-]{13,64})")

@Composable
fun PinField(value: String, label: String, change: (String) -> Unit) = OutlinedTextField(value, { t -> change(t.filter(Char::isDigit).take(8)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), shape = RoundedCornerShape(16.dp))

/** Asks for the parent's PIN before something children should not do alone. */
@Composable
fun PinDialog(title: String, note: String, close: () -> Unit, done: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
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
private fun Head(text: String) = Text(text, Modifier.padding(start = 14.dp, top = 20.dp, bottom = 4.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
@Composable
private fun Note(text: String, color: Color = MaterialTheme.colorScheme.onBackground.copy(alpha = .75f)) = Text(text, Modifier.padding(horizontal = 14.dp, vertical = 4.dp), color = color, style = MaterialTheme.typography.bodyMedium)

/** Page of the settings panel for the parent. Everything in it, and leaving Kids Zone's list for others, needs the PIN. */
@Composable
fun ColumnScope.KidsGuardPage(channels: List<Pair<String, List<Channel>>>, tabOn: Boolean, tab: (Boolean) -> Unit, directOn: Boolean, direct: (Boolean) -> Unit, listOn: Boolean, list: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    remember { KidsGuard.open(context); true }
    var inside by remember { mutableStateOf(false) }
    if (!inside) {
        var pin by remember { mutableStateOf("") }
        var again by remember { mutableStateOf("") }
        var wrong by remember { mutableStateOf("") }
        var forget by remember { mutableStateOf(false) }
        val fresh = !KidsGuard.hasPin
        Note(if (fresh) say("Choose a PIN of 4 to 8 digits. It locks the settings of Kids Zone.", "Pilih PIN 4 hingga 8 digit. PIN ini mengunci tetapan Kids Zone.") else say("Enter the PIN to change Kids Zone.", "Masukkan PIN untuk mengubah Kids Zone."))
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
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
                    Text(say("Resetting removes the PIN, the API key, the page address and your list. The player is off until it is set up again.", "Set semula memadam PIN, kunci API, alamat halaman dan senarai anda. Pemain dimatikan sehingga disediakan semula."), style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton({ KidsGuard.reset(context); forget = false; pin = ""; wrong = "" }) { Text(say("Reset Kids Zone", "Set semula Kids Zone")) }
                }
            }
        }
    } else {
        Head(say("Player", "Pemain"))
        Note(if (KidsGuard.ready) say("The player is ready. Videos play inside Kids Zone.", "Pemain sedia. Video dimainkan terus dalam Kids Zone.")
            else say("Not ready yet. YouTube requires both steps for a player that is meant for children.", "Belum sedia. YouTube mewajibkan kedua-dua langkah ini untuk pemain yang ditujukan kepada kanak-kanak."), if (KidsGuard.ready) Color(0xFF66DDBB) else colors.onBackground.copy(alpha = .85f))

        var key by remember { mutableStateOf(KidsGuard.key) }
        var keySays by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text(say("1. YouTube Data API key", "1. Kunci YouTube Data API") + if (KidsGuard.key.isNotEmpty()) "  ✓" else "", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(say("Used to check that each video is marked Made for Kids. It is free and is only sent to Google.", "Digunakan untuk menyemak setiap video ditanda Made for Kids. Ia percuma dan hanya dihantar kepada Google."), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(key, { key = it.trim(); keySays = "" }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(say("API key", "Kunci API")) }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = RoundedCornerShape(16.dp))
            if (keySays.isNotEmpty()) Text(keySays, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ busy = true; scope.launch {
                    // A real question to YouTube: the mark of one known children's video
                    keySays = try { val s = KidsApi.status(context, key, listOf("XqZsoesa55w"), true).values.first(); KidsGuard.key(key); say("The key works. Checked with: ", "Kunci berfungsi. Disemak dengan: ") + s.title }
                        catch (e: CancellationException) { throw e } catch (e: Exception) { refusal(e) }
                    busy = false
                } }, enabled = key.isNotEmpty() && !busy) { Text(say("Check key", "Semak kunci")) }
                TextButton({ kidsWebsite(context, KEY_HELP) }) { Text(say("Get a key", "Dapatkan kunci")) }
            }
        }

        var page by remember { mutableStateOf(KidsGuard.page) }
        var pageSays by remember { mutableStateOf("") }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text(say("2. Player page marked for children", "2. Halaman pemain ditanda untuk kanak-kanak") + if (KidsGuard.page.isNotEmpty() && KidsGuard.tagged) "  ✓" else "", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(say("The page that holds YouTube's player must be yours, so that you can report it to Google as child-directed in Search Console.", "Halaman yang menempatkan pemain YouTube mesti milik anda, supaya anda boleh menandakannya sebagai untuk kanak-kanak di Search Console."), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(page, { page = it.trim(); pageSays = "" }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(say("Page address", "Alamat halaman")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), shape = RoundedCornerShape(16.dp))
            if (pageSays.isNotEmpty()) Text(pageSays, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ busy = true; scope.launch {
                    pageSays = try { if (KidsApi.page(page)) { KidsGuard.page(page); say("The player page was found.", "Halaman pemain dijumpai.") } else say("This address does not hold the CinematicOS player page.", "Alamat ini tidak mengandungi halaman pemain CinematicOS.") }
                        catch (e: CancellationException) { throw e } catch (e: Exception) { say("The page could not be opened.", "Halaman itu tidak dapat dibuka.") }
                    busy = false
                } }, enabled = page.startsWith(SECURE) && !busy) { Text(say("Check page", "Semak halaman")) }
                TextButton({ kidsWebsite(context, TAG_HELP) }) { Text(say("How to mark it", "Cara menandakan")) }
            }
        }
        PanelSwitch(say("I have marked this page as child-directed", "Saya sudah menandakan halaman ini"), if (KidsGuard.page.isEmpty()) say("Check the page first", "Semak halaman dahulu") else say("CinematicOS cannot check this at Google", "CinematicOS tidak boleh menyemaknya di Google"), KidsGuard.tagged) { if (KidsGuard.page.isNotEmpty()) KidsGuard.tag(it) }

        Head(say("Your list", "Senarai anda"))
        var link by remember { mutableStateOf("") }
        var linkSays by remember { mutableStateOf("") }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
            Text(say("Paste a YouTube link to a video or a playlist. Only videos marked Made for Kids are accepted.", "Tampal link video atau playlist YouTube. Hanya video yang ditanda Made for Kids diterima."), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(link, { link = it; linkSays = "" }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(say("YouTube link", "Link YouTube")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), shape = RoundedCornerShape(16.dp))
            if (linkSays.isNotEmpty()) Text(linkSays, style = MaterialTheme.typography.bodyMedium)
            Button({ busy = true; scope.launch {
                val video = VIDEO.find(link)?.groupValues?.get(1); val list = LIST.find(link)?.groupValues?.get(1)
                linkSays = try {
                    if (video != null) {
                        val s = KidsApi.status(context, KidsGuard.key, listOf(video), true).getValue(video)
                        if (s.allowed) { KidsGuard.add(Own(video, s.title, false)); link = ""; say("Added: ", "Ditambah: ") + s.title }
                        else if (s.title.isEmpty()) say("YouTube does not know this video.", "YouTube tidak menemui video ini.")
                        else if (!s.kids) say("Not added. This video is not marked Made for Kids.", "Tidak ditambah. Video ini tidak ditanda Made for Kids.")
                        else say("Not added. Its owner does not allow it in other apps.", "Tidak ditambah. Pemiliknya tidak membenarkan video ini dalam app lain.")
                    } else if (list != null) {
                        val (name, ids) = KidsApi.playlist(KidsGuard.key, list) ?: ("" to emptyList())
                        val good = if (ids.isEmpty()) 0 else KidsApi.status(context, KidsGuard.key, ids).values.count { it.allowed }
                        if (good > 0) { KidsGuard.add(Own(list, name, true)); link = ""; say("Added: $name ($good of ${ids.size} videos are allowed)", "Ditambah: $name ($good daripada ${ids.size} video dibenarkan)") }
                        else say("Not added. No allowed video was found in this playlist.", "Tidak ditambah. Tiada video yang dibenarkan dalam playlist ini.")
                    } else say("This is not a link to a YouTube video or playlist.", "Ini bukan link video atau playlist YouTube.")
                } catch (e: CancellationException) { throw e } catch (e: Exception) { refusal(e) }
                busy = false
            } }, enabled = link.isNotBlank() && KidsGuard.key.isNotEmpty() && !busy) { Text(if (KidsGuard.key.isEmpty()) say("Needs the API key first", "Perlukan kunci API dahulu") else say("Add", "Tambah")) }
        }
        KidsGuard.own.forEach { o -> PanelRow(o.title, if (o.list) "Playlist" else "Video", end = { Text(say("Remove", "Buang"), color = colors.error) }) { KidsGuard.drop(o) } }
        PanelSwitch(say("Show only my list", "Papar senarai saya sahaja"), say("Hides every channel below", "Menyembunyikan semua saluran di bawah"), KidsGuard.onlyOwn) { KidsGuard.only(it) }

        Head(say("Channels", "Saluran"))
        channels.forEach { (group, list) -> list.forEach { ch -> PanelSwitch(ch.name, group, ch.id !in KidsGuard.off) { KidsGuard.channel(ch.id, it) } } }
        if (KidsGuard.hidden.isNotEmpty()) PanelRow(say("Show hidden videos again", "Papar semula video tersembunyi"), "${KidsGuard.hidden.size}", "show", Color(0xFF7A7F8A)) { KidsGuard.showAll() }
        else Note(say("To hide one video, hold its picture in Kids Zone.", "Untuk menyembunyikan satu video, tekan lama gambarnya dalam Kids Zone."))

        Head(say("This tablet", "Tablet ini"))
        DeviceCheck()
        PanelSwitch(say("Show the Kids tab", "Papar tab Kids"), say("Beside Movies", "Di sebelah Filem"), tabOn, tab)
        PanelSwitch(say("Open YouTube Kids at once", "Buka YouTube Kids terus"), say("When the Kids tab is pressed", "Bila tab Kids ditekan"), directOn, direct)
        PanelSwitch(say("Show the Kids Zone list", "Papar senarai Kids Zone"), say("Videos with the built-in player, below YouTube Kids", "Video dengan pemain terbina, di bawah YouTube Kids"), listOn, list)
        Note(say("Kids Zone is not YouTube Kids. It shows chosen official channels and checks each video's Made for Kids mark, which is less than the filtering inside YouTube Kids. The PIN locks these settings, not the tablet.",
            "Kids Zone bukan YouTube Kids. Ia memaparkan saluran rasmi terpilih dan menyemak tanda Made for Kids setiap video, iaitu kurang daripada penapisan dalam YouTube Kids. PIN mengunci tetapan ini, bukan tablet anda."))
    }
    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime))
}

/** Real answers of this tablet: which web engine it has, whether scripts run in it, and the network. */
@android.annotation.SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DeviceCheck() {
    val context = LocalContext.current
    val engine = remember { WebView.getCurrentWebViewPackage() }
    var scripts by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) {
        if (engine == null) { scripts = false; return@LaunchedEffect }
        val web = runCatching { WebView(context) }.getOrNull()
        if (web == null) { scripts = false; return@LaunchedEffect }
        try {
            web.settings.javaScriptEnabled = true
            web.evaluateJavascript("typeof HTMLVideoElement==='function'&&1+1===2") { scripts = it == "true" }
            delay(4000); if (scripts == null) scripts = false
        } finally { web.destroy() }
    }
    val yes = say("yes", "ya"); val no = say("no", "tidak")
    Note("WebView: " + (engine?.let { "${it.packageName} ${it.versionName}" } ?: say("not found", "tidak dijumpai")))
    Note("JavaScript: " + (scripts?.let { if (it) yes else no } ?: "…"))
    Note(say("Internet: ", "Internet: ") + if (!online(context)) no else if (metered(context)) say("yes, limited data", "ya, data terhad") else yes)
    Note("Google Play services: " + (if (runCatching { context.packageManager.getApplicationInfo("com.google.android.gms", 0).enabled }.getOrDefault(false)) yes else no) + say(" (the player does not need it)", " (pemain ini tidak memerlukannya)"))
}
