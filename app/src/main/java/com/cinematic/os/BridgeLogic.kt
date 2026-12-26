package com.cinematic.os

import java.net.URLDecoder
import java.net.URLEncoder

/*
 * The decisions behind VirtualAppBridge, without any Android code, so they can be checked on an ordinary computer.
 * What other apps really allow:
 *  - GBox and GSpace run their apps inside themselves. Android sees one package, GBox or GSpace, and nothing of what is inside.
 *  - What they do offer is "Create shortcut", Android's own pinned shortcut. It carries a name, a picture and a way to start the app.
 *  - The intent in a shortcut is hidden from launchers on purpose. So the only signs of which app it is are its name and its id.
 */

/** Where an app really lives. Shown only on the settings and test pages, never on an icon. */
enum class Place(val label: String) { NATIVE("Android"), GBOX("GBox"), GSPACE("GSpace"), OTHER("Shortcut") }

const val GBOX = "com.gbox.android"
const val GSPACE = "com.gspace.android"
const val YT_KIDS = "com.google.android.apps.youtube.kids"
const val YT_MUSIC = "com.google.android.apps.youtube.music"
private const val MARK = "shortcut:"

private fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

/** GBox or GSpace, by package, or by its exact name for an edition with another package. Anything else is null. */
fun containerOf(pkg: String, name: String): Place? = when {
    // Helper packages of the same maker, such as a 32-bit part, begin with the same name
    pkg == GBOX || pkg.startsWith("com.gbox.") -> Place.GBOX
    pkg == GSPACE || pkg.startsWith("com.gspace.") -> Place.GSPACE
    plain(name) == "gbox" -> Place.GBOX
    plain(name) == "gspace" -> Place.GSPACE
    else -> null
}

// ---- One name for every entry. Apps of Android keep their package; a shortcut gets its owner and its id. ----

fun isShortcut(key: String) = key.startsWith(MARK)
/** The id is written so that it never holds a comma or a slash, because lists of apps are saved with commas. */
fun shortcutKey(owner: String, id: String) = "$MARK$owner/" + URLEncoder.encode(id, "UTF-8")
/** The package Android knows: the container for a shortcut, the app itself otherwise. Media sessions and notifications come under this name. */
fun ownerOf(key: String) = if (isShortcut(key)) key.removePrefix(MARK).substringBefore('/') else key
fun shortcutId(key: String): String = runCatching { URLDecoder.decode(key.substringAfter('/'), "UTF-8") }.getOrDefault("")

/**
 * How an entry reached the launcher. Every way is one Android or its launchers have always offered to other apps:
 *  PINNED  Android's own request, kept by Android itself
 *  MENU    an entry of the app's long-press menu
 *  LEGACY  the answer of an older shortcut picker, which carries the name, the picture and the intent. The launcher keeps it itself.
 *          The old broadcast INSTALL_SHORTCUT is not a way any more: Android 8 and later throw it away before any launcher sees it.
 *  ENTRY   one more launcher icon that the same package shows
 */
enum class Way { PINNED, MENU, LEGACY, ENTRY }
private const val LEGACY_ID = "\u0001i:"
private const val ENTRY_ID = "\u0001a:"
fun legacyId(sum: String) = LEGACY_ID + sum
fun entryId(activity: String) = ENTRY_ID + activity
fun entryActivity(id: String) = id.removePrefix(ENTRY_ID)
/** Null for the shortcuts Android keeps: whether those are PINNED or MENU is only known from Android. */
fun ownWay(id: String): Way? = when { id.startsWith(LEGACY_ID) -> Way.LEGACY; id.startsWith(ENTRY_ID) -> Way.ENTRY; else -> null }

/** What an old-style shortcut wants to open. Only plain starts of another app's screen are taken. */
enum class Refusal { NONE, NO_TARGET, OWN_APP, CALL }
fun refusal(action: String?, target: String?, self: String) = when {
    action == "android.intent.action.CALL" || action.orEmpty().startsWith("android.intent.action.CALL_") -> Refusal.CALL
    target == null -> Refusal.NO_TARGET
    target == self -> Refusal.OWN_APP
    else -> Refusal.NONE
}

/** An accepted shortcut stays although Android does not list it, until Android has listed it once. After that, missing means removed. */
fun staysWithoutAndroid(listedOnce: Boolean) = !listedOnce

// ---- Which app is behind a shortcut ----

