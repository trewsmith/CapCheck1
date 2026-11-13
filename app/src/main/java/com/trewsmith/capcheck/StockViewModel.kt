package com.trewsmith.capcheck

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trewsmith.capcheck.data.StockRepository
import com.trewsmith.capcheck.data.PriceAlertRepository
import com.trewsmith.capcheck.data.api.MassiveHttp
import com.trewsmith.capcheck.data.model.CompanyFundamentals
import com.trewsmith.capcheck.data.model.AlertDirection
import com.trewsmith.capcheck.data.model.PriceAlert
import com.trewsmith.capcheck.data.model.StockResult
import com.trewsmith.capcheck.data.model.TickerDetails
import com.trewsmith.capcheck.data.model.TickerResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale

class StockViewModel(private val preferencesManager: PreferencesManager? = null) : ViewModel() {

    private val repository = StockRepository()
    private val priceAlertRepository = PriceAlertRepository()
    private val demoSymbols = setOf("GOOGL", "AAPL", "C:EURUSD", "X:BTCUSD")

    enum class LoadState {
        Idle, Loading, Ok, NoData, Error
    }

    private val _price = MutableStateFlow("Loading...")
    val price: StateFlow<String> = _price

    private val _searchResults = MutableStateFlow<List<TickerResult>>(emptyList())
    val searchResults: StateFlow<List<TickerResult>> = _searchResults

    private val _selectedStock = MutableStateFlow<StockResult?>(null)
    val selectedStock: StateFlow<StockResult?> = _selectedStock
    private val _selectedTickerDetails = MutableStateFlow<TickerDetails?>(null)
    val selectedTickerDetails: StateFlow<TickerDetails?> = _selectedTickerDetails
    private val _selectedFundamentals = MutableStateFlow(CompanyFundamentals())
    val selectedFundamentals: StateFlow<CompanyFundamentals> = _selectedFundamentals
    private val _priceHistory = MutableStateFlow<List<StockResult>>(emptyList())
    val priceHistory: StateFlow<List<StockResult>> = _priceHistory
    private val _selectedRange = MutableStateFlow("1M")
    val selectedRange: StateFlow<String> = _selectedRange
    private val _selectedCandleTimespan = MutableStateFlow("day")
    val selectedCandleTimespan: StateFlow<String> = _selectedCandleTimespan
    private val _selectedCandleMultiplier = MutableStateFlow(1)
    val selectedCandleMultiplier: StateFlow<Int> = _selectedCandleMultiplier
    private val _selectedMarket = MutableStateFlow("stocks")
    val selectedMarket: StateFlow<String> = _selectedMarket
    private val _selectedSymbol = MutableStateFlow("AAPL")
    val selectedSymbol: StateFlow<String> = _selectedSymbol

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _quoteState = MutableStateFlow(LoadState.Idle)
    val quoteState: StateFlow<LoadState> = _quoteState

    private val _historyState = MutableStateFlow(LoadState.Idle)
    val historyState: StateFlow<LoadState> = _historyState

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory

    private val _marketFilter = MutableStateFlow("stocks")
    val marketFilter: StateFlow<String> = _marketFilter

    private val _bookmarks = MutableStateFlow<Set<String>>(emptySet())
    val bookmarks: StateFlow<Set<String>> = _bookmarks

    private val _priceAlerts = MutableStateFlow<Map<String, PriceAlert>>(emptyMap())
    val priceAlerts: StateFlow<Map<String, PriceAlert>> = _priceAlerts

    private var searchJob: Job? = null
    private var priceHistoryJob: Job? = null
    private var lastKnownGoodHistory: List<StockResult> = emptyList()

    init {
        fetchStockPrice()
        loadPriceAlerts()
        viewModelScope.launch {
            preferencesManager?.searchHistoryFlow?.collect {
                _searchHistory.value = it
            }
        }
    }

    fun setMarketFilter(market: String) {
        _marketFilter.value = market
    }

    fun clearSearch() {
        _searchResults.value = emptyList()
    }

    fun clearHistory() {
        _searchHistory.value = emptyList()
        viewModelScope.launch {
            preferencesManager?.saveSearchHistory(emptyList())
        }
    }

    fun toggleBookmark(symbol: String) {
        val current = _bookmarks.value
        _bookmarks.value = if (current.contains(symbol)) current - symbol else current + symbol
    }

    fun upsertPriceAlert(symbol: String, targetPrice: Double, direction: AlertDirection) {
        viewModelScope.launch {
            try {
                val alert = PriceAlert(symbol = symbol, targetPrice = targetPrice, direction = direction)
                priceAlertRepository.upsertAlert(alert)
                loadPriceAlerts()
            } catch (_: Exception) {
                // errors are surfaced via UI elsewhere; keep silent here
            }
        }
    }

    fun removePriceAlert(symbol: String) {
        viewModelScope.launch {
            try {
                priceAlertRepository.removeAlert(symbol)
                loadPriceAlerts()
            } catch (_: Exception) {
            }
        }
    }

