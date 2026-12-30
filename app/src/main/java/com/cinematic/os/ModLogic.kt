package com.cinematic.os

/*
 * The rules behind the climate control, the live island, the lock screen and the widgets of version 68. No Android code, so every rule can be checked on
 * an ordinary computer. Bad or old values are put right while reading.
 */

private fun fields(text: String) = text.split(";").mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it) to p.substring(it + 1) } }.toMap()
private fun join(vararg v: Pair<String, Any>) = v.joinToString(";") { "${it.first}=${if (it.second is Boolean) (if (it.second == true) 1 else 0) else it.second}" }
private fun Map<String, String>.on(k: String, other: Boolean) = when (this[k]) { "1" -> true; "0" -> false; else -> other }
private fun Map<String, String>.num(k: String, other: Int, range: IntRange) = this[k]?.toIntOrNull()?.coerceIn(range) ?: other
private inline fun <reified T : Enum<T>> Map<String, String>.one(k: String, other: T) = enumValues<T>().find { it.name == this[k] } ?: other

// ---- Air conditioner: Coway F Series, cooling only ----

enum class AcMode { AUTO, COOL, DRY, FAN }
enum class AcFan(val label: String) { AUTO("Auto"), QUIET("Quiet"), LOW("Low"), LOWMID("Low-Mid"), MID("Mid"), MIDHIGH("Mid-High"), HIGH("High"), TURBO("Turbo") }
enum class AcAir { OFF, AUTO, LOW, MID, HIGH }
/** The functions in the order of the panel. */
enum class AcPart { FAN, SWING, ECO, TURBO, SLEEP, TIMER, GENTLE, DISPLAY, FEEL, QUIET, CLEAN, FRESH, BUZZER, HEALTH, MOULD, LIMIT }
/** Where the flaps point: 0 to 2 swing (all, upper half, lower half), 3 to 7 stand from top to bottom, 8 stands where it was. */
const val VANE_HELD = 8
/** Sideways: 0 swings, 1 to 5 stand from left to right, 6 wide, 7 stands where it was. */
const val SIDE_HELD = 7
/** Why a function cannot be used now. */
enum class AcBar { OFF, ON, COOL, DRY }

val AC_MODELS = listOf("CAC09-ST01F" to "1.0 HP", "CAC12-ST01F" to "1.5 HP")
/** Half hours up to ten, whole hours up to 24, as on the remote control. Kept in half hours. */
val AC_HOURS = (0..20) + (22..48 step 2)

