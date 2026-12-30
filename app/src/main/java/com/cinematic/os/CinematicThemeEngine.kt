package com.cinematic.os

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * The four identities of CinematicOS: Original, One UI 8, Nothing OS and iOS 27. This is the only place that says what each of them looks like.
 * Parts of the launcher ask here for colours, letters and surfaces and keep their own place, size and order; only the settings have a layout for each.
 */
object CinematicThemeEngine {
    /** The identity that is on now. Drawing code that has no composition around it reads it here. */
    var now by mutableStateOf(Skin.ORIGINAL); private set
    private var words: FontFamily? = null; private var heads: FontFamily? = null
    /** Letters are read once for each identity. */
    fun wear(c: Context, skin: Skin) { EdgeRule.split = if (skin == Skin.ONEUI) .66f else .5f; if (skin == now && (skin == Skin.ORIGINAL || words != null || skin == Skin.ONEUI)) return
        words = if (skin == Skin.IOS || skin == Skin.NOTHING) OwnFonts.of(c, "Inter", 460) else null; heads = when (skin) { Skin.NOTHING -> OwnFonts.of(c, "Doto", 900); Skin.IOS -> OwnFonts.of(c, "Inter", 680); else -> null }; now = skin }
    val plain get() = now == Skin.ORIGINAL
    /** What the person chose for the identity that is on. */
    var kit by mutableStateOf(Kit()); private set
    fun paint(k: Kit) { if (k != kit) kit = k }
    /** The person's own colour in an OS theme. Original has its accent in the appearance page and brings it along with its colours. */
    val own: Color? get() = if (plain || kit.hue == 0) null else Color(kit.hue)
    /** The same, light enough to be read on dark ground or dark enough on light. */
    private fun own(light: Boolean) = own?.let { c -> val l = c.luminance(); if (light && l > .42f) lerp(c, Color.Black, .38f) else if (!light && l < .12f) lerp(c, Color.White, .4f) else c }
    private val red get() = own ?: Color(0xFFD81921)
    /** [c] with some of the chosen colour in it, as light as it was. */
    fun wash(c: Color, tone: Color? = own): Color { val part = kit.cards; if (part == 0 || tone == null) return c; val a = FloatArray(3); val b = FloatArray(3); androidx.core.graphics.ColorUtils.colorToHSL(tone.toArgb(), a); androidx.core.graphics.ColorUtils.colorToHSL(c.toArgb(), b)
        val l = if (b[2] > .5f) b[2] - (b[2] - .84f).coerceAtLeast(0f) * part / 90f else b[2] + part / 900f; return Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(a[0], (part / 100f * if (b[2] > .5f) 1f else .55f).coerceAtMost(a[1] + .1f), l))).copy(alpha = c.alpha) }
    /** The dotted letters of Nothing OS, for large words and numbers only: small ones would be hard to read. */
    val dots: FontFamily? get() = if (now == Skin.NOTHING) heads else null

    // ---- Colours ----

    @Composable
    fun scheme(skin: Skin, bright: Boolean): ColorScheme { val main = accent(skin, bright)
        val base = if (bright) lightColorScheme(primary = main, background = when (skin) { Skin.ONEUI -> One.ground(true); Skin.NOTHING -> Color(0xFFF0F0F0); else -> Color(0xFFF2F2F7) }, onBackground = Color(0xFF15181F), onSurface = Color(0xFF15181F))
            else darkColorScheme(primary = main, background = when (skin) { Skin.ONEUI -> One.ground(false); Skin.NOTHING -> Color.Black; else -> Color(0xFF0A0C15) })
        return base.calm(ground(skin, bright)).copy(onPrimary = Color.White) }
    fun accent(skin: Skin, bright: Boolean) = own(bright) ?: when (skin) { Skin.ONEUI -> if (bright) Color(0xFF387AFF) else One.on; Skin.NOTHING -> Color(0xFFD81921); else -> if (bright) Color(0xFF007AFF) else Color(0xFF2F93FF) }
    fun ground(skin: Skin, bright: Boolean) = wash(when (skin) { Skin.ONEUI -> if (bright) Color(0xFFE9E9EE) else Color(0xFF1E1E22); Skin.NOTHING -> if (bright) Color(0xFFF0F0F0) else Color.Black; else -> if (bright) Color(0xFFE4E7F8) else Color(0xFF232A5C) })
    /** Accent, middle and deep tone for modules and glass. Null leaves them to the colours of the theme. */
    fun tint(light: Boolean): Tint? = if (now != Skin.NOTHING) null else Tint(light, if (light) Color(0xFF111111) else Color.White, own(light) ?: if (light) Color(0xFFC9141C) else Color(0xFFFF4A50), red, lerp(red, Color.Black, .27f))

    // ---- Panels ----

    /** Ground of a control that is on, and the mark on it. */
    val face get() = when (now) { Skin.ONEUI -> One.on; Skin.NOTHING -> red; else -> Color.White }
    val faceInk get() = when (now) { Skin.ORIGINAL -> Color(0xFF1D5FC4); Skin.IOS -> own(true) ?: Color(0xFF0A6BE0); else -> if ((own?.luminance() ?: 0f) > .55f) Color(0xFF15171C) else Color.White }
    val link get() = when (now) { Skin.NOTHING -> red; Skin.IOS -> own ?: Color(0xFF0A84FF); Skin.ONEUI -> One.on; else -> Color(0xFF2F7BEA) }
    /** Ground of a round control that is on, on dark and on light panes. */
    fun lamp(light: Boolean) = if (now == Skin.IOS && light) own ?: Color(0xFF007AFF) else face
    /** Ground of a list or a card that opens over something else, and its chosen line. */
    fun menu(light: Boolean): Color = wash(when (now) { Skin.ONEUI -> if (light) Color(0xFFFCFCFE) else Color(0xFF2A2A2E); Skin.NOTHING -> if (light) Color.White else Color(0xFF0B0B0B); Skin.IOS -> if (light) Color(0xF5F6F6FB) else Color(0xF524253A); else -> if (light) Color(0xFCF6F3F1) else Color(0xFB1D2030) })
    fun chosen(ink: Color): Color = if (plain) ink.copy(alpha = .16f) else if (now == Skin.IOS) own ?: Color(0xFF0A84FF) else face
    /** What a standing bar is filled with, and the mark that lies on the filling. */
    val fill get() = if (now == Skin.ONEUI) Color.White else Color.White.copy(alpha = .95f)
    val fillInk get() = if (now == Skin.ONEUI) Color(0xFF17171A) else if (now == Skin.NOTHING) Color.Black else Color(0xFF5A606E)
    /** The mark of the chosen tab. Null keeps the launcher's own. */
    val mark get() = when (now) { Skin.ONEUI -> One.on; Skin.NOTHING -> red; else -> null }
    /** Something that is fine or charging. */
    val good get() = when (now) { Skin.ONEUI -> Color(0xFF1FAE5B); Skin.NOTHING -> Color.White; else -> Color(0xFF34C759) }
    /** The part of a line that has been passed: a song, the volume. */
    val passed get() = when (now) { Skin.ONEUI -> Color.White; Skin.NOTHING -> own ?: Color(0xFFFF3B40); else -> Color.White }
    /** Mark on the round Play button. */
    val playInk get() = if (now == Skin.ONEUI || now == Skin.NOTHING) faceInk else Color(0xFF15171C)
    /** Ground of the player and of its control bar. Null keeps the launcher's own glass; iOS has clear glass there. */
    val stage: Color? get() = when (now) { Skin.ONEUI -> wash(Color(0xDB1C1C20)); Skin.NOTHING -> wash(Color(0xF00B0B0B)); else -> null }
    val stageLine get() = when (now) { Skin.ONEUI -> Color(0x17FFFFFF); Skin.NOTHING -> Color(0x57FFFFFF); else -> Color(0x57FFFFFF) }
    /** Laid over the moving picture of a song, so that it takes the light of the identity. */
    fun DrawScope.overSong() { when (now) { Skin.ONEUI -> drawRect(Brush.linearGradient(listOf(Color(0x99000000), Color(0xB3000000), Color(0x99000000)))); Skin.NOTHING -> { drawRect(Color(0xB3000000)); val s = 22.dp.toPx(); val all = ArrayList<Offset>(); var y = s / 2; while (y < size.height) { var x = s / 2; while (x < size.width) { all += Offset(x, y); x += s }; y += s }; drawPoints(all, PointMode.Points, Color(0x24FFFFFF), 2.2.dp.toPx(), StrokeCap.Round) }; else -> {} } }
    val switchOn get() = if (now == Skin.IOS) Color(0xFF34C759) else null
    /** Pictures and icons of other apps lose their colours in Nothing OS. */
    val grey: ColorFilter? get() = if (now == Skin.NOTHING) GREY else null
    private val GREY = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    /** Round corners as a part of the usual ones. */
    val round get() = when (now) { Skin.ONEUI -> 1.12f; Skin.IOS -> 1.1f; else -> 1f }

    // ---- Letters ----

    /** Inter runs wider than the tablet's own letters. A little smaller and closer it takes the same room, so nothing on a page moves. */
    val narrow get() = if (words != null && !plain) .955f else 1f

    fun type(t: Typography): Typography { if (plain) return t; val w = words; val h = heads ?: words
        fun TextStyle.body() = if (w == null) this else copy(fontFamily = w, fontSize = fontSize * narrow, letterSpacing = (-.02).em)
        fun TextStyle.head(weight: FontWeight, close: Float) = copy(fontFamily = h ?: fontFamily, fontWeight = weight, letterSpacing = close.sp)
        val bold = if (now == Skin.ONEUI) FontWeight.Bold else FontWeight.SemiBold; val near = when (now) { Skin.NOTHING -> 0f; Skin.IOS -> -.5f; else -> -.2f }
        return t.copy(displayLarge = t.displayLarge.head(bold, near), displayMedium = t.displayMedium.head(bold, near), displaySmall = t.displaySmall.head(bold, near), headlineLarge = t.headlineLarge.head(bold, near), headlineMedium = t.headlineMedium.head(bold, near), headlineSmall = t.headlineSmall.head(bold, near), titleLarge = t.titleLarge.head(bold, near * .5f),
            titleMedium = t.titleMedium.body(), titleSmall = t.titleSmall.body(), bodyLarge = t.bodyLarge.body(), bodyMedium = t.bodyMedium.body(), bodySmall = t.bodySmall.body(), labelLarge = t.labelLarge.body().let { if (w == null) it else it.copy(fontSize = t.labelLarge.fontSize * .977f) }, labelMedium = t.labelMedium.body(), labelSmall = t.labelSmall.body()) }

    // ---- App icons ----

    /** Card of an app in this identity: its ground, the colour of its words and its corners. The card keeps the size it had. */
    fun card(own: Color): Pair<Brush, Color> = when (now) {
        Skin.NOTHING -> SolidColor(Color(0xFF101010)) to Color.White
        Skin.ONEUI -> lerp(own, Color(0xFF3E7DF6), .16f).let { Brush.linearGradient(listOf(lerp(it, Color.White, .26f), it, lerp(it, Color.Black, .06f))) to if (it.luminance() > .5f) Color(0xFF1B2333) else Color.White }
        else -> own.let { Brush.linearGradient(listOf(lerp(it, Color.White, .38f).copy(alpha = .86f), it.copy(alpha = .72f), lerp(it, Color.White, .2f).copy(alpha = .8f))) to if (it.luminance() > .6f) Color(0xFF22252B) else Color.White } }
    fun corner(round: Int) = when (now) { Skin.ONEUI -> maxOf(round, 52); Skin.IOS -> maxOf(round, 46); Skin.NOTHING -> maxOf(round, 40); else -> round }
}

