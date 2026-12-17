package com.wasummary.ai.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.wasummary.ai.util.SummaryNotificationHelper

class KeepAliveForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = SummaryNotificationHelper.buildKeepAliveNotification(this)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            SummaryNotificationHelper.KEEP_ALIVE_NOTIFICATION_ID,
            notification,
            serviceType
        )
        return START_STICKY
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, KeepAliveForegroundService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, KeepAliveForegroundService::class.java)
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
