package com.cinematic.os

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** color 0 means follow the theme accent. */
data class FxConfig(val on: Boolean = true, val ripple: Boolean = true, val particles: Boolean = false, val glow: Boolean = true,
                    val wave: Boolean = false, val level: Int = 1, val speed: Int = 1, val size: Int = 100, val color: Long = 0) {
    fun encode() = listOf(if (on) 1 else 0, if (ripple) 1 else 0, if (particles) 1 else 0, if (glow) 1 else 0,
        if (wave) 1 else 0, level, speed, size, color).joinToString(",")

    companion object {
        fun decode(text: String): FxConfig {
            val v = text.split(",").mapNotNull { it.toLongOrNull() }
            if (v.size != 9) return FxConfig()
            return FxConfig(v[0] == 1L, v[1] == 1L, v[2] == 1L, v[3] == 1L, v[4] == 1L,
                v[5].toInt().coerceIn(0, 2), v[6].toInt().coerceIn(0, 2), v[7].toInt().coerceIn(50, 200), v[8])
        }
    }
}

private class Effect(val pointer: Long, val at: Offset, val seeds: List<Pair<Float, Float>>) { var start = -1L }

class TouchFx {
    private val effects = ArrayList<Effect>()
    private var now by mutableLongStateOf(0L)
    var running by mutableStateOf(false)
        private set

    fun add(pointer: Long, at: Offset, config: FxConfig) {
        if (effects.size >= 10) effects.removeAt(0)
        val count = if (config.particles) listOf(8, 12, 18)[config.level] else 0
        effects.add(Effect(pointer, at, List(count) { i ->
            (i * 2 * PI.toFloat() / count + Random.nextFloat() * .5f) to (.6f + Random.nextFloat() * .8f)
        }))
        running = true
    }

    /** A finger that moves is scrolling or dragging, so its effect is removed. */
    fun cancel(pointer: Long) { effects.removeAll { it.pointer == pointer } }

    fun startOf(pointer: Long): Offset? = effects.lastOrNull { it.pointer == pointer }?.at

    suspend fun run(duration: Long) {
        while (effects.isNotEmpty()) withFrameMillis { time ->
            effects.forEach { if (it.start < 0) it.start = time }
            effects.removeAll { time - it.start >= duration }
            now = time
        }
        running = false
    }

    fun draw(scope: androidx.compose.ui.graphics.drawscope.DrawScope, config: FxConfig, color: Color, duration: Long) = with(scope) {
        val time = now
        val radius = 56f * density * config.size / 100f
        val alpha = listOf(.3f, .55f, .85f)[config.level]
        effects.forEach { e ->
            val q = if (e.start < 0) 0f else ((time - e.start).toFloat() / duration).coerceIn(0f, 1f)
            val out = 1f - (1f - q) * (1f - q) * (1f - q)
            val fade = (1f - q) * alpha
            if (config.glow) drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), e.at, radius * 1.3f), radius * 1.3f, e.at,
                alpha = (alpha * sin(PI.toFloat() * (q * .85f + .1f))).coerceIn(0f, 1f))
            if (config.ripple) drawCircle(color, 8f + radius * out, e.at, alpha = fade * .6f)
            if (config.wave) for (ring in 0..2) {
                val u = q * 1.35f - ring * .17f
                if (u > 0f && u < 1f) drawCircle(color, radius * 1.6f * u, e.at, alpha = (1f - u) * alpha, style = Stroke(2f * density))
            }
            e.seeds.forEach { (angle, reach) ->
                drawCircle(color, (2.5f * (1f - q) + .5f) * density,
                    e.at + Offset(cos(angle), sin(angle)) * (radius * out * reach), alpha = fade)
            }
        }
    }
}

/** Watches touches before children do and never consumes them, so taps, scrolls and drags behave as before. */
fun Modifier.watchTouches(fx: TouchFx, config: FxConfig, enabled: Boolean) =
    if (!enabled) this else pointerInput(config) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { c ->
                    if (c.pressed && !c.previousPressed) fx.add(c.id.value, c.position, config)
                    else if (c.pressed) {
                        val from = fx.startOf(c.id.value)
                        if (from != null && (c.position - from).getDistance() > viewConfiguration.touchSlop) fx.cancel(c.id.value)
                    }
                }
            }
        }
    }

/** False when the user has turned system animations off. */
@Composable
fun motionAllowed() = Settings.Global.getFloat(LocalContext.current.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

@Composable
fun TouchFxLayer(fx: TouchFx, config: FxConfig, modifier: Modifier = Modifier) {
    val color = if (config.color == 0L) MaterialTheme.colorScheme.primary else Color(config.color)
    val duration = listOf(900L, 600L, 380L)[config.speed]
    LaunchedEffect(fx.running, duration) { if (fx.running) fx.run(duration) }
    Canvas(modifier) { fx.draw(this, config, color, duration) }
}