private val byName = mapOf("youtubekids" to YT_KIDS, "ytkids" to YT_KIDS, "youtubemusic" to YT_MUSIC, "ytmusic" to YT_MUSIC, "youtube" to "com.google.android.youtube",
    "netflix" to "com.netflix.mediaclient", "disney" to "com.disney.disneyplus", "disneyplus" to "com.disney.disneyplus", "primevideo" to "com.amazon.avod.thirdpartyclient", "viu" to "com.vuclip.viu",
    "iqiyi" to "com.iqiyi.i18n", "spotify" to "com.spotify.music", "joox" to "com.tencent.ibg.joox", "applemusic" to "com.apple.android.music", "soundcloud" to "com.soundcloud.android")
private val packages = byName.values.distinct().sortedByDescending { it.length }

/**
 * The app a container's shortcut stands for, or "" when that is not certain. A package name inside the id counts first, then the exact name.
 * Only for GBox and GSpace: a browser can also make a shortcut called "YouTube Kids", and that one is a website.
 */
fun appBehind(id: String, name: String): String {
    packages.firstOrNull { p -> val at = id.indexOf(p); at >= 0 && id.getOrNull(at + p.length).let { it == null || !it.isLetter() && it != '.' } && id.getOrNull(at - 1).let { it == null || !it.isLetterOrDigit() && it != '.' } }?.let { return it }
    val word = plain(name)
    // Second copies are often called "YouTube Kids 2"
    return byName[word] ?: byName[word.trimEnd { it.isDigit() }].orEmpty()
}

/** Pinned ones were asked for by the person and always count. Others of the same container only when nothing pinned has that name. */
fun <T> oncePerApp(all: List<T>, pinned: (T) -> Boolean, owner: (T) -> String, name: (T) -> String, id: (T) -> String): List<T> {
    val kept = all.filter(pinned).distinctBy { owner(it) to id(it) }
    val names = kept.map { owner(it) to plain(name(it)) }.toSet()
    return kept + all.filter { !pinned(it) && (owner(it) to plain(name(it))) !in names }.distinctBy { owner(it) to plain(name(it)) }
}

// ---- Results of the test page. Nothing counts as supported unless this very tablet has shown it. ----

enum class Grade { SUPPORTED, PARTLY, NOT_SUPPORTED, NOT_TESTED }

/** [opened]: null when never tried, true when its window really covered the launcher, false when it failed. [searched]: the launcher was allowed to look. */
fun gradeApp(found: Boolean, opened: Boolean?, container: Boolean, searched: Boolean) = when {
    found && opened == true -> Grade.SUPPORTED
    found && opened == false -> Grade.NOT_SUPPORTED
    found -> Grade.PARTLY
    container -> Grade.NOT_TESTED // A missing shortcut says nothing about what is inside the container
    searched -> Grade.NOT_SUPPORTED
    else -> Grade.NOT_TESTED
}
/** A container shows only what the person makes a shortcut for, so this never reaches "supported". */
fun gradeFinding(container: Boolean, home: Boolean, shortcuts: Int) = if (container && home && shortcuts > 0) Grade.PARTLY else Grade.NOT_TESTED
/** Whether other apps' requests reach this launcher. [passed]: result of the launcher's own test request, null when never tried. */
fun gradeWay(home: Boolean, passed: Boolean?, received: Boolean) = when {
    received || passed == true -> Grade.SUPPORTED
    passed == false -> Grade.NOT_SUPPORTED
    else -> Grade.NOT_TESTED
}
fun gradeStart(results: List<Boolean>) = when {
    results.isEmpty() -> Grade.NOT_TESTED
    results.all { it } -> Grade.SUPPORTED
    results.any { it } -> Grade.PARTLY
    else -> Grade.NOT_SUPPORTED
}

val MEDIA_PARTS = listOf("title", "artist", "art", "length", "position", "play", "next", "prev")
/** [parts] are the ones really received. Null means that nothing was ever received; [loud] that sound plays now without anyone reporting it. */
fun gradeMedia(allowed: Boolean, parts: Set<String>?, loud: Boolean) = when {
    !allowed -> Grade.NOT_TESTED
    parts == null -> if (loud) Grade.NOT_SUPPORTED else Grade.NOT_TESTED
    MEDIA_PARTS.all { it in parts } -> Grade.SUPPORTED
    parts.isEmpty() -> Grade.NOT_SUPPORTED
    else -> Grade.PARTLY
}
