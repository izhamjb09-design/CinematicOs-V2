package com.cinematic.os

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import androidx.datastore.preferences.core.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Prefs(
    val pinned: Set<String> = emptySet(), val added: Set<String> = emptySet(),
    val removed: Set<String> = emptySet(), val recent: List<String> = emptyList(),
    val fav: Set<String> = emptySet(), val hidden: Set<String> = emptySet(),
    val theme: Int = 0, val side: Int = 0, val wall: String = "", val watch: Set<String> = emptySet(), val saverMin: Int = 2, val saverStyle: Int = 0, val player: String = "", val gamePosters: Set<String> = emptySet(), val chargeClock: Int = 1, val icons: Int = 8, val english: Int = 0, val city: String = "", val touch: String = "", val vp: String = "", val notes: String = "", val clips: String = "", val pins: String = "", val perf: String = "", val cc: String = "",
    val hero: Set<String> = emptySet(), val videoAdd: Set<String> = emptySet(), val videoRemove: Set<String> = emptySet(), val movie: String = "", val iconShape: Int = 1, val iconSize: Int = 1, val widgets: String = "", val eq: String = "", val homeAnim: Int = 2, val dockOn: Int = 1, val iconRound: Int = 30, val cardForm: Int = 0, val cardName: Int = 0, val songWall: Int = 2, val songWide: Int = 1, val details: Int = 1, val appSort: Int = 0,
    val stream: StreamConfig = StreamConfig(), val streamSource: Int = 0, val youtube: String = "", val lyrics: Int = 1, val kids: Int = 1,
    val kidsApp: String = "", val kidsDirect: Int = 0, val kidsList: Int = -1, val sys: String = "", val air: String = "", val mods: String = "", val lock: String = "", val glass: String = "", val normalText: String = "", val normalWidgets: String = "", val soundText: String = "", val kits: String = "", val entries: String = "", val works: String = ""
) {
    val sound by lazy(LazyThreadSafetyMode.NONE) { SoundConfig.decode(soundText) }
    val normal by lazy(LazyThreadSafetyMode.NONE) { NormalConfig.decode(normalText) }
    /** What stands here until the saved choices have been read. */
    companion object { val FIRST = Prefs(theme = -1) } // Unlike anything that can be saved, or a new tablet with nothing saved yet would seem to wait for ever
    fun isGame(a: App) = a.pkg !in removed && (a.pkg in added || a.category == ApplicationInfo.CATEGORY_GAME)
}

class LauncherViewModel(app: Application, private val kept: SavedStateHandle) : AndroidViewModel(app) {
    private val repo = AppRepository(app)
    val apps = MutableStateFlow<List<App>>(emptyList())
    val prefs = app.store.data.map {
        Prefs(it[PINNED].orEmpty(), it[GAMES].orEmpty(), it[NOT_GAMES].orEmpty(),
            it[RECENT].orEmpty().split(",").filter(String::isNotEmpty),
            it[FAV].orEmpty(), it[HIDDEN].orEmpty(), it[THEME] ?: 0, it[SIDE] ?: 0, it[WALL].orEmpty(), it[WATCH].orEmpty(), it[SAVER_MIN] ?: 2, it[SAVER_STYLE] ?: 0, it[PLAYER].orEmpty(), it[GPOSTERS].orEmpty(), it[CHARGE_CLOCK] ?: 1, it[ICONS] ?: 8, it[ENGLISH] ?: 0, it[WX_CITY].orEmpty(), it[TOUCH].orEmpty(), it[VP].orEmpty(), it[NOTES].orEmpty(), it[CLIPS].orEmpty(), it[PIN_PANEL].orEmpty(), it[PERF].orEmpty(), it[CC].orEmpty(), it[HERO].orEmpty(), it[VIDEO_ADD].orEmpty(), it[VIDEO_REMOVE].orEmpty(), it[MOVIE].orEmpty(), it[ICON_SHAPE] ?: 1, it[ICON_SIZE] ?: 1, it[WIDGETS].orEmpty(), it[EQ].orEmpty(), it[HOME_ANIM] ?: 2, it[DOCK_ON] ?: 1,
            // Older versions saved one of three shapes
            it[ICON_ROUND] ?: when (it[ICON_SHAPE]) { 0 -> 0; 2 -> 100; else -> 30 }, it[CARD_FORM] ?: 0, it[CARD_NAME] ?: 0, it[SONG_WALL] ?: 2, it[SONG_WIDE] ?: 1, it[DETAILS] ?: 1, it[APP_SORT] ?: 0,
            StreamConfig(it[STREAM_SAVER] == 1, it[STREAM_ROTATE] != 0, it[STREAM_SECONDS]?.takeIf { s -> s in 8..30 } ?: 12, it[STREAM_PICTURE] ?: 0), it[STREAM_SOURCE] ?: 0, it[YOUTUBE_APP].orEmpty(), it[LYRICS] ?: 1, it[KIDS_TAB] ?: 1,
            it[KIDS_APP].orEmpty(), it[KIDS_DIRECT] ?: 0, it[KIDS_LIST] ?: -1, it[SYS].orEmpty(), it[AIR].orEmpty(), it[MODS].orEmpty(), it[LOCK].orEmpty(), it[GLASS].orEmpty(), it[NORMAL].orEmpty(), it[NORMAL_WIDGETS].orEmpty(), it[SOUNDS].orEmpty(), it[KITS].orEmpty(), it[ENTRIES].orEmpty(), it[WORKS].orEmpty())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Prefs.FIRST)

