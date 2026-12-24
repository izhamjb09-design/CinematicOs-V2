package com.cinematic.os

import androidx.datastore.preferences.core.stringPreferencesKey
import org.json.JSONArray
import org.json.JSONObject

val VP = stringPreferencesKey("vp_settings")
val NOTES = stringPreferencesKey("vp_notes")
val CLIPS = stringPreferencesKey("vp_clips")
val PIN_PANEL = stringPreferencesKey("vp_pins")

/** All module settings in one JSON object. Everything is off until the user turns it on. */
class Vp(private val raw: String) {
    private val json = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
    fun on(key: String, default: Boolean = false) = json.optBoolean(key, default)
    fun num(key: String, default: Int) = json.optInt(key, default)
    fun text(key: String, default: String) = json.optString(key, default)
    fun color(key: String, default: Long) = json.optLong(key, default)
    fun with(vararg values: Pair<String, Any>): String {
        val next = JSONObject(json.toString())
        values.forEach { (k, v) -> next.put(k, v) }
        return next.toString()
    }
    /** Restores one module by forgetting its keys. */
    fun reset(module: String): String {
        val next = JSONObject(json.toString())
        json.keys().asSequence().filter { it.startsWith("$module.") }.toList().forEach { next.remove(it) }
        return next.toString()
    }
}

data class Note(val id: Long, val text: String, val color: Long, val pinned: Boolean, val time: Long)
data class Clip(val text: String, val pinned: Boolean, val time: Long)
data class Pin(val pkg: String, val label: String, val category: String)

private fun <T> list(raw: String, read: (JSONObject) -> T): List<T> = runCatching {
    val a = JSONArray(raw)
    List(a.length()) { read(a.getJSONObject(it)) }
}.getOrDefault(emptyList())

private fun <T> write(items: List<T>, fill: JSONObject.(T) -> Unit) =
    JSONArray(items.map { JSONObject().apply { fill(it) } }).toString()

fun notes(raw: String) = list(raw) { Note(it.getLong("id"), it.getString("text"), it.getLong("color"), it.getBoolean("pin"), it.getLong("time")) }
fun encodeNotes(items: List<Note>) = write(items) { put("id", it.id); put("text", it.text); put("color", it.color); put("pin", it.pinned); put("time", it.time) }
fun clips(raw: String) = list(raw) { Clip(it.getString("text"), it.getBoolean("pin"), it.getLong("time")) }
fun encodeClips(items: List<Clip>) = write(items) { put("text", it.text); put("pin", it.pinned); put("time", it.time) }
fun pins(raw: String) = list(raw) { Pin(it.getString("pkg"), it.optString("label"), it.optString("category")) }
fun encodePins(items: List<Pin>) = write(items) { put("pkg", it.pkg); put("label", it.label); put("category", it.category) }
