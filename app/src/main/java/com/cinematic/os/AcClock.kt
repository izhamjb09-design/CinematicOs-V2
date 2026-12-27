package com.cinematic.os

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * A timer for airconds that offer none through their app: the tablet itself sends the signal later. It works only while the tablet is on and connected, and
 * every place that shows it says so.
 */
object AcClock {
    private val KEY = stringPreferencesKey("acclock")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** When it goes off, 0 for never, and whether it turns the aircond on or off. */
    var at by mutableStateOf(0L); private set
    var turnsOn by mutableStateOf(false); private set
    /** Half hours that were chosen */
    var half by mutableStateOf(0); private set
    /** Set after a signal that did not reach the aircond. */
    var missed by mutableStateOf(""); private set
    private var read = false

    private fun intent(c: Context) = PendingIntent.getBroadcast(c, 71, Intent(c, AcClockReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun arm(c: Context) { val a = c.getSystemService(AlarmManager::class.java); if (at == 0L) a.cancel(intent(c)) else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(c)) }
    private suspend fun keep(c: Context) { val t = "$at;$half;$turnsOn"; c.store.edit { it[KEY] = t } }
    suspend fun load(c: Context) { if (read) return; read = true; val v = runCatching { c.store.data.first()[KEY] }.getOrNull().orEmpty().split(";"); if (v.size == 3 && at == 0L) { at = v[0].toLongOrNull() ?: 0L; half = v[1].toIntOrNull() ?: 0; turnsOn = v[2] == "true" } }
    fun start(c: Context) { val app = c.applicationContext; scope.launch { load(app); if (at > 0L) { if (at < System.currentTimeMillis() - 60_000) { miss(); at = 0L; half = 0; keep(app) } else arm(app) } } }
    fun set(c: Context, halfHours: Int) { val app = c.applicationContext; read = true; missed = ""; half = halfHours; at = if (halfHours == 0) 0L else System.currentTimeMillis() + halfHours * 1_800_000L; turnsOn = !Climate.state.on; arm(app); scope.launch { keep(app) } }
    private fun miss() { missed = say("The timer could not reach the aircond", "Pemasa tidak sampai ke aircond") }
    suspend fun ring(c: Context) {
        load(c); if (at == 0L) return; val want = turnsOn; at = 0L; half = 0; keep(c); ClimateLink.start(c)
        // The connection needs a moment when the launcher was not running
        var n = 0; while (ClimateLink.now != LinkNow.READY && n++ < 60) { if (n == 20) ClimateLink.back(); delay(300) }
        if (ClimateLink.now != LinkNow.READY) { if (ClimateLink.now != LinkNow.DEMO) miss(); return }
        val s = Climate.state; if (s.on == want) return
        Climate.change(c, s.copy(lock = false).power().copy(lock = s.lock)); delay(6000); if (Climate.state.on != want || ClimateLink.now != LinkNow.READY) miss()
    }
}
class AcClockReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val end = goAsync(); CoroutineScope(SupervisorJob() + Dispatchers.Main).launch { try { AcClock.ring(c.applicationContext) } finally { end.finish() } } }
}
