package com.cinematic.os

import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.security.SecureRandom
import kotlin.math.PI
import kotlin.math.sin

/* Pure rules for the Connectivity Hub. No Android classes, so they can be tested on a computer. */

fun newSecret(bytes: Int = 18): String = ByteArray(bytes).also { SecureRandom().nextBytes(it) }
    .joinToString("") { "%02x".format(it.toInt() and 255) }

private val IMAGE = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "bmp")
private val VIDEO = setOf("mp4", "mkv", "mov", "webm", "3gp", "avi")
private val DOC = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md", "rtf", "odt", "ods", "odp", "epub")

fun ext(name: String) = name.substringAfterLast('.', "").lowercase()
fun allowedType(name: String) = ext(name).let { it in IMAGE || it in VIDEO || it in DOC }

/** Strips folders and unusual characters so a sender cannot choose where a file lands. */
fun safeName(raw: String): String {
    val cleaned = raw.substringAfterLast('/').substringAfterLast('\\')
        .replace(Regex("[\\p{Cntrl}:*?\"<>|]"), "_").trim().trimStart('.')
    return if (cleaned.length <= 120) cleaned.ifEmpty { "file" } else cleaned.takeLast(120).trimStart('.')
}

/** Checks the first bytes of common formats so a renamed program is not accepted as a photo. */
fun contentMatches(name: String, head: ByteArray): Boolean {
    fun at(offset: Int, vararg b: Int) = head.size >= offset + b.size && b.indices.all { head[offset + it] == b[it].toByte() }
    return when (ext(name)) {
        "jpg", "jpeg" -> at(0, 0xFF, 0xD8, 0xFF)
        "png" -> at(0, 0x89, 0x50, 0x4E, 0x47)
        "gif" -> at(0, 0x47, 0x49, 0x46, 0x38)
        "webp" -> at(0, 0x52, 0x49, 0x46, 0x46) && at(8, 0x57, 0x45, 0x42, 0x50)
        "pdf" -> at(0, 0x25, 0x50, 0x44, 0x46)
        "mp4", "mov", "3gp", "heic" -> at(4, 0x66, 0x74, 0x79, 0x70)
        "docx", "xlsx", "pptx", "odt", "ods", "odp", "epub" -> at(0, 0x50, 0x4B)
        else -> !(at(0, 0x4D, 0x5A) || at(0, 0x7F, 0x45, 0x4C, 0x46) || at(0, 0x64, 0x65, 0x78, 0x0A))
    }
}

/** Only addresses on a home or office network may talk to the tablet. */
fun isLocal(a: InetAddress) = a.isLoopbackAddress || a.isLinkLocalAddress || (a is Inet4Address && a.isSiteLocalAddress)

/** A scanned code is only offered for opening if it is an https link to a private IPv4 address. */
fun pairingHost(code: String): String? = runCatching {
    val uri = URI(code.trim())
    val host = uri.host ?: return null
    if (uri.scheme != "https" || uri.userInfo != null || !Regex("\\d{1,3}(\\.\\d{1,3}){3}").matches(host)) return null
    if (isLocal(InetAddress.getByName(host))) host else null
}.getOrNull()

fun sizeText(b: Long) = when {
    b >= 1L shl 30 -> "%.1f GB".format(b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> "%.1f MB".format(b / (1L shl 20).toDouble())
    b >= 1L shl 10 -> "%.0f KB".format(b / 1024.0)
    else -> "$b B"
}

/** Bytes per second and seconds left, or null while there is not enough to measure. */
fun rate(done: Long, total: Long, millis: Long): Pair<Long, Long>? {
    if (millis < 700 || done <= 0) return null
    val speed = done * 1000 / millis
    return if (speed <= 0) null else speed to (total - done).coerceAtLeast(0) / speed
}

enum class Link { BLUETOOTH, HDMI, USB, OPTICAL, WIRED, SPEAKER, OTHER }

/** [channels] is the largest count Android reports for the output; 0 means it reports none. */
data class Output(val link: Link, val name: String, val channels: Int, /** Names of the formats Android lists for it */ val formats: List<String> = emptyList())

enum class Surround { STEREO_ONLY, REPORTED, NOT_REPORTED }

fun surround(o: Output?): Surround = when {
    o == null -> Surround.NOT_REPORTED
    o.link == Link.BLUETOOTH || o.link == Link.SPEAKER || o.link == Link.WIRED -> Surround.STEREO_ONLY
    o.channels >= 6 -> Surround.REPORTED
    o.channels == 0 -> Surround.NOT_REPORTED
    else -> Surround.STEREO_ONLY
}

/** Order Android uses for CHANNEL_OUT_5POINT1. */
val CHANNELS_51 = listOf("Front Left", "Front Right", "Center", "Subwoofer / LFE", "Surround Left", "Surround Right")

/** 16-bit interleaved 6-channel audio with a tone in one channel and silence in the other five. */
fun channelTone(channel: Int, sampleRate: Int = 48000, millis: Int = 1200): ShortArray {
    val frames = sampleRate * millis / 1000
    val hz = if (channel == 3) 60.0 else 440.0
    val fade = sampleRate / 50
    val out = ShortArray(frames * 6)
    for (i in 0 until frames) {
        val gain = minOf(1.0, i.toDouble() / fade, (frames - 1 - i).toDouble() / fade)
        out[i * 6 + channel] = (sin(2 * PI * hz * i / sampleRate) * gain * 9000).toInt().toShort()
    }
    return out
}
