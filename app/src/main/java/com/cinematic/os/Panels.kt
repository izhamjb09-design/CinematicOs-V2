package com.cinematic.os

import android.net.ConnectivityManager
import android.os.BatteryManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun GamePanel() {
    val context = LocalContext.current
    var status by remember { mutableStateOf("") }
    val factor = LocalPerf.current.updateFactor
    WhileVisible(factor) {
        while (true) {
            val battery = context.getSystemService(BatteryManager::class.java)
                .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val online = context.getSystemService(ConnectivityManager::class.java).activeNetwork != null
            status = say("Battery ", "Bateri ") + "$battery% · " + if (online) say("Online", "Dalam talian") else say("Offline", "Luar talian")
            delay(5000L * factor)
        }
    }
    Column {
        Text(status)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val openPanel = LocalOpenPanel.current
            listOf<Pair<String, () -> Unit>>("Do Not Disturb" to { toggleFocus(context) }, "Brightness" to { openPanel("display") }, "Volume" to { openPanel("sound") }, "Equalizer" to { openPanel("eq") })
                .forEach { (name, click) -> OutlinedButton(click) { Text(tr(name)) } }
        }
    }
}

