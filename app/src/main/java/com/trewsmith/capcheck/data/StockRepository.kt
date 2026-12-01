package com.trewsmith.capcheck.data

import com.trewsmith.capcheck.DebugLog
import com.trewsmith.capcheck.data.api.RetrofitInstance
import com.trewsmith.capcheck.data.model.CompanyFundamentals
import com.trewsmith.capcheck.data.model.StockResult
import com.trewsmith.capcheck.data.model.TickerResult
import com.trewsmith.capcheck.data.model.TickerDetails
import com.trewsmith.capcheck.data.model.LastTradeResult
import com.trewsmith.capcheck.data.model.StockSnapshotTicker
import java.text.SimpleDateFormat
import java.util.*

class StockRepository {

    private val stockApi = RetrofitInstance.api
    private val cacheTtlMs = 5 * 60 * 1000L
    private val tickerDetailsCache = mutableMapOf<String, Pair<Long, TickerDetails>>()
    private val fundamentalsCache = mutableMapOf<String, Pair<Long, CompanyFundamentals>>()
    private val historyCacheTtlMs = 20 * 1000L
    private val historyCache = mutableMapOf<String, Pair<Long, List<StockResult>>>()

    /**
     * Returns:
     * - Success(non-null) when we found a valid OHLC bar via any route.
     * - Success(null) when requests succeeded but no valid bars exist (true NoData).
     * - Failure(e) when all routes failed due to request/parsing/network errors.
     */
    suspend fun getStockPriceResult(symbol: String, market: String = "stocks"): Result<StockResult?> {
        val normalizedSymbol = normalizeTickerSymbol(symbol, market)
        if (normalizedSymbol.isBlank()) return Result.success(null)

        var lastFailure: Throwable? = null

        suspend fun <T> recordFailure(block: suspend () -> T): T? {
            return try {
                block()
            } catch (t: Throwable) {
                lastFailure = t
                null
            }
        }

        val fromPrev = recordFailure {
            stockApi.getQuote(normalizedSymbol)
        }?.also { /* logged below */ }

        if (fromPrev == null && lastFailure != null) {
            DebugLog.w(
                "StockRepository",
                "getQuote threw (symbol=$normalizedSymbol, market=$market): ${lastFailure!!::class.java.simpleName}: ${lastFailure!!.message}"
            )
        }

        // Some payloads can deserialize into 0.0 values (primitives) and look like “real” data.
        // Treat invalid bars as missing so we can fall back to other routes (snapshot/last trade/aggregates).
        //
        // Also: don't require status == OK if results exist. Some providers omit status or use different strings.
        val prevResults = fromPrev?.results
        val prevHasResults = !prevResults.isNullOrEmpty()
        if (prevHasResults) {
            if (fromPrev?.status?.equals("OK", ignoreCase = true) == false) {
                DebugLog.w(
                    "StockRepository",
                    "getQuote returned results but status=${fromPrev.status} (symbol=$normalizedSymbol)"
                )
            }
            prevResults?.firstOrNull()
                ?.let { if (it.symbol.isNullOrBlank()) it.copy(symbol = normalizedSymbol) else it }
                ?.takeIf { isValidOhlcBar(it) }
                ?.let {
                    DebugLog.d("StockRepository", "quote route=prev symbol=$normalizedSymbol")
                    return Result.success(it)
                }
        }

        if (market.equals("stocks", ignoreCase = true)) {
            val fromSnap = recordFailure { stockApi.getStockSnapshot(normalizedSymbol) }
            if (fromSnap == null && lastFailure != null) {
                DebugLog.w(
                    "StockRepository",
                    "getStockSnapshot threw (symbol=$normalizedSymbol): ${lastFailure!!::class.java.simpleName}: ${lastFailure!!.message}"
                )
            }
            stockSnapshotToResult(normalizedSymbol, fromSnap?.ticker)?.let {
                DebugLog.d("StockRepository", "quote route=snapshot symbol=$normalizedSymbol")
                return Result.success(it)
            }

            val last = recordFailure { stockApi.getLastTrade(normalizedSymbol) }
            if (last == null && lastFailure != null) {
                DebugLog.w(
                    "StockRepository",
                    "getLastTrade threw (symbol=$normalizedSymbol): ${lastFailure!!::class.java.simpleName}: ${lastFailure!!.message}"
                )
            }
            lastTradeToResult(normalizedSymbol, last?.results)?.let {
                DebugLog.d("StockRepository", "quote route=last_trade symbol=$normalizedSymbol")
                return Result.success(it)
            }
        }

        // When /prev has no bar (plan edge cases, thin symbols), use the most recent daily aggregate.
        val fromAgg = recordFailure {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val to = sdf.format(Date())
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -14)
            val from = sdf.format(cal.time)
            val agg = stockApi.getAggregates(
                stocksTicker = normalizedSymbol,
                multiplier = 1,
                timespan = "day",
                from = from,
                to = to,
                adjusted = true,
                sort = "asc",
                limit = null
            )
            agg.results?.lastOrNull()?.let { bar ->
                StockResult(
                    symbol = normalizedSymbol,
                    close = bar.close,
                    open = bar.open,
                    high = bar.high,
                    low = bar.low,
                    volume = bar.volume,
                    timestamp = bar.timestamp
                ).takeIf { isValidOhlcBar(it) }
            }
        }
        if (fromAgg == null && lastFailure != null) {
            DebugLog.w(
                "StockRepository",
                "getAggregates fallback threw (symbol=$normalizedSymbol, market=$market): ${lastFailure!!::class.java.simpleName}: ${lastFailure!!.message}"
            )
        }
        if (fromAgg != null) {
            DebugLog.d("StockRepository", "quote route=aggregates_fallback symbol=$normalizedSymbol")
            return Result.success(fromAgg)
        }

