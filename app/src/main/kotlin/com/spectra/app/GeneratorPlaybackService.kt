package com.spectra.app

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
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Keeps the active signal generator alive while SPECTRA is in the background. The native Oboe
 * output stream is owned by [SignalOutputManager]; this service only promotes the process to a
 * media-playback foreground service with an ongoing notification and a Stop action. It stops
 * itself as soon as the generator reports idle, such as after audio-focus loss or a focus action.
 */
class GeneratorPlaybackService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var statusJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val container = (application as? SpectraApplication)?.container
            serviceScope.launch {
                container?.generator?.stop()
                stopPlaybackService()
            }
            return START_NOT_STICKY
        }
        promoteToForeground()
        if (statusJob == null) {
            val container = (application as SpectraApplication).container
            statusJob = serviceScope.launch {
                var sawActive = false
                val startupGrace = launch {
                    // Never leave an orphaned foreground notification if the stream fails before
                    // the first running telemetry frame is observed.
                    delay(STARTUP_GRACE_MS)
                    if (!sawActive) stopPlaybackService()
                }
                container.generator.status.collect { status ->
                    if (status.isActive) {
                        sawActive = true
                        startupGrace.cancel()
                    } else if (sawActive) {
                        stopPlaybackService()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteToForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, GeneratorPlaybackService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_generator)
            .setContentTitle(getString(R.string.generator_service_notification_title))
            .setContentText(getString(R.string.generator_service_notification_text))
            .setContentIntent(openPendingIntent)
            .setOngoing(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                0,
                getString(R.string.generator_service_notification_stop),
                stopPendingIntent,
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.generator_service_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.generator_service_channel_description)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun stopPlaybackService() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        statusJob?.cancel()
        serviceScope.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "spectra_generator_playback"
        private const val NOTIFICATION_ID = 4104
        private const val STARTUP_GRACE_MS = 2_500L
        const val ACTION_STOP = "com.spectra.app.action.STOP_GENERATOR"

        /** Promote to a foreground playback service; safe to call only while app is visible. */
        fun start(context: Context) {
            val intent = Intent(context, GeneratorPlaybackService::class.java)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: IllegalStateException) {
                // Android 12+ can reject foreground promotion if the app is already backgrounded.
                // The native output stream still runs; the next visible start promotes normally.
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GeneratorPlaybackService::class.java))
        }
    }
}
