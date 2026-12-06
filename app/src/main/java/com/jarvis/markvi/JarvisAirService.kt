package com.jarvis.markvi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Base64
import androidx.core.app.ServiceCompat
import java.io.ByteArrayOutputStream

object JarvisAirFrames {
    @Volatile private var latest: String? = null
    @Volatile var active: Boolean = false
        internal set
    fun latestAttachment(): Attachment? = latest?.let { Attachment("jarvis-air-live-frame.jpg", "image/jpeg", it) }
    internal fun update(bytes: ByteArray) { latest = Base64.encodeToString(bytes, Base64.NO_WRAP) }
    internal fun clear() { latest = null; active = false }
}

class JarvisAirService : Service() {
    companion object {
        const val ACTION_START = "com.jarvis.markvi.AIR_START"
        const val ACTION_STOP = "com.jarvis.markvi.AIR_STOP"
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"
        private const val CHANNEL = "jarvis_air_capture"
        private const val NOTIFICATION_ID = 411
    }
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCapture()
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_START) return START_NOT_STICKY
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (data == null) { stopSelf(); return START_NOT_STICKY }

        createChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else startForeground(NOTIFICATION_ID, notification)

        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val p = manager.getMediaProjection(resultCode, data) ?: error("MediaProjection unavailable")
            projection = p
            p.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { stopCapture(); stopSelf() }
            }, handler)
            val metrics = resources.displayMetrics
            val width = metrics.widthPixels.coerceAtLeast(1)
            val height = metrics.heightPixels.coerceAtLeast(1)
            val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
            reader = imageReader
            imageReader.setOnImageAvailableListener({ source ->
                val image = try { source.acquireLatestImage() } catch (_: Exception) { null } ?: return@setOnImageAvailableListener
                try {
                    image.use {
                        val plane = it.planes[0]
                        val paddedWidth = plane.rowStride / plane.pixelStride
                        val bitmap = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
                        bitmap.copyPixelsFromBuffer(plane.buffer)
                        val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, height)
                        val output = ByteArrayOutputStream()
                        cropped.compress(Bitmap.CompressFormat.JPEG, 60, output)
                        if (output.size() <= 5 * 1024 * 1024) JarvisAirFrames.update(output.toByteArray())
                        bitmap.recycle()
                        cropped.recycle()
                    }
                } catch (_: Exception) { }
            }, handler)
            display = p.createVirtualDisplay("JARVIS-Air-Live", width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader.surface, null, handler)
            JarvisAirFrames.active = true
        } catch (_: Exception) {
            stopCapture()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "JARVIS Air screen sharing", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, JarvisAirService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(this, 412, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("JARVIS Air is sharing your screen")
            .setContentText("Frames stay on this device until you choose to send one to JARVIS.")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop sharing", stopPending)
            .build()
    }

    private fun stopCapture() {
        try { display?.release() } catch (_: Exception) { }
        display = null
        try { reader?.close() } catch (_: Exception) { }
        reader = null
        try { projection?.stop() } catch (_: Exception) { }
        projection = null
        JarvisAirFrames.clear()
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    override fun onDestroy() { stopCapture(); super.onDestroy() }
}