package com.cinematic.os

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.SystemClock
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.edit
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class LinkNow { DEMO, NOKEY, SYNC, READY, LOST, BADKEY, OPEN }

/** Keys are written only after a key that never leaves this tablet's key store has encrypted them. */
private object KeyBox {
    private fun key(): SecretKey { val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return ks.getKey("aircond", null) as? SecretKey ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("aircond", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()); generateKey() } }
    fun seal(text: String): String { val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }; return Base64.encodeToString(c.iv + c.doFinal(text.toByteArray()), Base64.NO_WRAP) }
    fun open(text: String): String? = if (text.isEmpty()) null else runCatching { val b = Base64.decode(text, Base64.NO_WRAP); val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12)) }; String(c.doFinal(b, 12, b.size - 12)) }.getOrNull()
}

/** The chosen app and its connection. The connection comes back by itself after a restart, when the launcher returns and when the network does. */
object ClimateLink {
    var config by mutableStateOf(LinkConfig()); private set
    var now by mutableStateOf(LinkNow.DEMO); private set
    /** Why it did not work the last time. */
    var words by mutableStateOf(""); private set
    /** More than one aircond in the account: the person chooses. */
    var found by mutableStateOf<List<AcDevice>>(emptyList()); private set
    /** The list of apps is open. */
    var picking by mutableStateOf(false)
    private var keys by mutableStateOf<Map<Door, List<String>>>(emptyMap())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate); private val one = Mutex()
    private lateinit var app: Context; private var started = false
    private var service: Service? = null; private var syncing: Job? = null; private var sending: Job? = null; private var stamp = 0L; private var sent: AcState? = null
    /** When the aircond last answered, and the last thing that went wrong. */
    private var heard = 0L; private var trouble by mutableStateOf("")
    var facts by mutableStateOf<List<Pair<String, String>>>(emptyList()); private set

    fun has(d: Door) = keys[d] != null
    val linked get() = config.door.direct && config.device != null && has(config.door)
    /** Only what the service can pass on is shown while one is chosen. */
    val device get() = if (linked) config.device else null
    private fun rest(): LinkNow? = when { config.door == Door.NONE -> LinkNow.DEMO; config.door == Door.APP -> LinkNow.OPEN; !linked -> LinkNow.NOKEY; else -> null }

    fun start(c: Context) {
        if (started) return; started = true; app = c.applicationContext
        scope.launch {
            val p = runCatching { app.store.data.first() }.getOrNull(); config = LinkConfig.decode(p?.get(LINK).orEmpty()); Climate.load(p?.get(AIR).orEmpty())
            keys = withContext(Dispatchers.IO) { KeyBox.open(p?.get(LINK_KEYS).orEmpty()) }?.let { t -> unpackWords(t).chunked(2).mapNotNull { v -> runCatching { Door.valueOf(v[0]) to unpackWords(v[1]) }.getOrNull() }.toMap() }.orEmpty()
            now = rest() ?: LinkNow.LOST
            runCatching { app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(n: Network) { scope.launch { back() } }
                override fun onLost(n: Network) { scope.launch { if (now == LinkNow.READY) now = LinkNow.LOST } }
            }) }
            if (config.auto) sync(true)
        }
    }
    /** The launcher is in front again. */
    fun back() { if (started && config.auto && now == LinkNow.LOST && syncing?.isActive != true) sync() }

    private fun save(next: LinkConfig) { config = next; val t = next.encode(); scope.launch { app.store.edit { it[LINK] = t } } }
    fun settings(next: LinkConfig) = save(next)
    fun choose(d: Door, pkg: String = "", name: String = "") {
        if (d == config.door && pkg == config.pkg) return
        syncing?.cancel(); sending?.cancel(); service = null; sent = null; words = ""; found = emptyList()
        save(config.copy(door = d, pkg = pkg, app = name, site = "")); fit(); Climate.quiet(); sync()
    }
    fun keep(d: Door, typed: List<String>) {
        keys = keys + (d to typed.map { it.trim() }); service = null; sent = null; save(config.copy(site = "", devices = config.devices - d))
        val all = keys; scope.launch { val sealed = withContext(Dispatchers.IO) { runCatching { KeyBox.seal(packWords(all.flatMap { listOf(it.key.name, packWords(it.value)) })) }.getOrNull() }; if (sealed != null) app.store.edit { it[LINK_KEYS] = sealed } else words = say("The key could not be kept safely, so it is forgotten after a restart", "Kunci tidak dapat disimpan dengan selamat, jadi ia hilang selepas restart") }
        find()
    }
    fun forget(d: Door) { keys = keys - d; service = null; sent = null; found = emptyList(); words = ""; syncing?.cancel(); save(config.copy(devices = config.devices - d)); now = rest() ?: now
        val all = keys; scope.launch { val sealed = withContext(Dispatchers.IO) { runCatching { KeyBox.seal(packWords(all.flatMap { listOf(it.key.name, packWords(it.value)) })) }.getOrDefault("") }; app.store.edit { if (all.isEmpty()) it.remove(LINK_KEYS) else it[LINK_KEYS] = sealed } } }
    fun take(d: AcDevice) {
        syncing?.cancel(); now = LinkNow.SYNC; words = ""
        syncing = scope.launch { try { val whole = io { it.detail(d) }; keepSite(); save(config.copy(devices = config.devices + (config.door to whole))); fit(); sent = null; sync() } catch (e: LinkFault) { fail(e); if (config.device == null) now = LinkNow.NOKEY } }
    }
    /** The limits of the service become the limits of the slider. */
    private fun fit() { config.device?.takeIf { linked }?.let { d -> Climate.own(app, Climate.state.limits(d.low, d.high)) } }

    private suspend fun <T> io(work: (Service) -> T): T = one.withLock { withContext(Dispatchers.IO) { try { val s = service ?: serviceOf(config.door, keys.getValue(config.door), config.site).also { service = it }; work(s) } catch (e: LinkFault) { throw e } catch (e: IOException) { throw LinkFault(Fault.OFFLINE) } catch (e: RuntimeException) { throw LinkFault(Fault.REFUSED, e.javaClass.simpleName) } } }
    private fun fail(e: LinkFault) { words = told(e); trouble = java.time.LocalTime.now().toString().take(5) + "  " + words; facts = service?.facts().orEmpty(); now = when (e.fault) { Fault.KEY -> LinkNow.BADKEY; else -> LinkNow.LOST } }
    private fun find() { syncing?.cancel(); now = LinkNow.SYNC; words = ""; found = emptyList()
        syncing = scope.launch { try { val all = io { it.devices() }; keepSite(); found = all; now = LinkNow.NOKEY; val airs = if (config.door == Door.TUYA) all.filter(SmartLife::cools) else all; if (airs.size == 1) take(airs[0]) else if (all.isEmpty()) words = say("The key works, but this account has no aircond yet. Add the Coway remote in the app first.", "Kunci betul, tetapi akaun ini belum ada aircond. Tambah remote Coway dalam app itu dahulu.") } catch (e: LinkFault) { fail(e) } } }
    private fun keepSite() { facts = service?.facts().orEmpty(); heard = System.currentTimeMillis(); service?.site?.takeIf { it.isNotEmpty() && it != config.site }?.let { save(config.copy(site = it)) } }

    /** Connects and takes over what the aircond does now, where the service knows it. */
    fun sync(first: Boolean = false) {
        syncing?.cancel(); rest()?.let { r -> if (r == LinkNow.NOKEY && has(config.door)) find() else now = r; return }
        now = LinkNow.SYNC; words = ""
        syncing = scope.launch {
            val boot = runCatching { Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(0); val restarted = first && config.boot >= 0 && config.boot != boot; if (config.boot != boot) save(config.copy(boot = boot))
            val kept = Climate.state; var wait = 2000L
            for (n in 0..3) {
                try {
                    val asked = Climate.state; val seen = io { it.seen(config.device!!, asked) }; keepSite(); now = LinkNow.READY
                    if (sending?.isActive != true) {
                        sent = null
                        if (seen != null) adopt(seen)
                        if (restarted && config.again) { Climate.own(app, kept); queue() }
                    }
                    return@launch
                } catch (e: LinkFault) { fail(e); if (e.fault != Fault.OFFLINE) return@launch }
                if (n < 3) { delay(wait); wait *= 3; now = LinkNow.SYNC }
            }
            now = LinkNow.LOST
        }
    }
    /** What the aircond does, with the choices that belong to the screen left alone. */
    private fun adopt(seen: AcState) { val s = Climate.state; val n = seen.copy(lock = s.lock, low = s.low, high = s.high, model = s.model, hidden = s.hidden, ask = s.ask, folded = s.folded, tinted = s.tinted, weather = s.weather); Climate.own(app, n); sent = n }
    /** A quiet look now and then while the control is on the screen, so that a change made with the remote shows here too. */
    suspend fun look() { back(); val d = device ?: return; if (config.door != Door.TUYA || now != LinkNow.READY || sending?.isActive == true) return
        try { val asked = Climate.state; val seen = io { it.seen(d, asked) }; keepSite(); if (seen != null && sending?.isActive != true && Climate.held == null) adopt(seen) } catch (e: LinkFault) { fail(e) } }
    /** Whether [b] differs from [a] in something that the aircond has to hear. */
    fun differs(a: AcState, b: AcState): Boolean { val d = device ?: return false; return d.plan?.let { p -> p.change(b, a).isNotEmpty() } ?: (a.core() != b.core()) }
    /** Sends what the control shows once the finger has rested, one signal at a time. */
    fun queue() {
        stamp = SystemClock.uptimeMillis(); if (sending?.isActive == true) return
        sending = scope.launch {
            Climate.tell(say("Sending command", "Menghantar arahan"), 30_000)
            while (true) {
                while (SystemClock.uptimeMillis() - stamp < 450) delay(60)
                var n = 0; while (now == LinkNow.SYNC && n++ < 120) delay(100)
                if (rest() != null) return@launch
                val want = Climate.state; if (sent?.let { !differs(it, want) } == true) { Climate.quiet(); return@launch }
                val before = sent
                try {
                    val r = io { it.send(config.device!!, want, before) }; keepSite(); now = LinkNow.READY; words = ""; sent = r.now ?: want
                    // The control ends up showing what the aircond reports, unless the person has gone on meanwhile
                    val same = !differs(want, Climate.state); if (r.now != null && same) adopt(r.now)
                    Climate.tell(if (r.confirmed) say("Confirmed by the aircond", "Disahkan oleh aircond") else if (r.now != null) say("Sent, but the aircond did not change", "Dihantar, tetapi aircond tidak berubah") else say("Sent, not confirmed", "Dihantar, belum disahkan"), if (r.confirmed) 2600 else 4000)
                    if (same) return@launch
                } catch (e: LinkFault) {
                    // Nothing reached the aircond: the control goes back to what is known
                    fail(e); sent = null; if (before != null) { Climate.own(app, before.copy(folded = Climate.state.folded, hidden = Climate.state.hidden)); sent = before }
                    Climate.tell(say("Not sent. ", "Tidak dihantar. ") + words, 5000); return@launch
                }
            }
        }
    }
    private fun told(e: LinkFault) = when (e.fault) {
        Fault.KEY -> say("The key was refused", "Kunci ditolak"); Fault.OFFLINE -> when { e.words == "cloud" -> say("Tuya Cloud does not answer", "Tuya Cloud tidak menjawab"); e.words.startsWith("backend") -> say("The backend does not answer", "Backend tidak menjawab"); else -> say("No connection", "Tiada sambungan") }; Fault.HUB -> if (config.door == Door.TUYA) say("The aircond is offline in Smart Life", "Aircond terputus dalam Smart Life") else say("The infrared hub is offline", "Hub infrared terputus")
        Fault.LIMIT -> say("Too many signals today", "Terlalu banyak isyarat hari ini"); Fault.GONE -> say("This aircond is no longer in the account", "Aircond ini tiada lagi dalam akaun")
        Fault.REFUSED -> when (e.words.substringBefore('|')) {
            "nodp" -> say("Tuya sent no list of functions for this device. Check IoT Core under Service API.", "Tuya tidak menghantar senarai fungsi peranti ini. Semak IoT Core di bahagian Service API.")
            "noac" -> say("This device has no power and temperature that can be set", "Peranti ini tiada kuasa dan suhu yang boleh ditetapkan"); "setup" -> say("The backend still lacks: ", "Backend belum lengkap: ") + e.words.substringAfter('|'); "tuya_key" -> say("Tuya refused the Access ID or Secret in the backend", "Tuya menolak Access ID atau Secret dalam backend")
            "permission" -> say("The Tuya project may not reach this device. Link the Smart Life account and add IoT Core.", "Projek Tuya belum dibenarkan. Pautkan akaun Smart Life dan tambah IoT Core."); "expired" -> say("The free IoT Core trial has ended. Renew it at platform.tuya.com.", "Percubaan percuma IoT Core sudah tamat. Perbaharui di platform.tuya.com.")
            "https" -> say("Outside your home the address must start with https", "Di luar rumah, alamat mesti bermula dengan https"); "address" -> say("This is no address", "Ini bukan alamat"); else -> say("The service refused it", "Servis menolaknya") + if (e.words.isEmpty()) "" else ": ${e.words.take(80)}" }
    }
    val status: String get() { val n = config.label; return when (now) {
        LinkNow.DEMO -> say("Demo / Not connected", "Demo / Tidak disambung"); LinkNow.NOKEY -> n + if (has(config.door)) say(", no aircond yet", ", belum ada aircond") else say(", key needed", ", perlu kunci"); LinkNow.SYNC -> say("Connecting to $n", "Menyambung ke $n"); LinkNow.READY -> n + say(" connected", " disambung")
        LinkNow.LOST -> n + say(" offline", " terputus"); LinkNow.BADKEY -> n + say(", key refused", ", kunci ditolak"); LinkNow.OPEN -> n + say(", opens the app", ", buka app") } }
    /** Everything that helps to find a fault; no key is ever in it. */
    fun report(): List<Pair<String, String>> { val d = config.device; val p = d?.plan; val time = if (heard == 0L) "-" else java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ENGLISH).format(java.util.Date(heard))
        return listOf("Status" to status) + facts + listOfNotNull(d?.let { "Device ID" to it.id }, d?.about?.takeIf { it.isNotEmpty() }?.let { say("Product", "Produk") to it }, say("Last answer", "Jawapan terakhir") to time, trouble.takeIf { it.isNotEmpty() }?.let { say("Last fault", "Ralat terakhir") to it },
            p?.let { say("Understood", "Difahami") to it.known.entries.joinToString("\n") { e -> "${e.value}: ${e.key}" } }, p?.let { say("Not understood", "Tidak difahami") to it.unknown.joinToString(", ").ifEmpty { "-" } }) }
    val short: String get() = when (now) { LinkNow.DEMO -> "Demo"; LinkNow.LOST, LinkNow.BADKEY -> say("Offline", "Terputus"); else -> config.label }
}
