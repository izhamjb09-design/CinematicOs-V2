package com.cinematic.os

/* Pure performance rules, testable on a computer. */

enum class PerfMode { CINEMATIC, BALANCED, LITE }
enum class AnimLevel { HIGH, MEDIUM, LOW }
enum class SaverChoice { OFF, ON, AUTO }

/** [anim] null follows the profile. The default keeps the original look. */
data class PerfConfig(val mode: PerfMode = PerfMode.CINEMATIC, val anim: AnimLevel? = null, val saver: SaverChoice = SaverChoice.AUTO) {
    fun encode() = "${mode.name};${anim?.name.orEmpty()};${saver.name}"

    companion object {
        fun decode(text: String): PerfConfig {
            val p = text.split(";")
            return PerfConfig(
                PerfMode.entries.find { it.name == p.getOrNull(0) } ?: PerfMode.CINEMATIC,
                AnimLevel.entries.find { it.name == p.getOrNull(1) },
                SaverChoice.entries.find { it.name == p.getOrNull(2) } ?: SaverChoice.AUTO)
        }
    }
}

/** What the screens actually do, after profile, battery and accessibility settings. */
data class PerfState(val level: AnimLevel = AnimLevel.HIGH, val saving: Boolean = false, val reducedMotion: Boolean = false, val covered: Boolean = false) {
    /** Background scenery keeps moving only when it is visible and allowed. */
    val moving get() = level != AnimLevel.LOW && !reducedMotion && !covered
    val endlessEffects get() = level == AnimLevel.HIGH && !reducedMotion && !covered
    val particles get() = level == AnimLevel.HIGH && !reducedMotion
    val touchEffects get() = level != AnimLevel.LOW && !reducedMotion
    val shadows get() = level != AnimLevel.LOW
    val particleShare get() = when (level) { AnimLevel.HIGH -> 1f; AnimLevel.MEDIUM -> .5f; AnimLevel.LOW -> .25f }
    val frameMillis get() = if (level == AnimLevel.HIGH) 33L else 66L
    /** How much longer widgets wait between updates. */
    val updateFactor get() = if (saving) 3 else 1
}

fun resolvePerf(c: PerfConfig, reducedMotion: Boolean, battery: Int, charging: Boolean, powerSave: Boolean, covered: Boolean = false): PerfState {
    val saving = when (c.saver) {
        SaverChoice.ON -> true
        SaverChoice.OFF -> false
        SaverChoice.AUTO -> powerSave || (!charging && battery in 0..20)
    }
    val profile = when (c.mode) { PerfMode.CINEMATIC -> AnimLevel.HIGH; PerfMode.BALANCED -> AnimLevel.MEDIUM; PerfMode.LITE -> AnimLevel.LOW }
    val wanted = if (c.mode == PerfMode.LITE) AnimLevel.LOW else c.anim ?: profile
    return PerfState(if (saving) AnimLevel.LOW else wanted, saving, reducedMotion, covered)
}

data class FrameSummary(val count: Int, val medianMs: Double, val slowPercent: Int)

/** [millis] are measured render durations of frames that were really drawn. */
fun summariseFrames(millis: List<Double>, budgetMs: Double): FrameSummary? {
    if (millis.size < 30) return null
    val sorted = millis.sorted()
    return FrameSummary(sorted.size, sorted[sorted.size / 2], sorted.count { it > budgetMs } * 100 / sorted.size)
}
