package com.cinematic.os

import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.net.InetSocketAddress
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/*
 * How the aircond is reached: only through the ways that SwitchBot, Tuya and Home Assistant publish for this, with keys the person makes in his own account.
 * Tuya's own keys never come here: they lie in the backend (folder backend), and this app only knows the key of that backend.
 * No Android code, so that every request can be checked on an ordinary computer.
 */

/** The ways to an aircond. APP only opens another app. */
enum class Door(val label: String, val keys: List<String>) {
    SWITCHBOT("SwitchBot", listOf("Token", "Secret key")), TUYA("Smart Life", listOf("Backend address", "App key")), HOME("Home Assistant", listOf("Address", "Access token")), APP("", emptyList()), NONE("", emptyList());
    val direct get() = keys.isNotEmpty()
}
/** An aircond as the service describes it. [modes] and [fans] hold the service's own words. */
data class AcDevice(val id: String, val name: String, val low: Int, val high: Int, val modes: Map<AcMode, String>, val fans: Map<AcFan, String>, /** Tuya: the datapoints as the device describes them */ val schema: String = "", /** Maker, category, model */ val about: String = "") {
    val plan by lazy { if (schema.isEmpty()) null else DpPlan(Json.read(schema).list()) }
    /** What can be passed on. */
    val parts: Set<AcPart> get() = plan?.parts ?: setOf(AcPart.FAN)
}
/** What became of a command: whether the aircond itself reported it back, and what it does now where that is known. */
class Sent(val confirmed: Boolean, val now: AcState? = null)
enum class Fault { KEY, OFFLINE, HUB, LIMIT, GONE, REFUSED }
class LinkFault(val fault: Fault, val words: String = "") : IOException(words)

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8"); private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")
fun packWords(all: List<String>) = all.joinToString("&") { enc(it) }
fun unpackWords(text: String) = if (text.isEmpty()) emptyList() else text.split("&").map(::dec)
private fun <K : Enum<K>> words(m: Map<K, String>) = m.entries.joinToString(",") { "${it.key.name}:${enc(it.value)}" }
fun AcDevice.pack() = packWords(listOf(id, name, "$low", "$high", words(modes), words(fans), schema, about))
fun unpackDevice(text: String): AcDevice? = runCatching {
    val v = unpackWords(text); fun map(s: String) = s.split(",").filter { ':' in it }.associate { it.substringBefore(':') to dec(it.substringAfter(':')) }
    AcDevice(v[0], v[1], v[2].toInt(), v[3].toInt(), map(v[4]).mapKeys { AcMode.valueOf(it.key) }, map(v[5]).mapKeys { AcFan.valueOf(it.key) }, v.getOrElse(6) { "" }, v.getOrElse(7) { "" })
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
        fun write(v: Any?): String = when (v) { null -> "null"; is Map<*, *> -> v.entries.joinToString(",", "{", "}") { quote("${it.key}") + ":" + write(it.value) }; is List<*> -> v.joinToString(",", "[", "]") { write(it) }; is Double -> if (v % 1 == 0.0) "${v.toLong()}" else "$v"; is Number, is Boolean -> "$v"; else -> quote("$v") }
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
    /** [d] with everything that is only read for the one that was chosen. */
    open fun detail(d: AcDevice) = d
    /** [s] with what the aircond really does now; null where the service does not know. */
    abstract fun seen(d: AcDevice, s: AcState): AcState?
    /** [before] is what was sent or seen last, null when that is not known. Returns when the service has taken it. */
    abstract fun send(d: AcDevice, state: AcState, before: AcState?): Sent
    /** Facts for the diagnostics page; never a key. */
    open fun facts(): List<Pair<String, String>> = emptyList()
    /** Where the account was found, to ask there first the next time. */
    open val site get() = ""
    protected fun code(r: Reply): Reply = when (r.code) { in 200..299 -> r; 401, 403 -> throw LinkFault(Fault.KEY); 404 -> throw LinkFault(Fault.GONE); 429 -> throw LinkFault(Fault.LIMIT); in 500..599 -> throw LinkFault(Fault.OFFLINE, "${r.code}"); else -> throw LinkFault(Fault.REFUSED, "${r.code}") }
}
private fun hmac(secret: String, text: String): ByteArray = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(secret.toByteArray(), "HmacSHA256")); doFinal(text.toByteArray()) }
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
    override fun seen(d: AcDevice, s: AcState): AcState? { if (devices().none { it.id == d.id }) throw LinkFault(Fault.GONE); return null }
    override fun send(d: AcDevice, state: AcState, before: AcState?): Sent { val now = state.core()
        val v = "${now.degrees.coerceIn(d.low, d.high)},${d.modes[now.mode] ?: "2"},${nearestFan(now.fan, d.fans.keys)?.let(d.fans::get) ?: "1"},${if (now.on) "on" else "off"}"
        ask("POST", "devices/${enc(d.id)}/commands", "{\"command\":\"setAll\",\"parameter\":\"$v\",\"commandType\":\"command\"}"); return Sent(false)
    }
}

