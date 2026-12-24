package com.cinematic.os

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

const val DOCK_LIMIT = 6

/** Fixed at the bottom, up to six apps with their normal icons. */
@Composable
fun BoxScope.Dock(apps: List<App>, canAdd: Boolean, add: () -> Unit, open: (App) -> Unit) {
    Surface(Modifier.align(Alignment.BottomCenter).padding(12.dp), shape = RoundedCornerShape(Radius.large),
        color = MaterialTheme.colorScheme.surface.copy(alpha = .78f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            CompositionLocalProvider(LocalIconPack provides 0, LocalIconLook provides IconLook(round = 50)) {
                apps.take(DOCK_LIMIT).forEach { AppIcon(it, it.name, 52.dp, Modifier.clip(RoundedCornerShape(13.dp)).clickable { open(it) }) }
            }
            if (canAdd) IconButton(add, Modifier.semantics { contentDescription = say("Add to dock", "Tambah ke dok") }) { LineIcon("plus") }
        }
    }
}
