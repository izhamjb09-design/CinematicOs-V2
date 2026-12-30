package com.cinematic.os

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp

/** The colours of the player and its bar: those of the theme, of the cover, or the person's own. Drawing code reads them here. */
object SongHue {
    /** The bright tone; null leaves everything to the theme. */ var tone by mutableStateOf<Color?>(null); private set
    var ground by mutableStateOf<Pair<Color, Color>?>(null); private set
    fun wear(mode: Int, kit: Kit, cover: Pair<Color, Color>?, primary: Color) { val e = CinematicThemeEngine
        val base = when (mode) { 2 -> Color(kit.songHue); 1 -> cover?.first ?: primary; else -> if (e.plain) primary else e.own }
        // Without a colour of the person's own a cover or a theme keeps the look it always had
        tone = if (base == null || mode == 1 && e.plain) null else at(base, .66f, .85f); ground = when { mode == 2 || mode == 0 && e.plain -> at(base!!, .24f, .42f) to at(base, .12f, .42f); mode == 1 -> cover; else -> null } }
    private fun at(c: Color, l: Float, most: Float): Color { val h = FloatArray(3); androidx.core.graphics.ColorUtils.colorToHSL(c.toArgb(), h); return Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(h[0], h[1].coerceAtMost(most), l))) }
    val passed get() = tone ?: CinematicThemeEngine.passed
    val mark get() = tone ?: CinematicThemeEngine.mark
    val face get() = tone ?: CinematicThemeEngine.face
    val playInk get() = if (tone != null) Color(0xFF15171C) else CinematicThemeEngine.playInk
    val stage: Color? get() = if (ground != null && !CinematicThemeEngine.plain && CinematicThemeEngine.stage != null) lerp(CinematicThemeEngine.stage!!, ground!!.first, .8f).copy(alpha = .94f) else CinematicThemeEngine.stage
}

/** The colours of the theme that is on, kept for that theme alone. */
@Composable
fun HuePage(h: SetHost) { val l = LocalLook.current; val k = h.kit; val t = tintOf(Tone.FOLLOW); val skin = l.skin; val plain = skin == Skin.ORIGINAL; val now = if (plain) l.accent else k.hue; fun pick(v: Int) = if (plain) h.glass(l.copy(accent = v)) else h.kit(k.copy(hue = v)); val ground = LocalThemeTop.current
    SetGroup(skin.title, SetKind.OWN, say("Every theme keeps its own colours.", "Setiap tema simpan warnanya sendiri.")) { Row(Modifier.fillMaxWidth().padding(vertical = 14.dp).clip(RoundedCornerShape(24.dp)).background(CinematicThemeEngine.menu(t.light)).padding(20.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(22.dp)).background(t.ink.copy(alpha = .08f))) { Liquid(.61f, MaterialTheme.colorScheme.primary, Modifier.fillMaxSize()) }; Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) { Say(say("This is how it looks", "Beginilah rupanya"), 16, t.ink); Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(t.ink.copy(alpha = .15f))) { Box(Modifier.fillMaxWidth(.6f).fillMaxHeight().background(MaterialTheme.colorScheme.primary)) } }; Box(Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), Alignment.Center) { LineIcon("check", Color.White, 22.dp) } } }
    SetGroup(say("Accent", "Warna aksen"), SetKind.OWN, say("For switches, sliders, widgets, clock, Live Island, Control Center and settings. The first circle is the colour of the theme.", "Untuk suis, slider, widget, jam, Live Island, Control Center dan Tetapan. Bulatan pertama ialah warna asal tema.")) { Box(Modifier.padding(vertical = 10.dp)) { Colours(listOf(0) + ACCENTS.map { it.toInt() }, now) { pick(it) } }
        val from = wallTone(l.wall); PanelRow(say("Take it from the wallpaper", "Ambil dari kertas dinding"), if (from == null) say("The picture is still being read", "Gambar sedang dibaca") else "", end = { Box(Modifier.size(26.dp).clip(CircleShape).background(from ?: Color.Gray)) }) { from?.let { pick(it.toArgb()) } } }
    if (!plain) SetGroup(say("Cards and panels", "Kad dan panel"), SetKind.OWN, if (k.hue == 0) say("Choose an accent first.", "Pilih warna aksen dulu.") else say("How much of the colour lies on them.", "Berapa banyak warna di atasnya.")) { if (k.hue != 0) SetSlider(say("Colour of the cards", "Warna kad"), k.cards, 0..70) { h.kit(k.copy(cards = it)) } }
    SetGroup(say("Player in the Music tab", "Panel muzik"), SetKind.OWN) { val m = k.song(skin); PanelChoice(say("Colours", "Warna"), listOf(say("As the theme", "Ikut warna tema"), say("As the cover", "Ikut kulit lagu"), say("Own colour", "Warna sendiri")), m) { h.kit(k.copy(song = it)) }
        if (m == 2) Box(Modifier.padding(vertical = 10.dp)) { Colours(ACCENTS.map { it.toInt() }, k.songHue) { h.kit(k.copy(songHue = it)) } } }
    SetGroup { ResetRow(say("The colours of this theme as at first.", "Warna tema ini seperti asal.")) { if (plain) h.glass(l.copy(accent = 0)); h.kit(k.copy(hue = 0, cards = 0, song = -1)) } }
}
/** The strongest colour of a wallpaper. */
@Composable
private fun wallTone(id: String): Color? { val soft = rememberSoft(id, Color.Transparent); return remember(soft) { soft?.let { b -> runCatching { val tiny = android.graphics.Bitmap.createScaledBitmap(b.asAndroidBitmap().let { if (it.config == android.graphics.Bitmap.Config.HARDWARE) it.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else it }, 16, 10, true); val px = IntArray(160).also { tiny.getPixels(it, 0, 16, 0, 0, 16, 10) }; val hsl = FloatArray(3)
    val best = px.maxBy { androidx.core.graphics.ColorUtils.colorToHSL(it, hsl); hsl[1] * (1 - kotlin.math.abs(hsl[2] - .5f)) }; androidx.core.graphics.ColorUtils.colorToHSL(best, hsl); Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1].coerceIn(.35f, .85f), hsl[2].coerceIn(.45f, .64f)))) }.getOrNull() } } }
