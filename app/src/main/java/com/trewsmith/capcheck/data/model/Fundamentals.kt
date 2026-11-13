package com.trewsmith.capcheck.data.model

import com.google.gson.annotations.SerializedName

data class CompanyFundamentals(
    val marketCap: Double? = null,
    val peRatio: Double? = null,
    val eps: Double? = null,
    val revenue: Double? = null,
    val ebitda: Double? = null,
    val debtToEquity: Double? = null,
    val beta: Double? = null,
    /** Rolling approx from ~1Y of daily bars when reference data is missing. */
    val week52High: Double? = null,
    val week52Low: Double? = null
)

data class RatiosResponse(
    @SerializedName("count")
    val count: Int? = null,
    @SerializedName("results")
    val results: List<RatioResult>?,
    @SerializedName("status")
    val status: String? = null
)

data class RatioResult(
    @SerializedName("market_cap")
    val marketCap: Double?,
    @SerializedName("price_to_earnings")
    val priceToEarnings: Double?,
    @SerializedName("pe_ratio")
    val peRatio: Double?,
    @SerializedName("debt_to_equity")
    val debtToEquity: Double?,
    @SerializedName("debt_equity_ratio")
    val debtEquityRatio: Double?,
    @SerializedName("earnings_per_share")
    val earningsPerShare: Double?,
    @SerializedName("eps")
    val eps: Double?,
    @SerializedName("beta")
    val beta: Double?
)

data class IncomeStatementsResponse(
    @SerializedName("next_url")
    val nextUrl: String? = null,
    @SerializedName("results")
    val results: List<IncomeStatementResult>?,
    @SerializedName("status")
    val status: String? = null
)

data class IncomeStatementResult(
    @SerializedName("tickers")
    val tickers: List<String>? = null,
    @SerializedName("timeframe")
    val timeframe: String? = null,
    @SerializedName("period_end")
    val periodEnd: String? = null,
    @SerializedName("basic_earnings_per_share")
    val basicEps: Double?,
    @SerializedName("diluted_earnings_per_share")
    val dilutedEps: Double?,
    @SerializedName("revenue")
    val revenue: Double?,
    @SerializedName("ebitda")
    val ebitda: Double?
)
