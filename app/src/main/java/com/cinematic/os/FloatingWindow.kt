package com.cinematic.os

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** A window inside the launcher: drag by its title, resize by the corner. It does not float over other apps. */
@Composable
fun FloatingWindow(title: String, start: Int, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    var x by rememberSaveable { mutableFloatStateOf(60f + start * 50) }
    var y by rememberSaveable { mutableFloatStateOf(70f + start * 30) }
    var width by rememberSaveable { mutableFloatStateOf(360f) }
    var height by rememberSaveable { mutableFloatStateOf(460f) }
    var minimised by rememberSaveable { mutableStateOf(false) }
    var maximised by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).imePadding()) {
        val maxW = maxWidth.value
        val maxH = maxHeight.value
        val w = if (maximised) maxW - 16 else width.coerceAtMost(maxW)
        val h = if (maximised) maxH - 16 else height.coerceAtMost(maxH)
        val left = if (maximised) 8f else x.coerceIn(0f, (maxW - 120).coerceAtLeast(0f))
        val top = if (maximised) 8f else y.coerceIn(0f, (maxH - 56).coerceAtLeast(0f))
        Surface(Modifier.offset(left.dp, top.dp).width(w.dp).then(if (minimised) Modifier.wrapContentHeight() else Modifier.height(h.dp)).ambient(),
            shape = RoundedCornerShape(20.dp), tonalElevation = 6.dp, shadowElevation = if (LocalPerf.current.shadows) 12.dp else 0.dp,
            color = MaterialTheme.colorScheme.surface.copy(alpha = .8f), contentColor = MaterialTheme.colorScheme.onSurface) {
            Box {
                Column {
                    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(Unit) { detectDragGestures { change, d -> change.consume(); x = (x + d.x / density).coerceIn(0f, 2000f); y = (y + d.y / density).coerceIn(0f, 2000f) } }
                        .padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton({ minimised = !minimised }) { Text("—") }
                        TextButton({ maximised = !maximised; minimised = false }) { Text("▢") }
                        TextButton(close) { Text("✕") }
                    }
                    if (!minimised) Column(Modifier.weight(1f).padding(12.dp), content = content)
                }
                if (!minimised && !maximised) Text("◢", Modifier.align(Alignment.BottomEnd)
                    .pointerInput(Unit) { detectDragGestures { change, d -> change.consume(); width = (width + d.x / density).coerceIn(280f, 1200f); height = (height + d.y / density).coerceIn(240f, 1000f) } }
                    .padding(10.dp))
            }
        }
    }
}