data class AcState(
    val on: Boolean = false, val mode: AcMode = AcMode.COOL, val degrees: Int = 24, val fan: AcFan = AcFan.AUTO,
    val upDown: Boolean = true, val leftRight: Boolean = true, val eco: Boolean = false, val sleep: Boolean = false, val gentle: Boolean = false,
    val display: Boolean = true, val feel: Boolean = false, val clean: Boolean = false, val fresh: AcAir = AcAir.OFF, val timer: Int = 0, val lock: Boolean = false,
    val low: Int = 16, val high: Int = 31, val model: Int = 1, val hidden: Set<AcPart> = emptySet(), val ask: Boolean = false, val folded: Boolean = false,
    /** The control takes the colour of the temperature; ice and warm air show in it. */ val tinted: Boolean = true, val weather: Boolean = true,
    /** See [VANE_HELD] and [SIDE_HELD]; [upDown] and [leftRight] say only whether they swing. */ val vane: Int = 0, val side: Int = 0,
    /** Sleep: 0 standard, 1 for older people, 2 for children. */ val nap: Int = 0, val beep: Boolean = true, val health: Boolean = false, val mould: Boolean = false, /** Power limit, 0 none to 3 */ val limit: Int = 0,
    /** Measured by the aircond; not kept. */ val roomNow: Int = AcState.NONE, val damp: Int = AcState.NONE, /** The packed switches and abilities as the aircond last reported them */ val packed: Int = AcState.NONE, val marks: Int = AcState.NONE
) {
    val bothSwing get() = vane == 0 && side == 0
    val turbo get() = fan == AcFan.TURBO
    val quiet get() = fan == AcFan.QUIET

    fun bar(part: AcPart): AcBar? = when {
        part == AcPart.TIMER -> null
        part == AcPart.CLEAN -> if (on) AcBar.ON else null
        !on -> AcBar.OFF
        (part == AcPart.TURBO || part == AcPart.GENTLE) && mode != AcMode.COOL -> AcBar.COOL
        (part == AcPart.QUIET || part == AcPart.FRESH) && mode == AcMode.DRY -> AcBar.DRY
        else -> null
    }
    private fun may(part: AcPart) = !lock && bar(part) == null

    fun power() = if (lock) this else if (on) copy(on = false, fan = if (turbo || quiet) AcFan.AUTO else fan, gentle = false, sleep = false, feel = false, fresh = AcAir.OFF, timer = 0) else copy(on = true, clean = false, timer = 0)
    /** Setting a temperature by hand ends "I Feel", which leaves it to the remote's sensor. */
    fun warmth(v: Int) = if (!on || lock) this else copy(degrees = v.coerceIn(low, high), feel = false)
    fun mode(m: AcMode) = if (!on || lock) this else copy(mode = m, gentle = gentle && m == AcMode.COOL, fresh = if (m == AcMode.DRY) AcAir.OFF else fresh,
        fan = if (turbo && m != AcMode.COOL || quiet && m == AcMode.DRY) AcFan.AUTO else fan)
    fun fan(f: AcFan) = if (!may(AcPart.FAN) || f == AcFan.TURBO && !may(AcPart.TURBO) || f == AcFan.QUIET && !may(AcPart.QUIET)) this else copy(fan = f)
    fun swing(ud: Boolean = upDown, lr: Boolean = leftRight) = aim(if (ud == upDown) vane else if (ud) 0 else 5, if (lr == leftRight) side else if (lr) 0 else 3)
    fun aim(v: Int = vane, h: Int = side) = if (may(AcPart.SWING)) copy(vane = v, side = h, upDown = v < 3, leftRight = h == 0) else this
    fun nap(kind: Int?) = if (!may(AcPart.SLEEP)) this else if (kind == null) copy(sleep = false) else flip(AcPart.SLEEP, true).copy(nap = kind.coerceIn(0, 2))
    fun limit(v: Int) = if (may(AcPart.LIMIT)) copy(limit = v.coerceIn(0, 3)) else this
    fun air(a: AcAir) = if (may(AcPart.FRESH)) copy(fresh = a) else this
    fun flip(part: AcPart, v: Boolean) = if (!may(part)) this else when (part) {
        AcPart.ECO -> copy(eco = v); AcPart.GENTLE -> copy(gentle = v); AcPart.DISPLAY -> copy(display = v); AcPart.FEEL -> copy(feel = v); AcPart.CLEAN -> copy(clean = v); AcPart.BUZZER -> copy(beep = v); AcPart.HEALTH -> copy(health = v); AcPart.MOULD -> copy(mould = v)
        AcPart.TURBO -> copy(fan = if (v) AcFan.TURBO else AcFan.AUTO); AcPart.QUIET -> copy(fan = if (v) AcFan.QUIET else AcFan.AUTO)
        // The manual: pressing SLEEP ends Quiet
        AcPart.SLEEP -> copy(sleep = v, fan = if (v && quiet) AcFan.AUTO else fan)
        else -> this
    }
    fun wait(step: Int) = if (lock) this else copy(timer = if (step == 0) 0 else AC_HOURS[(AC_HOURS.indexOf(timer).coerceAtLeast(0) + step).coerceIn(0, AC_HOURS.lastIndex)])
    fun limits(a: Int = low, b: Int = high): AcState { val l = a.coerceIn(10, 30); val h = b.coerceIn(l + 1, 35); return copy(low = l, high = h, degrees = degrees.coerceIn(l, h)) }

    fun encode() = join("on" to on, "mode" to mode, "deg" to degrees, "fan" to fan, "ud" to upDown, "lr" to leftRight, "eco" to eco, "sleep" to sleep, "gentle" to gentle, "disp" to display, "feel" to feel, "clean" to clean, "fresh" to fresh,
        "timer" to timer, "lock" to lock, "low" to low, "high" to high, "model" to model, "hidden" to hidden.sorted().joinToString(","), "ask" to ask, "fold" to folded, "tint" to tinted, "air" to weather, "vane" to vane, "side" to side, "nap" to nap, "beep" to beep, "health" to health, "mould" to mould, "limit" to limit)
    companion object {
        const val NONE = -999
        fun decode(text: String): AcState {
            val v = fields(text); val d = AcState(); val ud = v.on("ud", d.upDown); val lr = v.on("lr", d.leftRight)
            return AcState(v.on("on", d.on), v.one("mode", d.mode), v.num("deg", d.degrees, 10..35), v.one("fan", d.fan), ud, lr, v.on("eco", d.eco), v.on("sleep", d.sleep), v.on("gentle", d.gentle),
                v.on("disp", d.display), v.on("feel", d.feel), v.on("clean", d.clean), v.one("fresh", d.fresh), v["timer"]?.toIntOrNull()?.takeIf { it in AC_HOURS } ?: 0, v.on("lock", d.lock), model = v.num("model", d.model, 0..1),
                hidden = v["hidden"].orEmpty().split(",").mapNotNull { n -> AcPart.entries.find { it.name == n } }.toSet(), ask = v.on("ask", d.ask), folded = v.on("fold", d.folded), tinted = v.on("tint", d.tinted), weather = v.on("air", d.weather), vane = v.num("vane", if (ud) 0 else 5, 0..VANE_HELD), side = v.num("side", if (lr) 0 else 3, 0..SIDE_HELD), nap = v.num("nap", 0, 0..2), beep = v.on("beep", true), health = v.on("health", false), mould = v.on("mould", false), limit = v.num("limit", 0, 0..3)).limits(v.num("low", d.low, 10..30), v.num("high", d.high, 11..35))
        }
    }
}
/** Where a temperature stands between the lowest (0) and the highest (1), and how frozen or how hot that looks. */
fun AcState.share(v: Int = degrees) = (v - low).toFloat() / (high - low).coerceAtLeast(1)
fun coldness(share: Float) = (1f - share / .34f).coerceIn(0f, 1f)
fun hotness(share: Float) = ((share - .68f) / .32f).coerceIn(0f, 1f)
/** The bedroom follows the whole range: as it is in the middle, blue towards the lowest, amber towards the highest. */
fun roomChill(share: Float) = ((.5f - share) / .46f).coerceIn(0f, 1f)
fun roomWarmth(share: Float) = ((share - .54f) / .42f).coerceIn(0f, 1f)
private val HEAT = listOf(0f to 0xB9ECFF, .22f to 0x58B4FF, .48f to 0x3FC2B4, .72f to 0xFFB648, 1f to 0xFF5A3C)
fun blend(a: Int, b: Int, k: Float): Int = listOf(16, 8, 0).fold(0) { all, s -> val x = a shr s and 255; val y = b shr s and 255; all or (Math.round(x + (y - x) * k.coerceIn(0f, 1f)) shl s) }
/** Ice, blue, green blue, amber, red. */
fun heatColour(share: Float): Int { val p = share.coerceIn(0f, 1f); val i = HEAT.indexOfFirst { it.first >= p }.coerceAtLeast(1); val (a, x) = HEAT[i - 1]; val (b, y) = HEAT[i]; return blend(x, y, (p - a) / (b - a)) }
fun hours(half: Int) = if (half % 2 == 0) "${half / 2} h" else "${half / 2}.5 h"

