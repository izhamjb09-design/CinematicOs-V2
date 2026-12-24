package com.cinematic.os

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

@Composable
fun BoxScope.Dock(apps: List<App>, side: Int, move: () -> Unit, add: () -> Unit, open: (App) -> Unit) {
    var open_ by remember { mutableStateOf(true) }
    var drag by remember(side) { mutableStateOf(Offset.Zero) }
    val vertical = side != 0
    val items: @Composable () -> Unit = {
        IconButton({ open_ = !open_ }) { LineIcon(if (open_) "hide" else "show") }
        if (open_) {
            apps.forEach { AppIcon(it, it.name, 54.dp * LocalIconLook.current.scale.coerceIn(.93f, 1.2f), Modifier.clickable { open(it) }) }
            IconButton(add) { LineIcon("plus") }
            IconButton(move) { LineIcon("move") }
        }
    }
    val align = when (side) { 1 -> Alignment.CenterStart; 2 -> Alignment.CenterEnd; else -> Alignment.BottomCenter }
    Surface(
        Modifier.align(align).padding(12.dp)
            .offset { IntOffset(drag.x.roundToInt(), drag.y.roundToInt()) }
            .pointerInput(side) { detectDragGestures { change, amount -> change.consume(); drag += amount } },
        shape = RoundedCornerShape(Radius.large), color = MaterialTheme.colorScheme.surface.copy(alpha = .78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        if (vertical) Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(8.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) { items() }
        else Row(Modifier.horizontalScroll(rememberScrollState()).padding(8.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { items() }
    }
}
