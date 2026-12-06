package com.ricq.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ricq.app.MainActivity
import com.ricq.app.R

/**
 * Keeps a call alive while RICQ is in the background and shows the system call
 * notification. An incoming call is posted as a high-priority notification with
 * a full-screen intent, so the call screen opens even over the lock screen.
 */
class CallService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val name = intent?.getStringExtra(EXTRA_NAME) ?: "Звонок"
        val video = intent?.getBooleanExtra(EXTRA_VIDEO, false) == true
        val incoming = intent?.getBooleanExtra(EXTRA_INCOMING, false) == true
        val notification = buildNotification(this, name, video, incoming)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var types = 0
            if (granted(this, Manifest.permission.RECORD_AUDIO)) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (video && granted(this, Manifest.permission.CAMERA)) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            if (types == 0) {
                startForeground(NOTIFICATION_ID, notification)
            } else {
                startForeground(NOTIFICATION_ID, notification, types)
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val CHANNEL = "ricq_calls"
        private const val NOTIFICATION_ID = 7401
        private const val EXTRA_NAME = "name"
        private const val EXTRA_VIDEO = "video"
        private const val EXTRA_INCOMING = "incoming"

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL) != null) return
            val channel = NotificationChannel(
                CHANNEL,
                "Звонки RICQ",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Входящие и активные звонки Telegram"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }

        private fun buildNotification(
            context: Context,
            name: String,
            video: Boolean,
            incoming: Boolean,
        ) = run {
            ensureChannel(context)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("ricq_call", true)
            }
            val pending = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_call_notification)
                .setContentTitle(if (incoming) "Входящий звонок" else "RICQ · звонок")
                .setContentText(if (video) "$name · видео" else name)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setShowWhen(false)
                .setContentIntent(pending)
                .setFullScreenIntent(pending, incoming)
                .build()
        }

        /** Shows the incoming call without starting a foreground service. */
        fun incoming(context: Context, name: String, video: Boolean) {
            runCatching {
                ensureChannel(context)
                context.getSystemService(NotificationManager::class.java)
                    ?.notify(NOTIFICATION_ID, buildNotification(context, name, video, true))
            }
        }

        /** Ongoing call: notification plus a microphone/camera foreground service. */
        fun start(context: Context, name: String, video: Boolean) {
            runCatching {
                ensureChannel(context)
                context.getSystemService(NotificationManager::class.java)
                    ?.notify(NOTIFICATION_ID, buildNotification(context, name, video, false))
            }
            runCatching {
                val intent = Intent(context, CallService::class.java)
                    .putExtra(EXTRA_NAME, name)
                    .putExtra(EXTRA_VIDEO, video)
                    .putExtra(EXTRA_INCOMING, false)
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, CallService::class.java)) }
            runCatching {
                context.getSystemService(NotificationManager::class.java)
                    ?.cancel(NOTIFICATION_ID)
            }
        }
    }
}