// ---- Settings of the modules ----

enum class Tone { FOLLOW, LIGHT, DARK }
enum class Isle { MUSIC, TIMER, BLUETOOTH, NOTES, DOWNLOADS, CLIMATE, CHARGE, MIC }

data class ModConfig(
    val climate: Tone = Tone.FOLLOW, val widgets: Tone = Tone.FOLLOW, val island: Tone = Tone.FOLLOW, val lock: Tone = Tone.FOLLOW,
    /** The bedroom behind the Home tab; without it the launcher's own wallpaper shows. */
    val room: Boolean = true,
    val isle: Boolean = true, val isles: Set<Isle> = Isle.entries.toSet(), /** 0 left, 1 centre, 2 right */ val side: Int = 1, val top: Int = 9, val size: Int = 100, /** 0 dark, 1 glass, 2 theme */ val look: Int = 1, val closes: Int = 0,
    /** Also over other apps, through [EdgeGuard]; and there also while an app hides the bars of the tablet. */
    val far: Boolean = true, val full: Boolean = true, /** The charger stays on the island for as long as it is plugged in. */ val stay: Boolean = true,
    /** The liquid of the widgets: 0 light, 1 a little heavy, 2 thick. */ val heavy: Int = 1,
    /** The launcher's own bar over that of the tablet in other apps, and its ground: 0 black, 1 light, 2 the theme. */ val bar: Boolean = true, val barTone: Int = 0
) {
    fun encode() = join("climate" to climate, "widgets" to widgets, "island" to island, "lock" to lock, "room" to room, "isle" to isle, "isles" to isles.sorted().joinToString(",").ifEmpty { "-" }, "side" to side, "top" to top, "size" to size, "look" to look, "closes" to closes, "glassy" to 1, "charge" to 1, "mic" to 1, "far" to far, "full" to full, "stay" to stay, "heavy" to heavy, "bar" to bar, "tone" to barTone)
    companion object {
        fun decode(text: String): ModConfig {
            val v = fields(text); val d = ModConfig()
            return ModConfig(v.one("climate", d.climate), v.one("widgets", d.widgets), v.one("island", d.island), v.one("lock", d.lock), v.on("room", d.room), v.on("isle", d.isle),
                v["isles"]?.split(",")?.mapNotNull { n -> Isle.entries.find { it.name == n } }?.toSet()?.let { if (v["charge"] == null) it + Isle.CHARGE else it }?.let { if (v["mic"] == null) it + Isle.MIC else it } ?: d.isles, v.num("side", d.side, 0..2), v.num("top", d.top, 2..60), v.num("size", d.size, 80..130), if (v["glassy"] == null) d.look else v.num("look", d.look, 0..2), v.num("closes", d.closes, 0..30), v.on("far", d.far), v.on("full", d.full), v.on("stay", d.stay), v.num("heavy", d.heavy, 0..2), v.on("bar", d.bar), v.num("tone", d.barTone, 0..2))
        }
    }
}

