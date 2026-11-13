package com.trewsmith.capcheck

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeframePolicyTest {
    @Test
    fun recommendCandle_isAlwaysAllowed() {
        val ranges = listOf("1D", "1W", "1M", "3M", "1Y", "5Y")
        for (range in ranges) {
            val rec = TimeframePolicy.recommendCandleForRange(range)
            assertTrue(TimeframePolicy.isCandleAllowedForRange(range, rec.multiplier, rec.timespan))
        }
    }

    @Test
    fun veryGranularCandle_isRejectedForLargeRange() {
        assertFalse(TimeframePolicy.isCandleAllowedForRange("5Y", 1, "minute"))
    }
}

