package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class App(val pkg: String, val name: String, val icon: ImageBitmap, val category: Int, val banner: ImageBitmap? = null)

val Context.store by preferencesDataStore("settings")
val PINNED = stringSetPreferencesKey("pinned")
val GAMES = stringSetPreferencesKey("games_added")
val NOT_GAMES = stringSetPreferencesKey("games_removed")
val RECENT = stringPreferencesKey("recent")

val FAV = stringSetPreferencesKey("favourites")
val HIDDEN = stringSetPreferencesKey("hidden")
val THEME = intPreferencesKey("theme")
val WALL = stringPreferencesKey("wallpaper")
val WATCH = stringSetPreferencesKey("watchlist")
val SAVER_MIN = intPreferencesKey("saver_minutes")
val SAVER_STYLE = intPreferencesKey("saver_style")
val PLAYER = stringPreferencesKey("music_app")
val GPOSTERS = stringSetPreferencesKey("game_posters")
val MOVIE = stringPreferencesKey("movie_source")
val HERO = stringSetPreferencesKey("hero_apps")
val VIDEO_ADD = stringSetPreferencesKey("video_added")
val VIDEO_REMOVE = stringSetPreferencesKey("video_removed")
val CHARGE_CLOCK = intPreferencesKey("charge_clock")
val ICONS = intPreferencesKey("icon_pack")
val ENGLISH = intPreferencesKey("english")
val WX_CITY = stringPreferencesKey("weather_city")
val TOUCH = stringPreferencesKey("touch_fx")
val SIDE = intPreferencesKey("dock_side")
val PERF = stringPreferencesKey("performance")
val CC = stringPreferencesKey("control_center")

class AppRepository(private val context: Context) {
    /** Pictures of apps already loaded, keyed by package and reused until that app is updated. */
    private val cache = ConcurrentHashMap<String, Pair<String, App>>()

    fun trim() = cache.clear()

    fun installed(banners: Boolean = false): List<App> {
        val pm = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        var loaded = 0
        var reused = 0
        val list = pm.queryIntentActivities(main, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map {
                val info: ApplicationInfo = it.activityInfo.applicationInfo
                val name = it.loadLabel(pm).toString()
                val updated = File(info.sourceDir).lastModified()
                val stamp = "$updated|$name|${info.enabled}|$banners|${context.resources.configuration.uiMode}"
                cache[info.packageName]?.takeIf { old -> old.first == stamp }?.second?.also { reused++ }
                    ?: App(info.packageName, name, it.loadIcon(pm).toBitmap(128, 128).asImageBitmap(), info.category,
                        if (banners) it.activityInfo.loadBanner(pm)?.toBitmap(320, 180)?.asImageBitmap() else null)
                        .also { app -> loaded++; cache[info.packageName] = stamp to app }
            }
            .sortedBy { it.name.lowercase() }
        cache.keys.retainAll(list.map { it.pkg }.toSet())
        PerfStats.iconsLoaded = loaded
        PerfStats.iconsReused = reused
        return list
    }
}
