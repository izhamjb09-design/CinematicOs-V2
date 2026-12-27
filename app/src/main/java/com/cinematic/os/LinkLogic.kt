package com.cinematic.os

import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.net.InetSocketAddress
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/*
 * How the aircond is reached: only through the ways that SwitchBot, Tuya and Home Assistant publish for this, with keys the person makes in his own account.
 * No Android code, so that every request can be checked on an ordinary computer.
 */

/** The ways to an aircond. APP only opens another app. */
enum class Door(val label: String, val keys: List<String>) {
    SWITCHBOT("SwitchBot", listOf("Token", "Secret key")), TUYA("Smart Life", listOf("Access ID", "Access Secret", "Infrared hub ID")), HOME("Home Assistant", listOf("Address", "Access token")), APP("", emptyList()), NONE("", emptyList());
    val direct get() = keys.isNotEmpty()
}
/** An aircond as the service describes it. [modes] and [fans] hold the service's own words. */
data class AcDevice(val id: String, val name: String, val low: Int, val high: Int, val modes: Map<AcMode, String>, val fans: Map<AcFan, String>)
/** What the service believes the aircond does now. */
data class AcSeen(val on: Boolean, val mode: AcMode?, val degrees: Int?, val fan: AcFan?)
enum class Fault { KEY, OFFLINE, HUB, LIMIT, GONE, REFUSED }
class LinkFault(val fault: Fault, val words: String = "") : IOException(words)

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8"); private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")
fun packWords(all: List<String>) = all.joinToString("&") { enc(it) }
fun unpackWords(text: String) = if (text.isEmpty()) emptyList() else text.split("&").map(::dec)
private fun <K : Enum<K>> words(m: Map<K, String>) = m.entries.joinToString(",") { "${it.key.name}:${enc(it.value)}" }
fun AcDevice.pack() = packWords(listOf(id, name, "$low", "$high", words(modes), words(fans)))
fun unpackDevice(text: String): AcDevice? = runCatching {
    val v = unpackWords(text); fun map(s: String) = s.split(",").filter { ':' in it }.associate { it.substringBefore(':') to dec(it.substringAfter(':')) }
    AcDevice(v[0], v[1], v[2].toInt(), v[3].toInt(), map(v[4]).mapKeys { AcMode.valueOf(it.key) }, map(v[5]).mapKeys { AcFan.valueOf(it.key) })
}.getOrNull()

/** The choice of the person. The keys are kept apart from this, encrypted. */
data class LinkConfig(val door: Door = Door.NONE, val pkg: String = "", val app: String = "", val auto: Boolean = true, /** Send the last setting again after a restart */ val again: Boolean = false, val boot: Int = -1, val site: String = "", val devices: Map<Door, AcDevice> = emptyMap()) {
    val device get() = devices[door]
    val label get() = if (door == Door.APP) app else door.label
    fun encode() = packWords(listOf(door.name, pkg, app, "$auto", "$again", "$boot", site) + devices.flatMap { listOf(it.key.name, it.value.pack()) })
    companion object {
        fun decode(text: String): LinkConfig = runCatching {
            val v = unpackWords(text); if (v.size < 7) return LinkConfig()
            LinkConfig(Door.valueOf(v[0]), v[1], v[2], v[3] == "true", v[4] == "true", v[5].toInt(), v[6], v.drop(7).chunked(2).mapNotNull { p -> unpackDevice(p.getOrElse(1) { "" })?.let { Door.valueOf(p[0]) to it } }.toMap())
        }.getOrDefault(LinkConfig())
    }
}

/** The nearest speed the service knows. */
fun nearestFan(want: AcFan, have: Set<AcFan>): AcFan? {
    if (want in have) return want
    val steps = listOf(AcFan.QUIET, AcFan.LOW, AcFan.LOWMID, AcFan.MID, AcFan.MIDHIGH, AcFan.HIGH, AcFan.TURBO); val i = steps.indexOf(want)
    return if (i < 0) null else have.filter { it in steps }.minByOrNull { kotlin.math.abs(steps.indexOf(it) - i) * 2 + if (steps.indexOf(it) > i) 0 else 1 }
}
/** The part of the state that a service can be told. */
data class AcCore(val on: Boolean, val mode: AcMode, val degrees: Int, val fan: AcFan)
fun AcState.core() = AcCore(on, mode, degrees, fan)

// ---- A small reader for JSON ----

