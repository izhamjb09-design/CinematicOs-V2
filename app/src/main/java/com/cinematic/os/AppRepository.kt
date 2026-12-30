package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.DisplayMetrics
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class App(val pkg: String, val name: String, val icon: ImageBitmap, val category: Int, val banner: ImageBitmap? = null, val color: Int = 0xFFECEFF4.toInt(),
    val logo: ImageBitmap? = null, val tile: Boolean = false,
    /** For an app inside GBox or GSpace: the package it stands for, when that is certain. [pkg] is then the shortcut's own key. */
    val inner: String = "")
/** The app this entry stands for, wherever it lives. */
val App.real get() = inner.ifEmpty { pkg }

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
val WIDGETS = stringPreferencesKey("widgets")
val EQ = stringPreferencesKey("equalizer")
val HOME_ANIM = intPreferencesKey("home_animation")
val ICON_ROUND = intPreferencesKey("icon_round")
val CARD_FORM = intPreferencesKey("card_form")
val CARD_NAME = intPreferencesKey("card_name")
val SONG_WALL = intPreferencesKey("song_wall")
val DETAILS = intPreferencesKey("details")
val APP_SORT = intPreferencesKey("app_sort")
val STREAM_ROTATE = intPreferencesKey("stream_rotate")
val STREAM_SECONDS = intPreferencesKey("stream_seconds")
val STREAM_MUTED = intPreferencesKey("stream_muted")
val STREAM_RESUME = intPreferencesKey("stream_resume")
val STREAM_PICTURE = intPreferencesKey("stream_picture")
val STREAM_MODE = intPreferencesKey("stream_mode")
val STREAM_MOBILE = intPreferencesKey("stream_mobile")
val STREAM_SAVER = intPreferencesKey("stream_saver")
val STREAM_SOURCE = intPreferencesKey("stream_source")
val YOUTUBE_APP = stringPreferencesKey("youtube_app")
val SONG_WIDE = intPreferencesKey("song_wide")
val LYRICS = intPreferencesKey("lyrics")
val KIDS_TAB = intPreferencesKey("kids_tab")
val KIDS_APP = stringPreferencesKey("kids_app")
val SYS = stringPreferencesKey("liquid_system")
val KIDS_DIRECT = intPreferencesKey("kids_direct")
val KIDS_LIST = intPreferencesKey("kids_list")
val DOCK_ON = intPreferencesKey("dock_on")
val HERO = stringSetPreferencesKey("hero_apps")
val VIDEO_ADD = stringSetPreferencesKey("video_added")
val VIDEO_REMOVE = stringSetPreferencesKey("video_removed")
val CHARGE_CLOCK = intPreferencesKey("charge_clock")
// New key, so everyone starts with the Android TV cards
val ICONS = intPreferencesKey("icon_style")
val ICON_SHAPE = intPreferencesKey("icon_shape")
val ICON_SIZE = intPreferencesKey("icon_size")
val ENGLISH = intPreferencesKey("english")
val WX_CITY = stringPreferencesKey("weather_city")
val TOUCH = stringPreferencesKey("touch_fx")
val SIDE = intPreferencesKey("dock_side")
val PERF = stringPreferencesKey("performance")
val CC = stringPreferencesKey("control_center")
val AIR = stringPreferencesKey("aircond")
/** The chosen aircond app, and its keys, encrypted. Neither goes into a backup file. */
val LINK = stringPreferencesKey("aircond_link")
val LINK_KEYS = stringPreferencesKey("aircond_keys")
val MODS = stringPreferencesKey("modules")
val GLASS = stringPreferencesKey("liquid_glass")
val LOCK = stringPreferencesKey("lock_screen")
/** The Normal Home and the widgets on it. Kept apart from the Cinematic Home. */
val NORMAL = stringPreferencesKey("normal_home")
val NORMAL_WIDGETS = stringPreferencesKey("normal_widgets")
/** Interface sounds. */
val SOUNDS = stringPreferencesKey("interface_sounds")
/** Icons, dock and widgets of each identity. */
val KITS = stringPreferencesKey("theme_kits")
val CHARGE = stringPreferencesKey("charge_look")
val SCENES = stringPreferencesKey("scenes")
val ZANE = stringPreferencesKey("zane")
/** Pairs, links and settings pages of the person's own, and the workspaces that are not on. */
val ENTRIES = stringPreferencesKey("own_entries")
val WORKS = stringPreferencesKey("workspaces")
/** The identity whose layout is on, and the layouts of the others. */
val DRESSED = stringPreferencesKey("dressed")
val DRESSES = stringPreferencesKey("dresses")