/** One datapoint of a Tuya device, as the device's own description gives it. */
class DataPoint(j: Any?) {
    val code = j["code"].id(); val name = j["name"].id(); val kind = j["kind"].id(); val write = j["write"] == true; val range = j["range"].list().map { it.id() }; val words = j["words"].list().map { it.id() }.ifEmpty { range }
    // Some makers write 160 to 310 and forget to say that these are tenths
    private val scale = Math.pow(10.0, j["scale"].num() ?: 0.0).let { if (it == 1.0 && Codes.warm(code) && (j["min"].num() ?: 0.0) >= 100) 10.0 else it }; val unit = j["unit"].id(); private val step = (j["step"].num() ?: 1.0).coerceAtLeast(1.0)
    val low = (j["min"].num() ?: 0.0) / scale; val high = (j["max"].num() ?: 0.0) / scale
    fun of(v: Double): Long { val min = low * scale; return Math.round(min + Math.round((v * scale - min) / step) * step).coerceIn(Math.round(min), Math.round(high * scale)) }
    fun from(v: Any?): Double? = v.num()?.let { it / scale }
    /** The value whose meaning is one of [any]. */
    fun word(any: Set<String>): String? = words.indexOfFirst { plain(it) in any }.takeIf { it >= 0 }?.let(range::get)
    /** For the diagnostics: exactly what the device says about itself. */
    val line get() = code + (if (name.isEmpty() || name == code) "" else " ($name)") + ": " + when (kind) { "enum" -> range.joinToString("/"); "number" -> "${low.toString().removeSuffix(".0")} to ${high.toString().removeSuffix(".0")} $unit".trim(); else -> kind } + if (write) "" else ", read only"
    companion object { fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() } }
}
private object Codes { private val NOT = Regex("current|curr|upper|lower|max|min|offset|calib|correction|indoor|room|outdoor|hysteresis|unit|floor|comp")
    /** A code that can only be the wanted temperature. */
    fun warm(code: String) = code.lowercase().let { "temp" in it && !NOT.containsMatchIn(it) && !it.endsWith("_f") && !it.endsWith("tempf") }
    private val OTHER = Regex("swing|horizontal|vertical|light|fan|wind|fresh|eco|sleep|turbo|lock|mute|quiet|beep|buzz|led|display|clean|ion|uv|heat|dry")
    fun power(code: String) = code.lowercase().let { Regex("^(switch|power)|(switch|power)$").containsMatchIn(it) && !OTHER.containsMatchIn(it) } }
/**
 * Which datapoint of this very device does what. The names are those of Tuya's standard for air conditioners and common makers' names; what the device does
 * not describe is not offered, and what is not understood is listed in the diagnostics instead of guessed.
 */
