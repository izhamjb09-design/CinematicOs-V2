package com.cinematic.os

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.nio.ByteOrder

/**
 * Says what Zane answers. The pieces were made once with the British voices of Kokoro-82M (Apache License 2.0) and lie in the app; nothing is fetched. It is quiet when the
 * tablet is on silent, follows the media volume, and other sound goes down while he speaks.
 */
object ZaneMouth { private class Pak(val name: String, val bytes: ByteArray, val at: Map<String, Pair<Int, Int>>); private var pak: Pak? = null
    /** Loudness of this moment, for his sign. */ var level by mutableFloatStateOf(0f); private set
    var speaks by mutableStateOf(false); private set
    @Volatile private var turn = 0
    /** The recording of the person plays, which may be long; a short answer may end after the page is left. */ var long = false; private set
    /** Why the last answer could not be heard, or empty. Shown under it, so that silence is never a riddle. */ var why by mutableStateOf(""); private set
    /** The person wants him to speak on silent too. */ @Volatile var bold = false
    fun hush() { turn++ }
    private fun mute(c: Context): Boolean { val a = c.getSystemService(AudioManager::class.java); val still = runCatching { c.getSystemService(android.app.NotificationManager::class.java).currentInterruptionFilter == android.app.NotificationManager.INTERRUPTION_FILTER_NONE }.getOrDefault(false)
        why = if (a.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 || a.isStreamMute(AudioManager.STREAM_MUSIC)) say("No sound: the media volume is at 0", "Tiada suara: kelantangan media 0") else if (still) say("No sound: Do Not Disturb silences everything", "Tiada suara: Jangan Ganggu menyenyapkan semua bunyi") else if (!bold && a.ringerMode == AudioManager.RINGER_MODE_SILENT) say("No sound: the tablet is on silent. This can be changed in Settings, Zane", "Tiada suara: tablet dalam mod senyap. Boleh diubah di Tetapan → Zane") else ""
        return why.isNotEmpty() }
    private fun fault(e: Throwable?) { why = say("The voice could not be played", "Suara gagal dimainkan") + (e?.let { " (${it.javaClass.simpleName})" } ?: ""); android.util.Log.w("CinematicOS", "zane voice", e) }

    private fun open(c: Context, name: String): Pak? { pak?.takeIf { it.name == name }?.let { return it }
        return runCatching { val b = c.assets.open("zane/$name.pak").use { it.readBytes() }; val n = java.nio.ByteBuffer.wrap(b, 0, 4).int; val j = JSONObject(String(b, 4, n)); Pak(name, b, j.keys().asSequence().associateWith { k -> j.getJSONArray(k).let { (4 + n + it.getInt(0)) to it.getInt(1) } }) }.getOrNull()?.also { pak = it } }

    /** The sound inside [open], as one channel; [Pair.second] is its rate. */
    private fun decode(open: (MediaExtractor) -> Unit): Pair<ShortArray, Int> { val x = MediaExtractor(); var codec: MediaCodec? = null; var rate = 24000; var ways = 1; val out = java.io.ByteArrayOutputStream()
        try { open(x); val i = (0 until x.trackCount).first { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }; val f = x.getTrackFormat(i); x.selectTrack(i); rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); ways = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val m = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!); codec = m; m.configure(f, null, null, 0); m.start(); val info = MediaCodec.BufferInfo(); var fed = false; var idle = 0
            while (idle < 200) { if (!fed) { val b = m.dequeueInputBuffer(5000); if (b >= 0) { val n = x.readSampleData(m.getInputBuffer(b)!!, 0); if (n < 0) { m.queueInputBuffer(b, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { m.queueInputBuffer(b, 0, n, x.sampleTime, 0); x.advance() } } }
                val o = m.dequeueOutputBuffer(info, 5000); if (o >= 0) { idle = 0; val part = ByteArray(info.size); m.getOutputBuffer(o)!!.apply { position(info.offset); get(part) }; out.write(part); m.releaseOutputBuffer(o, false); if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break; if (out.size() > 12_000_000) break }
                else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { rate = m.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE); ways = m.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) } else idle++ } }
        finally { runCatching { codec?.stop() }; runCatching { codec?.release() }; x.release() }
        val s = java.nio.ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(); val all = ShortArray(s.remaining()); s.get(all); return (if (ways < 2) all else ShortArray(all.size / ways) { all[it * ways] }) to rate }

    /** Says [text] with [voice] and comes back when it is over. False: nothing was said. */
    suspend fun say(c: Context, voice: String, text: String): Boolean { if (voice.isEmpty()) { why = ""; return false }; if (mute(c)) return false; val my = ++turn
        val sound = withContext(Dispatchers.IO) { runCatching { val p = open(c, voice) ?: return@runCatching null; val list = ZaneTalk.pieces(text, p.at.keys); if (list.isEmpty()) return@runCatching null
            val gap = ShortArray(1100); val parts = list.flatMap { k -> val (at, n) = p.at.getValue(k); listOf(decode { x -> x.setDataSource(Piece(p.bytes, at, n)) }.also { rate = it.second }.first, gap) }; join(parts).also { android.util.Log.i("CinematicOS", "zane says $voice ${list.size} pieces, ${it.size * 10 / rate / 10f} s") } }.onFailure { fault(it) }.getOrNull() } ?: return false
        return play(c, sound, rate, my) }
    /** A recording of the person's own; at most twenty seconds of it. */
    suspend fun own(c: Context, uri: String): Boolean { if (uri.isEmpty() || mute(c)) return false; val my = ++turn
        val s = withContext(Dispatchers.IO) { runCatching { decode { it.setDataSource(c, android.net.Uri.parse(uri), null) } }.getOrNull() } ?: return false; long = true; try { return play(c, s.first.copyOf(minOf(s.first.size, s.second * 20)), s.second, my) } finally { long = false } }
    private var rate = 24000
    private fun join(p: List<ShortArray>): ShortArray { val out = ShortArray(p.sumOf { it.size }); var i = 0; p.forEach { it.copyInto(out, i); i += it.size }; return out }
    private class Piece(val b: ByteArray, val at: Int, val n: Int) : MediaDataSource() { override fun readAt(p: Long, to: ByteArray, o: Int, size: Int): Int { if (p >= n) return -1; val k = minOf(size, n - p.toInt()); System.arraycopy(b, at + p.toInt(), to, o, k); return k }
        override fun getSize() = n.toLong()
        override fun close() {} }

    private suspend fun play(c: Context, x: ShortArray, rate: Int, my: Int): Boolean { if (x.isEmpty() || my != turn) return false; val audio = c.getSystemService(AudioManager::class.java); val kind = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(kind).build(); val track = runCatching { AudioTrack.Builder().setAudioAttributes(kind).setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(x.size * 2).build() }.onFailure { fault(it) }.getOrNull() ?: return false
        try { track.write(x, 0, x.size); audio.requestAudioFocus(focus); speaks = true; track.play(); android.util.Log.i("CinematicOS", "zane plays, state ${track.playState}"); val end = android.os.SystemClock.uptimeMillis() + x.size * 1000L / rate + 700; var at = 0
            while (my == turn && at < x.size - rate / 20 && android.os.SystemClock.uptimeMillis() < end) { at = track.playbackHeadPosition; var top = 0; for (i in at until minOf(x.size, at + rate / 25) step 6) top = maxOf(top, kotlin.math.abs(x[i].toInt())); level += (top / 32768f - level) * .45f; delay(33) }
            return true }
        finally { withContext(NonCancellable) { runCatching { track.stop() }; track.release(); audio.abandonAudioFocusRequest(focus); speaks = false; level = 0f } } }
}