class Json private constructor(private val s: String) {
    private var i = 0
    private fun space() { while (i < s.length && s[i].isWhitespace()) i++ }
    private fun value(depth: Int): Any? {
        require(depth < 60); space()
        return when (val c = s[i]) {
            '{' -> { i++; val m = LinkedHashMap<String, Any?>(); space(); if (s[i] == '}') i++ else while (true) { space(); val k = text(); space(); require(s[i++] == ':'); m[k] = value(depth + 1); space(); if (s[i++] == '}') break }; m }
            '[' -> { i++; val l = ArrayList<Any?>(); space(); if (s[i] == ']') i++ else while (true) { l += value(depth + 1); space(); if (s[i++] == ']') break }; l }
            '"' -> text()
            else -> { val from = i; while (i < s.length && s[i] !in ",]} \n\r\t") i++; when (val w = s.substring(from, i)) { "true" -> true; "false" -> false; "null" -> null; else -> { require(c == '-' || c.isDigit()); w.toDouble() } } }
        }
    }
    private fun text(): String { require(s[i++] == '"'); val b = StringBuilder(); while (s[i] != '"') { var c = s[i++]; if (c == '\\') { c = s[i++]; when (c) { 'n' -> c = '\n'; 't' -> c = '\t'; 'r' -> c = '\r'; 'b' -> c = '\b'; 'f' -> c = '\u000c'; 'u' -> { c = s.substring(i, i + 4).toInt(16).toChar(); i += 4 } } }; b.append(c) }; i++; return b.toString() }
    companion object {
        /** Null when it is no JSON. */
        fun read(text: String): Any? = runCatching { Json(text).value(0) }.getOrNull()
        fun quote(t: String) = buildString { append('"'); t.forEach { c -> if (c == '"' || c == '\\') append('\\').append(c) else if (c < ' ') append("\\u%04x".format(c.code)) else append(c) }; append('"') }
    }
}
@Suppress("UNCHECKED_CAST") private operator fun Any?.get(key: String): Any? = (this as? Map<String, Any?>)?.let { m -> m.getOrDefault(key, null) }
private fun Any?.list() = this as? List<*> ?: emptyList<Any?>()
private fun Any?.num(): Double? = this as? Double ?: (this as? String)?.toDoubleOrNull()
private fun Any?.id(): String = (this as? Double)?.let { if (it % 1 == 0.0) "${it.toLong()}" else "$it" } ?: this as? String ?: ""

// ---- The wire ----

class Reply(val code: Int, val text: String)
fun interface Wire { fun ask(method: String, url: String, headers: Map<String, String>, body: String?): Reply }

/**
 * Encrypted everywhere, except to an address in the own home, where Home Assistant usually has no certificate. Such an address is checked after its name was
 * looked up, so an unencrypted key never leaves the home network.
 */
object NetWire : Wire {
    private const val MOST = 8_000_000
    override fun ask(method: String, url: String, headers: Map<String, String>, body: String?): Reply {
        if (url.startsWith("https://")) {
            val c = URL(url).openConnection() as java.net.HttpURLConnection
            try {
                c.requestMethod = method; c.connectTimeout = 8000; c.readTimeout = 12000; c.instanceFollowRedirects = false; c.useCaches = false
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
                val code = c.responseCode
                return Reply(code, (if (code >= 400) c.errorStream else c.inputStream)?.use { read(it) }.orEmpty())
            } finally { c.disconnect() }
        }
        val u = URI(url); val port = if (u.port > 0) u.port else 80
        val at = InetAddress.getByName(u.host.trim('[', ']')); if (!atHome(at)) throw LinkFault(Fault.REFUSED, "https")
        Socket().use { s ->
            s.connect(InetSocketAddress(at, port), 5000); s.soTimeout = 12000
            val data = body?.toByteArray(); require(headers.none { '\n' in it.value || '\r' in it.value })
            // HTTP/1.0: the answer ends with the connection and never comes in pieces
            s.getOutputStream().run { write(("$method ${u.rawPath}${u.rawQuery?.let { "?$it" }.orEmpty()} HTTP/1.0\r\nHost: ${u.host}:$port\r\nConnection: close\r\n" + headers.entries.joinToString("") { "${it.key}: ${it.value}\r\n" } + (if (data != null) "Content-Length: ${data.size}\r\n" else "") + "\r\n").toByteArray()); if (data != null) write(data); flush() }
            val all = read(s.getInputStream()); val cut = all.indexOf("\r\n\r\n"); if (!all.startsWith("HTTP/") || cut < 0) throw IOException("no http")
            return Reply(all.substringBefore("\r\n").split(" ")[1].toInt(), all.substring(cut + 4))
        }
    }
    private fun read(s: java.io.InputStream): String { val out = java.io.ByteArrayOutputStream(); val b = ByteArray(16384); while (true) { val n = s.read(b); if (n < 0) break; out.write(b, 0, n); if (out.size() > MOST) throw IOException("too long") }; return out.toString("UTF-8") }
    fun atHome(a: InetAddress) = a.isSiteLocalAddress || a.isLoopbackAddress || a.isLinkLocalAddress || a.address.size == 16 && a.address[0].toInt() and 0xFE == 0xFC
}

