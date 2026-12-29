package com.cinematic.os

/*
 * The rules of the Smart Performance Engine. No Android code here, so every rule can be checked on an ordinary computer.
 * What the person chose is never overwritten: battery, memory and rest only lower it for as long as they last.
 */

/** [CINEMATIC] is Smooth and [LITE] the Battery Saver profile; the names are older than the engine and stay, so saved settings keep working. */
enum class PerfMode { CINEMATIC, BALANCED, LITE, CUSTOM }
enum class AnimLevel { HIGH, MEDIUM, LOW }
enum class SaverChoice { OFF, ON, AUTO }

/** How much the battery asks for: [SAVE] at the first threshold, [STRONG] at the second. */
enum class BatteryStep { NONE, SAVE, STRONG }
/** Memory as Android reports it. [LOW]: free what is not in use. [CRITICAL]: also stop moving scenery. */
enum class MemStep { OK, LOW, CRITICAL }

data class PerfConfig(
    val mode: PerfMode = PerfMode.CINEMATIC, val anim: AnimLevel? = null, val saver: SaverChoice = SaverChoice.AUTO,
    /** The main switch, and one for each engine. */
    val auto: Boolean = true, val ram: Boolean = true, val battery: Boolean = true, val rate: Boolean = true, val idle: Boolean = true,
    /** 0 is Auto; otherwise the wanted refresh rate. */
    val hz: Int = 0,
    val low: Int = 30, val strong: Int = 15, val strongOn: Boolean = true,
    /** While charging: back to the chosen profile, or go on saving. */
    val chargeFree: Boolean = true,
    /** Whether saving also takes away blur and effects, or only slows the updates. */
    val visual: Boolean = true,
    /** A short message when the engine freed memory or changed the profile. */
    val tell: Boolean = false,
    // The Custom profile
    /** 0 off, 1 light, 2 medium, 3 strong. */
    val blur: Int = 2,
    val glass: Boolean = true,
    /** Waiting time of widgets and of wallpaper movement: 0 often, 1 normal, 2 seldom. */
    val widgets: Int = 1, val wall: Int = 1,
    val background: Boolean = true
) {
    fun encode() = "${mode.name};${anim?.name.orEmpty()};${saver.name};" + listOf("auto" to auto.bit, "ram" to ram.bit, "bat" to battery.bit, "rate" to rate.bit, "idle" to idle.bit, "hz" to hz, "low" to low, "strong" to strong, "son" to strongOn.bit,
        "free" to chargeFree.bit, "vis" to visual.bit, "tell" to tell.bit, "blur" to blur, "glass" to glass.bit, "wid" to widgets, "wall" to wall, "bg" to background.bit).joinToString(",") { "${it.first}=${it.second}" }

    companion object {
        private val Boolean.bit get() = if (this) 1 else 0
        /** Reads older settings as well; what they do not hold gets its default, and bad values are put right. */
        fun decode(text: String): PerfConfig {
            val p = text.split(";"); val d = PerfConfig()
            val v = p.getOrNull(3).orEmpty().split(",").mapNotNull { x -> x.split("=").takeIf { it.size == 2 }?.let { it[0] to it[1].toIntOrNull() } }.toMap()
            fun on(k: String, other: Boolean) = when (v[k]) { 1 -> true; 0 -> false; else -> other }
            fun num(k: String, other: Int, range: IntRange) = v[k]?.coerceIn(range) ?: other
            val low = num("low", d.low, 10..60)
            return PerfConfig(PerfMode.entries.find { it.name == p.getOrNull(0) } ?: d.mode, AnimLevel.entries.find { it.name == p.getOrNull(1) }, SaverChoice.entries.find { it.name == p.getOrNull(2) } ?: d.saver,
                on("auto", d.auto), on("ram", d.ram), on("bat", d.battery), on("rate", d.rate), on("idle", d.idle), v["hz"]?.takeIf { it in HZ } ?: 0, low, num("strong", d.strong, 5..30).coerceAtMost(low - 5), on("son", d.strongOn),
                on("free", d.chargeFree), on("vis", d.visual), on("tell", d.tell), num("blur", d.blur, 0..3), on("glass", d.glass), num("wid", d.widgets, 0..2), num("wall", d.wall, 0..2), on("bg", d.background))
        }
    }
}
val HZ = listOf(0, 60, 90, 120)

