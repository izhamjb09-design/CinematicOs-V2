package com.cinematic.os

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.content.Context
import android.media.*
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private fun linkOf(type: Int) = when (type) {
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26 /* BLE headset */, 27 /* BLE speaker */ -> Link.BLUETOOTH
    AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC, 29 /* eARC */ -> Link.HDMI
    AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> Link.USB
    AudioDeviceInfo.TYPE_LINE_DIGITAL -> Link.OPTICAL
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_LINE_ANALOG -> Link.WIRED
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> Link.SPEAKER
    else -> Link.OTHER
}

private fun output(d: AudioDeviceInfo): Output {
    val channels = maxOf(d.channelCounts.maxOrNull() ?: 0, d.channelMasks.maxOfOrNull { Integer.bitCount(it) } ?: 0)
    val formats = d.encodings.toList().mapNotNull { when (it) { AudioFormat.ENCODING_PCM_16BIT, AudioFormat.ENCODING_PCM_FLOAT -> "PCM"; AudioFormat.ENCODING_AC3 -> "Dolby Digital"; AudioFormat.ENCODING_E_AC3 -> "Dolby Digital Plus"; AudioFormat.ENCODING_E_AC3_JOC -> "Dolby Atmos (DD+)"; AudioFormat.ENCODING_AC4 -> "Dolby AC-4"; AudioFormat.ENCODING_DTS -> "DTS"; AudioFormat.ENCODING_DTS_HD -> "DTS-HD"; AudioFormat.ENCODING_DOLBY_TRUEHD -> "Dolby TrueHD"; else -> null } }.distinct()
    return Output(linkOf(d.type), d.productName.toString(), channels, formats)
}

/** Outputs Android currently lists, external ones first. */
fun audioOutputs(context: Context): List<Output> = context.getSystemService(AudioManager::class.java)
    .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    .filter { linkOf(it.type) != Link.OTHER }
    .map(::output).distinct()
    .sortedBy { listOf(Link.HDMI, Link.USB, Link.OPTICAL, Link.BLUETOOTH, Link.WIRED, Link.SPEAKER).indexOf(it.link) }

/** Plays one channel of a real 5.1 stream, but only if Android actually routes it to a multichannel output. */
private fun playChannel(channel: Int, report: (String) -> Unit): AudioTrack? {
    val samples = channelTone(channel)
    val track = runCatching {
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(48000)
                .setChannelMask(AudioFormat.CHANNEL_OUT_5POINT1).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(samples.size * 2).build()
    }.getOrNull() ?: run { report(say("Android could not open a 5.1 stream on this route.", "Android tidak dapat membuka strim 5.1 pada laluan ini.")); return null }
    track.write(samples, 0, samples.size)
    track.setVolume(0f)
    track.play()
    Handler(Looper.getMainLooper()).postDelayed({
        runCatching {
            val routed = track.routedDevice?.let(::output)
            if (surround(routed) == Surround.REPORTED) {
                track.stop(); track.reloadStaticData(); track.setVolume(1f); track.play()
                report(say("Playing on ", "Dimainkan pada ") + CHANNELS_51[channel] + " · " + routed?.name)
            } else {
                track.stop()
                report(say("Test stopped: Android is not sending this to a multichannel output.", "Ujian dihentikan: Android tidak menghantar ini ke output berbilang saluran."))
            }
        }
    }, 200)
    return track
}