class DpPlan(schema: List<Any?>) {
    val all = schema.map(::DataPoint); private val used = LinkedHashMap<String, String>()
    private fun find(role: String, kinds: Set<String>, vararg names: String): DataPoint? { for (n in names) all.find { it.write && it.kind in kinds && it.code !in used && DataPoint.plain(it.code) == n }?.let { used[it.code] = role; return it }; return null }
    private inner class Flip(val dp: DataPoint, val on: Any, val off: Any)
    private fun flip(role: String, vararg names: String): Flip? {
        for (n in names) all.find { it.write && it.code !in used && DataPoint.plain(it.code) == n }?.let { d ->
            val f = if (d.kind == "bool") Flip(d, true, false) else if (d.kind == "enum") { val off = d.word(setOf("off", "close", "closed", "stop")); val on = d.word(setOf("on", "open", "normal")); if (off != null && on != null) Flip(d, on, off) else null } else null
            if (f != null) { used[d.code] = role; return f } }
        return null
    }
    private val power = find("Power", setOf("bool"), "switch", "power", "switch1", "onoff", "powerswitch", "switchpower", "acswitch", "switchac", "mainswitch", "poweronoff", "start", "run")
        ?: all.filter { it.write && it.kind == "bool" && Codes.power(it.code) }.singleOrNull()?.also { used[it.code] = "Power" }
    // The upper end is often nonsense, such as 88 degrees; the slider then ends where airconds do
    private fun celsius(d: DataPoint) = d.write && d.kind == "number" && !d.unit.contains('F') && !d.unit.contains('℉') && d.low < 35 && d.high > 18
    private val temp = (all.find { it.write && it.kind == "number" && !it.unit.contains('F') && !it.unit.contains('℉') && DataPoint.plain(it.code) in setOf("tempset", "temp", "temperature", "settemp", "tempsetc", "targettemp") && celsius(it) } ?: all.filter { celsius(it) && Codes.warm(it.code) }.singleOrNull())?.also { used[it.code] = "Temperature" }
    private val mode = find("Mode", setOf("enum"), "mode", "workmode", "acmode")
    val modes: Map<AcMode, String> = mode?.let { m -> listOf(AcMode.AUTO to setOf("auto", "smart"), AcMode.COOL to setOf("cold", "cool", "cooling", "refrigeration"), AcMode.DRY to setOf("wet", "dry", "dehumidify", "dehumidification", "dehumidifying"), AcMode.FAN to setOf("wind", "fan", "fanonly", "ventilation", "airsupply", "blow")).mapNotNull { (k, w) -> m.word(w)?.let { k to it } }.toMap() }.orEmpty()
    private val speeds = listOf(AcFan.AUTO to setOf("auto"), AcFan.QUIET to setOf("mute", "quiet", "silent", "silence", "sleep"), AcFan.LOW to setOf("low"), AcFan.LOWMID to setOf("lowmid", "midlow", "lowmiddle", "middlelow", "mediumlow", "lowmedium"), AcFan.MID to setOf("mid", "middle", "medium"),
        AcFan.MIDHIGH to setOf("midhigh", "highmid", "middlehigh", "mediumhigh", "highmedium"), AcFan.HIGH to setOf("high"), AcFan.TURBO to setOf("strong", "turbo", "super", "powerful", "max"))
    private fun named(d: DataPoint) = speeds.mapNotNull { (k, w) -> d.word(w)?.let { k to it } }.toMap()
    /** Gears that are only numbers rise from the lowest to the highest, as Tuya's standard says. */
    private fun numbered(d: DataPoint): Map<AcFan, String> { val g = d.words.filter { it.toIntOrNull() != null && it != "0" }.sortedBy { it.toInt() }; if (g.size < 2) return emptyMap(); val s = listOf(AcFan.LOW, AcFan.LOWMID, AcFan.MID, AcFan.MIDHIGH, AcFan.HIGH)
        return if (g.size >= 5) s.mapIndexed { i, f -> f to g[Math.round(i * (g.size - 1) / 4f)] }.toMap() else when (g.size) { 2 -> listOf(0, 4); 3 -> listOf(0, 2, 4); else -> listOf(0, 1, 3, 4) }.mapIndexed { i, k -> s[k] to g[i] }.toMap() }
    private val fan: DataPoint?; private val fanWords: Map<AcFan, String>
    init { val c = all.filter { it.write && it.kind == "enum" && DataPoint.plain(it.code) in setOf("fanspeedenum", "fanspeed", "windspeed", "windspeedenum", "wind", "fanlevel", "fanmode") }; val best = c.maxByOrNull { named(it).size * 10 + numbered(it).size }; val w = best?.let { named(it).ifEmpty { numbered(it) } }.orEmpty()
        fan = best?.takeIf { w.isNotEmpty() }?.also { used[it.code] = "Fan speed" }; fanWords = w }
    /** Flaps with numbered places: a sweep (0 none, 1 all, 2 and 3 a part) and a fixed place beside it. */
    private fun numbered(role: String, code: String) = all.find { it.write && it.kind == "enum" && it.code !in used && DataPoint.plain(it.code) == code && "0" in it.range && "1" in it.range }?.also { used[it.code] = role }
    private val sweepV = numbered("Swing up/down", "updownsweep"); private val placeV = if (sweepV != null) numbered("Direction up/down", "updownfreeze") else null
    private val sweepH = numbered("Swing left/right", "leftrightsweep"); private val placeH = if (sweepH != null) numbered("Direction left/right", "leftrightfreeze") else null
    /** The directions this device knows, as [AcState.vane] and [AcState.side]. */
    val vanes: List<Int> get() = if (sweepV == null) emptyList() else (0..2).filter { "${it + 1}" in sweepV.range } + (3..7).filter { placeV?.range?.contains("${it - 2}") == true }
    val sides: List<Int> get() = if (sweepH == null) emptyList() else listOf(0) + (1..6).filter { placeH?.range?.contains(if (it == 6) "8" else "$it") == true }
    private val updown = flip("Swing up/down", "switchvertical", "swingud", "verticalswing", "swingvertical", "updownsweep", "windshakevertical", "swingupdown", "swing", "windshake", "shake")
    private val sideways = flip("Swing left/right", "switchhorizontal", "swinglr", "horizontalswing", "swinghorizontal", "leftrightsweep", "windshakehorizontal", "swingleftright")
    private val naps = all.find { it.write && it.kind == "enum" && DataPoint.plain(it.code) == "sleep" && it.word(setOf("off")) != null && it.word(setOf("old", "child")) != null }?.let { d -> val w = listOf(0 to setOf("normal", "standard", "on"), 1 to setOf("old", "elderly"), 2 to setOf("child", "children", "kid")).mapNotNull { (k, s) -> d.word(s)?.let { k to it } }.toMap(); used[d.code] = "Sleep"; d to w }
    val napKinds: Set<Int> get() = naps?.second?.keys.orEmpty()
    private val limit = all.find { it.write && it.kind == "enum" && DataPoint.plain(it.code) == "energy" && it.word(setOf("off")) != null && it.word(setOf("l1")) != null }?.also { used[it.code] = "Power limit" }
    /** Two bytes as four hex digits, in which TCL packs Eco, light, buzzer and more. */
    private val pack = all.find { it.write && DataPoint.plain(it.code) == "boolcode" }?.also { used[it.code] = "Eco, Display, Buzzer, Health, Gentle Wind, Dry inside, Self-Clean" }
    private val bits = if (pack == null) emptyMap() else linkedMapOf(AcPart.ECO to 0x1, AcPart.MOULD to 0x2, AcPart.CLEAN to 0x4, AcPart.DISPLAY to 0x8, AcPart.BUZZER to 0x10, AcPart.HEALTH to 0x20, AcPart.GENTLE to 0x8000)
    /** Whether [p] can be used now: the packed switches need a first report from the aircond, and it says itself which of them it has. */
    fun has(p: AcPart, s: AcState): Boolean { if (p !in bits || p in flips) return true; if (s.packed == AcState.NONE) return false; if (s.marks == AcState.NONE) return true; val b = when (p) { AcPart.MOULD -> 7; AcPart.CLEAN -> 9; AcPart.GENTLE -> 22; else -> return true }; return s.marks shr b and 1 == 1 }
    private val reads = all.associateBy { DataPoint.plain(it.code) }
    private val flips = listOfNotNull(
        flip("Eco", "modeeco", "eco", "ecomode", "switcheco", "energysaving")?.let { AcPart.ECO to it }, flip("Turbo", "turbo", "strong", "powerful", "boost", "switchturbo", "modeturbo", "turbomode")?.let { AcPart.TURBO to it }, flip("Sleep", "sleep", "modesleep", "sleepmode", "switchsleep")?.let { AcPart.SLEEP to it },
        flip("Gentle Wind", "gentlewind", "softwind", "nowindfeel", "windfree", "mildwind", "gentle", "nofeelwind")?.let { AcPart.GENTLE to it }, flip("Display", "light", "display", "screendisplay", "ledlight", "led", "switchlight", "displayswitch")?.let { AcPart.DISPLAY to it }, flip("I Feel", "ifeel", "followme", "feel", "bodyfeel")?.let { AcPart.FEEL to it },
        flip("Quiet", "quiet", "mute", "silent", "silence", "quietmode")?.let { AcPart.QUIET to it }, flip("Self-Clean", "selfclean", "clean", "cleaning", "autoclean", "selfcleaning")?.let { AcPart.CLEAN to it }).toMap()
    private val fresh = all.find { it.write && it.kind == "enum" && DataPoint.plain(it.code) in setOf("freshair", "fresh", "freshairfan", "freshairspeed", "newwind") }?.let { d -> val w = listOf(AcAir.OFF to setOf("off", "close"), AcAir.AUTO to setOf("auto"), AcAir.LOW to setOf("low"), AcAir.MID to setOf("mid", "middle", "medium"), AcAir.HIGH to setOf("high", "strong")).mapNotNull { (k, s) -> d.word(s)?.let { k to it } }.toMap(); if (AcAir.OFF in w && w.size > 1) { used[d.code] = "Fresh Air"; d to w } else null }
    private val freshOnly = if (fresh == null) flip("Fresh Air", "freshair", "fresh", "switchfreshair", "newwind", "freshairswitch") else null
    val airs: Set<AcAir> = fresh?.second?.keys ?: if (freshOnly != null) setOf(AcAir.OFF, AcAir.HIGH) else emptySet()
    private val timer = all.find { it.write && DataPoint.plain(it.code) in setOf("countdownset", "countdown", "timer", "timeroff") && it.kind in setOf("enum", "number") }?.let { d ->
        val w: Map<Int, Any> = if (d.kind == "enum") d.words.mapIndexedNotNull { i, x -> val p = x.lowercase(); val half = if (p in setOf("cancel", "off", "0", "0h")) 0 else Regex("^(\\d+)([._]5)?h?$").find(p)?.let { it.groupValues[1].toInt() * 2 + if (it.groupValues[2].isEmpty()) 0 else 1 }; half?.takeIf { it in AC_HOURS }?.let { it to d.range[i] } }.toMap()
            else { val each = if (d.unit.lowercase().startsWith("m")) .5 * 60 else if (d.unit.lowercase().startsWith("h")) .5 else if (d.unit.lowercase().startsWith("s")) .5 * 3600 else 0.0; if (each == 0.0) emptyMap() else AC_HOURS.filter { it * each % 1 == 0.0 && it * each in d.low..d.high }.associateWith { d.of(it * each) } }
        if (0 in w && w.size > 1) { used[d.code] = "Timer"; d to w } else null }
    val hours: List<Int> = timer?.second?.keys?.sorted().orEmpty()
    val swings get() = (updown != null || sweepV != null) to (sideways != null || sweepH != null)
    val works get() = power != null && temp != null
    val low = Math.ceil(temp?.low ?: 16.0).toInt().coerceAtLeast(10).let { if (it == 10) 16 else it }; val high = (temp?.high ?: 30.0).toInt().let { if (it > 35) 31 else it }
    val fans: Map<AcFan, String> = fanWords + listOfNotNull(if (AcPart.TURBO in flips && AcFan.TURBO !in fanWords) AcFan.TURBO to "" else null, if (AcPart.QUIET in flips && AcFan.QUIET !in fanWords) AcFan.QUIET to "" else null)
    val parts: Set<AcPart> = flips.keys + bits.keys + listOfNotNull(AcPart.FAN.takeIf { fanWords.isNotEmpty() }, AcPart.SWING.takeIf { updown != null || sideways != null || sweepV != null || sweepH != null }, AcPart.SLEEP.takeIf { naps != null }, AcPart.LIMIT.takeIf { limit != null }, AcPart.TIMER.takeIf { timer != null }, AcPart.FRESH.takeIf { airs.isNotEmpty() }, AcPart.TURBO.takeIf { AcFan.TURBO in fans }, AcPart.QUIET.takeIf { AcFan.QUIET in fans })
    /** What was understood, and what the device can do besides. */
    val known: Map<String, String> get() = used
    val unknown get() = all.filter { it.write && it.code !in used }.map { it.code }