enum class LockClock { DIGITAL, STACKED, ANALOG, WORDS, SMALL, GIANT, SPLIT, DUO, FOUR, FLIP, RING, BAR, ARC, DOTS, WEEK, PILL, TALL }
/** What the digits are made of. */
enum class LockInk { SOLID, GLASS, BLEND, LINE }
enum class LockBack { ROOM, NIGHT, MIST, THEME, OWN }
enum class LockPart { WEATHER, BATTERY, MUSIC, BLUETOOTH, CLIMATE, DAY, ALARM }
enum class LockCut { TORCH, CAMERA, MUSIC, CLIMATE, NONE }

/** How the lock screen looks; this part is what a saved theme keeps. */
data class LockLook(val clock: LockClock = LockClock.DIGITAL, val font: String = "Inter", val weight: Int = 300, val size: Int = 100, val ink: Int = -1, /** 0 follows the theme */ val accent: Int = 0,
    /** Nine places, by row and column. */ val place: Int = 1, val back: LockBack = LockBack.THEME,
    /** One of [PAPERS]; empty in looks saved before there were more. */ val wall: String = "", val made: LockInk = LockInk.SOLID, /** Moves the clock down, in dp */ val drop: Int = 0, /** The front of the picture stands before the clock */ val depth: Boolean = true) {
    val paper get() = wall.ifEmpty { if (back == LockBack.OWN) "own" else back.name.lowercase() }
    fun encode() = join("clock" to clock, "font" to font, "weight" to weight, "size" to size, "ink" to ink, "accent" to accent, "place" to place, "back" to back, "wall" to wall, "made" to made, "drop" to drop, "depth" to depth)
    companion object {
        fun decode(text: String): LockLook { val v = fields(text); val d = LockLook()
            return LockLook(v.one("clock", d.clock), v["font"] ?: d.font, v.num("weight", d.weight, 100..900), v.num("size", d.size, 50..160), v["ink"]?.toIntOrNull() ?: d.ink, v["accent"]?.toIntOrNull() ?: d.accent, v.num("place", d.place, 0..8), v.one("back", d.back), v["wall"]?.takeIf { paper(it) != null }.orEmpty(), v.one("made", d.made), v.num("drop", 0, -120..300), v.on("depth", true)) }
    }
}
data class LockConfig(val on: Boolean = false, val look: LockLook = LockLook(), val moves: Boolean = true, /** 0 none, 1 whole, 2 without the words */ val notes: Int = 1,
    val parts: Set<LockPart> = setOf(LockPart.WEATHER, LockPart.BATTERY, LockPart.MUSIC, LockPart.CLIMATE), val left: LockCut = LockCut.TORCH, val right: LockCut = LockCut.CAMERA, val picture: String = "", val saved: List<LockLook> = emptyList(), /** 0 as the launcher, else 1 + [GlassKind] */ val glass: Int = 0,
    /** A reader under the glass of a phone: -1 as Android says, 0 none, 1 there; and how high it lies, in percent of the screen. */ val finger: Int = -1, val fingerAt: Int = 19,
    /** The Live Island while a face is looked for: 0 never, 1 when Android says that the device knows faces, 2 always. */ val face: Int = 1) {
    fun encode() = listOf(join("themed" to 1, "on" to on, "moves" to moves, "notes" to notes, "parts" to parts.sorted().joinToString(",").ifEmpty { "-" }, "left" to left, "right" to right, "glass" to glass, "finger" to finger, "at" to fingerAt, "face" to face), look.encode(), picture).plus(saved.map { it.encode() }).joinToString("\n")
    companion object {
        fun decode(text: String): LockConfig {
            if (text.isEmpty()) return LockConfig()
            val rows = text.split("\n"); val v = fields(rows[0]); val d = LockConfig()
            return LockConfig(v.on("on", d.on), LockLook.decode(rows.getOrElse(1) { "" }).let { if (v["themed"] == null && it.paper == "room") it.copy(back = LockBack.THEME, wall = "") else it }, v.on("moves", d.moves), v.num("notes", d.notes, 0..2), v["parts"]?.split(",")?.mapNotNull { n -> LockPart.entries.find { it.name == n } }?.toSet() ?: d.parts,
                v.one("left", d.left), v.one("right", d.right), rows.getOrElse(2) { "" }, rows.drop(3).filter { it.isNotEmpty() }.take(12).map { LockLook.decode(it) }, v.num("glass", 0, 0..3), v.num("finger", -1, -1..1), v.num("at", 19, 8..38), v.num("face", 1, 0..2))
        }
    }
}
/** How the lock screen of an identity begins. What belongs to the device and not to the looks is taken over from [old]. */
fun lockOf(skin: Skin, old: LockConfig): LockConfig = when (skin) {
    Skin.IOS -> LockConfig(look = LockLook(LockClock.TALL, "Oswald", 300, wall = "liquid", made = LockInk.GLASS), parts = setOf(LockPart.BATTERY, LockPart.ALARM, LockPart.MUSIC))
    Skin.ONEUI -> LockConfig(look = LockLook(LockClock.STACKED, "Montserrat", 600, accent = -1, wall = "one_wave"), parts = setOf(LockPart.BATTERY, LockPart.WEATHER, LockPart.DAY, LockPart.ALARM, LockPart.MUSIC))
    Skin.NOTHING -> LockConfig(look = LockLook(LockClock.DIGITAL, "Playfair Display", 600, accent = -1, wall = "dots"), parts = setOf(LockPart.BATTERY, LockPart.WEATHER, LockPart.CLIMATE, LockPart.MUSIC))
    else -> LockConfig(look = LockLook(wall = "cin_amber"), parts = setOf(LockPart.BATTERY, LockPart.WEATHER, LockPart.DAY, LockPart.CLIMATE, LockPart.MUSIC))
}.device(old)
/** The same looks on the device of [o]. */
fun LockConfig.device(o: LockConfig) = copy(on = o.on, notes = o.notes, picture = picture.ifEmpty { o.picture }, saved = o.saved, finger = o.finger, fingerAt = o.fingerAt, face = o.face)
class LockTheme(private val en: String, private val ms: String, val look: LockLook) { val name get() = say(en, ms) }
private fun look(clock: LockClock, font: String, weight: Int, size: Int, ink: Long, accent: Long, place: Int, wall: String, made: LockInk = LockInk.SOLID, drop: Int = 0) = LockLook(clock, font, weight, size, ink.toInt(), accent.toInt(), place, LockBack.ROOM, wall, made, drop)
val LOCK_THEMES = listOf(LockTheme("Theme colours", "Warna tema", LockLook()), LockTheme("Bedroom", "Bilik", LockLook(back = LockBack.ROOM)), LockTheme("Snow peak", "Puncak salji", look(LockClock.GIANT, "Inter", 700, 100, 0xFFFFFFFF, 0, 1, "peak", drop = 96)), LockTheme("Planet", "Planet", look(LockClock.DIGITAL, "Inter", 500, 150, 0xFFFFFFFF, 0xFFFFB38A, 1, "planet", LockInk.GLASS, 150)),
    LockTheme("Drops", "Titisan", look(LockClock.STACKED, "Poppins", 700, 118, 0xFFFFFFFF, 0xFFFFE6F4, 1, "orbs", LockInk.GLASS, 10)), LockTheme("Pines", "Pokok berkabus", look(LockClock.WEEK, "Oswald", 700, 130, 0xFFFFFFFF, 0xFFFFD08A, 1, "forest", drop = 90)), LockTheme("Dunes", "Bukit pasir", look(LockClock.DIGITAL, "Montserrat", 300, 150, 0xFFFFF6E4, 0xFFFFD08A, 1, "dunes", drop = 130)),
    LockTheme("Silk", "Sutera", look(LockClock.DUO, "Inter", 600, 140, 0xFFFFFFFF, 0xFFFFC9F0, 0, "silk", drop = 120)), LockTheme("Lagoon", "Lagun", look(LockClock.SPLIT, "Quicksand", 700, 90, 0xFFFFFFFF, 0, 4, "ocean", LockInk.GLASS, -20)), LockTheme("Northern lights", "Aurora", look(LockClock.DIGITAL, "Inter", 300, 150, 0xFFEAFFF6, 0xFF5AFFC8, 1, "aurora", LockInk.GLASS, 30)),
    LockTheme("Palms", "Pokok palma", look(LockClock.GIANT, "Montserrat", 700, 92, 0xFFFFF1D6, 0xFFFFD08A, 1, "palms", drop = 70)), LockTheme("Blue hour", "Bandar senja", look(LockClock.GIANT, "Oswald", 500, 120, 0xFFFFFFFF, 0xFFFFC58A, 1, "city", LockInk.BLEND, 10)), LockTheme("Bloom", "Kelopak", look(LockClock.ARC, "Inter", 700, 150, 0xFFFFFFFF, 0xFFB8DCFF, 1, "bloom", LockInk.GLASS, 60)),
    LockTheme("Retro", "Retro", look(LockClock.DOTS, "Orbitron", 700, 86, 0xFFFFFFFF, 0xFF56C8FF, 1, "retro", drop = -24)), LockTheme("Full moon", "Bulan penuh", look(LockClock.PILL, "Inter", 500, 110, 0xFFFFFFFF, 0xFFFFE6A8, 7, "moon", drop = -40)), LockTheme("Rose", "Mawar", look(LockClock.WORDS, "Playfair Display", 400, 92, 0xFF5A1F3A, 0xFFA03060, 0, "rose", drop = 30)),
    LockTheme("Graphite", "Grafit", look(LockClock.RING, "Inter", 300, 100, 0xFFFFFFFF, 0, 4, "graphite", drop = -30)), LockTheme("Night", "Malam", LockLook(LockClock.WORDS, "Cormorant Garamond", 400, 100, 0xFFFFF3D6.toInt(), 0xFFFFD08A.toInt(), 3, LockBack.NIGHT)), LockTheme("Mist", "Kabus", LockLook(LockClock.FOUR, "Bebas Neue", 400, 100, -1, 0xFFFFD08A.toInt(), 3, LockBack.MIST)),
    LockTheme("Colours", "Warna", LockLook(LockClock.ANALOG, "Montserrat", 300, 100, -1, 0, 4, LockBack.THEME)))

