package com.trewsmith.capcheck.data.api

import com.trewsmith.capcheck.data.model.AggregatesResponse
import com.trewsmith.capcheck.data.model.IncomeStatementsResponse
import com.trewsmith.capcheck.data.model.LastTradeResponse
import com.trewsmith.capcheck.data.model.RatiosResponse
import com.trewsmith.capcheck.data.model.StockResponse
import com.trewsmith.capcheck.data.model.StockSnapshotResponse
import com.trewsmith.capcheck.data.model.TickerDetailsResponse
import com.trewsmith.capcheck.data.model.TickerSearchResponse
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Massive REST paths and query names follow:
 * https://massive.com/docs/rest/stocks/
 */
interface StockApi {

    /** Previous day bar — docs/rest/stocks/aggregates/previous-day-bar */
    @GET("v2/aggs/ticker/{stocksTicker}/prev")
    suspend fun getQuote(
        @Path("stocksTicker") stocksTicker: String
    ): StockResponse

    /** Single ticker snapshot — docs/rest/stocks/snapshots/single-ticker-snapshot */
    @GET("v2/snapshot/locale/us/markets/stocks/tickers/{stocksTicker}")
    suspend fun getStockSnapshot(
        @Path("stocksTicker") stocksTicker: String
    ): StockSnapshotResponse

    /** Last trade — docs/rest/stocks/trades-quotes/last-trade (results is one object, not a list) */
    @GET("v2/last/trade/{stocksTicker}")
    suspend fun getLastTrade(
        @Path("stocksTicker") stocksTicker: String
    ): LastTradeResponse

    /** All tickers / search — docs/rest/stocks/tickers/all-tickers */
    @GET("v3/reference/tickers")
    suspend fun searchTickers(
        @Query("search") query: String,
        @Query("market") market: String = "stocks",
        @Query("active") active: Boolean = true,
        @Query("limit") limit: Int = 10
    ): TickerSearchResponse

    /** Ticker overview — docs/rest/stocks/tickers/ticker-overview */
    @GET("v3/reference/tickers/{ticker}")
    suspend fun getTickerDetails(
        @Path("ticker") ticker: String
    ): TickerDetailsResponse

    /** Custom bars (OHLC) — docs/rest/stocks/aggregates/custom-bars */
    @GET("v2/aggs/ticker/{stocksTicker}/range/{multiplier}/{timespan}/{from}/{to}")
    suspend fun getAggregates(
        @Path("stocksTicker") stocksTicker: String,
        @Path("multiplier") multiplier: Int,
        @Path("timespan") timespan: String,
        @Path("from") from: String,
        @Path("to") to: String,
        @Query("adjusted") adjusted: Boolean = true,
        @Query("sort") sort: String = "asc",
        @Query("limit") limit: Int? = null
    ): AggregatesResponse

    /** Ratios — docs/rest/stocks/fundamentals/ratios (sort: comma-separated column.direction, e.g. date.desc) */
    @GET("stocks/financials/v1/ratios")
    suspend fun getFundamentalRatios(
        @Query("ticker") ticker: String,
        @Query("limit") limit: Int = 1,
        @Query("sort") sort: String = "date.desc"
    ): RatiosResponse

    /** Income statements — docs/rest/stocks/fundamentals/income-statements (`tickers` filters array rows) */
    @GET("stocks/financials/v1/income-statements")
    suspend fun getIncomeStatements(
        @Query("tickers") tickers: String,
        @Query("timeframe") timeframe: String = "trailing_twelve_months",
        @Query("limit") limit: Int = 1,
        @Query("sort") sort: String = "period_end.desc"
    ): IncomeStatementsResponse
}
