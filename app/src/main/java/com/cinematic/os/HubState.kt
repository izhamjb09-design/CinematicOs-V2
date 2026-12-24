package com.cinematic.os

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.security.auth.x500.X500Principal

private const val ALIAS = "cos_hub_tls"

/** Saved hub data. Kept in noBackupFilesDir so clipboard text never enters a cloud backup. */
class HubStore(context: Context) {
    private val file = File(context.noBackupFilesDir, "hub.json")
    private val data = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())
    var version by mutableIntStateOf(0); private set

    private fun write() { runCatching { file.writeText(data.toString()) }; version++ }

    @Synchronized fun list(key: String): List<String> {
        version
        val a = data.optJSONArray(key) ?: return emptyList()
        return List(a.length()) { a.getString(it) }
    }
    @Synchronized fun add(key: String, value: String, max: Int = 50) {
        data.put(key, JSONArray((listOf(value) + list(key).filter { it != value }).take(max))); write()
    }
    @Synchronized fun remove(key: String, value: String) { data.put(key, JSONArray(list(key) - value)); write() }
    @Synchronized fun clear(key: String) { data.remove(key); write() }
    fun get(key: String): String { version; return data.optString(key) }
    @Synchronized fun put(key: String, value: String) { if (value.isEmpty()) data.remove(key) else data.put(key, value); write() }
}

/** Owns the local server. It only runs after the user starts it and stops when the hub is closed. */
object Hub {
    var server by mutableStateOf<HubServer?>(null); private set
    var store: HubStore? = null; private set
    var address by mutableStateOf(""); private set
    var fingerprint by mutableStateOf(""); private set
    var tick by mutableIntStateOf(0)
    var message by mutableStateOf("")
    private val main = Handler(Looper.getMainLooper())

    fun store(context: Context) = store ?: HubStore(context.applicationContext).also { store = it }

    /** The tablet's address on Wi-Fi or Ethernet, or null. Mobile data is never used. */
    fun lanAddress(context: Context): InetAddress? {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val network = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(network) ?: return null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return null
        return cm.getLinkProperties(network)?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
    }

    private fun tls(): Pair<SSLContext, String> {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!ks.containsAlias(ALIAS)) {
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
                initialize(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                    .setCertificateSubject(X500Principal("CN=CinematicOS")).build())
                generateKeyPair()
            }
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, null) }
        val print = MessageDigest.getInstance("SHA-256").digest(ks.getCertificate(ALIAS).encoded)
            .joinToString(":") { "%02X".format(it.toInt() and 255) }
        return SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) } to print
    }

    fun start(context: Context) {
        if (server != null) return
        val app = context.applicationContext
        val store = store(app)
        val ip = lanAddress(app) ?: run { message = say("Connect the tablet to Wi-Fi first.", "Sambungkan tablet ke Wi-Fi dahulu."); return }
        runCatching {
            val (ssl, print) = tls()
            val socket = ssl.serverSocketFactory.createServerSocket(0, 16, ip)
            val events = object : HubEvents {
                override fun changed() { main.post { tick++ } }
                override fun received(file: File, name: String, device: String) {
                    val ok = runCatching { saveToDownloads(app, file, name) }.isSuccess
                    store.add("history", (if (ok) "↓ " else "✕ ") + "$name · ${sizeText(file.length())} · $device")
                    main.post { tick++ }
                    if (!ok) error("save failed")
                }
                override fun sent(name: String, size: Long, device: String) { store.add("history", "↑ $name · ${sizeText(size)} · $device"); changed() }
                override fun clip(device: String, text: String) { store.add("clips", "$device\n$text", 30); changed() }
            }
            val page = app.assets.open("transfer.html").use { it.readBytes() }
            server = HubServer(socket, File(app.cacheDir, "hub"), page, events).also { it.start() }
            address = "https://${ip.hostAddress}:${socket.localPort}"
            fingerprint = print
            message = ""
            watchIdle()
        }.onFailure { message = say("The secure server could not start: ", "Pelayan selamat tidak dapat dimulakan: ") + (it.message ?: it.javaClass.simpleName) }
    }

    private fun watchIdle() {
        main.postDelayed({
            val s = server ?: return@postDelayed
            if (System.currentTimeMillis() - s.lastActivity > 10 * 60_000) stop() else watchIdle()
        }, 30_000)
    }

    fun stop() {
        server?.stop(); server = null; address = ""; tick++
    }

    private fun saveToDownloads(context: Context, file: File, name: String) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/CinematicOS")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("No storage")
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null); throw e
        }
    }

    /** Offers files chosen in the Android file picker to paired devices. */
    fun share(context: Context, uris: List<Uri>) {
        val s = server ?: return
        val resolver = context.applicationContext.contentResolver
        var id = (s.shared.maxOfOrNull { it.id } ?: 0)
        s.shared = s.shared + uris.mapNotNull { uri ->
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (!c.moveToFirst() || c.isNull(1)) null
                else SharedFile(++id, c.getString(0), c.getLong(1)) { resolver.openInputStream(uri)!! }
            }
        }
        tick++
    }

    /** Reads the clipboard only because the user pressed Send. */
    fun clipboardText(context: Context): String = context.getSystemService(ClipboardManager::class.java)
        .primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()

    fun copy(context: Context, text: String) =
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("CinematicOS", text))
}
