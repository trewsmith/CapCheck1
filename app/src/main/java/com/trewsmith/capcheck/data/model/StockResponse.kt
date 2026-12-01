package com.trewsmith.capcheck.data.model

import com.google.gson.annotations.SerializedName

data class StockResponse(
    @SerializedName("results")
    val results: List<StockResult>?,
    @SerializedName("status")
    val status: String? = null
)

data class StockResult(
    @SerializedName("T")
    val symbol: String?,
    @SerializedName("c")
    val close: Double,
    @SerializedName("o")
    val open: Double,
    @SerializedName("h")
    val high: Double,
    @SerializedName("l")
    val low: Double,
    @SerializedName("v")
    val volume: Double,
    @SerializedName("t")
    val timestamp: Long = 0L
)

data class TickerDetailsResponse(
    @SerializedName("results")
    val results: TickerDetails?
)

/**
 * GET /v3/reference/tickers/{ticker} — see docs/rest/stocks/tickers/ticker-overview.
 * Only fields documented on that endpoint are required; extras are optional if the API adds them.
 */
data class TickerDetails(
    @SerializedName("ticker")
    val ticker: String? = null,
    @SerializedName("name")
    val name: String? = null,
    @SerializedName("market")
    val market: String? = null,
    @SerializedName("primary_exchange")
    val primaryExchange: String? = null,
    @SerializedName("market_cap")
    val marketCap: Double? = null,
    @SerializedName("weighted_shares_outstanding")
    val sharesOutstanding: Long? = null,
    @SerializedName("share_class_shares_outstanding")
    val shareClassSharesOutstanding: Long? = null,
    @SerializedName("description")
    val description: String? = null,
    @SerializedName("sic_description")
    val sector: String? = null,
    @SerializedName("sic_code")
    val sicCode: String? = null,
    @SerializedName("type")
    val type: String? = null,
    @SerializedName("list_date")
    val listDate: String? = null,
    @SerializedName("locale")
    val locale: String? = null,
    @SerializedName("active")
    val active: Boolean? = null,
    /** Not on ticker-overview; populated only if the API returns them. */
    @SerializedName("pe_ratio")
    val peRatio: Double? = null,
    @SerializedName("earnings_per_share")
    val eps: Double? = null,
    @SerializedName("revenue")
    val revenue: Double? = null,
    @SerializedName("ebitda")
    val ebitda: Double? = null,
    @SerializedName("debt_to_equity")
    val debtToEquity: Double? = null,
    @SerializedName("beta")
    val beta: Double? = null,
    @SerializedName("week_52_high")
    val week52High: Double? = null,
    @SerializedName("week_52_low")
    val week52Low: Double? = null
)

data class AggregatesResponse(
    @SerializedName("results")
    val results: List<StockResult>?,
    @SerializedName("status")
    val status: String? = null
)

/** US stocks snapshot: GET v2/snapshot/locale/us/markets/stocks/tickers/{ticker} */
data class StockSnapshotResponse(
    @SerializedName("status")
    val status: String? = null,
    @SerializedName("ticker")
    val ticker: StockSnapshotTicker? = null
)

data class StockSnapshotTicker(
    @SerializedName("ticker")
    val symbol: String? = null,
    @SerializedName("day")
    val day: SnapshotBar? = null,
    @SerializedName("prevDay")
    val prevDay: SnapshotBar? = null,
    @SerializedName("min")
    val min: SnapshotBar? = null
)

data class SnapshotBar(
    @SerializedName("o")
    val open: Double? = null,
    @SerializedName("h")
    val high: Double? = null,
    @SerializedName("l")
    val low: Double? = null,
    @SerializedName("c")
    val close: Double? = null,
    @SerializedName("v")
    val volume: Double? = null
)

/** GET /v2/last/trade/{stocksTicker} — results is a single object, not an array. */
data class LastTradeResponse(
    @SerializedName("results")
    val results: LastTradeResult? = null,
    @SerializedName("status")
    val status: String? = null
)

data class LastTradeResult(
    @SerializedName("T")
    val ticker: String? = null,
    @SerializedName("p")
    val price: Double? = null,
    @SerializedName("s")
    val size: Double? = null
)
