package com.trewsmith.capcheck.data.model

import com.google.gson.annotations.SerializedName

data class TickerSearchResponse(
    @SerializedName("count")
    val count: Int? = null,
    @SerializedName("next_url")
    val nextUrl: String? = null,
    @SerializedName("results")
    val results: List<TickerResult>?,
    @SerializedName("status")
    val status: String? = null
)

data class TickerResult(
    @SerializedName("ticker")
    val ticker: String,
    @SerializedName("name")
    val name: String? = null,
    /** Massive omits this on some rows; default to stocks when calling quote endpoints. */
    @SerializedName("market")
    val market: String? = null,
    @SerializedName("primary_exchange")
    val exchange: String?
)