// ---- The three services ----

abstract class Service(protected val keys: List<String>, protected val wire: Wire) {
    /** Every aircond of this account. */
    abstract fun devices(): List<AcDevice>
    /** Null where the service does not know. */
    abstract fun seen(d: AcDevice): AcSeen?
    /** [before] is what was sent last, null when that is not known. Returns when the service has taken it. */
    abstract fun send(d: AcDevice, now: AcCore, before: AcCore?)
    /** Where the account was found, to ask there first the next time. */
    open val site get() = ""
    protected fun code(r: Reply): Reply = when (r.code) { in 200..299 -> r; 401, 403 -> throw LinkFault(Fault.KEY); 404 -> throw LinkFault(Fault.GONE); 429 -> throw LinkFault(Fault.LIMIT); in 500..599 -> throw LinkFault(Fault.OFFLINE, "${r.code}"); else -> throw LinkFault(Fault.REFUSED, "${r.code}") }
}
private fun hmac(secret: String, text: String): ByteArray = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(secret.toByteArray(), "HmacSHA256")); doFinal(text.toByteArray()) }
private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
private val FOUR = mapOf(AcFan.AUTO to 0, AcFan.LOW to 1, AcFan.MID to 2, AcFan.HIGH to 3)

/** SwitchBot API 1.1: an aircond remote in the hub. The hub cannot say what the aircond does. */
class SwitchBot(keys: List<String>, wire: Wire = NetWire, private val clock: () -> Long = System::currentTimeMillis, private val once: () -> String = { java.util.UUID.randomUUID().toString() }) : Service(keys, wire) {
    private fun ask(method: String, path: String, body: String?): Any? {
        val t = clock(); val nonce = once()
        val r = code(wire.ask(method, "https://api.switch-bot.com/v1.1/$path", mapOf("Authorization" to keys[0], "sign" to Base64.getEncoder().encodeToString(hmac(keys[1], "${keys[0]}$t$nonce")), "t" to "$t", "nonce" to nonce, "Content-Type" to "application/json; charset=utf8"), body))
        val j = Json.read(r.text)
        when (val s = j["statusCode"].num()?.toInt()) { 100 -> return j["body"]; 161, 171 -> throw LinkFault(Fault.HUB); 152 -> throw LinkFault(Fault.GONE); else -> throw LinkFault(Fault.REFUSED, (j["message"] as? String).orEmpty().ifEmpty { "$s" }) }
    }
    override fun devices() = ask("GET", "devices", null)["infraredRemoteList"].list().filter { (it["remoteType"] as? String).orEmpty().endsWith("Air Conditioner") }
        .map { AcDevice(it["deviceId"].id(), it["deviceName"].id().ifEmpty { "Aircond" }, 16, 30, mapOf(AcMode.AUTO to "1", AcMode.COOL to "2", AcMode.DRY to "3", AcMode.FAN to "4"), FOUR.mapValues { f -> "${f.value + 1}" }) }
    override fun seen(d: AcDevice): AcSeen? { if (devices().none { it.id == d.id }) throw LinkFault(Fault.GONE); return null }
    override fun send(d: AcDevice, now: AcCore, before: AcCore?) {
        val v = "${now.degrees.coerceIn(d.low, d.high)},${d.modes[now.mode] ?: "2"},${nearestFan(now.fan, d.fans.keys)?.let(d.fans::get) ?: "1"},${if (now.on) "on" else "off"}"
        ask("POST", "devices/${enc(d.id)}/commands", "{\"command\":\"setAll\",\"parameter\":\"$v\",\"commandType\":\"command\"}")
    }
}