/** The wallpapers that belong to the identities. */
fun DrawScope.skinPaper(id: String, light: Boolean) { if (id.startsWith("hill_")) return hills(id, light); if (collected(id, light)) return; val w = size.width; val h = size.height
    fun spot(c: Color, x: Float, y: Float, r: Float) = drawRect(Brush.radialGradient(listOf(c, Color.Transparent), Offset(w * x, h * y), maxOf(w, h) * r))
    when (id) {
        "oneui" -> { drawRect(Brush.linearGradient(if (light) listOf(Color(0xFFCFE0FB), Color(0xFFAFCBFA), Color(0xFFD5DDF6)) else listOf(Color(0xFF365FA8), Color(0xFF2347A6), Color(0xFF162C78)), Offset.Zero, Offset(w, h)))
            spot(if (light) Color(0xFFFBF1CF) else Color(0xFFB5A67C), .8f, .04f, .46f); spot(if (light) Color(0xFF9CBDFB) else Color(0xFF1740B8), .12f, 1f, .6f)
            val r = maxOf(w, h) * .4f; val m = Offset(w * .78f, h * .34f + r); drawCircle(Brush.linearGradient(listOf(Color(if (light) 0x8CFFFFFF else 0x3DFFFFFF), Color.Transparent), Offset(m.x - r, m.y - r), Offset(m.x + r * .5f, m.y + r * .6f)), r, m) }
        "dots" -> { drawRect(if (light) Color(0xFFF0F0F0) else Color.Black); val s = 22.dp.toPx(); val r = 1.1.dp.toPx(); val c = if (light) Color(0x24000000) else Color(0x24FFFFFF); val all = ArrayList<Offset>(); var y = s / 2; while (y < h) { var x = s / 2; while (x < w) { all += Offset(x, y); x += s }; y += s }; drawPoints(all, PointMode.Points, c, r * 2, StrokeCap.Round); drawCircle(Color(0xFFD81921), r * 2.6f, Offset((w * .93f / s).toInt() * s + s / 2, (h * .1f / s).toInt() * s + s / 2)) }
        else -> { drawRect(if (light) Color(0xFFE8EBFA) else Color(0xFF10132E)); spot(if (light) Color(0xFFBFD0FF) else Color(0xFF3D63E8), .12f, .1f, .55f); spot(if (light) Color(0xFFE3C6FA) else Color(0xFF8A4FD8), .92f, .3f, .5f); spot(if (light) Color(0xFFC9ECFA) else Color(0xFF1C8FB8), .5f, 1.05f, .5f); spot(if (light) Color(0xFFFBD9EC) else Color(0xFFB0529C), .98f, .98f, .34f)
            // Folds with a bright edge: clear glass shows itself by what it bends
            fun fold(a: Float, b: Float, c: Float, d: Float, e: Float, deep: Float) { val edge = Path().apply { moveTo(-w * .04f, h * a); cubicTo(w * .26f, h * b, w * .5f, h * c, w * .74f, h * d); cubicTo(w * .84f, h * (d + (d - c) * .42f), w * .94f, h * e, w * 1.04f, h * e) }
                val area = Path().apply { addPath(edge); lineTo(w * 1.04f, h * 1.05f); lineTo(-w * .04f, h * 1.05f); close() }; drawPath(area, Brush.verticalGradient(listOf((if (light) Color.White else Color(0xFF05071A)).copy(alpha = deep), Color.Transparent), startY = h * minOf(a, e, d) - h * .04f, endY = h * (maxOf(a, e, d) + .3f)))
                drawPath(edge, Brush.horizontalGradient(listOf(Color(0x40FFFFFF), Color(if (light) 0xF2FFFFFF else 0xA6DCE6FF), Color(0x4DFFFFFF))), style = Stroke(1.6.dp.toPx())) }
            fold(.36f, -.06f, .52f, .2f, .02f, .34f); fold(.74f, .3f, .92f, .5f, .3f, .38f); fold(1.02f, .7f, 1.12f, .84f, .62f, .42f) }
    } }
