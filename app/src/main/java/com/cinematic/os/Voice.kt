package com.cinematic.os

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File
import kotlin.math.sqrt

/*
 * Speech to text inside the launcher. The library is sherpa-onnx, the model Tiny Malaysian STT by Scicom, both under the Apache License 2.0. Nothing that is heard
 * leaves the tablet, and no sound is kept: every piece is worked out and dropped.
 */
object Voice { private var heart: OnlineRecognizer? = null; private var users = 0; private val main = Handler(Looper.getMainLooper())
    private val rest = Runnable { synchronized(this) { if (users == 0) { heart?.release(); heart = null } } }
    fun there(c: Context) = runCatching { c.assets.open("voice/tokens.txt").close(); true }.getOrDefault(false)
    fun may(c: Context) = c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    /** Takes about a second the first time. It stays for a minute after its last use. */
    fun take(c: Context): OnlineRecognizer? = synchronized(this) { main.removeCallbacks(rest)
        val r = heart ?: runCatching { OnlineRecognizer(c.applicationContext.assets, OnlineRecognizerConfig(featConfig = FeatureConfig(16000, 80), modelConfig = OnlineModelConfig(transducer = OnlineTransducerModelConfig("voice/encoder.int8.onnx", "voice/decoder.int8.onnx", "voice/joiner.int8.onnx"), tokens = "voice/tokens.txt", numThreads = 1, modelingUnit = "bpe", bpeVocab = "voice/bpe.vocab"),
            endpointConfig = EndpointConfig(EndpointRule(false, 7f, 0f), EndpointRule(true, 1.1f, 0f), EndpointRule(false, 0f, 15f)), enableEndpoint = true, decodingMethod = "modified_beam_search", hotwordsFile = "voice/words.txt", hotwordsScore = 3f)) }.onFailure { android.util.Log.w("CinematicOS", "voice", it) }.getOrNull()
        heart = r; if (r != null) users++; r }
    fun leave() = synchronized(this) { users--; if (users == 0) main.postDelayed(rest, 60_000); Unit }
}

/** One time of listening. [part] gets what is understood so far, [ready] comes when the microphone is on, [end] the sentence, or null and why: 1 no recognition, 3 no microphone, 7 nothing was said. */
class ZaneEar(private val c: Context, private val part: (String) -> Unit, private val ready: () -> Unit = {}, private val end: (String?, Int) -> Unit) { @Volatile private var run: Thread? = null; private val main = Handler(Looper.getMainLooper())
    /** With [hit] it goes on until a sentence is meant for him; [hit] gives what is left of it without his name, or null. */
    fun start(hit: ((String) -> String?)? = null) { stop(); Thread({ work(hit) }, "zane-ear").let { run = it; it.start() } }
    fun stop() { run = null }

    @SuppressLint("MissingPermission") // Asked for before he may listen
    private fun work(hit: ((String) -> String?)?) { val me = Thread.currentThread(); fun live(): Boolean { return run === me }; fun over(s: String?, e: Int) { main.post { if (live()) { run = null; end(s, e) } } }
        val r = Voice.take(c) ?: return over(null, 1); var mic: AudioRecord? = null; val s = synchronized(Voice) { r.createStream() }
        try { if (!live()) return
            // Only a test can put a file into the launcher's own cache; it is heard in place of the microphone, once
            val file = File(c.cacheDir, "zane.wav"); val test = if (file.exists()) file.readBytes().also { file.delete() }.let { b -> ShortArray((b.size - 44) / 2) { i -> ((b[45 + 2 * i].toInt() shl 8) or (b[44 + 2 * i].toInt() and 255)).toShort() } } else null; var at = 0
            val low = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT); mic = runCatching { AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(low, 16000)) }.getOrNull()
            if (mic == null || mic.state != AudioRecord.STATE_INITIALIZED) return over(null, 3); mic.startRecording(); if (mic.recordingState != AudioRecord.RECORDSTATE_RECORDING) return over(null, 3)
            main.post { if (live()) ready() }
            val buf = ShortArray(1600); var told = ""; fun feed(x: FloatArray): String { return synchronized(Voice) { s.acceptWaveform(x, 16000); while (r.isReady(s)) r.decode(s); r.getResult(s).text.trim() } }
            // While he waits for his name, only what is louder than the room is worked out; a little of what came before belongs to it
            val before = ArrayDeque<FloatArray>(); var room = 200f; var quiet = 99; var long = 0
            while (live()) { val n = mic.read(buf, 0, buf.size); if (n <= 0) return over(null, 3); if (test != null) for (i in 0 until n) buf[i] = if (at < test.size) test[at++] else 0
                val x = FloatArray(n) { buf[it] / 32768f }
                if (hit == null) { val text = feed(x); if (text.isNotEmpty() && text != told) { told = text; main.post { if (live()) part(text) } }; if (synchronized(Voice) { r.isEndpoint(s) }) return over(text.ifEmpty { null }, if (text.isEmpty()) 7 else 0); continue }
                var sum = 0f; for (i in 0 until n) sum += buf[i].toFloat() * buf[i]; val loud = sqrt(sum / n); room = if (loud < room) loud * .5f + room * .5f else room + (loud - room) * .004f
                if (loud > room * 2.2f + 50f) { if (quiet > 9) { before.forEach { feed(it) }; long = 0 }; quiet = 0 } else quiet++
                if (quiet > 9) { before.addLast(x); if (before.size > 5) before.removeFirst(); continue }
                before.clear(); long++; feed(x)
                if (quiet == 9 || long > 100) { val text = feed(FloatArray(11200)); synchronized(Voice) { r.reset(s) }; if (test != null) android.util.Log.i("CinematicOS", "test heard: $text"); val rest = if (text.isEmpty()) null else hit(text); if (rest != null) return over(rest, 0); long = 0; quiet = 10 } } }
        catch (e: Throwable) { android.util.Log.w("CinematicOS", "listening", e); over(null, 1) }
        finally { runCatching { mic?.stop() }; runCatching { mic?.release() }; synchronized(Voice) { runCatching { s.release() } }; Voice.leave() } }
}
