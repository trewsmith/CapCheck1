package com.trewsmith.capcheck.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.trewsmith.capcheck.data.PriceAlertRepository
import com.trewsmith.capcheck.data.StockRepository
import com.trewsmith.capcheck.data.model.AlertDirection
import com.trewsmith.capcheck.notifications.NotificationUtils

class PriceAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val user = FirebaseAuth.getInstance().currentUser ?: return Result.success()

        return try {
            val alerts = PriceAlertRepository().getAlerts()
            if (alerts.isEmpty()) return Result.success()

            val stockRepo = StockRepository()
            val now = System.currentTimeMillis()

            alerts.forEach { alert ->
                val quote = stockRepo.getStockPrice(alert.symbol)
                val price = quote?.close ?: return@forEach

                val alreadyTriggeredRecently = alert.lastTriggeredAt?.let { now - it < 30 * 60 * 1000 } ?: false
                if (alreadyTriggeredRecently) return@forEach

                val shouldTrigger = when (alert.direction) {
                    AlertDirection.ABOVE -> price >= alert.targetPrice
                    AlertDirection.BELOW -> price <= alert.targetPrice
                }

                if (shouldTrigger) {
                    val msg = when (alert.direction) {
                        AlertDirection.ABOVE -> "Price reached ${formatPrice(alert.targetPrice)} (now ${formatPrice(price)})"
                        AlertDirection.BELOW -> "Price dropped to ${formatPrice(alert.targetPrice)} (now ${formatPrice(price)})"
                    }
                    NotificationUtils.notifyPriceAlert(applicationContext, alert.symbol, msg)
                    PriceAlertRepository().markTriggered(alert.symbol, now)
                }
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun formatPrice(value: Double): String = "$" + String.format(java.util.Locale.US, "%.2f", value)
}

