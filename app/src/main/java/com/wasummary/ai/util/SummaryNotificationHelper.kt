package com.wasummary.ai.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.wasummary.ai.MainActivity
import com.wasummary.ai.R

object SummaryNotificationHelper {

    const val CHANNEL_SUMMARIES = "summary_alerts"
    const val CHANNEL_KEEP_ALIVE = "keep_alive_service"
    const val KEEP_ALIVE_NOTIFICATION_ID = 1001
    const val EXTRA_OPEN_SUMMARY_ID = "extra_open_summary_id"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val summaryChannel = NotificationChannel(
            CHANNEL_SUMMARIES,
            "ملخصات واتساب الذكية",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "إشعارات ملخصات الذكاء الاصطناعي لرسائل واتساب"
            enableVibration(true)
        }

        val keepAliveChannel = NotificationChannel(
            CHANNEL_KEEP_ALIVE,
            "خدمة الالتقاط في الخلفية",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "إشعار صامت لإبقاء مراقبة إشعارات واتساب نشطة"
            setShowBadge(false)
        }

        manager.createNotificationChannel(summaryChannel)
        manager.createNotificationChannel(keepAliveChannel)
    }

    fun showSummaryNotification(
        context: Context,
        summaryId: Long,
        summaryText: String,
        messageCount: Int
    ) {
        if (!SystemHealthHelper.isPostNotificationsGranted(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SUMMARY_ID, summaryId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            summaryId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val preview = summaryText.trim().let {
            if (it.length > 120) it.take(120) + "..." else it
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_SUMMARIES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("ملخص واتساب جديد ($messageCount رسالة)")
            .setContentText(preview)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle("ملخص واتساب جديد ($messageCount رسالة)")
                    .bigText(summaryText)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val notificationId = 2000 + (summaryId % 100_000).toInt()
        manager.notify(notificationId, notification)
    }

    fun buildKeepAliveNotification(context: Context): Notification {
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_KEEP_ALIVE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("ملخص واتساب يعمل في الخلفية")
            .setContentText("التقاط الرسائل أوفلاين نشط")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .build()
    }
}
