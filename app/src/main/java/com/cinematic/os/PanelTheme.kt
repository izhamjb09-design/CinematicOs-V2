package com.cinematic.os

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

val LocalThemeTop = compositionLocalOf { Color(0xFF17294A) }

/** Tints the newer panels with the chosen theme. The rest of the launcher is not affected. */
@Composable
fun PanelTheme(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    if (LocalLook.current.classic) { Pressed(content); return }
    val top = LocalThemeTop.current
    fun mix(amount: Float) = lerp(base.background, top, amount)
    // Glass look: see-through cards and controls. Android 10 and 11 cannot blur what is behind a view.
    val veil = base.onBackground
    MaterialTheme(base.copy(
        background = mix(.2f), surface = mix(.25f), surfaceVariant = veil.copy(alpha = .12f),
        surfaceContainerLow = mix(.3f).copy(alpha = .9f), surfaceContainer = mix(.33f).copy(alpha = .94f),
        surfaceContainerHigh = mix(.38f).copy(alpha = .92f), surfaceContainerHighest = veil.copy(alpha = .1f),
        secondaryContainer = base.primary.copy(alpha = .24f), onSecondaryContainer = base.onBackground,
        surfaceTint = Color.Transparent), AppShapes, AppType) { Pressed(content) }
}