    /** Android keeps it with the screen, so the same tab is there again when the tablet had to close the launcher behind another app. */
    val tab = androidx.compose.runtime.mutableStateOf(kept.get<String>("tab") ?: "Home")
    fun keepTab() { kept["tab"] = tab.value }
    /** Goes up with every press of the Home key or gesture. */
    val homes = androidx.compose.runtime.mutableIntStateOf(0)
    /** Goes up when the recent apps are asked for from outside. */
    val asks = androidx.compose.runtime.mutableIntStateOf(0)
    /** Whether that press came from another app. */
    var homeFrom = false
    private var banners = false
    private var loading: Job? = null

    /** Reloads the app list. Unchanged apps reuse their pictures; an older reload is cancelled. */
    fun refresh() {
        loading?.cancel()
        loading = viewModelScope.launch {
            val start = System.nanoTime()
            val list = withContext(Dispatchers.IO) { repo.installed(banners) }
            PerfStats.appListMs = (System.nanoTime() - start) / 1_000_000
            apps.value = list
        }
    }
    private var packages = -1
    fun refreshIfChanged() {
        val pm = getApplication<Application>().packageManager
        // -1: nothing read yet. The number tells Android which changes are already known
        val changed = runCatching { pm.getChangedPackages(packages.coerceAtLeast(0)) }
        val first = packages < 0 || apps.value.isEmpty()
        changed.getOrNull()?.let { packages = it.sequenceNumber }
        if (packages < 0) packages = 0
        if (first || stale || changed.isFailure || changed.getOrNull() != null || VirtualAppBridge.rightsChanged(getApplication())) { stale = false; refresh() }
    }

    // Android tells the launcher when a shortcut comes or goes, so nothing has to be checked in the background.
    // While the launcher is out of sight the news only waits for the next return.
    private var stale = false
    var visible = false
    private val watch = object : LauncherApps.Callback() {
        override fun onPackageRemoved(pkg: String, user: UserHandle) = news(pkg)
        override fun onPackageAdded(pkg: String, user: UserHandle) = news(pkg)
        override fun onPackageChanged(pkg: String, user: UserHandle) = news(pkg)
        override fun onPackagesAvailable(pkgs: Array<out String>, user: UserHandle, replacing: Boolean) {}
        override fun onPackagesUnavailable(pkgs: Array<out String>, user: UserHandle, replacing: Boolean) {}
        override fun onShortcutsChanged(pkg: String, shortcuts: MutableList<ShortcutInfo>, user: UserHandle) = news(pkg)
        private fun news(pkg: String) { if (VirtualAppBridge.isHost(pkg) || apps.value.any { isShortcut(it.pkg) && ownerOf(it.pkg) == pkg }) VirtualAppBridge.changed() }
    }
    private val shortcuts = app.getSystemService(LauncherApps::class.java)
    init {
        runCatching { shortcuts.registerCallback(watch, Handler(Looper.getMainLooper())) }
        viewModelScope.launch { VirtualAppBridge.changes.drop(1).collect { if (visible) refresh() else stale = true } }
    }
    override fun onCleared() { runCatching { shortcuts.unregisterCallback(watch) }; super.onCleared() }
    fun setBanners(wanted: Boolean) { if (wanted != banners) { banners = wanted; refresh() } }
    fun trim() = repo.trim()