/** The person's theme as a wallpaper: its ground with two soft lights of its accent. The same on the start page, the opening and the lock screen. */
fun DrawScope.themePaper(ground: Color, accent: Color, light: Boolean) { val w = size.width; val h = size.height; fun spot(c: Color, x: Float, y: Float, r: Float) = drawRect(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), Offset(w * x, h * y), maxOf(w, h) * r))
    if (CinematicThemeEngine.now == Skin.NOTHING) return skinPaper("dots", light)
    drawRect(if (light) lerp(ground, Color.White, .35f) else lerp(ground, Color.Black, .38f)); spot(lerp(ground, accent, if (light) .34f else .62f).copy(alpha = if (light) .75f else .8f), .82f, .04f, .7f); spot(lerp(ground, accent, if (light) .22f else .34f).copy(alpha = .95f), .08f, 1.04f, .68f); spot(if (light) Color(0xB3FFFFFF) else lerp(ground, accent, .14f).copy(alpha = .7f), .4f, .3f, .4f) }

// ---- Choosing one ----

/** A small picture of an identity: bar, card, switches and dock in its colours. */
@Composable
private fun SkinPicture(s: Skin, modifier: Modifier) { val c = LocalContext.current; val head = remember(s) { when (s) { Skin.NOTHING -> OwnFonts.of(c, "Doto", 900); Skin.ONEUI -> FontFamily.SansSerif; else -> OwnFonts.of(c, "Inter", 600) } }
    Box(modifier.clip(RoundedCornerShape(18.dp))) { if (s == Skin.ORIGINAL) PaperPicture("room", small = true) else Canvas(Modifier.fillMaxSize()) { skinPaper(papersOf(s).first().id, false) }
        val card = when (s) { Skin.ONEUI -> Color(0xD9202C48); Skin.NOTHING -> Color(0xF20E0E0E); else -> Color(0x40FFFFFF) }; val line = when (s) { Skin.NOTHING -> Color(0x6BFFFFFF); Skin.ONEUI -> Color(0x14FFFFFF); else -> Color(0x73FFFFFF) }; val on = when (s) { Skin.ONEUI -> Color(0xFF3E7DF6); Skin.NOTHING -> Color(0xFFD81921); else -> Color.White }; val round = if (s == Skin.NOTHING) 12.dp else 14.dp
        @Composable fun pane(m: Modifier, inner: @Composable BoxScope.() -> Unit = {}) = Box(m.clip(RoundedCornerShape(round)).background(card).border(1.dp, line, RoundedCornerShape(round)), Alignment.Center, content = inner)
        Column(Modifier.fillMaxSize().padding(12.dp), Arrangement.SpaceBetween) {
            pane(Modifier.size(112.dp, 20.dp)) { Row(Modifier.fillMaxWidth().padding(3.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Box(Modifier.size(26.dp, 14.dp).clip(CircleShape).background(on)); repeat(4) { Box(Modifier.size(5.dp).clip(CircleShape).background(Color(0xB3FFFFFF))) } } }
            Text("20:43", color = Color.White, fontFamily = head, fontWeight = if (s == Skin.ONEUI) FontWeight.Bold else null, fontSize = 30.sp, lineHeight = 32.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { repeat(4) { i -> Box(Modifier.size(26.dp).clip(if (s == Skin.NOTHING) CircleShape else RoundedCornerShape(9.dp)).background(if (i == 0) on else card).border(1.dp, line, if (s == Skin.NOTHING) CircleShape else RoundedCornerShape(9.dp))) } } } } }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OsThemePage(h: SetHost) { val l = LocalLook.current; val t = tintOf(Tone.FOLLOW)
    SetGroup(say("OS theme", "Tema OS"), SetKind.OWN, say("Only the look changes. Places, sizes, apps, widgets and gestures stay as they are; the settings alone get a layout of their own. Your own look is kept and comes back with Original.", "Hanya rupa yang berubah. Kedudukan, saiz, app, widget dan gerak isyarat kekal; hanya Tetapan ada susun atur sendiri. Rupa awak sendiri disimpan dan kembali bila pilih Original.")) {
        Skin.entries.chunked(2).forEach { row -> Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.spacedBy(14.dp)) { row.forEach { s -> val on = l.skin == s
            Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(t.ink.copy(alpha = .07f)).then(if (on) Modifier.border(2.5.dp, t.accent, RoundedCornerShape(24.dp)) else Modifier).clickable { if (!on) h.glass(l.copy(skin = s)) }.semantics(mergeDescendants = true) { selected = on; role = Role.RadioButton }.padding(12.dp), Arrangement.spacedBy(10.dp)) { SkinPicture(s, Modifier.fillMaxWidth().height(150.dp)); Say(s.title, 16, t.ink, Modifier.padding(start = 4.dp), FontWeight.SemiBold) } } } } }
    SetGroup(say("Try a theme first", "Cuba tema dulu"), SetKind.OWN, say("It is put on for 20 seconds. Without your word the old one comes back.", "Ia dipakai selama 20 saat. Kalau awak tak pilih, tema lama kembali sendiri.")) { Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) { Skin.entries.filter { it != l.skin }.forEach { s -> GlassChip(s.title, icon = "eye") { TryOn.ends = android.os.SystemClock.elapsedRealtime() + 20_000; TryOn.was = TryOn.was ?: l.skin; h.glass(l.copy(skin = s)) } } } }
    if (l.skin != Skin.ORIGINAL) SetGroup(l.skin.title, SetKind.OWN, say("Kept for this theme alone.", "Disimpan untuk tema ini sahaja.")) { val all = listOf(Shade.DARK, Shade.LIGHT, Shade.SYSTEM, Shade.TIME)
        PanelChoice(say("Light or dark", "Cerah atau gelap"), listOf(say("Dark", "Gelap"), say("Light", "Cerah"), say("As the tablet", "Ikut tablet"), say("By clock, 7 to 19", "Ikut jam, 7 hingga 19")), all.indexOf(l.shade)) { h.glass(l.copy(shade = all[it])) }
        PanelRow(say("Wallpaper of Apps and Settings", "Kertas dinding Apps dan Tetapan"), paper(l.wall)?.name ?: say("Your picture", "Gambar awak")) { h.go("wallpapers") } }
    SetGroup(say("Kept for this theme", "Simpanan tema ini"), SetKind.OWN, say("Wallpaper, icons, dock, widgets of the Normal Home and light or dark are remembered for each theme. Where your apps lie is the same in all.", "Kertas dinding, ikon, dok, widget Home Normal dan cerah atau gelap diingat bagi setiap tema. Kedudukan app sama dalam semua tema.")) {
        PanelRow(say("Theme colour", "Warna tema"), say("Accent, cards, colours of the player", "Aksen, kad, warna panel muzik")) { h.go("hue") }; PanelRow(say("Top bar and clock", "Bar atas dan jam"), say("Signs, battery percentage, thickness", "Ikon, peratus bateri, ketebalan")) { h.go("topline") }; PanelRow(say("Lock screen", "Skrin kunci"), say("Clock, widgets, notifications", "Jam, widget, notifikasi")) { h.go("lockscreen") }
        PanelRow(say("Icon Studio", "Studio Ikon"), say("Collections, packs, single icons", "Koleksi, pek ikon, ikon satu-satu")) { h.go("icons") }; PanelRow(say("Dock", "Dok"), say("Size, place, ground", "Saiz, kedudukan, latar")) { h.go("dock") }; PanelRow(say("Wallpaper Studio", "Studio Kertas Dinding"), paper(l.wall)?.name ?: say("Your picture", "Gambar awak")) { h.go("wallpapers") }
        ThemeFile()
        PanelRow("Sound Studio", say("Sounds of this theme", "Bunyi tema ini")) { h.go("sounds") }
        ResetRow(say("${l.skin.title}: wallpaper, icons, dock and widgets as at first", "${l.skin.title}: kertas dinding, ikon, dok dan widget seperti asal")) { h.freshKit(l.skin); h.glass(l.fresh(l.skin)) }
        ResetRow(say("All four themes. Apps, folders and Cinematic Home stay", "Keempat-empat tema. App, folder dan Cinematic Home kekal")) { h.freshKit(null); h.glass(l.fresh(null)) } }
    SetGroup(note = say("Inspired by those systems, drawn by CinematicOS. Not made or approved by Samsung, Nothing or Apple.", "Berinspirasikan sistem tersebut, dilukis oleh CinematicOS. Bukan buatan atau kelulusan Samsung, Nothing atau Apple.")) { PanelRow(say("Opening", "Pembukaan"), say("It takes the colours of this theme", "Ia ikut warna tema ini")) { h.go("opening") } }
}