private const val ART = 144

private fun Drawable.pixels(grow: Int = 0): IntArray {
    val bitmap = Bitmap.createBitmap(ART, ART, Bitmap.Config.ARGB_8888)
    setBounds(-grow, -grow, ART + grow, ART + grow)
    draw(Canvas(bitmap))
    return IntArray(ART * ART).also { bitmap.getPixels(it, 0, ART, 0, 0, ART, ART) }
}

/** Reads the icon from the app itself first, because the tablet's theme puts its own frame around the shared one. */
private fun ownIcon(pm: PackageManager, info: ApplicationInfo) = runCatching { pm.getResourcesForApplication(info).getDrawableForDensity(info.icon, DisplayMetrics.DENSITY_XXHIGH, null) }.getOrNull()
private fun cardArt(own: Drawable?, shared: Drawable): CardArt? = runCatching {
    val layered = own as? AdaptiveIconDrawable ?: shared as? AdaptiveIconDrawable
    val back = layered?.background
    val front = layered?.foreground
    // Only the middle two thirds of a layer is ever visible
    (if (back != null && front != null) layeredArt(back.mutate().pixels(ART / 4), front.mutate().pixels(ART / 4), ART, ART) else null)
        ?: flatArt((own ?: shared).pixels(), ART, ART)
        ?: flatArt(shared.pixels(), ART, ART)
}.getOrNull()

/** One entry with every picture the launcher draws. The same for an app of Android and for a shortcut. */
internal fun pictured(pkg: String, name: String, shared: Drawable, own: Drawable?, category: Int, banner: ImageBitmap?, inner: String): App {
    val plain = shared.toBitmap(128, 128).asImageBitmap()
    val art = cardArt(own, shared)
    return App(pkg, name, plain, category, banner, art?.color ?: 0xFFECEFF4.toInt(),
        art?.let { a -> Bitmap.createBitmap(a.logo, a.width, a.height, Bitmap.Config.ARGB_8888).asImageBitmap() }, art?.tile == true, inner)
        // Pictures go to the graphics chip now, not in the middle of a scroll
        .also { app -> listOfNotNull(app.icon, app.banner, app.logo).forEach { p -> p.asAndroidBitmap().prepareToDraw() } }
}

class AppRepository(private val context: Context) {
    /** Pictures of apps already loaded, keyed by package and reused until that app is updated. */
    private val cache = ConcurrentHashMap<String, Pair<String, App>>()

    fun trim() { cache.clear(); VirtualAppBridge.trim() }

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
                    ?: pictured(info.packageName, name, it.loadIcon(pm), ownIcon(pm, info), info.category,
                        if (banners) it.activityInfo.loadBanner(pm)?.toBitmap(320, 180)?.asImageBitmap() else null, "").also { app -> loaded++; cache[info.packageName] = stamp to app }
            }
        cache.keys.retainAll(list.map { it.pkg }.toSet())
        PerfStats.iconsLoaded = loaded
        PerfStats.iconsReused = reused
        // One list: apps of Android first, then the shortcuts of apps inside GBox and GSpace, sorted by name together
        return (list + runCatching { VirtualAppBridge.load(context, list) }.getOrDefault(emptyList())).sortedBy { it.name.lowercase() }
    }
}