    private fun flag(s: AcState, p: AcPart) = when (p) { AcPart.ECO -> s.eco; AcPart.MOULD -> s.mould; AcPart.CLEAN -> s.clean; AcPart.DISPLAY -> s.display; AcPart.BUZZER -> s.beep; AcPart.HEALTH -> s.health; else -> s.gentle }
    fun whole(s: AcState): Map<String, Any> { val m = LinkedHashMap<String, Any>()
        power?.let { m[it.code] = s.on }; if (mode != null) modes[s.mode]?.let { m[mode.code] = it }; if (temp != null && s.mode != AcMode.FAN) m[temp.code] = temp.of(s.degrees.toDouble())
        if (fan != null) (fanWords[s.fan] ?: if (s.fan == AcFan.TURBO && AcPart.TURBO in flips || s.fan == AcFan.QUIET && AcPart.QUIET in flips) null else nearestFan(s.fan, fanWords.keys)?.let(fanWords::get))?.let { m[fan.code] = it }
        updown?.let { m[it.dp.code] = if (s.upDown) it.on else it.off }; sideways?.let { m[it.dp.code] = if (s.leftRight) it.on else it.off }
        flips.forEach { (p, f) -> m[f.dp.code] = if (when (p) { AcPart.ECO -> s.eco; AcPart.TURBO -> s.turbo; AcPart.SLEEP -> s.sleep; AcPart.GENTLE -> s.gentle; AcPart.DISPLAY -> s.display; AcPart.FEEL -> s.feel; AcPart.QUIET -> s.quiet; else -> s.clean }) f.on else f.off }
        if (sweepV != null) { if (s.vane < 3) m[sweepV.code] = "${s.vane + 1}" else { m[sweepV.code] = "0"; if (placeV != null && s.vane != VANE_HELD) m[placeV.code] = "${s.vane - 2}" } }
        if (sweepH != null) { if (s.side == 0) m[sweepH.code] = "1" else { m[sweepH.code] = "0"; if (placeH != null && s.side != SIDE_HELD) m[placeH.code] = if (s.side == 6) "8" else "${s.side}" } }
        naps?.let { (d, w) -> m[d.code] = if (s.sleep) w[s.nap] ?: w.values.first() else d.word(setOf("off"))!! }
        limit?.let { d -> d.word(setOf(if (s.limit == 0) "off" else "l${s.limit}"))?.let { v -> m[d.code] = v } }
        // The other bits stay exactly as the aircond reported them; without a report nothing is sent
        if (pack != null && s.packed != AcState.NONE) m[pack.code] = "%04X".format(bits.entries.fold(s.packed) { v, (p, b) -> if (p in flips) v else if (flag(s, p)) v or b else v and b.inv() } and 0xFFFF)
        fresh?.let { (d, w) -> (w[s.fresh] ?: w.entries.lastOrNull { it.key != AcAir.OFF }?.value)?.let { v -> m[d.code] = v } }; freshOnly?.let { m[it.dp.code] = if (s.fresh != AcAir.OFF) it.on else it.off }
        timer?.let { (d, w) -> w[s.timer]?.let { v -> m[d.code] = v } }
        return m }
    val quietly get() = setOfNotNull(power?.code, timer?.first?.code, flips[AcPart.CLEAN]?.dp?.code)
    /** Only what the person changed. While the aircond is off, only what works while it is off. */
    fun change(now: AcState, before: AcState): Map<String, Any> { val old = whole(before)
        return whole(now).filter { (k, v) -> v != old[k] && (now.on || k in quietly || k == pack?.code && now.clean != before.clean) } }
    /** [s] with what the device reports. */
    fun take(s: AcState, state: Map<*, *>): AcState { fun at(d: DataPoint?) = d?.let { state[it.code] }
        fun Flip?.now(other: Boolean) = when { this == null || at(dp) == null -> other; at(dp) == on -> true; at(dp) == off -> false; else -> at(dp) is String }
        val speed = fanWords.entries.find { it.value == at(fan) }?.key; val clean = flips[AcPart.CLEAN].now(false); val temperature = temp?.from(at(temp))?.let { Math.round(it).toInt() }
        fun word(d: DataPoint?) = (at(d) as? String)?.toIntOrNull()
        val vane = if (sweepV == null) s.vane else word(sweepV).let { w -> if (w == null) s.vane else if (w in 1..3) w - 1 else word(placeV)?.takeIf { it in 1..5 }?.plus(2) ?: VANE_HELD }
        val side = if (sweepH == null) s.side else word(sweepH).let { w -> if (w == null) s.side else if (w > 0) 0 else word(placeH)?.let { p -> if (p in 1..5) p else if (p in 6..8) 6 else null } ?: SIDE_HELD }
        val code = (at(pack) as? String)?.takeIf { it.length in 1..4 }?.toIntOrNull(16) ?: s.packed; fun bit(p: AcPart, other: Boolean) = if (p !in bits || p in flips || code == AcState.NONE) other else code and bits.getValue(p) != 0
        val nap = naps?.let { (d, w) -> at(d)?.let { v -> w.entries.find { it.value == v }?.key ?: -1 } }; val marks = (state[reads["markbit"]?.code]).let { (it as? String)?.toLongOrNull()?.toInt() ?: it.num()?.toLong()?.toInt() } ?: s.marks
        fun sense(name: String) = reads[name]?.let { d -> d.from(state[d.code]) }?.let { Math.round(it).toInt() } ?: AcState.NONE
        return s.copy(vane = vane, side = side, nap = nap?.takeIf { it >= 0 } ?: s.nap, limit = limit?.let { d -> (at(d) as? String)?.let { v -> if (v.length == 2) v.drop(1).toIntOrNull() ?: 0 else 0 } } ?: s.limit, packed = code, marks = marks, roomNow = sense("tempcurrent"), damp = sense("humiditycurrent"),
            beep = bit(AcPart.BUZZER, s.beep), health = bit(AcPart.HEALTH, s.health), mould = bit(AcPart.MOULD, s.mould), on = at(power) as? Boolean ?: s.on, mode = modes.entries.find { it.value == at(mode) }?.key ?: s.mode, degrees = (temperature ?: s.degrees).coerceIn(s.low, s.high),
            fan = if (flips[AcPart.TURBO].now(false)) AcFan.TURBO else if (flips[AcPart.QUIET].now(false)) AcFan.QUIET else speed ?: s.fan, upDown = if (sweepV != null) vane < 3 else updown.now(s.upDown), leftRight = if (sweepH != null) side == 0 else sideways.now(s.leftRight), eco = bit(AcPart.ECO, flips[AcPart.ECO].now(s.eco)), sleep = if (naps != null) nap?.let { it >= 0 } ?: s.sleep else flips[AcPart.SLEEP].now(s.sleep), gentle = bit(AcPart.GENTLE, flips[AcPart.GENTLE].now(s.gentle)),
            display = bit(AcPart.DISPLAY, flips[AcPart.DISPLAY].now(s.display)), feel = flips[AcPart.FEEL].now(s.feel), clean = bit(AcPart.CLEAN, clean), fresh = fresh?.let { (d, w) -> w.entries.find { it.value == state[d.code] }?.key } ?: if (freshOnly != null) (if (freshOnly.now(false)) AcAir.HIGH else AcAir.OFF) else s.fresh,
            timer = timer?.let { (d, w) -> w.entries.find { it.value == (state[d.code] as? Double)?.toLong() || it.value == state[d.code] }?.key } ?: s.timer) }
    /** Whether the device reports exactly what was asked. */
    fun holds(asked: Map<String, Any>, state: Map<*, *>) = asked.all { (k, v) -> val a = state[k]; if (v is Long) a.num()?.let { Math.round(it) } == v else a == v }
}