// ---- Time in words, to the nearest five minutes ----

private val NUMBERS = "twelve one two three four five six seven eight nine ten eleven".split(" ")
private val ANGKA = "dua belas,satu,dua,tiga,empat,lima,enam,tujuh,lapan,sembilan,sepuluh,sebelas".split(",")
fun spokenTime(hour: Int, minute: Int, malay: Boolean): String {
    val near = (minute + 2) / 5 * 5
    if (malay) { val h = ANGKA[(hour + near / 60) % 12]
        return "Pukul $h" + when (near % 60) { 0 -> ""; 5 -> " lima minit"; 10 -> " sepuluh minit"; 15 -> " suku"; 20 -> " dua puluh minit"; 25 -> " dua puluh lima minit"; 30 -> " setengah"; 35 -> " tiga puluh lima minit"; 40 -> " empat puluh minit"; 45 -> " tiga suku"; 50 -> " lima puluh minit"; else -> " lima puluh lima minit" } }
    val h = NUMBERS[(hour + if (near > 30) 1 else 0) % 12]
    return "It is " + when (near % 60) { 0 -> "$h o'clock"; 5 -> "five past $h"; 10 -> "ten past $h"; 15 -> "quarter past $h"; 20 -> "twenty past $h"; 25 -> "twenty-five past $h"; 30 -> "half past $h"; 35 -> "twenty-five to $h"; 40 -> "twenty to $h"; 45 -> "quarter to $h"; 50 -> "ten to $h"; else -> "five to $h" }
}

