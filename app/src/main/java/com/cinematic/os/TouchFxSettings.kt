package com.cinematic.os

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp

@Composable
private fun Choices(title: String, names: List<String>, selected: Int, pick: (Int) -> Unit) {
    Column {
        Text(title)
        Row(Modifier.horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { i, name -> FilterChip(selected == i, { pick(i) }, { Text(name) }) }
        }
    }
}

@Composable
fun TouchFxSettings(config: FxConfig, save: (FxConfig) -> Unit, close: () -> Unit) {
    val preview = remember { TouchFx() }
    val allowed = motionAllowed()
    var hex by remember(config.color) { mutableStateOf(if (config.color == 0L) "" else "%06X".format(config.color and 0xFFFFFF)) }
    AlertDialog(onDismissRequest = close,
        confirmButton = { TextButton(close) { Text(tr("Close")) } },
        dismissButton = { TextButton({ save(FxConfig()) }) { Text(say("Restore defaults", "Pulihkan tetapan asal")) } },
        title = { Text(say("Touch feedback", "Kesan sentuhan")) },
        text = {
            Column(Modifier.smoothScroll(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(say("Effects enabled", "Kesan dihidupkan"), Modifier.weight(1f))
                    Switch(config.on, { save(config.copy(on = it)) })
                }
                Row(Modifier.horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(config.ripple, { save(config.copy(ripple = !config.ripple)) }, { Text("Ripple") })
                    FilterChip(config.particles, { save(config.copy(particles = !config.particles)) }, { Text(say("Particles", "Zarah")) })
                    FilterChip(config.glow, { save(config.copy(glow = !config.glow)) }, { Text(say("Glow", "Cahaya")) })
                    FilterChip(config.wave, { save(config.copy(wave = !config.wave)) }, { Text(say("Wave", "Gelombang")) })
                }
                Choices(say("Intensity", "Keamatan"), listOf(say("Low", "Rendah"), say("Medium", "Sederhana"), say("High", "Tinggi")), config.level) { save(config.copy(level = it)) }
                Choices(say("Speed", "Kelajuan"), listOf(say("Slow", "Perlahan"), "Normal", say("Fast", "Laju")), config.speed) { save(config.copy(speed = it)) }
                val sizes = listOf(60, 80, 100, 140, 180)
                Choices(say("Size", "Saiz"), sizes.map { "$it%" }, sizes.indexOf(config.size)) { save(config.copy(size = sizes[it])) }
                val colors = listOf(0L, 0xFFFFFFFF, 0xFF4DF0E0, 0xFFFF5FC4, 0xFFF4C95D)
                Choices(say("Colour", "Warna"), listOf(say("Theme", "Tema"), say("White", "Putih"), "Cyan", say("Pink", "Merah jambu"), say("Gold", "Emas")),
                    colors.indexOf(config.color)) { save(config.copy(color = colors[it])) }
                OutlinedTextField(hex, { typed ->
                    hex = typed.filter { it.isLetterOrDigit() }.take(6)
                    if (hex.length == 6) hex.toLongOrNull(16)?.let { save(config.copy(color = 0xFF000000 or it)) }
                }, label = { Text(say("Custom colour (hex)", "Warna sendiri (hex)")) }, singleLine = true)
                Box(Modifier.fillMaxWidth().height(160.dp).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                    .clipToBounds().watchTouches(preview, config, config.on && allowed), contentAlignment = Alignment.Center) {
                    Text(say("Tap here to try", "Ketik di sini untuk cuba"))
                    TouchFxLayer(preview, config, Modifier.matchParentSize())
                }
                if (!allowed) Text(say("Effects are paused because system animations are off.", "Kesan dijeda kerana animasi sistem dimatikan."))
            }
        })
}
