package com.cinematic.os

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

/** Saved equalizer: on or off, bass strength 0..1000 and one level per band in millibels. */
data class EqConfig(val on: Boolean = false, val bass: Int = 0, val levels: List<Int> = emptyList()) {
    fun encode() = "${if (on) 1 else 0};$bass;${levels.joinToString(",")}"
    companion object {
        fun decode(text: String): EqConfig {
            val p = text.split(";")
            return EqConfig(p[0] == "1", p.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 1000) ?: 0, p.getOrNull(2).orEmpty().split(",").mapNotNull { it.toIntOrNull() })
        }
    }
}

/**
 * The launcher's own equalizer. It works on the tablet's shared output and on every player that announces
 * its audio session, for as long as the launcher is running. Some tablets refuse the shared output.
 */
object EqEngine {
    class Band(val hertz: Int)
    var bands by mutableStateOf<List<Band>>(emptyList())
        private set
    var range by mutableStateOf(-1500..1500)
        private set
    var available by mutableStateOf<Boolean?>(null)
        private set
    private val effects = HashMap<Int, Pair<Equalizer, BassBoost?>>()
    private var config = EqConfig()
    private var listening = false

    private fun attach(session: Int): Boolean {
        if (session in effects) return true
        val eq = runCatching { Equalizer(10, session) }.getOrNull() ?: return false
        if (bands.isEmpty()) runCatching {
            range = eq.bandLevelRange.let { it[0].toInt()..it[1].toInt() }
            bands = List(eq.numberOfBands.toInt()) { Band(eq.getCenterFreq(it.toShort()) / 1000) }
        }
        effects[session] = eq to runCatching { BassBoost(10, session) }.getOrNull()
        push(session)
        return true
    }
    private fun push(session: Int) {
        val (eq, bass) = effects[session] ?: return
        runCatching {
            config.levels.take(bands.size).forEachIndexed { i, level -> eq.setBandLevel(i.toShort(), level.coerceIn(range).toShort()) }
            eq.enabled = config.on
        }
        runCatching { bass?.setStrength(config.bass.toShort()); bass?.enabled = config.on && config.bass > 0 }
    }
    /** Called when the saved settings change. Nothing is touched until the person switches it on. */
    @Synchronized fun apply(context: Context, next: EqConfig) {
        config = next
        if (!listening) {
            listening = true
            val filter = IntentFilter(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply { addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION) }
            ContextCompat.registerReceiver(context.applicationContext, object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    val session = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
                    if (session <= 0) return
                    if (intent.action == AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION) attach(session)
                    else effects.remove(session)?.let { (e, b) -> runCatching { e.release(); b?.release() } }
                }
            }, filter, ContextCompat.RECEIVER_EXPORTED)
        }
        if (next.on) probe()
        effects.keys.toList().forEach(::push)
    }
    @Synchronized fun probe() { available = attach(0) || effects.isNotEmpty() }
}