    private fun loadPriceAlerts() {
        viewModelScope.launch {
            try {
                val alerts = priceAlertRepository.getAlerts()
                _priceAlerts.value = alerts.associateBy { it.symbol }
            } catch (_: Exception) {
                _priceAlerts.value = emptyMap()
            }
        }
    }

    fun fetchStockPrice(symbol: String = "AAPL", market: String = _marketFilter.value) {
        val normalizedSymbol = repository.normalizeSymbol(symbol, market)
        if (MassiveHttp.apiKey().isBlank()) {
            viewModelScope.launch {
                ErrorHandler.emitError(
                    "Add MASSIVE_API_KEY or POLYGON_API_KEY to local.properties. " +
                        "Massive REST matches the official client: apiKey as a query parameter on https://api.massive.com/."
                )
            }
            _isLoading.value = false
            _quoteState.value = LoadState.Error
            _historyState.value = LoadState.Idle
            _error.value = "Missing API key"
            _selectedMarket.value = market
            _selectedSymbol.value = normalizedSymbol
            _selectedRange.value = "1M"
            _price.value = "No API key"
            _selectedStock.value = StockResult(
                symbol = normalizedSymbol,
                close = 0.0,
                open = 0.0,
                high = 0.0,
                low = 0.0,
                volume = 0.0
            )
            _priceHistory.value = emptyList()
            _selectedTickerDetails.value = null
            _selectedFundamentals.value = CompanyFundamentals()
            return
        }
        _isLoading.value = true
        _quoteState.value = LoadState.Loading
        _error.value = null
        _selectedMarket.value = market
        _selectedSymbol.value = normalizedSymbol
        _selectedRange.value = "1M"
        // Provisional row so detail navigation (which happens immediately) never hits selectedStock == null,
        // and we never assign null on failed/empty API responses (that produced a blank detail screen).
        _selectedStock.value = StockResult(
            symbol = normalizedSymbol,
            close = 0.0,
            open = 0.0,
            high = 0.0,
            low = 0.0,
            volume = 0.0
        )

        // Demo mode: make ONLY ONE network call on tap — aggregates for the candlestick chart.
        // Headline price/volume is derived from the latest candle (see refreshPriceHistory()).
        _selectedTickerDetails.value = demoTickerDetails(normalizedSymbol, market)
        _selectedFundamentals.value = demoFundamentals(normalizedSymbol, market)

        refreshPriceHistory(
            symbol = normalizedSymbol,
            range = _selectedRange.value,
            candleMultiplier = _selectedCandleMultiplier.value,
            candleTimespan = _selectedCandleTimespan.value,
            market = market
        )

        _isLoading.value = false

        val currentHistory = _searchHistory.value.toMutableList()
        currentHistory.remove(symbol)
        currentHistory.add(0, symbol)
        if (currentHistory.size > 10) currentHistory.removeAt(currentHistory.size - 1)
        _searchHistory.value = currentHistory
        viewModelScope.launch {
            preferencesManager?.saveSearchHistory(currentHistory)
        }
    }

    fun ensureMetaLoadedForDemo(symbol: String = _selectedSymbol.value, market: String = _selectedMarket.value) {
        // Demo: no-op; we don't fetch meta from the network.
    }

    private fun demoTickerDetails(symbol: String, market: String): TickerDetails? {
        val normalized = repository.normalizeSymbol(symbol, market)
        return when (normalized) {
            "GOOGL" -> TickerDetails(
                ticker = "GOOGL",
                name = "Alphabet Inc. (Google)",
                market = "stocks",
                primaryExchange = "NASDAQ",
                marketCap = 4.14e12,
                peRatio = 31.86,
                eps = 10.81,
                revenue = 402.84e9,
                ebitda = 156.62e9,
                debtToEquity = 0.12,
                beta = 1.15,
                week52High = 349.00,
                week52Low = 147.84
            )
            "AAPL" -> TickerDetails(
                ticker = "AAPL",
                name = "Apple Inc.",
                market = "stocks",
                primaryExchange = "NASDAQ",
                marketCap = 3.98e12,
                peRatio = 34.44,
                eps = 7.87,
                revenue = 435.62e9,
                ebitda = 152.90e9,
                debtToEquity = 1.03,
                beta = 1.08,
                week52High = 288.62,
                week52Low = 193.25
            )
            "C:EURUSD" -> TickerDetails(ticker = "C:EURUSD", name = "EUR/USD", market = "fx")
            "X:BTCUSD" -> TickerDetails(ticker = "X:BTCUSD", name = "BTC/USD", market = "crypto")
            else -> null
        }
    }

    private fun demoFundamentals(symbol: String, market: String): CompanyFundamentals {
        val normalized = repository.normalizeSymbol(symbol, market)
        return when (normalized) {
            "GOOGL" -> CompanyFundamentals(
                marketCap = 4.14e12,
                eps = 10.81,
                ebitda = 156.62e9,
                week52High = 349.00,
                week52Low = 147.84,
                debtToEquity = 0.12,
                revenue = 402.84e9,
                peRatio = 31.86,
                beta = 1.15
            )
            "AAPL" -> CompanyFundamentals(
                marketCap = 3.98e12,
                eps = 7.87,
                ebitda = 152.90e9,
                week52High = 288.62,
                week52Low = 193.25,
                debtToEquity = 1.03,
                revenue = 435.62e9,
                peRatio = 34.44,
                beta = 1.08
            )
            else -> CompanyFundamentals()
        }
    }

