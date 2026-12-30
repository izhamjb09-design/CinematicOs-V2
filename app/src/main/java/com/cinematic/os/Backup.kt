package com.cinematic.os

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private val sets = listOf(PINNED, GAMES, NOT_GAMES, FAV, HIDDEN, WATCH, GPOSTERS, HERO, VIDEO_ADD, VIDEO_REMOVE)
private val ints = listOf(THEME, SIDE, SAVER_MIN, SAVER_STYLE, CHARGE_CLOCK, ICONS, ICON_SHAPE, ICON_SIZE, ICON_ROUND, CARD_FORM, CARD_NAME, SONG_WALL, SONG_WIDE, LYRICS, KIDS_TAB, KIDS_DIRECT, KIDS_LIST, STREAM_ROTATE, STREAM_SECONDS, STREAM_MUTED, STREAM_RESUME, STREAM_PICTURE, STREAM_MODE, STREAM_MOBILE, STREAM_SAVER, STREAM_SOURCE, DETAILS, APP_SORT, HOME_ANIM, DOCK_ON, ENGLISH)
private val texts = listOf(RECENT, WALL, PLAYER, WX_CITY, TOUCH, VP, NOTES, PIN_PANEL, PERF, CC, MOVIE, WIDGETS, EQ, YOUTUBE_APP, KIDS_APP, SYS, AIR, MODS, LOCK, GLASS, NORMAL, NORMAL_WIDGETS, SOUNDS, KITS)

// Image files are not copied; only their locations are saved
suspend fun Context.writeBackup(uri: Uri) {
    val prefs = store.data.first()
    val json = JSONObject().put("app", "cinematic-os")
    sets.forEach { key -> prefs[key]?.let { json.put(key.name, JSONArray(it.toList())) } }
    ints.forEach { key -> prefs[key]?.let { json.put(key.name, it) } }
    texts.forEach { key -> prefs[key]?.let { json.put(key.name, it) } }
    contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toString().toByteArray()) }
}

suspend fun Context.readBackup(uri: Uri) {
    val json = JSONObject(contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
    require(json.optString("app") == "cinematic-os")
    // Any bad value throws before the edit is committed
    store.edit { prefs ->
        prefs.clear()
        sets.filter { json.has(it.name) }.forEach { key ->
            val list = json.getJSONArray(key.name)
            prefs[key] = List(list.length()) { list.getString(it) }.toSet()
        }
        ints.filter { json.has(it.name) }.forEach { prefs[it] = json.getInt(it.name) }
        texts.filter { json.has(it.name) }.forEach { prefs[it] = json.getString(it.name) }
    }
}