/** Tuya's cloud, where Smart Life keeps its infrared hubs. Needs a developer project of the person, linked to his Smart Life account. */
class Tuya(keys: List<String>, private var host: String = "", wire: Wire = NetWire, private val clock: () -> Long = System::currentTimeMillis) : Service(keys, wire) {
    private var token = ""; private var until = 0L; private val hub get() = enc(keys[2])
    override val site get() = host
    private fun raw(at: String, method: String, path: String, body: String?, key: String): Any? {
        val t = clock(); val sum = MessageDigest.getInstance("SHA-256").digest((body ?: "").toByteArray()).hex()
        val sign = hmac(keys[1], keys[0] + key + t + "$method\n$sum\n\n$path").hex().uppercase()
        val r = wire.ask(method, at + path, mapOf("client_id" to keys[0], "sign" to sign, "t" to "$t", "sign_method" to "HMAC-SHA256", "Content-Type" to "application/json") + if (key.isEmpty()) emptyMap() else mapOf("access_token" to key), body)
        val j = Json.read(code(r).text); if (j["success"] == true) return j["result"]
        val c = j["code"].num()?.toInt() ?: 0; val m = (j["msg"] as? String).orEmpty()
        throw LinkFault(when (c) { 1001, 1004, 1005, 2009, 1010, 1011, 1012, 1114 -> Fault.KEY; 2001 -> Fault.HUB; 28841004 -> Fault.LIMIT; else -> Fault.REFUSED }, "$m ($c)")
    }
    private fun enter(at: String) { val r = raw(at, "GET", "/v1.0/token?grant_type=1", null, ""); token = r["access_token"].id(); until = clock() + ((r["expire_time"].num() ?: 3600.0) * 1000).toLong() - 60_000 }
    private fun ask(method: String, path: String, body: String? = null): Any? {
        if (host.isEmpty()) return find(method, path, body)
        if (token.isEmpty() || clock() > until) enter(host)
        return try { raw(host, method, path, body, token) } catch (e: LinkFault) { if (e.fault != Fault.KEY) throw e; enter(host); raw(host, method, path, body, token) }
    }
    /** Each Tuya account lives in one of its data centres; the first that knows the hub is kept. */
    private fun find(method: String, path: String, body: String?): Any? {
        var last: LinkFault? = null
        for (h in HOSTS) try { enter(h); val r = raw(h, method, path, body, token); host = h; return r } catch (e: LinkFault) { if (last == null || last.fault == Fault.KEY) last = e }
        throw last!!
    }
    override fun devices() = ask("GET", "/v2.0/infrareds/$hub/remotes").list().filter { it["category_id"].num() == 5.0 }
        .map { AcDevice(it["remote_id"].id(), it["remote_name"].id().ifEmpty { it["brand_name"].id() }.ifEmpty { "Aircond" }, 16, 30, mapOf(AcMode.COOL to "0", AcMode.AUTO to "2", AcMode.FAN to "3", AcMode.DRY to "4"), FOUR.mapValues { f -> "${f.value}" }) }
    override fun seen(d: AcDevice): AcSeen? {
        if (devices().none { it.id == d.id }) throw LinkFault(Fault.GONE)
        val r = try { ask("GET", "/v2.0/infrareds/$hub/remotes/${enc(d.id)}/ac/status") } catch (e: LinkFault) { if (e.fault == Fault.REFUSED || e.fault == Fault.GONE) return null; throw e }
        return AcSeen((r["power"].num() ?: return null) == 1.0, d.modes.entries.find { it.value.toDouble() == r["mode"].num() }?.key, r["temp"].num()?.toInt(), d.fans.entries.find { it.value.toDouble() == r["wind"].num() }?.key)
    }
    override fun send(d: AcDevice, now: AcCore, before: AcCore?) {
        val b = if (!now.on) "{\"power\":0}" else "{\"power\":1,\"mode\":${d.modes[now.mode] ?: "0"},\"temp\":${now.degrees.coerceIn(d.low, d.high)},\"wind\":${nearestFan(now.fan, d.fans.keys)?.let(d.fans::get) ?: "0"}}"
        ask("POST", "/v2.0/infrareds/$hub/air-conditioners/${enc(d.id)}/scenes/command", b)
    }
    companion object { val HOSTS = listOf("https://openapi-sg.iotbing.com", "https://openapi.tuyaus.com", "https://openapi.tuyaeu.com", "https://openapi-ueaz.tuyaus.com", "https://openapi-weaz.tuyaeu.com", "https://openapi.tuyain.com", "https://openapi.tuyacn.com") }
}