    private fun edit(block: (MutablePreferences) -> Unit) =
        viewModelScope.launch { getApplication<Application>().store.edit { block(it) } }

    fun opened(pkg: String) = edit {
        Recents.opened(getApplication(), pkg)
        val old = it[RECENT].orEmpty().split(",").filter { p -> p.isNotEmpty() && p != pkg }
        it[RECENT] = (listOf(pkg) + old).take(14).joinToString(",")
    }
    fun togglePin(pkg: String) = edit {
        val s = it[PINNED].orEmpty()
        it[PINNED] = if (pkg in s) s - pkg else s + pkg
    }
    fun toggle(key: Preferences.Key<Set<String>>, pkg: String) = edit {
        val s = it[key].orEmpty()
        it[key] = if (pkg in s) s - pkg else s + pkg
    }
    fun set(key: Preferences.Key<Int>, value: Int) = edit { it[key] = value }
    /** Back to the first value: what is not saved has its default. */
    fun reset(keys: List<Preferences.Key<*>>) = edit { p -> keys.forEach { p.remove(it) } }
    fun setWall(uri: String) = edit { it[WALL] = uri }
    fun setPlayer(pkg: String) = edit { it[PLAYER] = pkg }
    fun setCity(city: String) = edit { it[WX_CITY] = city }
    fun setTouch(value: String) = edit { it[TOUCH] = value }
    /** Puts on what was laid out for [skin]; see [Wardrobe]. */
    fun dress(skin: Skin) = edit { p -> val was = p[DRESSED]; if (was == skin.id) return@edit; val now = LockConfig.decode(p[LOCK].orEmpty())
        if (was == null) { if (skin != Skin.ORIGINAL) p[LOCK] = lockOf(skin, now.copy(saved = if (now.look == LockLook()) now.saved else (now.saved + now.look).takeLast(12))).encode() }
        else { val keys = listOf(NORMAL, WORKS, WIDGETS, LOCK); val (kept, on) = Wardrobe.change(p[DRESSES].orEmpty(), was, skin.id, keys.associate { it.name to p[it].orEmpty() }); p[DRESSES] = kept; on.forEach { (k, v) -> p[androidx.datastore.preferences.core.stringPreferencesKey(k)] = v }
            p[LOCK] = (on[LOCK.name]?.let { LockConfig.decode(it).device(now) } ?: lockOf(skin, now)).encode() }
        p[DRESSED] = skin.id }
    /** Goes to another scene. What was laid out for it comes back; the first time [fresh] lays it out from what is there. */
    fun scene(to: Ambience, fresh: (MutablePreferences) -> Unit) = edit { p -> val s = Scenes.decode(p[SCENES].orEmpty()); if (s.now == to) return@edit; val held = NormalConfig.decode(p[NORMAL].orEmpty()); val lock = LockConfig.decode(p[LOCK].orEmpty())
        val keys = listOf(NORMAL, WORKS, KITS, GLASS, DRESSED, DRESSES, NORMAL_WIDGETS, LOCK); val (kept, on) = Wardrobe.change(s.kept, s.now.id, to.id, keys.associate { it.name to p[it].orEmpty() })
        if (on.isEmpty()) fresh(p) else { keys.forEach { k -> on[k.name]?.let { v -> if (v.isEmpty()) p.remove(k) else p[k] = v } }; p[NORMAL] = NormalConfig.decode(p[NORMAL].orEmpty()).copy(on = held.on, desk = held.desk, hello = held.hello).encode(); p[LOCK] = LockConfig.decode(p[LOCK].orEmpty()).device(lock).encode() }
        p[SCENES] = Scenes(to, kept).encode() }
    fun update(key: Preferences.Key<String>, change: (String) -> String) = edit { it[key] = change(it[key].orEmpty()) }
    fun setVideo(pkg: String, on: Boolean) = edit {
        it[VIDEO_ADD] = if (on) it[VIDEO_ADD].orEmpty() + pkg else it[VIDEO_ADD].orEmpty() - pkg
        it[VIDEO_REMOVE] = if (on) it[VIDEO_REMOVE].orEmpty() - pkg else it[VIDEO_REMOVE].orEmpty() + pkg
    }
    fun setGame(pkg: String, game: Boolean) = edit {
        it[GAMES] = if (game) it[GAMES].orEmpty() + pkg else it[GAMES].orEmpty() - pkg
        it[NOT_GAMES] = if (game) it[NOT_GAMES].orEmpty() - pkg else it[NOT_GAMES].orEmpty() + pkg
    }
}
