package com.trewsmith.capcheck

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trewsmith.capcheck.BuildConfig
import com.trewsmith.capcheck.data.StockRepository
import com.trewsmith.capcheck.data.model.CompanyFundamentals
import com.trewsmith.capcheck.data.model.PortfolioHolding
import com.trewsmith.capcheck.data.model.StockResult
import com.trewsmith.capcheck.data.model.TickerDetails
import java.util.Locale
import com.trewsmith.capcheck.data.api.AiApi
import com.trewsmith.capcheck.data.api.ChatMessage
import com.trewsmith.capcheck.data.api.ChatRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class AiViewModel : ViewModel() {
    private val stockRepository = StockRepository()
    private val groqApiKey: String
        get() = BuildConfig.GROQ_API_KEY.trim()

    private val aiApi: AiApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.groq.com/openai/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AiApi::class.java)
    }

    private val _explanation = MutableStateFlow<String?>(null)
    val explanation: StateFlow<String?> = _explanation

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading
    private val _isPortfolioLoading = MutableStateFlow(false)
    val isPortfolioLoading: StateFlow<Boolean> = _isPortfolioLoading
    private val _portfolioAnalysis = MutableStateFlow<String?>(null)
    val portfolioAnalysis: StateFlow<String?> = _portfolioAnalysis

    fun explainMetric(
        metricName: String,
        value: String,
        companyName: String,
        ticker: String,
        tickerDetails: TickerDetails?,
        fundamentals: CompanyFundamentals,
        stock: StockResult
    ) {
        if (groqApiKey.isBlank()) {
            _explanation.value = "Groq API key missing. Add GROQ_API_KEY to local.properties."
            return
        }

        _isLoading.value = true
        _explanation.value = null
        
        viewModelScope.launch {
            try {
                val context = buildRichMetricContext(
                    metricName = metricName,
                    displayedValue = value,
                    companyName = companyName,
                    ticker = ticker,
                    tickerDetails = tickerDetails,
                    fundamentals = fundamentals,
                    stock = stock
                )

                val prompt = """
                    You are a calm, plain-spoken finance mentor for retail investors.

                    OUTPUT SKEW (very important):
                    - About 70% of your substance (roughly two-thirds of sentences and depth) must directly explain the PRIMARY METRIC the user tapped: what it means for THIS company, how to read THIS number, what is typical or notable, and caveats.
                    - About 30% should weave in 2–4 OTHER facts from the DATA PACKET below so the answer feels informed and specific—not generic—but those facts are SUPPORTING only. Do not let the answer drift into a general company essay; keep returning to the primary metric.

                    If the primary metric shows "N/A" or the value is clearly missing, explain what the metric measures, why it might be unavailable here, and what related fields in the packet the user can use instead.

                    Avoid hype and generic textbook dumps. Use the provided numbers; do not invent benchmarks. If you lack peer or industry comparison data, say so briefly.

                    Structure your reply in exactly three labeled sections (each can be several sentences—be substantive):
                    Context:
                    Why it matters:
                    What to watch:

                    --- DATA PACKET ---
                    $context
                """.trimIndent()
                
                val response = aiApi.getCompletion(
                    auth = "Bearer $groqApiKey",
                    request = ChatRequest(
                        messages = listOf(ChatMessage(role = "user", content = prompt))
                    )
                )
                
                _explanation.value = response.choices.firstOrNull()?.message?.content ?: "Could not generate explanation."
            } catch (e: Exception) {
                _explanation.value = "Error calling Groq AI: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun analyzePortfolio(holdings: List<PortfolioHolding>, watchlist: List<WatchlistEntry>) {
        if (groqApiKey.isBlank()) {
            _portfolioAnalysis.value = "Groq API key missing. Add GROQ_API_KEY to local.properties."
            return
        }

        if (holdings.isEmpty()) {
            _portfolioAnalysis.value = "Add at least one holding to generate portfolio analysis."
            return
        }

        _isPortfolioLoading.value = true
        _portfolioAnalysis.value = null

        viewModelScope.launch {
            try {
                val enrichedHoldings = holdings
                    .map { h ->
                        val px = when {
                            h.currentPrice > 0.0 -> h.currentPrice
                            h.avgCost > 0.0 -> h.avgCost
                            else -> 0.0
                        }
                        val mv = px * h.shares
                        Triple(h, px, mv)
                    }
                    .sortedByDescending { it.third }

                val totalMarketValue = enrichedHoldings.sumOf { it.third }.takeIf { it > 0.0 } ?: 0.0
                val topHoldings = enrichedHoldings.take(3)
                val topHoldingsSummary = topHoldings.joinToString("\n") { (h, px, mv) ->
                    val pct = if (totalMarketValue > 0.0) (mv / totalMarketValue) * 100.0 else 0.0
                    "${h.symbol} | value=${String.format(Locale.US, "%.2f", mv)} | weight=${String.format(Locale.US, "%.1f", pct)}% | shares=${h.shares} | px=${String.format(Locale.US, "%.2f", px)}"
                }

                val sectorSummary = holdings.map { holding ->
                    val details = stockRepository.getTickerDetails(holding.symbol)
                    "${holding.symbol}:${details?.sector ?: "Unknown"}"
                }.joinToString(", ")

                val holdingsSummary = holdings.joinToString("\n") { holding ->
                    val marketValue = holding.currentPrice * holding.shares
                    "${holding.symbol} | shares=${holding.shares} | avgCost=${holding.avgCost} | currentPrice=${holding.currentPrice} | marketValue=$marketValue"
                }

                val watchlistSummary = if (watchlist.isEmpty()) {
                    "No watchlist symbols."
                } else {
                    watchlist.joinToString("\n") { item ->
                        "${item.symbol} | price=${item.currentPrice ?: "N/A"} | dailyChangePct=${item.dailyChangePercent ?: "N/A"}"
                    }
                }

                val prompt = """
                    You are an equity portfolio analyst.
                    Analyze the portfolio and watchlist below.

                    Output rules (strict):
                    - Return exactly ONE paragraph.
                    - If there are 2+ holdings, you MUST explicitly mention at least TWO ticker symbols from the Holdings list.
                    - Use the provided weights/values to discuss concentration risk (do not guess).
                    - Mention at least one sector theme using the sector map.
                    - Provide exactly one actionable suggestion that is specific to this portfolio.

                    Return one concise paragraph that includes:
                    1) concentration risk,
                    2) sector exposure assessment,
                    3) one actionable suggestion.
                    Keep it practical and specific to these positions.

                    Holdings:
                    $holdingsSummary

                    Top holdings (computed from provided prices; use these for concentration):
                    Total market value: ${String.format(Locale.US, "%.2f", totalMarketValue)}
                    $topHoldingsSummary

                    Sector map for holdings:
                    $sectorSummary

                    Watchlist:
                    $watchlistSummary
                """.trimIndent()

                val response = aiApi.getCompletion(
                    auth = "Bearer $groqApiKey",
                    request = ChatRequest(
                        messages = listOf(ChatMessage(role = "user", content = prompt))
                    )
                )

                _portfolioAnalysis.value =
                    response.choices.firstOrNull()?.message?.content
                        ?: "Could not generate portfolio analysis."
            } catch (e: Exception) {
                _portfolioAnalysis.value = "Error generating portfolio analysis: ${e.message}"
            } finally {
                _isPortfolioLoading.value = false
            }
        }
    }

    private fun buildRichMetricContext(
        metricName: String,
        displayedValue: String,
        companyName: String,
        ticker: String,
        tickerDetails: TickerDetails?,
        fundamentals: CompanyFundamentals,
        stock: StockResult
    ): String {
        val pe = fundamentals.peRatio ?: tickerDetails?.peRatio
        val eps = fundamentals.eps ?: tickerDetails?.eps
        val revenue = fundamentals.revenue ?: tickerDetails?.revenue
        val ebitda = fundamentals.ebitda ?: tickerDetails?.ebitda
        val dte = fundamentals.debtToEquity ?: tickerDetails?.debtToEquity
        val beta = fundamentals.beta ?: tickerDetails?.beta
        val w52H = fundamentals.week52High ?: tickerDetails?.week52High
        val w52L = fundamentals.week52Low ?: tickerDetails?.week52Low
        val mcap = tickerDetails?.marketCap ?: fundamentals.marketCap
        val sharesOut = tickerDetails?.sharesOutstanding

        val dayChange = stock.close - stock.open
        val dayPct = if (stock.open != 0.0) (dayChange / stock.open) * 100.0 else null
        val desc = tickerDetails?.description?.trim()?.replace("\n", " ")
            ?.let { if (it.length > 900) it.take(897) + "…" else it }

        return buildString {
            appendLine("=== PRIMARY METRIC (user tapped — center most of your answer on this) ===")
            appendLine("Label: $metricName")
            appendLine("Displayed value in UI: $displayedValue")
            appendLine()
            appendLine("=== LATEST SESSION BAR (from previous close / daily aggregate feed) ===")
            appendLine("Symbol: ${stock.symbol ?: ticker}")
            appendLine("Open: ${stock.open}, High: ${stock.high}, Low: ${stock.low}, Close: ${stock.close}")
            appendLine("Volume (shares): ${stock.volume}")
            appendLine("Bar timestamp (ms since epoch): ${stock.timestamp}")
            if (dayPct != null) {
                val sign = if (dayChange >= 0) "+" else ""
                appendLine(
                    "Session move vs open: $sign${String.format(Locale.US, "%.2f", dayPct)}% " +
                        "(dollar change from open: ${String.format(Locale.US, "%.2f", dayChange)})"
                )
            }
            appendLine()
            appendLine("=== COMPANY PROFILE ===")
            appendLine("Name: $companyName")
            appendLine("Ticker: $ticker")
            appendLine("Sector / industry (SIC description): ${tickerDetails?.sector ?: "Unknown / not loaded"}")
            if (!desc.isNullOrBlank()) {
                appendLine("Business description (truncated): $desc")
            }
            appendLine()
            appendLine("=== VALUATION & FUNDAMENTALS (merged from reference + financials API where available) ===")
            appendLine("Market cap (USD): ${mcap?.let { String.format(Locale.US, "%.0f", it) } ?: "N/A"}")
            appendLine("Weighted / referenced shares outstanding: ${sharesOut ?: "N/A"}")
            appendLine("P/E: ${pe?.let { String.format(Locale.US, "%.2f", it) } ?: "N/A"}")
            appendLine("EPS: ${eps?.let { String.format(Locale.US, "%.2f", it) } ?: "N/A"}")
            appendLine("Revenue (as reported in feed): ${revenue?.let { String.format(Locale.US, "%.0f", it) } ?: "N/A"}")
            appendLine("EBITDA (as reported in feed): ${ebitda?.let { String.format(Locale.US, "%.0f", it) } ?: "N/A"}")
            appendLine("Debt/Equity: ${dte?.let { String.format(Locale.US, "%.2f", it) } ?: "N/A"}")
            appendLine("Beta: ${beta?.let { String.format(Locale.US, "%.2f", it) } ?: "N/A"}")
            appendLine("52-week high (reference or ~1Y bar-derived): ${w52H?.let { String.format(Locale.US, "%.2f", it) } ?: "N/A"}")
            appendLine("52-week low (reference or ~1Y bar-derived): ${w52L?.let { String.format(Locale.US, "%.2f", it) } ?: "N/A"}")
            appendLine()
            appendLine("=== RAW REFERENCE DETAILS (may duplicate row above; use for consistency checks) ===")
            appendLine("Reference P/E: ${tickerDetails?.peRatio ?: "N/A"}")
            appendLine("Reference EPS: ${tickerDetails?.eps ?: "N/A"}")
            appendLine("Reference revenue: ${tickerDetails?.revenue ?: "N/A"}")
            appendLine("Reference EBITDA: ${tickerDetails?.ebitda ?: "N/A"}")
            appendLine("Reference debt/equity: ${tickerDetails?.debtToEquity ?: "N/A"}")
            appendLine("Reference beta: ${tickerDetails?.beta ?: "N/A"}")
            appendLine("Reference 52W H/L: ${tickerDetails?.week52High ?: "N/A"} / ${tickerDetails?.week52Low ?: "N/A"}")

            // Demo-only: extra sector benchmark context for GOOGL explanations.
            if (ticker.equals("GOOGL", ignoreCase = true) || stock.symbol.equals("GOOGL", ignoreCase = true)) {
                appendLine()
                appendLine("=== DEMO BENCHMARKS (GOOGL vs Communication Services sector) ===")
                appendLine("Sources: Damodaran Jan 2026, FactSet Q1 2026, CNBC (as provided by demo operator).")
                appendLine("P/E (TTM): GOOGL 31.86x vs sector median 18.1x (≈ +75.8% premium)")
                appendLine("EV/EBITDA: GOOGL 27.1x vs sector median ~14–16x (≈ +70–90% premium)")
                appendLine("Debt/Equity: GOOGL 0.12x vs sector median ~0.80x (≈ −85% cleaner)")
                appendLine("Net margin: GOOGL 32.8% vs sector median ~14.1% (≈ +18.7 pp above)")
                appendLine("Revenue (TTM): GOOGL $402.8B vs sector median ~$35–50B (mega-cap outlier)")
                appendLine("Revenue growth (forward): GOOGL ~11–12% vs sector median ~8–10% (above average)")
                appendLine("Beta: GOOGL 1.15 vs sector median ~1.0–1.1 (roughly inline)")
                appendLine("EPS (TTM): GOOGL $10.81 vs sector median ~$2–4 (mega-cap outlier)")
            }
        }
    }
}
