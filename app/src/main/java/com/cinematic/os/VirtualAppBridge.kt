package com.cinematic.os

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Process
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/** Another app's window was asked for. [detail] is the technical reason, for the test page. */
class LaunchResult(val state: State, val detail: String = "") {
    enum class State { OK, MISSING, DISABLED, NO_ENTRY, HOST_MISSING, SHORTCUT_GONE, SHORTCUT_OFF, LOCKED, DENIED, FAILED }
    val ok get() = state == State.OK
    fun words(name: String): String = when (state) {
        State.OK -> say("$name is opening", "$name sedang dibuka")
        State.MISSING -> say("$name is no longer on this tablet", "$name sudah tiada dalam tablet ini")
        State.DISABLED -> say("$name is switched off in Android's settings", "$name dinyahaktifkan dalam tetapan Android")
        State.NO_ENTRY -> say("$name has no screen that can be opened", "$name tiada skrin yang boleh dibuka")
        State.HOST_MISSING -> say("The app that holds $name was removed or is switched off", "App yang menyimpan $name sudah dibuang atau dinyahaktifkan")
        State.SHORTCUT_GONE -> say("The shortcut of $name is gone. Make it again in GBox or GSpace.", "Shortcut $name sudah tiada. Buat semula di GBox atau GSpace.")
        State.SHORTCUT_OFF -> detail.ifEmpty { say("$name was switched off by the app that holds it", "$name dimatikan oleh app yang menyimpannya") }
        State.LOCKED -> say("Unlock the tablet first", "Buka kunci tablet dahulu")
        State.DENIED -> say("Android refused. Make CinematicOS the default launcher, then try again.", "Android tidak membenarkannya. Jadikan CinematicOS launcher utama, kemudian cuba lagi.")
        State.FAILED -> say("$name could not be opened", "$name tidak dapat dibuka")
    }
}

/** What happened the last time an app was opened from here. [opened] is null until its window has covered the launcher. */
class Trial(val key: String, val name: String, val time: Long, val state: String, val opened: Boolean?, val detail: String)

/**
 * One list and one way to open for apps of Android and for apps inside GBox and GSpace.
 * It uses only what Android gives a default launcher: LauncherApps and pinned shortcuts. Nothing inside a container is read,
 * and nothing runs in the background: the list is read when apps or shortcuts change.
 */
object VirtualAppBridge {
    class Host(val place: Place, val pkg: String, val name: String, val version: String, val code: Long)
    /** A shortcut that a container shows and that is not in the launcher yet. */
    class Offer(val owner: String, val id: String, val name: String)
    /** [listed]: Android has shown this one at least once. [link]: the saved intent of an old-style shortcut. */
    private class Entry(val owner: String, val id: String, val name: String, val way: Way, val on: Boolean, val stamp: Long, val listed: Boolean = true, val link: String = "") {
        val key = shortcutKey(owner, id)
        val asked get() = way == Way.PINNED || way == Way.LEGACY
    }

    var hosts by mutableStateOf(listOf<Host>()); private set
    var offers by mutableStateOf(listOf<Offer>()); private set
    /** Android lets only the default launcher look at shortcuts. */
    var home by mutableStateOf(false); private set
    /** Shortcuts that their app has switched off. */
    var off by mutableStateOf(setOf<String>()); private set
    /** Entries the container shows by itself. They were not added by the person, so they can be hidden but not removed. */
    var loose by mutableStateOf(setOf<String>()); private set
    /** How each entry got here, for the settings and test pages. */
    var ways by mutableStateOf(mapOf<String, Way>()); private set
    /** Goes up whenever the list should be read again. */
    val changes = MutableStateFlow(0)

