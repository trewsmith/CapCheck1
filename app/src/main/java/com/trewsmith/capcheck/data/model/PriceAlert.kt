package com.trewsmith.capcheck.data.model

data class PriceAlert(
    val symbol: String = "",
    val targetPrice: Double = 0.0,
    val direction: AlertDirection = AlertDirection.ABOVE,
    val createdAt: Long = System.currentTimeMillis(),
    val lastTriggeredAt: Long? = null
)

enum class AlertDirection {
    ABOVE, BELOW
}

