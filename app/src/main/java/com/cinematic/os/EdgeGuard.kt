package com.cinematic.os

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Optional, and only the person can switch it on in Android's settings. Android lets nothing but an accessibility
 * service place something over its status bar. While the launcher is in front, an invisible strip on the top edge
 * takes swipes before the tablet's own panel does. For the moment the tablet's bar appears, a strip with the launcher's own
 * picture, renewed all the time, lies over it, so that nothing of the bar is seen. For the two seconds in which an app opens it may also show the launcher's own water drop over it, when that is
 * switched on. In other apps the same strip, 14 dp high, opens the launcher's own panels when the person wants that; see [Over]. The Live Island may stand there too; see [FarIsle]. It is told the name of a screen that opens, and looks only for the tablet's list of recent apps, in whose place the launcher's own comes. It cannot read the screen (canRetrieveWindowContent is false) and it looks at no other app.
 */
class EdgeGuard : AccessibilityService() {
    companion object {
        private var service: EdgeGuard? = null
        /** The tablet's own key for two apps side by side. */
        fun split() = service?.performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN) == true
        fun start(i: Intent, o: android.os.Bundle? = null) { service?.startActivity(i, o) }
        /** Android's own menu to switch off or start again. False when the service is not allowed. */
        fun power() = service?.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG) == true
        private var swipe: ((Boolean) -> Unit)? = null
        private var level = 2
        /** [firm] is the sensitivity from the settings; 0 leaves the tablet's own bar alone. */
        private var window: java.lang.ref.WeakReference<android.view.Window>? = null
        fun attach(firm: Int, over: android.view.Window, onSwipe: (Boolean) -> Unit) { Over.shut(); window = java.lang.ref.WeakReference(over); if (firm == 0) return detach(); level = firm; swipe = onSwipe; service?.show() }
        fun detach() { swipe = null; window = null; service?.rest() }
        /** Whether the strip also stays in other apps, and how sensitive it is there. */
        fun away(on: Boolean, firm: Int) { far = on && firm > 0; if (firm > 0) level = firm; if (swipe == null) service?.rest(); service?.island() }
        private var far = false
        /** The launcher came to the front or left it. */
        fun isle() { service?.island() }
        fun cover() { service?.coverBar() }
        /** The launcher shows its own list, or Home: what lay over the one of the tablet goes. */
        fun listed(wait: Long) { service?.let { it.handler.removeCallbacks(it.unveil); it.handler.postDelayed(it.unveil, wait) } }
        val ready get() = service != null
        /** Android's own picture of the whole screen. */
        fun picture() = service?.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) == true
        /** Shows the drop of [Diving] over whatever opens. It lets every touch through and goes by itself. */
        fun dive() { if (Diving.now?.over == true && service?.water() != true) Diving.now?.let { d -> Diving.now = null; d.go() } }
        fun enabled(context: Context): Boolean {
            val name = ComponentName(context, EdgeGuard::class.java)
            return Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(":")
                .any { ComponentName.unflattenFromString(it) == name }
        }
    }
    private val handler = Handler(Looper.getMainLooper())
    private val uncover = Runnable { bare() }
    private fun bare() { remove(cover); cover = null; mirror = null; other = null; turn++ }
    /** The upper edge of the launcher, copied from its window. */
    private var mirror: android.graphics.Bitmap? = null
    /** Two pictures take turns: one is shown while the other is written. */
    private var other: android.graphics.Bitmap? = null
    private var turn = 0
    private var strip: View? = null
    private var cover: View? = null
    private val windows get() = getSystemService(WindowManager::class.java)

    private var ring: ChargeWindow? = null; private var litAt = 0L
    /** The charger came or went. Only over the lock or with the screen off; the island tells of it at all other times. */
    private val current = object : android.content.BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { handler.removeCallbacks(rings); if (i.action == Intent.ACTION_POWER_DISCONNECTED) { ring?.leave(); return }
        val l = Charging.look; val on = getSystemService(android.os.PowerManager::class.java).isInteractive; if (!l.on || on && lit && !shut) return; night = !on || android.os.SystemClock.elapsedRealtime() - litAt < 1500; handler.postDelayed(rings, l.wait * 1000L) } }
    private var night = false
    private val rings = Runnable { if (ring == null && (night || shut || !lit || !getSystemService(android.os.PowerManager::class.java).isInteractive)) { var w: ChargeWindow? = null; val asleep = !getSystemService(android.os.PowerManager::class.java).isInteractive
        // A screen that was lit for the ring alone goes dark again, unless somebody touched it
        w = ChargeWindow(this, night, asleep) { alone -> if (ring === w) ring = null; if (alone && getSystemService(android.os.PowerManager::class.java).isInteractive) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }; ring = w; val ok = w.show(); android.util.Log.i("CinematicOS", "ring $ok night $night"); if (!ok) ring = null } }
    override fun onServiceConnected() { service = this; Charging.follow(this); registerReceiver(current, android.content.IntentFilter(Intent.ACTION_POWER_CONNECTED).apply { addAction(Intent.ACTION_POWER_DISCONNECTED) }); registerReceiver(dark, android.content.IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_ON) })
        if (swipe != null) show() else reads.launch { val s = runCatching { SysConfig.decode(applicationContext.store.data.first()[SYS].orEmpty()) }.getOrNull() ?: return@launch; away(s.away, s.edge) }
        reads.launch { applicationContext.store.data.collect { p -> val m = ModConfig.decode(p[MODS].orEmpty()); val yes = m.isle && m.far; if (yes != wanted || m.bar != barred) { wanted = yes; barred = m.bar; island() } } } }
    private val reads = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main)
    /** Over the lock of the tablet nothing of the launcher lies at the edge. */
    private val dark = object : android.content.BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_SCREEN_ON) { litAt = android.os.SystemClock.elapsedRealtime(); if (!shut && !lit) handler.postDelayed({ if (!shut) { lit = true; rest(); island() } }, 700); return }; if (i.action == Intent.ACTION_SCREEN_OFF) { handler.removeCallbacks(rings); ring?.gone(); lit = false; Over.shut(); hide(); island() } else { lit = true; if (!night || getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure) ring?.leave(); rest(); island() } } }
    /** Whether the app in front hides the bars of the tablet. */
    @Suppress("DEPRECATION") private fun bars(v: View) = if (android.os.Build.VERSION.SDK_INT >= 30) v.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.statusBars()) == false else v.windowSystemUiVisibility and View.SYSTEM_UI_FLAG_FULLSCREEN != 0
    private var isle: FarIsle? = null; private var upper: FarBar? = null; private var wanted = false; private var barred = false; private var lit = true
    /** The island over other apps: only while the person wants it, the screen is on and open, and the launcher is not in front. */
    private fun island() { val top = barred && far && lit && !Over.home && !shut; if (top && upper == null) { isle?.gone(); isle = null; upper = FarBar(this).takeIf { it.open() } } else if (!top) { upper?.gone(); upper = null }
        val yes = wanted && lit && !Over.home && !shut; if (yes && isle == null) isle = FarIsle(this).takeIf { it.open() } else if (!yes) { isle?.gone(); isle = null }; handler.removeCallbacks(looks); if (isle != null || upper != null) looks.run(); android.util.Log.i("CinematicOS", "island ${isle != null} bar ${upper != null} wanted $wanted barred $barred far $far lit $lit home ${Over.home}") }
    private val looks = object : Runnable { override fun run() { if (isle == null && upper == null) return; Bars.look(this@EdgeGuard); handler.removeCallbacks(this); handler.postDelayed(this, 2000) } }
    private val shut get() = getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked
    /** The launcher is not in front: the strip stays for the panels over other apps, or goes. */
    private fun rest() { bare(); if (swipe != null || far && !shut) show() else hide() }
    /** The tablet's launchers and its system bar: nothing else can show the list of recent apps. Names of other screens are passed over. */
    private val shells by lazy { packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }.toSet() + "com.android.systemui" - packageName - "com.android.settings" }
    private var last = 0L
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (isle != null || upper != null) { Bars.look(this); handler.removeCallbacks(looks); handler.postDelayed(looks, 500) }
        val shell = event.packageName?.toString() in shells; if (!shell) return
        val name = event.className?.toString().orEmpty(); val now = android.os.SystemClock.uptimeMillis()
        if (now < Recents.learning && canTeach(true, name)) Recents.learned(this, name)
        if (!Recents.takes(this) || now - last < 900 || !isRecents(true, name, Recents.taught(this)) || getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return
        last = now; handler.removeCallbacks(take); handler.postDelayed(take, 320); veil?.gone(); veil = ListCover(this).takeIf { it.open() }; handler.removeCallbacks(unveil); handler.postDelayed(unveil, 2200)
    }
    private fun direct() = runCatching { startActivity(Intent(this, MainActivity::class.java).setAction(Recents.SHOW).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
    /**
     * The tablet's list is first left the regular way, by going Home, and the launcher then shows its own. Opening the launcher straight over the list while its movement
     * still runs can leave the list lying on top.
     */
    private var veil: ListCover? = null; private val unveil = Runnable { veil?.leave(); veil = null }
    private val take = Runnable { if (Recents.home > last - 600) { unveil.run(); return@Runnable }
        Recents.asked = android.os.SystemClock.uptimeMillis()
        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == packageName
        if (home && performGlobalAction(GLOBAL_ACTION_HOME)) handler.postDelayed({ if (Recents.asked > 0) direct() }, 1200) else direct()
    }
    override fun onInterrupt() {}
    override fun onUnbind(intent: Intent?): Boolean { hide(); isle?.gone(); isle = null; upper?.gone(); upper = null; veil?.gone(); veil = null; ring?.gone(); runCatching { unregisterReceiver(current) }; runCatching { unregisterReceiver(dark) }; reads.cancel(); service = null; return super.onUnbind(intent) }

    private fun add(view: View, height: Int, extra: Int) = runCatching {
        windows.addView(view, WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, height, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or extra,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP })
    }.isSuccess
    private fun remove(view: View?) { if (view != null) runCatching { windows.removeViewImmediate(view) } }

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        if (strip != null) return
        val density = resources.displayMetrics.density
        val view = View(this)
        var start = 0f
        var side = 0f
        var done = false
        var over = false; var lastY = 0f; var pace: android.view.VelocityTracker? = null
        view.setOnTouchListener { v, e ->
            if (e.actionMasked != MotionEvent.ACTION_MOVE) android.util.Log.i("CinematicOS", "strip ${MotionEvent.actionToString(e.actionMasked)} ${e.rawX.toInt()},${e.rawY.toInt()} high ${v.height}")
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { start = e.rawY; side = e.x; done = false; over = false; coverBar() }
                MotionEvent.ACTION_MOVE -> {
                    if (e.rawY - start > 6 * density) coverBar()
                    if (over) { pace?.addMovement(e); Over.pull((e.rawY - lastY) / density); lastY = e.rawY }
                    if (!done) EdgeRule.side(level, side / density, 0f, (e.x - side) / density, (e.rawY - start) / density, v.width / density, e.pointerCount)?.let { done = true; val own = swipe
                        if (own != null) own(it == Side.LEFT) else if (!shut) { over = true; lastY = e.rawY; pace = android.view.VelocityTracker.obtain().also { p -> p.addMovement(e) }; Bars.look(this); Over.open(this, it, if (android.os.Build.VERSION.SDK_INT >= 30) Bars.hidden else bars(v)) } }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { // Where the tablet shows its own bar it takes such a swipe away after some millimetres. The finger was already on its way down then, so it counts
                    if (e.actionMasked == MotionEvent.ACTION_CANCEL && !done) EdgeRule.side(level, side / density, 0f, (e.x - side) / density, (e.rawY - start) / density, v.width / density, e.pointerCount, 9f)?.let { done = true; val own = swipe; if (own != null) own(it == Side.LEFT) else if (!shut) { over = true; Bars.look(this); Over.open(this, it, Bars.hidden) } }
                    if (over) { over = false; pace?.computeCurrentVelocity(1000); Over.let((pace?.yVelocity ?: 0f) / density); pace?.recycle(); pace = null; handler.postDelayed(tidy, 120); handler.postDelayed(tidy, 700) } }
            }
            true
        }
        if (add(view, (14 * density).toInt(), 0)) strip = view
    }

    /** The tablet's own shade may have heard of the same swipe. It would lie open below the launcher's panel, so it is closed; nothing happens when it is shut already. */
    @Suppress("DEPRECATION", "MissingPermission") private val tidy = Runnable { if (android.os.Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE) else runCatching { sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)) } }
    private var drop: View? = null
    private var owner: OverOwner? = null
    private val dry = Runnable { dried() }
    private fun dried() { handler.removeCallbacks(dry); remove(drop); drop = null; owner?.end(); owner = null; if (Diving.now?.over == true) Diving.now = null }
    private fun water(): Boolean { dried0(); val o = OverOwner()
        val view = androidx.compose.ui.platform.ComposeView(this).apply { setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
            setContent { WaterDive(true); if (Diving.now == null) androidx.compose.runtime.LaunchedEffect(Unit) { handler.post(dry) } } }
        val ok = add(view, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
        if (ok) { drop = view; owner = o; handler.postDelayed(dry, 7000) } else o.end(); return ok }
    private fun dried0() { handler.removeCallbacks(dry); remove(drop); drop = null; owner?.end(); owner = null }

    private fun coverBar() {
        handler.removeCallbacks(uncover)
        handler.postDelayed(uncover, 1300)
        if (mirror != null) return
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        val height = maxOf(if (id > 0) resources.getDimensionPixelSize(id) else 0, (24 * resources.displayMetrics.density).toInt())
        val wide = window?.get()?.decorView?.width ?: return; if (wide < 8) return
        fun empty() = android.graphics.Bitmap.createBitmap(wide, height, android.graphics.Bitmap.Config.ARGB_8888)
        mirror = empty(); other = empty(); turn++; renew(turn, height)
    }
    /** Copies the edge again and again while the strip is there. The strip only appears once it has a picture, and never without one. */
    private fun renew(mine: Int, height: Int) {
        val from = window?.get(); val b = mirror; if (mine != turn) return; if (from == null || b == null || !from.decorView.isAttachedToWindow) return bare()
        runCatching { android.view.PixelCopy.request(from, android.graphics.Rect(0, 0, b.width, height), b, { ok ->
            if (mine == turn) { if (ok != android.view.PixelCopy.SUCCESS) bare() else {
                val c = cover; if (c != null) (c as android.widget.ImageView).setImageBitmap(b) else { val v = android.widget.ImageView(this).apply { scaleType = android.widget.ImageView.ScaleType.FIT_XY; setImageBitmap(b) }; if (add(v, height, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)) cover = v }
                mirror = other; other = b
                handler.postDelayed({ renew(mine, height) }, 24) } } }, handler) }.onFailure { bare() }
    }

    private fun hide() {
        handler.removeCallbacks(uncover)
        remove(strip); strip = null
        bare()
    }
}
