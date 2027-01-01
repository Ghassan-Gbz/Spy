package com.gbz.spycamera.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.gbz.spycamera.MainActivity
import com.gbz.spycamera.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Transparent Foreground Service for active camera streaming.
 * Guarantees an unmistakable persistent notification whenever the camera is streaming
 * and provides a one-tap "Stop Streaming" action button.
 */
class CameraStreamingForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "gbz_camera_streaming_channel"
        const val NOTIFICATION_ID = 4001
        const val ACTION_START = "com.gbz.spycamera.action.START_STREAM_SERVICE"
        const val ACTION_STOP = "com.gbz.spycamera.action.STOP_STREAM_SERVICE"
        const val EXTRA_VIEWER_NAME = "viewer_name"
        const val EXTRA_PROFILE = "profile_label"

        private val _stopRequestedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
        val stopRequestedEvents = _stopRequestedEvents.asSharedFlow()

        fun ensureChannel(context: Context) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_streaming),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_desc)
                    setShowBadge(true)
                }
                mgr.createNotificationChannel(channel)
            }
        }

        fun start(context: Context, viewerName: String, profileLabel: String) {
            ensureChannel(context)
            val intent = Intent(context, CameraStreamingForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_VIEWER_NAME, viewerName)
                putExtra(EXTRA_PROFILE, profileLabel)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CameraStreamingForegroundService::class.java))
        }
    }

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                _stopRequestedEvents.tryEmit(Unit)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val viewer = intent.getStringExtra(EXTRA_VIEWER_NAME) ?: "Authorized Viewer"
                val profile = intent.getStringExtra(EXTRA_PROFILE) ?: "720p"
                val notification = buildNotification(viewer, profile)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                acquireWakeLock()
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(viewerName: String, profileLabel: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, CameraStreamingForegroundService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_gbz_logo)
            .setContentTitle("GBZ Spy Camera — Camera Active")
            .setContentText("Live video streaming to $viewerName ($profileLabel)")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(
                android.R.drawable.ic_media_pause,
                getString(R.string.action_stop_streaming),
                stopIntent
            )
            .build()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GBZSpyCamera::StreamLock").apply {
            acquire(60 * 60 * 1000L) // 1 hour safety cap
        }
    }

    override fun onDestroy() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        super.onDestroy()
    }
}
