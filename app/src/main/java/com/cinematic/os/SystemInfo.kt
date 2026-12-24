package com.cinematic.os

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import java.io.File
import java.text.DateFormat
import java.util.Date

fun say(en: String, ms: String) = if (malay) ms else en
fun notAvailable() = say("Not Available", "Tidak Tersedia")
fun yesNo(value: Boolean) = if (value) say("Yes", "Ya") else say("No", "Tidak")

data class Info(val label: String, val value: String)

data class Battery(val percent: Int?, val charging: Boolean?, val temperature: Float?,
                   val voltage: Int?, val health: String?, val technology: String?)

fun battery(context: Context): Battery {
    val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?: return Battery(null, null, null, null, null, null)
    val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val temperature = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
    val voltage = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
    val health = when (i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
        BatteryManager.BATTERY_HEALTH_GOOD -> say("Good", "Baik")
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> say("Overheating", "Terlalu panas")
        BatteryManager.BATTERY_HEALTH_COLD -> say("Cold", "Sejuk")
        BatteryManager.BATTERY_HEALTH_DEAD -> say("Dead", "Rosak")
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> say("Over voltage", "Voltan berlebihan")
        else -> null
    }
    return Battery(
        if (level >= 0 && scale > 0) level * 100 / scale else null,
        if (status < 0) null else status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
        if (temperature == Int.MIN_VALUE) null else temperature / 10f,
        voltage.takeIf { it > 0 }, health, i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY))
}

fun memory(context: Context) = ActivityManager.MemoryInfo().also {
    context.getSystemService(ActivityManager::class.java).getMemoryInfo(it)
}

/** Idle and total ticks. Android 8 and later normally blocks this file, then the result is null. */
fun cpuTicks(): Pair<Long, Long>? = runCatching {
    val parts = File("/proc/stat").bufferedReader().use { it.readLine() }.split(Regex("\\s+")).drop(1).take(8).map { it.toLong() }
    (parts[3] + parts[4]) to parts.sum()
}.getOrNull()

private fun physicalDisplay(context: Context) =
    context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)

fun resolution(context: Context): String =
    physicalDisplay(context)?.mode?.let { "${it.physicalWidth} × ${it.physicalHeight}" } ?: notAvailable()

fun uptime(): String = formatDuration(SystemClock.elapsedRealtime())

fun thermal(context: Context): String = when (context.getSystemService(PowerManager::class.java).currentThermalStatus) {
    PowerManager.THERMAL_STATUS_NONE -> say("Normal", "Normal")
    PowerManager.THERMAL_STATUS_LIGHT -> say("Slightly warm", "Suam sedikit")
    PowerManager.THERMAL_STATUS_MODERATE -> say("Warm", "Suam")
    PowerManager.THERMAL_STATUS_SEVERE, PowerManager.THERMAL_STATUS_CRITICAL,
    PowerManager.THERMAL_STATUS_EMERGENCY, PowerManager.THERMAL_STATUS_SHUTDOWN -> say("Hot", "Panas")
    else -> notAvailable()
}

fun dashboardRows(context: Context): List<Info> {
    val b = battery(context)
    val m = memory(context)
    return listOf(
        Info(say("RAM used", "RAM digunakan"), "${formatBytes(m.totalMem - m.availMem)} / ${formatBytes(m.totalMem)}"),
        Info(say("RAM available", "RAM tersedia"), formatBytes(m.availMem)),
        Info(say("Battery", "Bateri"), b.percent?.let { "$it%" } ?: notAvailable()),
        Info(say("Charging", "Mengecas"), b.charging?.let(::yesNo) ?: notAvailable()),
        Info(say("Battery temperature", "Suhu bateri"), b.temperature?.let { "$it °C" } ?: notAvailable()),
        Info(say("Thermal state", "Keadaan haba"), thermal(context)),
        Info(say("Screen resolution", "Resolusi skrin"), resolution(context)),
        Info(say("Date and time", "Tarikh dan masa"), DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM).format(Date())),
        Info(say("Time since restart", "Masa sejak dihidupkan"), uptime())
    )
}

/** Cards of device information, as (title, rows). */
fun deviceCards(context: Context): List<Pair<String, List<Info>>> {
    val pm = context.packageManager
    val metrics = context.resources.displayMetrics
    val b = battery(context)
    val m = memory(context)
    val soc = if (Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL != Build.UNKNOWN) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE
    val name = runCatching { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
    val version = runCatching { pm.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    val features = listOf(
        "Camera" to PackageManager.FEATURE_CAMERA_ANY, "Flash" to PackageManager.FEATURE_CAMERA_FLASH,
        "Bluetooth" to PackageManager.FEATURE_BLUETOOTH, "Wi-Fi" to PackageManager.FEATURE_WIFI,
        "GPS" to PackageManager.FEATURE_LOCATION_GPS, "NFC" to PackageManager.FEATURE_NFC,
        "Microphone" to PackageManager.FEATURE_MICROPHONE, "Fingerprint" to PackageManager.FEATURE_FINGERPRINT,
        "Telephony" to PackageManager.FEATURE_TELEPHONY)
    val sensors = context.getSystemService(SensorManager::class.java).getSensorList(Sensor.TYPE_ALL)
    return listOf(
        say("Device", "Peranti") to listOf(
            Info(say("Manufacturer", "Pengeluar"), Build.MANUFACTURER),
            Info("Model", Build.MODEL),
            Info(say("Device name", "Nama peranti"), name ?: notAvailable()),
            Info(say("Android version", "Versi Android"), Build.VERSION.RELEASE),
            Info(say("API level", "Tahap API"), Build.VERSION.SDK_INT.toString()),
            Info(say("Launcher version", "Versi launcher"), version ?: notAvailable())),
        say("Display", "Paparan") to listOf(
            Info(say("Screen resolution", "Resolusi skrin"), resolution(context)),
            Info(say("Density", "Ketumpatan"), "${metrics.densityDpi} dpi (${metrics.density}x)"),
            Info(say("Refresh rate", "Kadar segar semula"), physicalDisplay(context)?.let { "${it.refreshRate.toInt()} Hz" } ?: notAvailable())),
        say("Processor and memory", "Pemproses dan memori") to listOf(
            Info(say("Processor", "Pemproses"), soc),
            Info(say("CPU cores", "Teras CPU"), Runtime.getRuntime().availableProcessors().toString()),
            Info(say("Architecture", "Seni bina"), Build.SUPPORTED_ABIS.joinToString()),
            Info(say("Total RAM", "Jumlah RAM"), formatBytes(m.totalMem)),
            Info(say("Available RAM", "RAM tersedia"), formatBytes(m.availMem))),
        say("Battery", "Bateri") to listOf(
            Info(say("Level", "Tahap"), b.percent?.let { "$it%" } ?: notAvailable()),
            Info(say("Health", "Kesihatan"), b.health ?: notAvailable()),
            Info(say("Temperature", "Suhu"), b.temperature?.let { "$it °C" } ?: notAvailable()),
            Info(say("Voltage", "Voltan"), b.voltage?.let { "$it mV" } ?: notAvailable()),
            Info(say("Technology", "Teknologi"), b.technology ?: notAvailable())),
        say("Hardware", "Perkakasan") to features.map { (label, f) -> Info(label, yesNo(pm.hasSystemFeature(f))) },
        say("Sensors", "Penderia") + " (${sensors.size})" to sensors.mapIndexed { i, s -> Info("${i + 1}", s.name) }
    )
}