// ---- Look of a widget ----

enum class Fill { SOLID, GLASS, BLEND, PICTURE, NONE }
/** Colours are ARGB; 0 follows the theme. */
data class Own(val design: String, val look: String, val font: String, val weight: Int, val fill: Fill, val back: Int, val back2: Int, val clear: Int, val ink: Int, val accent: Int, val corner: Int, val border: Int, val size: Int = 100, val align: Int = 0) {
    fun encode() = join("d" to design, "l" to look, "f" to font, "w" to weight, "k" to fill, "b" to back, "c" to back2, "o" to clear, "i" to ink, "a" to accent, "r" to corner, "e" to border, "z" to size, "g" to align)
    companion object {
        fun decode(text: String): Own? {
            val v = fields(text); val d = v["d"]?.takeIf { it in DESIGNS } ?: return null; val o = style(v["l"].orEmpty(), d)
            return Own(d, o.look, v["f"] ?: o.font, v.num("w", o.weight, 100..900), v.one("k", o.fill), v["b"]?.toIntOrNull() ?: o.back, v["c"]?.toIntOrNull() ?: o.back2, v.num("o", o.clear, 10..100), v["i"]?.toIntOrNull() ?: o.ink, v["a"]?.toIntOrNull() ?: o.accent,
                v.num("r", o.corner, 0..60), v.num("e", o.border, 0..2), v.num("z", 100, 60..150), v.num("g", o.align, 0..2))
        }
    }
}
/** [type] says which data a design shows, [sizes]: 0 small, 1 wide, 2 large, 3 tall; the first is the usual one. [look] is the style it comes in. */
class Design(val type: String, val group: String, val en: String, val ms: String, val sizes: List<Int>, val look: String)
val GROUPS = listOf("Clock" to "Jam", "Weather" to "Cuaca", "Calendar" to "Kalendar", "Battery" to "Bateri", "Music" to "Muzik", "Tools" to "Alatan")
val DESIGNS: Map<String, Design> = linkedMapOf(
    "digital" to Design("clock", "Clock", "Digital", "Digital", listOf(1, 0, 2), "glass"), "stack" to Design("clock", "Clock", "Stacked", "Bertingkat", listOf(0, 3, 2), "clear"), "flip" to Design("clock", "Clock", "Flip", "Kad", listOf(1), "ios"),
    "analog" to Design("clock", "Clock", "Analog", "Analog", listOf(0, 2), "mini"), "second" to Design("clock", "Clock", "Seconds", "Saat", listOf(0, 2), "noth"), "world" to Design("clock", "Clock", "World", "Dunia", listOf(1, 2), "room"), "words" to Design("clock", "Clock", "In words", "Perkataan", listOf(1, 2), "edit"),
    "now" to Design("weather", "Weather", "Now", "Sekarang", listOf(0, 1), "ios"), "hours" to Design("weather", "Weather", "Hours", "Ikut jam", listOf(1), "glass"), "five" to Design("weather", "Weather", "Five days", "Lima hari", listOf(2), "sam"), "path" to Design("weather", "Weather", "Sun path", "Laluan matahari", listOf(1), "grad"),
    "tile" to Design("calendar", "Calendar", "Day", "Hari", listOf(0), "edit"), "month" to Design("calendar", "Calendar", "Month", "Bulan", listOf(2), "mini"), "week" to Design("calendar", "Calendar", "Week", "Minggu", listOf(1), "pixel"), "plan" to Design("calendar", "Calendar", "Agenda", "Agenda", listOf(1, 2), "room"),
    "ring" to Design("battery", "Battery", "Ring", "Gelang", listOf(0), "noth"), "liquid" to Design("battery", "Battery", "Liquid", "Cecair", listOf(0, 3), "grad"), "cells" to Design("battery", "Battery", "Cells", "Sel", listOf(1, 0), "lcd"), "devs" to Design("battery", "Battery", "Devices", "Peranti", listOf(1, 2), "glass"),
    "player" to Design("music", "Music", "Player", "Pemain", listOf(1), "glass"), "vinyl" to Design("music", "Music", "Vinyl", "Piring hitam", listOf(1, 2), "room"), "cover" to Design("music", "Music", "Cover", "Kulit album", listOf(0, 2), "clear"), "lyric" to Design("music", "Music", "Lyrics", "Lirik", listOf(1, 2), "neon"),
    "todo" to Design("todo", "Tools", "To-do", "Tugasan", listOf(1, 2), "paper"), "timer" to Design("timer", "Tools", "Focus timer", "Pemasa fokus", listOf(0, 1), "ios"), "disk" to Design("storage", "Tools", "Storage", "Storan", listOf(1, 0), "sam"), "quick" to Design("toggles", "Tools", "Quick switches", "Suis pantas", listOf(1, 0), "pixel"),
    "photo" to Design("photo", "Tools", "Photo", "Gambar", listOf(2, 0, 1, 3), "clear"), "count" to Design("count", "Tools", "Countdown", "Kira detik", listOf(0, 1), "neon"), "note" to Design("note", "Tools", "Note", "Nota", listOf(0, 1, 2), "paper"), "air" to Design("air", "Tools", "Aircond", "Aircond", listOf(1, 0), "mini"))

