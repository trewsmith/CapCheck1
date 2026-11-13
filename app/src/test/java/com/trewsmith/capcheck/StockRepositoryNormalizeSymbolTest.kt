package com.trewsmith.capcheck

import com.trewsmith.capcheck.data.StockRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class StockRepositoryNormalizeSymbolTest {
    private val repo = StockRepository()

    @Test
    fun normalizeSymbol_stocksUppercasesAndStripsSlash() {
        assertEquals("AAPL", repo.normalizeSymbol("aapl", "stocks"))
        assertEquals("EURUSD", repo.normalizeSymbol("eur/usd", "stocks"))
    }

    @Test
    fun normalizeSymbol_fxAddsPrefix() {
        assertEquals("C:EURUSD", repo.normalizeSymbol("eurusd", "fx"))
        assertEquals("C:EURUSD", repo.normalizeSymbol("C:eurusd", "fx"))
    }

    @Test
    fun normalizeSymbol_cryptoAddsPrefix() {
        assertEquals("X:BTCUSD", repo.normalizeSymbol("btcusd", "crypto"))
        assertEquals("X:BTCUSD", repo.normalizeSymbol("X:btcusd", "crypto"))
    }
}