    fun setPriceHistoryRange(range: String) {
        if (range == _selectedRange.value) return
        _selectedRange.value = range

        if (!TimeframePolicy.isCandleAllowedForRange(range, _selectedCandleMultiplier.value, _selectedCandleTimespan.value)) {
            val recommended = TimeframePolicy.recommendCandleForRange(range)
            _selectedCandleMultiplier.value = recommended.multiplier
            _selectedCandleTimespan.value = recommended.timespan
        }

        refreshPriceHistory(
            symbol = _selectedSymbol.value,
            range = range,
            candleMultiplier = _selectedCandleMultiplier.value,
            candleTimespan = _selectedCandleTimespan.value,
            market = _selectedMarket.value
        )
    }

    fun setCandleSize(multiplier: Int, timespan: String) {
        if (multiplier <= 0) return
        if (timespan != "minute" && timespan != "hour" && timespan != "day") return
        if (_selectedCandleMultiplier.value == multiplier && _selectedCandleTimespan.value == timespan) return
        _selectedCandleMultiplier.value = multiplier
        _selectedCandleTimespan.value = timespan
        refreshPriceHistory(
            symbol = _selectedSymbol.value,
            range = _selectedRange.value,
            candleMultiplier = multiplier,
            candleTimespan = timespan,
            market = _selectedMarket.value
        )
    }

    private fun refreshPriceHistory(
        symbol: String,
        range: String,
        candleMultiplier: Int,
        candleTimespan: String,
        market: String
    ) {
        priceHistoryJob?.cancel()
        priceHistoryJob = viewModelScope.launch {
            // Debounce rapid chip taps to avoid bursty 429s.
            delay(250)
            _historyState.value = LoadState.Loading
            val result = repository.getPriceHistoryResult(
                symbol = symbol,
                range = range,
                candleMultiplier = candleMultiplier,
                candleTimespan = candleTimespan,
                market = market
            )

            result.onSuccess { history ->
                if (history.isNotEmpty()) {
                    lastKnownGoodHistory = history
                    _priceHistory.value = history
                    _historyState.value = LoadState.Ok

                    // If quote endpoints (/prev, snapshot, last trade) are rate-limited, the chart aggregates
                    // are still a reliable source for a “current” price display. Use the most recent bar to
                    // populate headline price/volume instead of showing "No data".
                    val latest = history.last()
                    val current = _selectedStock.value
                    if (current == null || current.close <= 0.0) {
                        _selectedStock.value = latest.copy(symbol = _selectedSymbol.value)
                        _price.value = latest.close.toString()
                        _quoteState.value = LoadState.Ok
                        _error.value = null
                    }
                } else {
                    // Keep the last good chart visible; avoid disappearing candles.
                    _priceHistory.value = lastKnownGoodHistory
                    _historyState.value = if (lastKnownGoodHistory.isEmpty()) LoadState.NoData else LoadState.Ok
                }
            }.onFailure { e ->
                _priceHistory.value = lastKnownGoodHistory
                _historyState.value = if (lastKnownGoodHistory.isEmpty()) LoadState.Error else LoadState.Ok
                ErrorHandler.emitError(e.message ?: "Failed to load chart history")
            }
        }
    }

    fun searchTickers(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(300)
            if (MassiveHttp.apiKey().isBlank()) {
                _searchResults.value = emptyList()
                _error.value = "Missing API key"
                return@launch
            }
            _isSearching.value = true
            _error.value = null
            try {
                // Demo mode: short-circuit search so the demo works even when rate-limited.
                val q = query.trim().uppercase(Locale.US)
                val local = when {
                    q.contains("GOOGL") || q.contains("GOOG") || q.contains("GOOGLE") -> listOf(
                        TickerResult(ticker = "GOOGL", name = "Alphabet Inc. (Google)", market = "stocks", exchange = "NASDAQ")
                    )
                    q.contains("AAPL") -> listOf(TickerResult(ticker = "AAPL", name = "Apple Inc.", market = "stocks", exchange = "NASDAQ"))
                    q.contains("EUR") || q.contains("EURUSD") -> listOf(TickerResult(ticker = "C:EURUSD", name = "EUR/USD", market = "fx", exchange = null))
                    q.contains("BTC") || q.contains("BTCUSD") -> listOf(TickerResult(ticker = "X:BTCUSD", name = "BTC/USD", market = "crypto", exchange = null))
                    else -> emptyList()
                }
                _searchResults.value = if (local.isNotEmpty()) local else repository.searchTickers(query, _marketFilter.value)
                _isSearching.value = false
            } catch (e: Exception) {
                _isSearching.value = false
                _error.value = e.message ?: "Search failed"
                ErrorHandler.emitError(e.message ?: "Search failed")
            }
        }
    }
}
