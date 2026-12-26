package com.flowbench.companion.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.flowbench.companion.ui.i18n.AppStrings

/**
 * Lightweight foreground service that hosts FlowBench's ongoing live status notification
 * and keeps status polling alive while the app is in the background.
 */
class CompanionMonitorService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_LIVE) {
            isRunning = false
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            onUserStopped?.invoke()
            return START_NOT_STICKY
        }

        val content = latestContent ?: LiveStatusNotificationContent(
            title = "FlowBench",
            body = latestStrings.l("正在同步电脑与服务器状态", "Syncing PC and server status"),
        )
        val notification = CompanionNotificationHelper.buildLiveNotification(
            context = this,
            content = content,
            strings = latestStrings,
        )
        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                CompanionNotificationIds.LIVE_STATUS,
                notification,
                fgsType,
            )
            isRunning = true
        } catch (_: Exception) {
            isRunning = false
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        isRunning = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        onTimedOut?.invoke()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        isRunning = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_OR_UPDATE = "com.flowbench.companion.action.START_OR_UPDATE_LIVE"
        const val ACTION_STOP_LIVE = "com.flowbench.companion.action.STOP_LIVE"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        private var latestContent: LiveStatusNotificationContent? = null

        @Volatile
        private var latestStrings: AppStrings = AppStrings(isZh = true)

        @Volatile
        var onUserStopped: (() -> Unit)? = null

        @Volatile
        var onTimedOut: (() -> Unit)? = null

        fun startOrUpdate(
            context: Context,
            content: LiveStatusNotificationContent,
            strings: AppStrings,
            allowStartService: Boolean,
        ) {
            latestContent = content
            latestStrings = strings

            if (!CompanionNotificationHelper.hasNotificationPermission(context)) {
                stop(context)
                return
            }

            if (isRunning) {
                val notification = CompanionNotificationHelper.buildLiveNotification(
                    context = context,
                    content = content,
                    strings = strings,
                )
                try {
                    NotificationManagerCompat.from(context).notify(
                        CompanionNotificationIds.LIVE_STATUS,
                        notification,
                    )
                } catch (_: SecurityException) {
                }
                return
            }

            if (!allowStartService) return

            val intent = Intent(context, CompanionMonitorService::class.java).apply {
                action = ACTION_START_OR_UPDATE
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // Guard against Android 12+ background start restrictions
            }
        }

        fun stop(context: Context) {
            val wasRunning = isRunning
            isRunning = false
            if (wasRunning) {
                try {
                    context.stopService(Intent(context, CompanionMonitorService::class.java))
                } catch (_: Exception) {
                }
            }
            CompanionNotificationHelper.cancelLiveNotification(context)
        }
    }
}