/** Home Assistant in the own home: every "climate" it knows, whatever reaches it. */
class HomeAssistant(keys: List<String>, wire: Wire = NetWire) : Service(keys, wire) {
    private val base = homeAddress(keys[0]) ?: throw LinkFault(Fault.REFUSED, "address")
    private fun ask(method: String, path: String, body: String? = null): Any? { val t = code(wire.ask(method, "$base/api/$path", mapOf("Authorization" to "Bearer ${keys[1]}", "Content-Type" to "application/json"), body)).text; return Json.read(t) ?: throw LinkFault(Fault.REFUSED, "no JSON") }
    override fun devices() = ask("GET", "states").list().filter { it["entity_id"].id().startsWith("climate.") }.map { e ->
        val a = e["attributes"]; val high = a["max_temp"].num() ?: 30.0; if (high > 45) throw LinkFault(Fault.REFUSED, "Home Assistant uses °F")
        val modes = a["hvac_modes"].list().map { it.id() }; val names = a["fan_modes"].list().map { it.id() }
        AcDevice(e["entity_id"].id(), a["friendly_name"].id().ifEmpty { e["entity_id"].id() }, Math.ceil(a["min_temp"].num() ?: 16.0).toInt(), high.toInt(),
            listOf(AcMode.AUTO to listOf("auto", "heat_cool"), AcMode.COOL to listOf("cool"), AcMode.DRY to listOf("dry"), AcMode.FAN to listOf("fan_only")).mapNotNull { (m, w) -> w.find { it in modes }?.let { m to it } }.toMap(),
            FANS.mapNotNull { (f, w) -> names.find { n -> n.lowercase().replace(Regex("[ _-]"), "") in w }?.let { f to it } }.toMap())
    }
    override fun seen(d: AcDevice): AcSeen? {
        val e = ask("GET", "states/${d.id}"); val s = e["state"].id(); if (s == "unavailable") throw LinkFault(Fault.HUB); if (s == "unknown") return null
        val a = e["attributes"]; return AcSeen(s != "off", d.modes.entries.find { it.value == s }?.key, a["temperature"].num()?.let { Math.round(it).toInt() }, d.fans.entries.find { it.value == a["fan_mode"] }?.key)
    }
    private fun act(name: String, d: AcDevice, more: String) { ask("POST", "services/climate/$name", "{\"entity_id\":${Json.quote(d.id)}$more}") }
    override fun send(d: AcDevice, now: AcCore, before: AcCore?) {
        if (!now.on) return act("set_hvac_mode", d, ",\"hvac_mode\":\"off\"")
        val fresh = before == null || !before.on
        if (fresh || before!!.mode != now.mode) d.modes[now.mode]?.let { act("set_hvac_mode", d, ",\"hvac_mode\":${Json.quote(it)}") }
        if (now.mode != AcMode.FAN && (fresh || before!!.degrees != now.degrees)) act("set_temperature", d, ",\"temperature\":${now.degrees.coerceIn(d.low, d.high)}")
        if (d.fans.isNotEmpty() && (fresh || before!!.fan != now.fan)) nearestFan(now.fan, d.fans.keys)?.let(d.fans::get)?.let { act("set_fan_mode", d, ",\"fan_mode\":${Json.quote(it)}") }
    }
    companion object {
        private val FANS = listOf(AcFan.AUTO to setOf("auto"), AcFan.QUIET to setOf("quiet", "silent", "silence", "min", "lowest"), AcFan.LOW to setOf("low"), AcFan.LOWMID to setOf("lowmid", "lowmedium", "mediumlow", "midlow"), AcFan.MID to setOf("medium", "mid", "middle", "med"),
            AcFan.MIDHIGH to setOf("midhigh", "mediumhigh", "highmedium", "highmid"), AcFan.HIGH to setOf("high"), AcFan.TURBO to setOf("turbo", "strong", "powerful", "max", "highest"))
    }
}
/** "192.168.1.10" becomes "http://192.168.1.10:8123"; null when it is no address. */
fun homeAddress(typed: String): String? {
    val t = typed.trim().trimEnd('/').removeSuffix("/api"); if (t.isEmpty()) return null
    val u = runCatching { URI(if ("://" in t) t else "http://$t") }.getOrNull() ?: return null
    if (u.scheme !in listOf("http", "https") || u.host.isNullOrEmpty() || u.userInfo != null) return null
    return "${u.scheme}://${u.host}" + (if (u.port > 0) ":${u.port}" else if (u.scheme == "http") ":8123" else "")
}
fun serviceOf(door: Door, keys: List<String>, site: String): Service = when (door) { Door.SWITCHBOT -> SwitchBot(keys); Door.TUYA -> Tuya(keys, site); Door.HOME -> HomeAssistant(keys); else -> throw LinkFault(Fault.REFUSED) }
