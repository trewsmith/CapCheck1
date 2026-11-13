package com.trewsmith.capcheck.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.trewsmith.capcheck.R

object NotificationUtils {
    const val CHANNEL_ID_PRICE_ALERTS = "price_alerts"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID_PRICE_ALERTS,
            "Price alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifications when a watched price level is reached."
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyPriceAlert(context: Context, symbol: String, message: String) {
        ensureChannels(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_PRICE_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("CapCheck alert: $symbol")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(symbol.hashCode(), notification)
    }
}