class LookKind(val name: String, val font: String, val weight: Int, val fill: Fill, val back: Long, val clear: Int, val ink: Long, val accent: Long, val corner: Int, val border: Int, val back2: Long = 0xFF8A5BD0)
private const val W = 0xFFFFFFFF
val LOOKS: Map<String, LookKind> = linkedMapOf("glass" to LookKind("Glass", "Inter", 500, Fill.GLASS, 0, 66, 0, 0, 30, 1), "clear" to LookKind("Clear", "Montserrat", 300, Fill.NONE, 0, 100, 0, 0, 0, 0), "ios" to LookKind("iOS", "Inter", 600, Fill.SOLID, 0xFF1C1C1E, 96, W, 0xFFFF7A70, 26, 0),
    "pixel" to LookKind("Pixel", "Poppins", 500, Fill.SOLID, 0xFFDBE6FB, 100, 0xFF14223F, 0xFF3A62C4, 44, 0), "sam" to LookKind("Samsung", "Quicksand", 700, Fill.BLEND, 0xFF3C61C9, 96, W, 0xFFFFE08A, 30, 0), "noth" to LookKind("Nothing", "Doto", 800, Fill.SOLID, 0xFF0A0A0A, 100, W, 0xFFFF4A45, 28, 0),
    "mini" to LookKind("Minimal", "Inter", 300, Fill.SOLID, 0xFFF4F2ED, 100, 0xFF1C1D21, 0xFFA65236, 18, 0), "paper" to LookKind("Paper", "Caveat", 700, Fill.SOLID, 0xFFF7EDD7, 100, 0xFF3A2D20, 0xFFA8452A, 8, 0), "lcd" to LookKind("LCD", "VT323", 400, Fill.SOLID, 0xFFB9C6A3, 100, 0xFF1B2215, 0xFF1B2215, 16, 0),
    "neon" to LookKind("Neon", "Orbitron", 700, Fill.SOLID, 0xFF0B0716, 94, 0xFFF6ECFF, 0xFFFF5FD6, 22, 2), "edit" to LookKind("Editorial", "Playfair Display", 700, Fill.SOLID, 0xFFECE3D5, 100, 0xFF191411, 0xFFA2331E, 3, 0), "grad" to LookKind("Gradient", "Quicksand", 700, Fill.BLEND, 0xFF3B2A78, 97, W, 0xFFFFE3A0, 36, 0, 0xFFCF5F7E),
    "room" to LookKind("Bedroom", "Cormorant Garamond", 600, Fill.SOLID, 0xFF43372F, 90, 0xFFFFF6EA, 0xFFF0BD85, 26, 1))
/** A design in one of the styles, as it is before the person changes it. */
fun style(look: String, design: String): Own { val id = look.takeIf { it in LOOKS } ?: DESIGNS.getValue(design).look; val k = LOOKS.getValue(id)
    return Own(design, id, k.font, k.weight, k.fill, k.back.toInt(), k.back2.toInt(), k.clear, k.ink.toInt(), k.accent.toInt(), k.corner, k.border, 100, if (design in setOf("tile", "ring", "now")) 1 else 0) }

/** Fonts the launcher brings along, with how large each has to be drawn to look equally large. */
val FONT_SIZE = linkedMapOf("Inter" to 1f, "Poppins" to .93f, "Montserrat" to .9f, "Quicksand" to .98f, "Oswald" to 1.08f, "Bebas Neue" to 1.18f, "Playfair Display" to .95f, "Cormorant Garamond" to 1.12f, "Space Mono" to .83f, "VT323" to 1.26f, "Orbitron" to .72f, "Doto" to .88f, "Caveat" to 1.14f)