/** The aircond in Smart Life, through the person's own CinematicOS backend. The keys of Tuya are there and never here. */
class SmartLife(keys: List<String>, private var centre: String = "", wire: Wire = NetWire, private val rest: (Long) -> Unit = Thread::sleep) : Service(keys, wire) {
    private val base = backendAddress(keys[0]) ?: throw LinkFault(Fault.REFUSED, "address")
    private var online = ""; private var took = ""; private var lines = ""; private val sure = HashMap<String, Boolean>()
    override val site get() = centre
    private fun ask(method: String, path: String, body: String? = null): Any? {
        val r = wire.ask(method, "$base/$path", mapOf("Authorization" to "Bearer ${keys[1]}", "Content-Type" to "application/json") + if (centre.isEmpty()) emptyMap() else mapOf("X-Centre" to centre), body); val j = Json.read(r.text)
        if (r.code in 200..299 && j is Map<*, *>) { j["centre"].id().let { if (it.isNotEmpty()) centre = it }; return j }
        val kind = j["error"].id(); val more = listOf(j["message"].id(), j["code"].id()).filter { it.isNotEmpty() }.joinToString(" ")
        throw when (kind) { "key" -> LinkFault(Fault.KEY); "limit" -> LinkFault(Fault.LIMIT); "device_offline" -> LinkFault(Fault.HUB); "gone" -> LinkFault(Fault.GONE); "cloud" -> LinkFault(Fault.OFFLINE, "cloud"); "" -> LinkFault(if (r.code >= 500) Fault.OFFLINE else Fault.REFUSED, "backend ${r.code}"); else -> LinkFault(Fault.REFUSED, "$kind|$more") }
    }
    /** All devices of the account; an aircond first, because the category or the name says so. */
    override fun devices() = ask("GET", "devices")["devices"].list().map { AcDevice(it["id"].id(), it["name"].id(), 16, 30, emptyMap(), emptyMap(), "", listOf(it["product"], it["model"], it["category"]).map { x -> x.id() }.filter { x -> x.isNotEmpty() }.joinToString(" · ")) }.sortedByDescending(::cools)
    override fun detail(d: AcDevice): AcDevice {
        val r = ask("GET", "device/${enc(d.id)}"); val i = r["device"]; val raw = i["schema"].list(); val plan = DpPlan(raw)
        lines = "${i["name"].id()} · ${i["category"].id()}\n" + plan.all.joinToString("\n") { it.line }.ifEmpty { "-" }
        if (!plan.works) throw LinkFault(Fault.REFUSED, if (raw.isEmpty()) "nodp" else "noac")
        return AcDevice(d.id, i["name"].id().ifEmpty { d.name }, plan.low, plan.high, plan.modes, plan.fans, Json.write(raw), d.about)
    }
    private fun state(d: AcDevice): Map<*, *> { val r = ask("GET", "state/${enc(d.id)}"); sure[d.id] = r["confirms"] != false; online = if (r["online"] == true) "online" else "offline"; if (r["online"] != true) throw LinkFault(Fault.HUB); return r["state"] as? Map<*, *> ?: emptyMap<String, Any>() }
    override fun seen(d: AcDevice, s: AcState) = state(d).let { if (it.isEmpty()) null else d.plan!!.take(s, it) }
    override fun send(d: AcDevice, state: AcState, before: AcState?): Sent {
        val p = d.plan!!; val from = before ?: p.take(state, state(d)); val asked = p.change(state, from)
        if (asked.isEmpty()) return Sent(true, state)
        ask("POST", "command/${enc(d.id)}", "{\"commands\":${Json.write(asked)}}"); took = asked.keys.joinToString(", ")
        // The aircond reports back by itself; that is waited for instead of assumed
        var last: Map<*, *> = emptyMap<String, Any>()
        for (ms in listOf(800L, 1000, 1400, 1800, 2400)) { rest(ms); last = state(d); if (sure[d.id] == false) return Sent(false); if (p.holds(asked, last)) return Sent(true, p.take(state, last)) }
        return Sent(false, p.take(state, last))
    }
    override fun facts() = listOf("Backend" to base.removePrefix("https://"), "Tuya data centre" to centre.ifEmpty { "-" }, "Device" to online.ifEmpty { "-" }, "Last datapoints sent" to took.ifEmpty { "-" }) + if (lines.isEmpty()) emptyList() else listOf("Datapoints of the device" to lines)
    companion object { fun cools(d: AcDevice) = Regex("(^| · )(kt|ktkzq|infrared_ac)$").containsMatchIn(d.about) || Regex("coway|air ?con|aircond|penghawa", RegexOption.IGNORE_CASE).containsMatchIn(d.name + " " + d.about) }
}
/** The backend is reached encrypted; only an address in the own home may be without. */
fun backendAddress(typed: String): String? {
    val t = typed.trim().trimEnd('/'); val near = Regex("^(http://)?(10\\.|192\\.168\\.|172\\.(1[6-9]|2\\d|3[01])\\.|127\\.).*").matches(t)
    val u = runCatching { URI(if ("://" in t) t else if (near) "http://$t" else "https://$t") }.getOrNull() ?: return null
    if (u.host.isNullOrEmpty() || u.userInfo != null || u.scheme != "https" && !(u.scheme == "http" && near)) return null
    return "${u.scheme}://${u.host}" + if (u.port > 0) ":${u.port}" else ""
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
    override fun seen(d: AcDevice, s: AcState): AcState? = look(d)?.let { n -> s.copy(on = n.on, mode = n.mode ?: s.mode, degrees = (n.degrees ?: s.degrees).coerceIn(s.low, s.high), fan = n.fan ?: s.fan) }
    private class Look(val on: Boolean, val mode: AcMode?, val degrees: Int?, val fan: AcFan?)
    private fun look(d: AcDevice): Look? {
        val e = ask("GET", "states/${d.id}"); val s = e["state"].id(); if (s == "unavailable") throw LinkFault(Fault.HUB); if (s == "unknown") return null
        val a = e["attributes"]; return Look(s != "off", d.modes.entries.find { it.value == s }?.key, a["temperature"].num()?.let { Math.round(it).toInt() }, d.fans.entries.find { it.value == a["fan_mode"] }?.key)
    }
    private fun act(name: String, d: AcDevice, more: String) { ask("POST", "services/climate/$name", "{\"entity_id\":${Json.quote(d.id)}$more}") }
    override fun send(d: AcDevice, state: AcState, before: AcState?): Sent { tell(d, state.core(), before?.core()); return Sent(false) }
    private fun tell(d: AcDevice, now: AcCore, before: AcCore?) {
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
fun serviceOf(door: Door, keys: List<String>, site: String): Service = when (door) { Door.SWITCHBOT -> SwitchBot(keys); Door.TUYA -> SmartLife(keys, site); Door.HOME -> HomeAssistant(keys); else -> throw LinkFault(Fault.REFUSED) }
