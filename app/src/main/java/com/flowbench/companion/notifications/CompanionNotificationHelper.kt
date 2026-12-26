package com.flowbench.companion.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.flowbench.companion.MainActivity
import com.flowbench.companion.R
import com.flowbench.companion.ui.i18n.AppStrings

object CompanionNotificationHelper {
    const val CHANNEL_LIVE_STATUS = "flowbench_live_status"
    const val CHANNEL_EVENTS = "flowbench_status_events"
    const val EXTRA_DESTINATION = "com.flowbench.companion.EXTRA_NOTIFICATION_DESTINATION"

    fun hasNotificationPermission(context: Context): Boolean {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun hasRuntimePermissionOnly(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openNotificationSettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun syncChannels(context: Context, strings: AppStrings) {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        val liveChannel = NotificationChannel(
            CHANNEL_LIVE_STATUS,
            strings.l("实时状态通知", "Live Status"),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = strings.l(
                "在通知栏常驻显示电脑连接状态、资源占用与压测进度",
                "Shows ongoing PC connection status, resource usage, and task progress",
            )
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        val eventChannel = NotificationChannel(
            CHANNEL_EVENTS,
            strings.l("任务与连接提醒", "Task & Connection Alerts"),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = strings.l(
                "电脑压测完成、异常、服务器任务结束及断连/重连通知",
                "Alerts for task completion, errors, server jobs, and PC disconnect/reconnect",
            )
        }
        mgr.createNotificationChannel(liveChannel)
        mgr.createNotificationChannel(eventChannel)
    }

    private fun openAppPendingIntent(
        context: Context,
        destination: NotificationDestination,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DESTINATION, destination.key)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun buildLiveNotification(
        context: Context,
        content: LiveStatusNotificationContent,
        strings: AppStrings,
    ): Notification {
        syncChannels(context, strings)
        val stopIntent = Intent(context, CompanionMonitorService::class.java).apply {
            action = CompanionMonitorService.ACTION_STOP_LIVE
        }
        val stopPending = PendingIntent.getService(
            context,
            CompanionNotificationIds.LIVE_STATUS + 100,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_LIVE_STATUS)
            .setSmallIcon(R.drawable.ic_stat_flowbench)
            .setContentTitle(content.title)
            .setContentText(content.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content.body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppPendingIntent(context, content.destination, CompanionNotificationIds.LIVE_STATUS))
            .addAction(
                0,
                strings.l("关闭通知", "Stop"),
                stopPending,
            )

        if (content.progressPercent != null) {
            builder.setProgress(100, content.progressPercent.coerceIn(0, 100), false)
        }
        return builder.build()
    }

    fun postAlert(context: Context, alert: CompanionAlert, strings: AppStrings): Boolean {
        if (!hasNotificationPermission(context)) return false
        syncChannels(context, strings)
        val notification = NotificationCompat.Builder(context, CHANNEL_EVENTS)
            .setSmallIcon(R.drawable.ic_stat_flowbench)
            .setContentTitle(alert.title)
            .setContentText(alert.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(openAppPendingIntent(context, alert.destination, alert.notificationId))
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(alert.notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun postTestNotification(context: Context, strings: AppStrings): Boolean {
        val alert = CompanionAlert(
            notificationId = CompanionNotificationIds.ALERT_TEST,
            kind = CompanionAlertKind.PC_RECONNECTED,
            title = strings.l("FlowBench 通知已就绪", "FlowBench Notifications Ready"),
            body = strings.l(
                "后续任务完成、出现异常或电脑连接状态变化时，将通过通知及时告知你。",
                "You will be notified when tasks complete, errors occur, or your PC connection changes.",
            ),
            destination = NotificationDestination.OVERVIEW,
        )
        return postAlert(context, alert, strings)
    }

    fun cancelLiveNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(CompanionNotificationIds.LIVE_STATUS)
        } catch (_: Exception) {
        }
    }
}