/** What makes the launcher easier to see, hear and press. Everything here is also found on its own page. */
@Composable
fun AccessPage(h: SetHost) { val l = LocalLook.current; val sys = LocalSys.current; val c = LocalContext.current
    SetGroup(say("Seeing", "Penglihatan"), SetKind.OWN) { SetSlider(say("Text size", "Saiz tulisan"), l.words, 80..130) { h.glass(l.copy(words = it)) }; PanelRow(say("Interface size", "Saiz antara muka"), "${sys.zoom}%") { h.go("screen") } }
    SetGroup(say("Movement", "Gerakan"), SetKind.OWN) { PanelSwitch(say("Reduce motion", "Kurangkan gerakan"), say("Panels only fade, the background stands still", "Panel hanya pudar, latar tidak bergerak"), sys.motion == Moving.REDUCED || sys.motion == Moving.OFF) { on -> h.sys(sys.copy(motion = if (on) Moving.REDUCED else Moving.FULL)) }; SetSlider(say("Animation speed", "Kelajuan animasi"), l.speed, 50..200) { h.glass(l.copy(speed = it)) } }
    SetGroup(say("Touch and voice", "Sentuhan dan suara"), SetKind.OWN) { PanelRow(say("Touch and voice", "Sentuhan dan suara"), say("Ripple, voice command", "Riak, arahan suara")) { h.go("touch") } }
    SetGroup("Android", SetKind.ANDROID) { PanelLink(say("Android accessibility", "Kebolehcapaian Android"), say("Screen reader, magnifier and more", "Pembaca skrin, pembesar dan lain-lain")) { runCatching { c.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) } } }
}