        return if (lastFailure != null) Result.failure(lastFailure!!) else Result.success(null)
    }

    suspend fun getStockPrice(symbol: String, market: String = "stocks"): StockResult? {
        return getStockPriceResult(symbol, market).getOrNull()
    }

    private fun isValidOhlcBar(bar: StockResult): Boolean {
        if (bar.close <= 0.0 || bar.open <= 0.0 || bar.high <= 0.0 || bar.low <= 0.0) return false
        if (bar.high < bar.low) return false
        if (bar.high < maxOf(bar.open, bar.close)) return false
        if (bar.low > minOf(bar.open, bar.close)) return false
        return true
    }

    private fun lastTradeToResult(normalizedSymbol: String, trade: LastTradeResult?): StockResult? {
        if (trade == null) return null
        val price = trade.price ?: return null
        val sym = trade.ticker?.takeIf { it.isNotBlank() } ?: normalizedSymbol
        val vol = trade.size ?: 0.0
        return StockResult(
            symbol = sym,
            close = price,
            open = price,
            high = price,
            low = price,
            volume = vol
        )
    }

    private fun stockSnapshotToResult(normalizedSymbol: String, snap: StockSnapshotTicker?): StockResult? {
        if (snap == null) return null
        val sym = snap.symbol?.takeIf { it.isNotBlank() } ?: normalizedSymbol
        val bar = snap.day ?: snap.min ?: snap.prevDay ?: return null
        val close = bar.close ?: return null
        val open = bar.open ?: close
        return StockResult(
            symbol = sym,
            close = close,
            open = open,
            high = bar.high ?: close,
            low = bar.low ?: close,
            volume = bar.volume ?: 0.0
        )
    }

    suspend fun searchTickers(query: String, market: String = "stocks"): List<TickerResult> {
        return try {
            val normalizedQuery = query.trim()
            val response = stockApi.searchTickers(normalizedQuery, market)
            val results = response.results ?: emptyList()
            if (results.isNotEmpty() || market != "fx") return results

            // Some Massive routes/documentation use "forex" while others use "fx".
            val forexResponse = stockApi.searchTickers(normalizedQuery, "forex")
            forexResponse.results ?: emptyList()
        } catch (e: Exception) {
            DebugLog.w("StockRepository", "searchTickers failed (market=$market, query=$query): ${e.message}")
            emptyList()
        }
    }

    suspend fun getTickerDetails(symbol: String, market: String = "stocks"): TickerDetails? {
        if (market != "stocks") return null
        val normalized = normalizeTickerSymbol(symbol, market)
        val now = System.currentTimeMillis()
        tickerDetailsCache[normalized]?.let { (ts, value) ->
            if (now - ts <= cacheTtlMs) return value
        }
        return try {
            val response = stockApi.getTickerDetails(normalized)
            response.results?.also { tickerDetailsCache[normalized] = now to it }
        } catch (e: Exception) {
            DebugLog.w("StockRepository", "getTickerDetails failed (symbol=$symbol): ${e.message}")
            null
        }
    }

    suspend fun getCompanyFundamentals(symbol: String, market: String = "stocks"): CompanyFundamentals {
        if (market != "stocks") return CompanyFundamentals()
        val normalizedSymbol = normalizeTickerSymbol(symbol, market)
        val now = System.currentTimeMillis()
        fundamentalsCache[normalizedSymbol]?.let { (ts, value) ->
            if (now - ts <= cacheTtlMs) return value
        }

        val tickerDetails = getTickerDetails(normalizedSymbol, market)

        val ratios = try {
            stockApi.getFundamentalRatios(normalizedSymbol).results?.firstOrNull()
        } catch (e: Exception) {
            DebugLog.w(
                "StockRepository",
                "getFundamentalRatios failed (symbol=$normalizedSymbol): ${e::class.java.simpleName}: ${e.message}"
            )
            null
        }

        val income = try {
            stockApi.getIncomeStatements(normalizedSymbol).results?.firstOrNull()
        } catch (e: Exception) {
            DebugLog.w(
                "StockRepository",
                "getIncomeStatements failed (symbol=$normalizedSymbol): ${e::class.java.simpleName}: ${e.message}"
            )
            null
        }

        // Avoid an extra 1Y aggregates download just to compute 52W ranges.
        // Use reference values when present; otherwise leave null (UI shows N/A).
        val wHigh = tickerDetails?.week52High
        val wLow = tickerDetails?.week52Low

        // P/E, EPS, debt/equity, beta: docs/rest/stocks/fundamentals/ratios (not ticker-overview).
        val marketCap = ratios?.marketCap ?: tickerDetails?.marketCap
        val pe = ratios?.priceToEarnings ?: ratios?.peRatio ?: tickerDetails?.peRatio
        val eps = ratios?.earningsPerShare ?: ratios?.eps
            ?: income?.basicEps ?: income?.dilutedEps ?: tickerDetails?.eps
        val dte = ratios?.debtToEquity ?: ratios?.debtEquityRatio ?: tickerDetails?.debtToEquity
        val beta = ratios?.beta ?: tickerDetails?.beta

        return CompanyFundamentals(
            marketCap = marketCap,
            peRatio = pe,
            eps = eps,
            revenue = income?.revenue ?: tickerDetails?.revenue,
            ebitda = income?.ebitda ?: tickerDetails?.ebitda,
            debtToEquity = dte,
            beta = beta,
            week52High = wHigh,
            week52Low = wLow
        ).also { fundamentalsCache[normalizedSymbol] = now to it }
    }

    suspend fun getPriceHistory(
        symbol: String,
        range: String,
        candleMultiplier: Int,
        candleTimespan: String,
        market: String = "stocks"
    ): List<StockResult> {
        return getPriceHistoryResult(
            symbol = symbol,
            range = range,
            candleMultiplier = candleMultiplier,
            candleTimespan = candleTimespan,
            market = market
        ).getOrElse {
            DebugLog.w(
                "StockRepository",
                "getPriceHistory failed (symbol=$symbol, range=$range, candle=${candleMultiplier}${candleTimespan.take(1)}, market=$market): ${it.message}"
            )
            emptyList()
        }
    }

    suspend fun getPriceHistoryResult(
        symbol: String,
        range: String,
        candleMultiplier: Int,
        candleTimespan: String,
        market: String = "stocks"
    ): Result<List<StockResult>> {
        val (multiplier, timespan) = candleMultiplier to candleTimespan

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val to = sdf.format(Date())
        val fromCalendar = Calendar.getInstance()
        when (range) {
            "1D" -> fromCalendar.add(Calendar.DAY_OF_YEAR, -1)
            "1W" -> fromCalendar.add(Calendar.WEEK_OF_YEAR, -1)
            "1M" -> fromCalendar.add(Calendar.MONTH, -1)
            "3M" -> fromCalendar.add(Calendar.MONTH, -3)
            "1Y" -> fromCalendar.add(Calendar.YEAR, -1)
            "5Y" -> fromCalendar.add(Calendar.YEAR, -5)
        }
        val from = sdf.format(fromCalendar.time)

        return runCatching {
            val normalizedSymbol = normalizeTickerSymbol(symbol, market)
            val cacheKey = "$normalizedSymbol|$range|$multiplier|$timespan"
            val now = System.currentTimeMillis()
            historyCache[cacheKey]?.let { (ts, value) ->
                if (now - ts <= historyCacheTtlMs) return@runCatching value
            }
            val response = stockApi.getAggregates(normalizedSymbol, multiplier, timespan, from, to)
            (response.results ?: emptyList()).also { historyCache[cacheKey] = now to it }
        }
    }

    /** Public so UI can show a provisional [StockResult] before the quote request finishes. */
    fun normalizeSymbol(symbol: String, market: String = "stocks"): String = normalizeTickerSymbol(symbol, market)

    private fun normalizeTickerSymbol(symbol: String, market: String): String {
        val trimmed = symbol.trim().uppercase(Locale.US).replace("/", "")
        if (trimmed.isBlank()) return trimmed

        return when (market.lowercase(Locale.US)) {
            "fx", "forex" -> if (trimmed.startsWith("C:")) trimmed else "C:$trimmed"
            "crypto" -> if (trimmed.startsWith("X:")) trimmed else "X:$trimmed"
            else -> trimmed
        }
    }
}