/** What the tablet reports right now. */
data class PerfSigns(val battery: Int = -1, val charging: Boolean = false, val powerSave: Boolean = false, val memory: MemStep = MemStep.OK, val reducedMotion: Boolean = false, val covered: Boolean = false, val resting: Boolean = false)

/** What the screens actually do, after profile, battery, memory and accessibility settings. */
data class PerfState(val level: AnimLevel = AnimLevel.HIGH, val saving: Boolean = false, val reducedMotion: Boolean = false, val covered: Boolean = false, val step: BatteryStep = BatteryStep.NONE, val memory: MemStep = MemStep.OK,
    /** Most blur allowed now, and whether glass may be drawn with it. */
    val blur: Int = 3, val glass: Boolean = true,
    /** How much longer widgets wait between updates, and pictures of moving scenery. */
    val updateFactor: Int = 1, val wallFactor: Int = 1,
    /** Updates the person did not ask for, such as new posters. */
    val background: Boolean = true) {
    /** Background scenery keeps moving only when it is visible and allowed. */
    val moving get() = level != AnimLevel.LOW && !reducedMotion && !covered && memory != MemStep.CRITICAL
    val endlessEffects get() = level == AnimLevel.HIGH && !reducedMotion && !covered && memory == MemStep.OK
    val particles get() = level == AnimLevel.HIGH && !reducedMotion && memory == MemStep.OK
    val touchEffects get() = level != AnimLevel.LOW && !reducedMotion
    val shadows get() = level != AnimLevel.LOW
    val particleShare get() = when (level) { AnimLevel.HIGH -> 1f; AnimLevel.MEDIUM -> .5f; AnimLevel.LOW -> .25f }
    val frameMillis get() = (if (level == AnimLevel.HIGH) 33L else 66L) * wallFactor
}

/** Which step of saving the battery calls for. [before] keeps the step until the charge is two percent above its threshold, so it does not switch to and fro. */
fun batteryStep(c: PerfConfig, s: PerfSigns, before: BatteryStep = BatteryStep.NONE): BatteryStep {
    if (c.saver == SaverChoice.ON) return if (c.strongOn && s.battery in 0..c.strong && !(s.charging && c.chargeFree)) BatteryStep.STRONG else BatteryStep.SAVE
    if (c.saver == SaverChoice.OFF || !c.auto || !c.battery) return BatteryStep.NONE
    if (s.charging && c.chargeFree) return BatteryStep.NONE
    fun under(at: Int, held: Boolean) = s.battery in 0..(at + if (held) 2 else 0)
    return when {
        c.strongOn && under(c.strong, before == BatteryStep.STRONG) -> BatteryStep.STRONG
        under(c.low, before != BatteryStep.NONE) || s.powerSave -> BatteryStep.SAVE
        else -> BatteryStep.NONE
    }
}

