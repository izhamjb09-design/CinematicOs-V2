package com.cinematic.os

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Records the screen with Android's own projection, after the system question is accepted. Picture only, no sound. */
class ScreenRecorder : Service() {
    companion object {
        var running by mutableStateOf(false)
            private set
        private const val STOP = "stop"
        fun start(context: Context, code: Int, data: Intent) { context.startForegroundService(Intent(context, ScreenRecorder::class.java).putExtra("code", code).putExtra("data", data)) }
        fun stop(context: Context) { context.startService(Intent(context, ScreenRecorder::class.java).setAction(STOP)) }
    }
    private var projection: MediaProjection? = null
    private var recorder: MediaRecorder? = null
    private var display: VirtualDisplay? = null
    private var target: Uri? = null
    private var file: ParcelFileDescriptor? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP || intent == null) { finish(true); return START_NOT_STICKY }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("record", say("Screen recording", "Rakaman skrin"), NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 1, Intent(this, ScreenRecorder::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        startForeground(7, Notification.Builder(this, "record").setSmallIcon(R.drawable.ic_mark_plain).setContentTitle(say("Recording the screen", "Sedang merakam skrin"))
            .setContentText(say("Tap to stop and save", "Ketik untuk henti dan simpan")).setContentIntent(stop).setOngoing(true).build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        if (running) return START_NOT_STICKY
        @Suppress("DEPRECATION") val data = intent.getParcelableExtra<Intent>("data")
        val ok = data != null && runCatching { begin(intent.getIntExtra("code", 0), data) }.isSuccess
        if (!ok) { tell(say("Recording could not start", "Rakaman tidak dapat dimulakan")); finish(false) }
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun begin(code: Int, data: Intent) {
        val screen = resources.displayMetrics
        val long = maxOf(screen.widthPixels, screen.heightPixels)
        val scale = minOf(1f, 1920f / long)
        // Encoders want sizes in steps of 16
        val width = (screen.widthPixels * scale).toInt() / 16 * 16
        val height = (screen.heightPixels * scale).toInt() / 16 * 16
        val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "CinematicOS_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/CinematicOS")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        })!!
        target = uri
        file = contentResolver.openFileDescriptor(uri, "rw")!!
        val rec = MediaRecorder()
        recorder = rec
        rec.setVideoSource(MediaRecorder.VideoSource.SURFACE)
        rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        rec.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
        rec.setVideoSize(width, height)
        rec.setVideoFrameRate(30)
        rec.setVideoEncodingBitRate(8_000_000)
        rec.setOutputFile(file!!.fileDescriptor)
        rec.prepare()
        val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data)!!
        projection = p
        p.registerCallback(object : MediaProjection.Callback() { override fun onStop() { finish(true) } }, Handler(Looper.getMainLooper()))
        display = p.createVirtualDisplay("CinematicOS", width, height, screen.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, rec.surface, null, null)
        rec.start()
        running = true
    }

    private fun finish(keep: Boolean) {
        val was = running
        running = false
        val saved = was && runCatching { recorder?.stop() }.isSuccess
        runCatching { recorder?.release() }; recorder = null
        runCatching { display?.release() }; display = null
        val p = projection; projection = null
        runCatching { p?.stop() }
        runCatching { file?.close() }; file = null
        target?.let { uri ->
            if (saved && keep) { contentResolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null); tell(say("Saved to Movies/CinematicOS", "Disimpan ke Movies/CinematicOS")) }
            else runCatching { contentResolver.delete(uri, null, null) }
        }
        target = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onDestroy() { if (running) finish(true); super.onDestroy() }
    private fun tell(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
