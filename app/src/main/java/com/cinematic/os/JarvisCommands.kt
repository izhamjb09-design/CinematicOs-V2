package com.cinematic.os

/** Small deterministic command set. Unknown phrases never become actions. */
sealed interface JarvisCommand {
    data class OpenApp(val query: String) : JarvisCommand
    data class OpenPage(val page: String) : JarvisCommand
    data object ControlCenter : JarvisCommand
    data object Notifications : JarvisCommand
    data object Settings : JarvisCommand
    data object VolumeUp : JarvisCommand
    data object VolumeDown : JarvisCommand
    data object Mute : JarvisCommand
    data class VolumePercent(val percent: Int) : JarvisCommand
    data object Help : JarvisCommand
    data object Cancel : JarvisCommand
    data object Unknown : JarvisCommand
}

private fun normalizeJarvis(text: String) = text.lowercase()
    .replace(Regex("[^\\p{L}\\p{N}% ]"), " ")
    .replace(Regex("\\s+"), " ")
    .trim()

/** Malay, English and common colloquial aliases for actions that the launcher can safely perform. */
fun parseJarvisCommand(input: String): JarvisCommand {
    val text = normalizeJarvis(input)
    if (text.isBlank()) return JarvisCommand.Unknown
    if (text in setOf("cancel", "stop", "batal", "berhenti", "tak jadi", "x jadi")) return JarvisCommand.Cancel
    if (text in setOf("help", "bantuan", "apa boleh buat", "arahan", "senarai arahan")) return JarvisCommand.Help
    if (text in setOf("control center", "control centre", "pusat kawalan", "buka control center", "buka pusat kawalan", "show control center", "open control centre", "open control center")) return JarvisCommand.ControlCenter
    if (text in setOf("notifications", "notification", "notifikasi", "buka notifikasi", "buka notification", "panel notifikasi", "open notifications", "show notifications")) return JarvisCommand.Notifications
    if (text in setOf("settings", "setting", "tetapan", "buka tetapan", "buka settings", "open settings")) return JarvisCommand.Settings
    if (text in setOf("volume up", "increase volume", "kuatkan suara", "kuatkan bunyi", "naikkan volume", "besarkan suara")) return JarvisCommand.VolumeUp
    if (text in setOf("volume down", "decrease volume", "perlahankan suara", "perlahankan bunyi", "turunkan volume", "kecilkan suara")) return JarvisCommand.VolumeDown
    if (text in setOf("mute", "silence", "senyap", "senyapkan", "senyapkan suara", "mute volume")) return JarvisCommand.Mute
    Regex("(?:set )?(?:volume|suara|bunyi) (?:to )?(\\d{1,3}) ?%").matchEntire(text)?.let {
        return JarvisCommand.VolumePercent(it.groupValues[1].toInt().coerceIn(0, 100))
    }

    val aliases = mapOf(
        "utama" to "Home", "home" to "Home", "laman utama" to "Home",
        "filem" to "Movies", "movies" to "Movies", "movie" to "Movies",
        "kanak kanak" to "Kids", "kids" to "Kids",
        "muzik" to "Music", "music" to "Music",
        "permainan" to "Gaming", "gaming" to "Gaming", "games" to "Gaming",
        "aplikasi" to "Apps", "apps" to "Apps"
    )
    val pagePhrase = text.removePrefix("buka ").removePrefix("open ").removePrefix("pergi ke ").removePrefix("go to ").trim()
    aliases[pagePhrase]?.let { return JarvisCommand.OpenPage(it) }
    val appPhrase = listOf("buka ", "open ", "launch ", "jalankan ", "start ").firstOrNull { text.startsWith(it) }
        ?.let { text.removePrefix(it).trim() }
    if (!appPhrase.isNullOrBlank()) return JarvisCommand.OpenApp(appPhrase)
    return JarvisCommand.Unknown
}