fun resolvePerf(c: PerfConfig, s: PerfSigns, step: BatteryStep = batteryStep(c, s)): PerfState {
    val profile = when (c.mode) { PerfMode.CINEMATIC -> AnimLevel.HIGH; PerfMode.BALANCED -> AnimLevel.MEDIUM; PerfMode.LITE -> AnimLevel.LOW; PerfMode.CUSTOM -> c.anim ?: AnimLevel.HIGH }
    val wanted = if (c.mode == PerfMode.LITE) AnimLevel.LOW else c.anim ?: profile
    val custom = c.mode == PerfMode.CUSTOM
    val lite = c.mode == PerfMode.LITE
    val memory = if (c.auto && c.ram) s.memory else MemStep.OK
    val calm = step != BatteryStep.NONE && c.visual
    val level = when { step == BatteryStep.STRONG -> AnimLevel.LOW; calm -> AnimLevel.LOW; memory == MemStep.CRITICAL -> AnimLevel.LOW; else -> wanted }
    val often = if (custom) listOf(1, 1, 3)[c.widgets] else if (lite) 3 else 1
    val drift = if (custom) listOf(1, 1, 2)[c.wall] else 1
    return PerfState(level, step != BatteryStep.NONE, s.reducedMotion, s.covered, step, memory,
        when { calm || step == BatteryStep.STRONG || lite || memory == MemStep.CRITICAL -> 0; custom -> c.blur; c.mode == PerfMode.BALANCED -> 2; else -> 3 },
        !(calm || step == BatteryStep.STRONG || lite || memory == MemStep.CRITICAL) && (!custom || c.glass),
        maxOf(often, when (step) { BatteryStep.NONE -> 1; BatteryStep.SAVE -> 3; BatteryStep.STRONG -> 6 }), if (step == BatteryStep.NONE) drift else 2,
        (!custom || c.background) && !lite && step == BatteryStep.NONE && memory == MemStep.OK)
}

// ---- Refresh rate ----

/** What is asked of the screen. [hz] 0 leaves the choice to the tablet. */
data class RateWish(val hz: Int, val why: Why) { enum class Why { CHOSEN, TOUCH, REST, SAVER, MODE, LEFT_ALONE, UNSUPPORTED } }

/**
 * The rate to ask for. Auto asks for the highest one while the launcher is in use and hands the choice back to the tablet when nobody touches it, so the tablet's own
 * adaptive control goes on working. A chosen rate the screen does not have becomes the next lower one it has.
 */
fun wishRate(c: PerfConfig, p: PerfState, rates: List<Int>, resting: Boolean): RateWish {
    val best = rates.maxOrNull() ?: return RateWish(0, RateWish.Why.UNSUPPORTED)
    fun at(wanted: Int) = rates.filter { it <= wanted + 1 }.maxOrNull() ?: rates.min()
    if (p.step != BatteryStep.NONE) return RateWish(at(60), RateWish.Why.SAVER)
    if (c.hz > 0) return RateWish(at(c.hz), if (rates.any { it in c.hz - 1..c.hz + 1 }) RateWish.Why.CHOSEN else RateWish.Why.UNSUPPORTED)
    if (c.mode == PerfMode.LITE) return RateWish(at(60), RateWish.Why.MODE)
    if (!c.auto || !c.rate) return RateWish(0, RateWish.Why.LEFT_ALONE)
    if (resting) return RateWish(0, RateWish.Why.REST)
    return if (c.mode == PerfMode.BALANCED && best > 90 && rates.any { it in 89..91 }) RateWish(at(90), RateWish.Why.MODE) else RateWish(best, RateWish.Why.TOUCH)
}

// ---- Memory ----

/** Android's own report turned into a step. [free] and [limit]: bytes free on the tablet and the limit below which Android starts closing apps. */
fun memStep(low: Boolean, free: Long, limit: Long, heapUsed: Long, heapMax: Long): MemStep = when {
    low || heapMax > 0 && heapUsed > heapMax * .92 -> MemStep.CRITICAL
    limit > 0 && free < limit * 3 / 2 || heapMax > 0 && heapUsed > heapMax * .8 -> MemStep.LOW
    else -> MemStep.OK
}

data class FrameSummary(val count: Int, val medianMs: Double, val slowPercent: Int)

/** [millis] are measured render durations of frames that were really drawn. */
fun summariseFrames(millis: List<Double>, budgetMs: Double): FrameSummary? {
    if (millis.size < 30) return null
    val sorted = millis.sorted()
    return FrameSummary(sorted.size, sorted[sorted.size / 2], sorted.count { it > budgetMs } * 100 / sorted.size)
}
