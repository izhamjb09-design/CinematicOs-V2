package com.cinematic.os

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray

/** Songs that music apps really played on this tablet, newest first. Kept on the tablet only. */
object Played {
    var list by mutableStateOf<List<Triple<String, String, String>>>(emptyList())
        private set
    private var ready = false
    private fun file(context: Context) = context.getSharedPreferences("played", Context.MODE_PRIVATE)
    fun open(context: Context) {
        if (ready) return
        ready = true
        list = runCatching { val a = JSONArray(file(context).getString("all", "[]")); List(a.length()) { a.getJSONArray(it) }.map { Triple(it.getString(0), it.getString(1), it.getString(2)) } }.getOrDefault(emptyList())
    }
    fun add(context: Context, pkg: String, title: String, artist: String) {
        open(context)
        val item = Triple(pkg, title, artist)
        if (title.isBlank() || list.firstOrNull() == item) return
        val own = (listOf(item) + list.filter { it != item }).take(80)
        list = own
        file(context).edit().putString("all", JSONArray(own.map { JSONArray(listOf(it.first, it.second, it.third)) }).toString()).apply()
    }
    fun clear(context: Context) { list = emptyList(); file(context).edit().clear().apply() }
}
