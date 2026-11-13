package com.trewsmith.capcheck

data class CandleSize(val multiplier: Int, val timespan: String)

object TimeframePolicy {
    private const val MaxCandles: Long = 2500L

    fun isCandleAllowedForRange(range: String, candleMultiplier: Int, candleTimespan: String): Boolean {
        val rangeDays = when (range) {
            "1D" -> 1
            "1W" -> 7
            "1M" -> 30
            "3M" -> 90
            "1Y" -> 365
            "5Y" -> 365 * 5
            else -> 30
        }
        val candleMinutes = when (candleTimespan) {
            "minute" -> candleMultiplier.toLong()
            "hour" -> candleMultiplier.toLong() * 60L
            "day" -> candleMultiplier.toLong() * 60L * 24L
            else -> return false
        }
        if (candleMinutes <= 0L) return false

        val estimatedCandles = (rangeDays.toLong() * 24L * 60L) / candleMinutes
        return estimatedCandles in 1..MaxCandles
    }

    /**
     * When a user changes range, their previously-selected candle size might become invalid.
     * Pick a safe (coarser) default that keeps downloads reasonable while preserving detail when possible.
     */
    fun recommendCandleForRange(range: String): CandleSize {
        val candidates = listOf(
            CandleSize(1, "day"),
            CandleSize(1, "hour"),
            CandleSize(15, "minute"),
            CandleSize(5, "minute"),
            CandleSize(1, "minute")
        )
        return candidates.firstOrNull { isCandleAllowedForRange(range, it.multiplier, it.timespan) }
            ?: CandleSize(1, "day")
    }
}