@SuppressLint("MissingPermission")
@Composable
fun TheaterScreen(store: HubStore) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    var changed by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    var track by remember { mutableStateOf<AudioTrack?>(null) }
    DisposableEffect(Unit) {
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) { changed++ }
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) { changed++ }
        }
        audio.registerAudioDeviceCallback(callback, null)
        onDispose { audio.unregisterAudioDeviceCallback(callback); runCatching { track?.release() } }
    }
    changed
    val outputs = audioOutputs(context)
    val main = outputs.firstOrNull()
    val route = context.getSystemService(MediaRouter::class.java).getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO).name.toString()
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    val bonded = bondedDevices(context).filter { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }
    val saved = store.get("theater")
    Column(Modifier.fillMaxSize().smoothScroll(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HubCard {
            val external = main != null && main.link != Link.SPEAKER
            Heading((if (external) "● " else "○ ") + if (external) main!!.name else say("No external audio connected", "Tiada audio luaran disambung"))
            Text(say("Android route: ", "Laluan Android: ") + route)
            Text(say("Media volume", "Kelantangan media"))
            Slider(volume, { volume = it; audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.roundToInt(), 0) }, valueRange = 0f..max.toFloat(),
                enabled = !audio.isVolumeFixed)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS) }) { Text(say("Connect / Disconnect", "Sambung / Putus")) }
                OutlinedButton({ openSettings(context, "android.settings.panel.action.VOLUME") }) { Text(say("Output selection", "Pilih output")) }
                TextButton({ changed++ }) { Text(say("Refresh", "Muat semula")) }
            }
        }
        HubCard {
            Heading(say("Home theater shortcut", "Pintasan home theater"))
            if (saved.isNotEmpty()) {
                Text("★ " + store.get("theaterName"))
                Row { Button({ openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS) }) { Text(say("Reconnect", "Sambung semula")) }
                    TextButton({ store.put("theater", ""); store.put("theaterName", "") }) { Text(say("Forget shortcut", "Buang pintasan")) } }
            }
            if (bonded.isEmpty()) Text(say("No paired Bluetooth audio devices are visible. Pair the receiver in Bluetooth settings, and allow the permission in Bluetooth Device Center.",
                "Tiada peranti audio Bluetooth berpasangan kelihatan. Pasangkan receiver dalam tetapan Bluetooth, dan benarkan kebenaran di Pusat Peranti Bluetooth."))
            bonded.forEach { d ->
                val uuids = d.uuids?.map { it.uuid.toString().substring(4, 8) }.orEmpty()
                val profiles = listOf("110b" to "A2DP", "110c" to "AVRCP", "110e" to "AVRCP", "111e" to "HFP", "1108" to "HSP")
                    .filter { it.first in uuids }.map { it.second }.distinct()
                TextButton({ store.put("theater", d.address); store.put("theaterName", d.name ?: d.address) }) {
                    Text((d.name ?: d.address) + " · " + profiles.joinToString().ifEmpty { say("profiles unknown", "profil tidak diketahui") })
                }
            }
        }
        HubCard {
            Heading(say("Audio compatibility", "Keserasian audio"))
            if (outputs.isEmpty()) Text(say("Android reports no outputs.", "Android tidak melaporkan sebarang output."))
            outputs.forEach { o ->
                Text("${o.link.name} · ${o.name} · " + if (o.channels > 0) say("${o.channels} channels reported", "${o.channels} saluran dilaporkan") else say("channels not reported", "saluran tidak dilaporkan"))
                Text(say("Formats: ", "Format: ") + o.formats.joinToString(", ").ifEmpty { say("not reported", "tidak dilaporkan") }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider()
            Text(when (surround(main)) {
                Surround.STEREO_ONLY -> if (main?.link == Link.BLUETOOTH)
                    say("Stereo Bluetooth. Standard Bluetooth (A2DP) audio is stereo, so this is NOT true 5.1. A receiver may upmix it to all speakers, which is still not discrete 5.1.",
                        "Bluetooth Stereo. Audio Bluetooth biasa (A2DP) ialah stereo, jadi ini BUKAN 5.1 sebenar. Receiver mungkin mengembangkannya ke semua pembesar suara, tetapi itu masih bukan 5.1 diskret.")
                else say("This output is stereo. True 5.1 is not available on it.", "Output ini stereo. 5.1 sebenar tidak tersedia padanya.")
                Surround.REPORTED -> say("Android reports ${main?.channels} channels on ${main?.name}. Run the test below and listen to confirm the receiver plays each speaker.",
                    "Android melaporkan ${main?.channels} saluran pada ${main?.name}. Jalankan ujian di bawah dan dengar untuk sahkan receiver memainkan setiap pembesar suara.")
                Surround.NOT_REPORTED -> say("Android does not report the channels of this output, so 5.1 cannot be confirmed.", "Android tidak melaporkan saluran output ini, jadi 5.1 tidak dapat disahkan.")
            })
            if (surround(main) != Surround.REPORTED) Text(say("For true 5.1, the receiver needs a multichannel connection: HDMI (ARC/eARC on the TV side), USB audio, or the maker's own wireless system. Optical carries 5.1 only as Dolby or DTS. Check that your tablet and adapter support video or audio out over USB-C.",
                "Untuk 5.1 sebenar, receiver perlukan sambungan berbilang saluran: HDMI (ARC/eARC di bahagian TV), audio USB, atau sistem tanpa wayar pengeluar. Optik membawa 5.1 hanya sebagai Dolby atau DTS. Semak sama ada tablet dan adapter anda menyokong output video atau audio melalui USB-C."))
        }
        HubCard {
            Heading(say("5.1 channel test", "Ujian saluran 5.1"))
            val can = surround(main) == Surround.REPORTED
            CHANNELS_51.indices.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { i ->
                        OutlinedButton({ runCatching { track?.release() }; track = playChannel(i) { status = it } }, Modifier.weight(1f), enabled = can) { Text(CHANNELS_51[i]) }
                    }
                }
            }
            Text(if (!can) say("Disabled: the current output cannot carry discrete 5.1.", "Dinyahaktifkan: output semasa tidak boleh membawa 5.1 diskret.") else status)
            Text(say("Android gives apps no separate volume for each speaker. Set speaker levels on the receiver.", "Android tidak memberi aplikasi kelantangan berasingan bagi setiap pembesar suara. Laraskan pada receiver."), style = MaterialTheme.typography.bodySmall)
        }
    }
}