    private const val FILE = "bridge"
    private val pictures = ConcurrentHashMap<String, Pair<String, App>>()
    private fun file(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private fun apps(c: Context) = c.getSystemService(LauncherApps::class.java)
    private fun me() = Process.myUserHandle()
    private fun allowed(l: LauncherApps) = runCatching { l.hasShortcutHostPermission() }.getOrDefault(false)
    fun changed() = changes.update { it + 1 }
    fun trim() = pictures.clear()
    fun isHost(pkg: String) = placeOf(pkg) != null
    private fun placeOf(pkg: String): Place? = hosts.find { it.pkg == pkg }?.place ?: containerOf(pkg, "")
    /** Whether something Android reports under [pkg], such as a media session, can come from the entry [key]. */
    fun belongs(pkg: String, key: String) = ownerOf(key).let { it == pkg || isShortcut(key) && placeOf(pkg) != null && placeOf(pkg) == placeOf(it) }
    private fun mainOf(pkg: String) = placeOf(pkg)?.let { p -> hosts.find { it.place == p }?.pkg } ?: pkg
    /** Whether becoming or losing the default launcher has changed what may be read. */
    fun rightsChanged(c: Context) = allowed(apps(c)) != home

    private fun installed(c: Context, pkg: String): ApplicationInfo? = runCatching { c.packageManager.getApplicationInfo(pkg, 0) }.getOrNull()
    private fun code(c: Context, pkg: String) = runCatching { c.packageManager.getPackageInfo(pkg, 0).longVersionCode }.getOrDefault(0L)

    // ---- Finding ----

    /** Null when Android gave no answer, which is not the same as an empty list. */
    private fun look(l: LauncherApps, pkg: String?, flags: Int): List<ShortcutInfo>? =
        runCatching { l.getShortcuts(LauncherApps.ShortcutQuery().apply { if (pkg != null) setPackage(pkg); setQueryFlags(flags) }, me()) }.getOrNull()
    private const val PINNED_ONES = LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
    private const val SHOWN_ONES = LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST

    /** Entries for apps that Android itself does not list. [native] is the list Android gave. Slow, so never on the main thread. */
    @Synchronized
    fun load(c: Context, native: List<App>): List<App> {
        val l = apps(c)
        val found = native.mapNotNull { a -> containerOf(a.pkg, a.name)?.let { Host(it, a.pkg, a.name, runCatching { c.packageManager.getPackageInfo(a.pkg, 0).versionName }.getOrNull().orEmpty(), code(c, a.pkg)) } }.sortedBy { it.place }
        hosts = found
        home = allowed(l)
        val own = found.map { it.pkg }.toSet()
        val here = native.map { it.pkg }.toSet()
        val seen = if (home) look(l, null, PINNED_ONES)?.let { pinned -> pinned + own.flatMap { look(l, it, SHOWN_ONES).orEmpty() } } else null
        val infos = seen.orEmpty().associateBy { shortcutKey(it.`package`, it.id) }
        val kept = read(c).filter { installed(c, it.owner)?.enabled == true }
        val old = kept.filter { it.way == Way.LEGACY }
        val more = secondIcons(c, l)
        val list: List<Entry>
        if (seen != null) {
            val all = seen.map { Entry(it.`package`, it.id, (it.shortLabel ?: it.longLabel ?: it.id).toString().trim(), if (it.isPinned) Way.PINNED else Way.MENU, it.isEnabled, it.lastChangedTimestamp) }
            // Accepted here, but not in Android's list: some systems answer late or not at all. It stays until Android has listed it once.
            val late = kept.filter { it.way == Way.PINNED && it.key !in infos && staysWithoutAndroid(it.listed) }
            // A container's own menu entries, such as "Feedback", are no apps. Without a clear match they are only offered.
            val sure = { e: Entry -> e.asked || e.way == Way.ENTRY || e.on && appBehind(e.id, e.name).let { it.isNotEmpty() && it !in here } }
            list = oncePerApp((all + late + old + more).filter(sure), { it.asked }, { it.owner }, { it.name }, { it.id })
            val keys = list.map { it.key }.toSet()
            offers = all.filter { it.way == Way.MENU && it.on && it.key !in keys }.distinctBy { it.key }.map { Offer(it.owner, it.id, it.name) }
        } else {
            // Not the default launcher now. What was added before still opens, so it stays in the list.
            list = oncePerApp(kept.filter { it.way != Way.ENTRY } + more, { it.asked }, { it.owner }, { it.name }, { it.id })
            offers = emptyList()
        }
        write(c, list)
        off = list.filter { !it.on }.map { it.key }.toSet()
        loose = list.filter { !it.asked }.map { it.key }.toSet()
        ways = list.associate { it.key to it.way }
        pictures.keys.retainAll(list.map { it.key }.toSet())
        return list.map { e ->
            val stamp = "${e.stamp}|${e.name}|${infos[e.key] != null}"
            pictures[e.key]?.takeIf { it.first == stamp }?.second ?: run {
                val real = if (e.owner in own) appBehind(if (e.way == Way.LEGACY) e.link else e.id, e.name) else ""
                val kind = when (real) { "" -> ApplicationInfo.CATEGORY_UNDEFINED; in MUSIC_APPS -> ApplicationInfo.CATEGORY_AUDIO; else -> ApplicationInfo.CATEGORY_VIDEO }
                pictured(e.key, e.name, picture(c, l, e, infos[e.key]), null, kind, null, real)
            }.also { pictures[e.key] = stamp to it }
        }
    }

    /** Some packages show several launcher icons, each with its own name. The app list keeps one per package; the others come from here. */
    private fun secondIcons(c: Context, l: LauncherApps): List<Entry> = runCatching {
        l.getActivityList(null, me()).filter { it.componentName.packageName != c.packageName }.groupBy { it.componentName.packageName }.filter { it.value.size > 1 }.flatMap { (pkg, all) ->
            val first = c.packageManager.getLaunchIntentForPackage(pkg)?.component?.className
            val main = all.find { it.componentName.className == first } ?: all.first()
            all.filter { it !== main && it.label.toString().trim() != main.label.toString().trim() }.distinctBy { it.label.toString() }
                .map { Entry(pkg, entryId(it.componentName.className), it.label.toString().trim(), Way.ENTRY, true, code(c, pkg)) }
        }
    }.getOrDefault(emptyList())

    private fun pictureFile(c: Context, key: String) = File(File(c.filesDir, "shortcuts").apply { mkdirs() }, MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) } + ".png")
    /** The shortcut's own picture, kept in a file so it is there again after a restart. */
    private fun picture(c: Context, l: LauncherApps, e: Entry, info: ShortcutInfo?): Drawable {
        val file = pictureFile(c, e.key)
        val live = if (e.way == Way.ENTRY) runCatching { l.getActivityList(e.owner, me()).find { it.componentName.className == entryActivity(e.id) }?.getIcon(480) }.getOrNull()
            else info?.let { runCatching { l.getShortcutIconDrawable(it, 480) }.getOrNull() }
        if (live != null) { runCatching { file.outputStream().use { live.toBitmap(288, 288).compress(Bitmap.CompressFormat.PNG, 100, it) } }; return live }
        return kept(c, file) ?: runCatching { c.packageManager.getApplicationIcon(e.owner) }.getOrElse { c.packageManager.defaultActivityIcon }
    }
    private fun kept(c: Context, file: File): Drawable? = if (file.exists()) BitmapFactory.decodeFile(file.path)?.let { BitmapDrawable(c.resources, it) } else null

    /** The app's real icon, sharp enough for a large card. */
    fun largeIcon(c: Context, app: App): ImageBitmap = runCatching {
        (if (isShortcut(app.pkg)) kept(c, pictureFile(c, app.pkg)) else c.packageManager.getApplicationIcon(app.pkg))?.toBitmap(288, 288)?.asImageBitmap()
    }.getOrNull() ?: app.icon

    private fun read(c: Context): List<Entry> = runCatching {
        val a = JSONArray(file(c).getString("book", "[]"))
        List(a.length()) { a.getJSONObject(it) }.map { Entry(it.getString("o"), it.getString("i"), it.getString("n"), if (it.has("w")) Way.valueOf(it.getString("w")) else if (it.getBoolean("p")) Way.PINNED else Way.MENU, it.getBoolean("e"), it.getLong("s"), it.optBoolean("l", true), it.optString("k")) }
    }.getOrDefault(emptyList())
    private fun write(c: Context, list: List<Entry>) {
        val text = JSONArray(list.map { JSONObject().put("o", it.owner).put("i", it.id).put("n", it.name).put("w", it.way.name).put("p", it.way == Way.PINNED).put("e", it.on).put("s", it.stamp).put("l", it.listed).put("k", it.link) }).toString()
        if (text == file(c).getString("book", "[]")) return
        val keep = list.map { pictureFile(c, it.key).name }.toSet()
        // Written before anything else reads it again
        file(c).edit().putString("book", text).commit()
        pictureFile(c, "").parentFile?.listFiles()?.filter { it.name !in keep && !it.name.startsWith("wait") }?.forEach { it.delete() }
    }
    /** Puts one entry in the book at once, with its picture, whatever Android's own list says later. */
    @Synchronized
    private fun keep(c: Context, e: Entry, icon: Bitmap?) {
        if (icon != null) runCatching { pictureFile(c, e.key).outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        pictures.remove(e.key)
        write(c, read(c).filter { it.key != e.key } + e)
        changed()
    }

    // ---- Requests of other apps ----

    /** The last request that reached this launcher, by the way it came. */
    class Seen(val way: String, val owner: String, val name: String, val time: Long)
    private fun saw(c: Context, way: String, owner: String, name: String) = file(c).edit().putString("seen", JSONObject().put("w", way).put("o", owner).put("n", name).put("t", System.currentTimeMillis()).toString()).apply()
    fun lastSeen(c: Context): Seen? = runCatching { JSONObject(file(c).getString("seen", null) ?: return null).let { Seen(it.getString("w"), it.getString("o"), it.getString("n"), it.getLong("t")) } }.getOrNull()

    fun asked(c: Context, info: ShortcutInfo, name: String) = saw(c, "pin", info.`package`, name)
    /** Android's request was agreed to. Kept here as well, because some systems do not list it afterwards. */
    fun accepted(c: Context, info: ShortcutInfo, name: String, icon: Bitmap?) = keep(c, Entry(info.`package`, info.id, name, Way.PINNED, true, info.lastChangedTimestamp, listed = false), icon)

    /** An old-style shortcut that waits for the person's answer. */
    class Waiting(val owner: String, val name: String, val link: String, val icon: Bitmap?, val web: Boolean)
    /** Kept in memory only: a request nobody answers is forgotten with the process. */
    val waiting = MutableStateFlow(listOf<Waiting>())

    /** Reads the extras of the older shortcut protocol, from a broadcast or from an app's own shortcut picker. Null with a reason when it is not usable. */
    @Suppress("DEPRECATION")
    fun readOld(c: Context, i: Intent): Pair<Waiting?, Refusal> {
        val open = runCatching { i.getParcelableExtra<Intent>(Intent.EXTRA_SHORTCUT_INTENT) }.getOrNull() ?: return null to Refusal.NO_TARGET
        val name = i.getStringExtra(Intent.EXTRA_SHORTCUT_NAME)?.trim().orEmpty().take(60)
        // Nothing but the start itself: no rights to files, no second hidden intent
        open.selector = null; open.clipData = null
        open.flags = open.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION).inv()
        val target = open.component?.packageName ?: open.`package` ?: runCatching { open.resolveActivity(c.packageManager)?.packageName }.getOrNull()
        val no = refusal(open.action, target, c.packageName)
        if (no != Refusal.NONE || target == null) return null to no
        val icon = runCatching { i.getParcelableExtra<Bitmap>(Intent.EXTRA_SHORTCUT_ICON) }.getOrNull() ?: runCatching {
            i.getParcelableExtra<Intent.ShortcutIconResource>(Intent.EXTRA_SHORTCUT_ICON_RESOURCE)?.let { r -> c.packageManager.getResourcesForApplication(r.packageName).let { res -> res.getDrawable(res.getIdentifier(r.resourceName, null, null), null).toBitmap(288, 288) } }
        }.getOrNull()
        val web = open.scheme.equals("http", true) || open.scheme.equals("https", true)
        return Waiting(target, name.ifEmpty { target }, open.toUri(Intent.URI_INTENT_SCHEME), icon?.let { if (it.width > 288 || it.height > 288) Bitmap.createScaledBitmap(it, 288, 288, true) else it }, web) to Refusal.NONE
    }
    /** A broadcast INSTALL_SHORTCUT arrived. Nothing is added until the person agrees. */
    fun broadcast(c: Context, i: Intent) {
        val (w, no) = readOld(c, i)
        if (w == null) { saw(c, "old, refused: ${no.name}", "?", i.getStringExtra(Intent.EXTRA_SHORTCUT_NAME).orEmpty()); return }
        saw(c, "old", w.owner, w.name)
        if (waiting.value.any { it.link == w.link && it.name == w.name }) return
        waiting.update { (it + w).takeLast(8) }
        Toast.makeText(c, say("Go back to CinematicOS to add ${w.name}", "Kembali ke CinematicOS untuk menambah ${w.name}"), Toast.LENGTH_LONG).show()
    }
    fun answered(w: Waiting) = waiting.update { it - w }
    fun addOld(c: Context, w: Waiting) {
        val sum = MessageDigest.getInstance("SHA-1").digest("${w.link}|${w.name}".toByteArray()).joinToString("") { "%02x".format(it) }.take(20)
        keep(c, Entry(w.owner, legacyId(sum), w.name, Way.LEGACY, true, System.currentTimeMillis(), link = w.link), w.icon)
    }

    // ---- Does a request reach this launcher at all? The launcher asks itself, with the same call GBox and GSpace have. ----

    const val SELF_ID = "cinematicos-self-test"
    private var selfAt = 0L
    /** False when Android refuses at once. The answer itself comes to PinActivity. */
    fun selfTest(c: Context): Boolean {
        file(c).edit().putString("self", "none").apply()
        selfAt = SystemClock.elapsedRealtime()
        return runCatching {
            val m = c.getSystemService(ShortcutManager::class.java)
            m.isRequestPinShortcutSupported && m.requestPinShortcut(ShortcutInfo.Builder(c, SELF_ID).setShortLabel("CinematicOS").setIcon(Icon.createWithResource(c, R.drawable.ic_launcher)).setIntent(Intent(c, MainActivity::class.java).setAction(Intent.ACTION_VIEW)).build(), null)
        }.getOrDefault(false)
    }
    fun selfPassed(c: Context) = file(c).edit().putString("self", "ok").apply()
    /** Null while never tried or still waiting. */
    fun selfResult(c: Context): Boolean? = when (file(c).getString("self", null)) { "ok" -> true; "none" -> if (selfAt != 0L && SystemClock.elapsedRealtime() - selfAt < 5000) null else false; else -> null }
    /** The app Android opens for Home. Empty when none was chosen. */
    fun homeApp(c: Context): String = runCatching {
        val i = c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)!!.activityInfo
        if (i.packageName == "android") "" else i.loadLabel(c.packageManager).toString()
    }.getOrDefault("")

    // ---- Adding and removing. Android keeps one list of pinned shortcuts per launcher and container. ----

    private fun pinnedOf(l: LauncherApps, owner: String) = look(l, owner, PINNED_ONES)?.map { it.id }
    private fun pin(c: Context, owner: String, change: (List<String>) -> List<String>): Boolean {
        val l = apps(c)
        val now = pinnedOf(l, owner) ?: return false
        return runCatching { l.pinShortcuts(owner, change(now).distinct(), me()) }.isSuccess.also { if (it) changed() }
    }
    fun add(c: Context, o: Offer) = pin(c, o.owner) { it + o.id }
    /** Takes the shortcut out of the launcher. The app inside the container stays. */
    @Synchronized
    fun remove(c: Context, key: String): Boolean {
        val e = read(c).find { it.key == key }
        val done = e?.way == Way.LEGACY || pin(c, ownerOf(key)) { it - shortcutId(key) }
        if (done) { write(c, read(c).filter { it.key != key }); changed() }
        return done
    }

    // ---- Opening ----

    fun launch(c: Context, key: String, name: String): LaunchResult {
        val r = if (isShortcut(key)) openShortcut(c, key) else openNative(c, key)
        if (isShortcut(key) || key == YT_KIDS || key == YT_MUSIC) {
            save(c, Trial(key, name, System.currentTimeMillis(), r.state.name, if (r.ok) null else false, r.detail))
            running = if (r.ok) Running(key, SystemClock.elapsedRealtime()) else null
        }
        return r
    }
    /** Opens and, when that fails, says why. */
    fun open(c: Context, key: String, name: String): Boolean = launch(c, key, name).also { if (!it.ok) Toast.makeText(c, it.words(name), Toast.LENGTH_LONG).show() }.ok

    private fun reason(e: Throwable) = LaunchResult(when (e) {
        is ActivityNotFoundException -> LaunchResult.State.SHORTCUT_GONE
        is SecurityException -> LaunchResult.State.DENIED
        is IllegalStateException -> LaunchResult.State.LOCKED
        else -> LaunchResult.State.FAILED
    }, "${e.javaClass.simpleName}: ${e.message.orEmpty()}".take(200))

    private fun openNative(c: Context, pkg: String): LaunchResult {
        val info = installed(c, pkg) ?: return LaunchResult(LaunchResult.State.MISSING)
        if (!info.enabled) return LaunchResult(LaunchResult.State.DISABLED)
        val i = c.packageManager.getLaunchIntentForPackage(pkg) ?: return LaunchResult(LaunchResult.State.NO_ENTRY)
        return try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); LaunchResult(LaunchResult.State.OK) }
        catch (e: Exception) { reason(e).let { if (it.state == LaunchResult.State.SHORTCUT_GONE || it.state == LaunchResult.State.DENIED) LaunchResult(LaunchResult.State.FAILED, it.detail) else it } }
    }
    private fun openShortcut(c: Context, key: String): LaunchResult {
        val l = apps(c); val owner = ownerOf(key); val id = shortcutId(key)
        if (installed(c, owner)?.enabled != true) return LaunchResult(LaunchResult.State.HOST_MISSING)
        when (ownWay(id)) {
            Way.ENTRY -> return try { l.startMainActivity(ComponentName(owner, entryActivity(id)), me(), null, null); LaunchResult(LaunchResult.State.OK) } catch (e: Exception) { reason(e) }
            Way.LEGACY -> {
                val i = runCatching { Intent.parseUri(read(c).first { it.key == key }.link, Intent.URI_INTENT_SCHEME) }.getOrNull() ?: return LaunchResult(LaunchResult.State.SHORTCUT_GONE)
                return try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); LaunchResult(LaunchResult.State.OK) } catch (e: Exception) { reason(e) }
            }
            else -> {}
        }
        // The reason is only known while Android lets the launcher look. An empty answer is no proof, so the start is tried anyway.
        val s = if (allowed(l)) runCatching { l.getShortcuts(LauncherApps.ShortcutQuery().setPackage(owner).setShortcutIds(listOf(id)).setQueryFlags(PINNED_ONES or SHOWN_ONES), me()) }.getOrNull() else null
        s?.firstOrNull()?.let { if (!it.isEnabled) return LaunchResult(LaunchResult.State.SHORTCUT_OFF, it.disabledMessage?.toString().orEmpty()) }
        return try { l.startShortcut(owner, id, null, null, me()); LaunchResult(LaunchResult.State.OK) } catch (e: Exception) { reason(e) }
    }
    /** Whether the target is there, without opening it. Null when Android does not let the launcher look. */
    fun targetReady(c: Context, key: String): Boolean? {
        val l = apps(c); val owner = ownerOf(key); val id = shortcutId(key)
        if (!isShortcut(key)) return c.packageManager.getLaunchIntentForPackage(key) != null
        if (installed(c, owner)?.enabled != true) return false
        return when (ownWay(id)) {
            Way.ENTRY -> runCatching { l.isActivityEnabled(ComponentName(owner, entryActivity(id)), me()) }.getOrNull()
            Way.LEGACY -> runCatching { Intent.parseUri(read(c).first { it.key == key }.link, Intent.URI_INTENT_SCHEME).resolveActivityInfo(c.packageManager, 0)?.exported == true }.getOrNull()
            else -> if (!allowed(l)) null else runCatching { l.getShortcuts(LauncherApps.ShortcutQuery().setPackage(owner).setShortcutIds(listOf(id)).setQueryFlags(PINNED_ONES or SHOWN_ONES), me())?.firstOrNull()?.isEnabled }.getOrNull()
        }
    }

    // ---- Evidence from this tablet, for the test page ----

    private class Running(val key: String, val at: Long, var left: Long = 0L)
    private var running: Running? = null
    /** The launcher's window is covered now. Shortly after a start, that is the opened app. */
    fun covered(c: Context) { running?.takeIf { it.left == 0L && SystemClock.elapsedRealtime() - it.at < 15_000 }?.let { r -> r.left = SystemClock.elapsedRealtime(); trial(c, r.key)?.let { save(c, Trial(it.key, it.name, it.time, it.state, true, it.detail)) } } }
    fun uncovered(c: Context) {
        val r = running?.takeIf { it.left > 0L } ?: return
        running = null
        // Counted from the start: Android may tell the launcher quite late that it is covered
        if (SystemClock.elapsedRealtime() - r.at < 1800) trial(c, r.key)?.let { save(c, Trial(it.key, it.name, it.time, it.state, false, "window closed at once")) }
    }
    private fun save(c: Context, t: Trial) = file(c).edit().putString("trial|${t.key}", JSONObject().put("n", t.name).put("t", t.time).put("s", t.state).put("d", t.detail).put("v", code(c, ownerOf(t.key))).apply { t.opened?.let { put("o", it) } }.toString()).apply()
    /** Null when never tried, or when the app or container was updated since. */
    fun trial(c: Context, key: String): Trial? = runCatching {
        val j = JSONObject(file(c).getString("trial|$key", null) ?: return null)
        if (j.getLong("v") != code(c, ownerOf(key))) null else Trial(key, j.getString("n"), j.getLong("t"), j.getString("s"), if (j.has("o")) j.getBoolean("o") else null, j.getString("d"))
    }.getOrNull()
    fun trials(c: Context, owner: String) = file(c).all.keys.filter { it.startsWith("trial|") }.map { it.removePrefix("trial|") }.filter { isShortcut(it) && ownerOf(it) == owner }.mapNotNull { trial(c, it) }

    private val heard = HashMap<String, Set<String>>()
    private val asked = HashMap<String, Long>()
    /** Remembers which parts of the playing song an app really hands over. Only the kinds are kept, never the song. */
    fun hear(c: Context, m: MediaController) {
        if (!isHost(m.packageName) && m.packageName != YT_MUSIC) return
        val pkg = mainOf(m.packageName)
        val before = heard[pkg] ?: parts(c, pkg)
        // Asked at most every eight seconds, and no more once everything has been seen
        val at = SystemClock.elapsedRealtime()
        if (before?.containsAll(MEDIA_PARTS) == true || at - (asked[pkg] ?: -9000L) < 8000L) return
        asked[pkg] = at
        val now = mediaParts(m)
        if (before != null && before.containsAll(now)) { heard[pkg] = before; return }
        val all = before.orEmpty() + now
        heard[pkg] = all
        file(c).edit().putString("media|$pkg", JSONObject().put("v", code(c, pkg)).put("p", all.joinToString(",")).toString()).apply()
    }
    fun parts(c: Context, pkg: String): Set<String>? = runCatching {
        val j = JSONObject(file(c).getString("media|$pkg", null) ?: return null)
        if (j.getLong("v") != code(c, pkg)) null else j.getString("p").split(",").filter { it.isNotEmpty() }.toSet()
    }.getOrNull()

    // ---- Music ----

    /**
     * The entry behind a media session. A session from inside a container carries the container's name, and all apps in it share that name.
     * So the chosen player counts, or the only media app added from there. Otherwise it stays open: no name is guessed.
     */
    fun player(apps: List<App>, pkg: String?, selected: String): App? {
        if (pkg == null) return apps.find { it.pkg == selected }
        if (!isHost(pkg)) return apps.find { it.pkg == pkg }
        return apps.find { it.pkg == selected && isShortcut(it.pkg) && belongs(pkg, it.pkg) }
            ?: apps.filter { isShortcut(it.pkg) && belongs(pkg, it.pkg) && it.inner.isNotEmpty() }.singleOrNull()
    }
}

fun mediaParts(m: MediaController): Set<String> {
    val d = m.metadata; val s = m.playbackState
    fun any(vararg keys: String) = keys.any { !d?.getString(it).isNullOrBlank() }
    val can = s?.actions ?: 0L
    return buildSet {
        if (any(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)) add("title")
        if (any(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)) add("artist")
        if (d?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) != null || d?.getBitmap(MediaMetadata.METADATA_KEY_ART) != null) add("art")
        if ((d?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L) > 0L) add("length")
        if (s != null && s.position >= 0 && s.lastPositionUpdateTime > 0) add("position")
        if (can and (PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE) != 0L) add("play")
        if (can and PlaybackState.ACTION_SKIP_TO_NEXT != 0L) add("next")
        if (can and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L) add("prev")
    }
}

/** YouTube Kids itself: the app the person picked, else Android's own, else the one a container has a shortcut for. Never a website. */
fun findKids(apps: List<App>, chosen: String): App? = apps.find { it.pkg == chosen }
    ?: apps.filter { it.real == YT_KIDS && it.pkg !in VirtualAppBridge.off }.minByOrNull { if (isShortcut(it.pkg)) 1 else 0 }
