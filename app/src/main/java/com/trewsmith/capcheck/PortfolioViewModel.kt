package com.trewsmith.capcheck

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trewsmith.capcheck.data.PortfolioRepository
import com.trewsmith.capcheck.data.StockRepository
import com.trewsmith.capcheck.data.model.PortfolioHolding
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

enum class SortOrder {
    BY_SYMBOL, BY_GAIN_LOSS, BY_VALUE
}

class PortfolioViewModel(private val preferencesManager: PreferencesManager? = null) : ViewModel() {

    private val repository = PortfolioRepository()
    private val stockRepository = StockRepository()

    private val _holdings = MutableStateFlow<List<PortfolioHolding>>(emptyList())
    private val _portfolioHistory = MutableStateFlow<List<Pair<Long, Double>>>(emptyList())
    val portfolioHistory: StateFlow<List<Pair<Long, Double>>> = _portfolioHistory
    
    private val _sortOrder = MutableStateFlow(SortOrder.BY_SYMBOL)
    val sortOrder: StateFlow<SortOrder> = _sortOrder

    val holdings: StateFlow<List<PortfolioHolding>> = combine(_holdings, _sortOrder) { holdings, order ->
        when (order) {
            SortOrder.BY_SYMBOL -> holdings.sortedBy { it.symbol }
            SortOrder.BY_GAIN_LOSS -> holdings.sortedByDescending { (it.currentPrice - it.avgCost) * it.shares }
            SortOrder.BY_VALUE -> holdings.sortedByDescending { it.currentPrice * it.shares }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        loadHoldings()
        viewModelScope.launch {
            preferencesManager?.portfolioSortFlow?.collect { savedSort ->
                _sortOrder.value = try { SortOrder.valueOf(savedSort) } catch (e: Exception) { SortOrder.BY_SYMBOL }
            }
        }
    }

    fun loadHoldings(showLoading: Boolean = true) {
        if (showLoading) _isLoading.value = true
        viewModelScope.launch {
            try {
                val baseHoldings = repository.getHoldings()
                val updatedHoldings = coroutineScope {
                    baseHoldings.map { holding ->
                        async {
                            val symbol = holding.symbol.trim().uppercase(Locale.US)
                            val price = stockRepository.getStockPrice(symbol)?.close ?: 0.0
                            holding.copy(symbol = symbol, currentPrice = price)
                        }
                    }.awaitAll()
                }
                _holdings.value = updatedHoldings
                _error.value = null
            } catch (e: Exception) {
                _error.value = e.message
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun loadPortfolioHistory(timeFilterKey: String) {
        viewModelScope.launch {
            val h = _holdings.value.filter { it.shares > 0 }
            if (h.isEmpty()) {
                _portfolioHistory.value = emptyList()
                return@launch
            }
            val range = when (timeFilterKey) {
                "1W" -> "1W"
                "1M" -> "1M"
                "3M" -> "3M"
                "1Y" -> "1Y"
                "All" -> "5Y"
                else -> "1M"
            }
            try {
                val barsBySymbol = h.associate { holding ->
                    holding.symbol to stockRepository.getPriceHistory(
                        holding.symbol, range, 1, "day", "stocks"
                    )
                }
                _portfolioHistory.value = mergePortfolioValueSeries(h, barsBySymbol)
            } catch (_: Exception) {
                _portfolioHistory.value = emptyList()
            }
        }
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
        viewModelScope.launch {
            preferencesManager?.savePortfolioSort(order.name)
        }
    }

    fun addHolding(symbol: String, name: String, shares: Double, avgCost: Double) {
        addHolding(symbol, name, shares, avgCost, notes = "")
    }

    fun addHolding(symbol: String, name: String, shares: Double, avgCost: Double, notes: String) {
        viewModelScope.launch {
            val holding = PortfolioHolding(symbol = symbol, name = name, shares = shares, avgCost = avgCost, notes = notes)
            val price = try {
                stockRepository.getStockPrice(symbol)?.close?.takeIf { it > 0 } ?: avgCost
            } catch (_: Exception) {
                avgCost
            }
            val optimistic = holding.copy(currentPrice = price)
            val prev = _holdings.value
            _holdings.value = prev.filter { it.symbol != symbol } + optimistic
            try {
                repository.addHolding(holding)
                loadHoldings(showLoading = false)
            } catch (e: Exception) {
                _holdings.value = prev
                _error.value = e.message
            }
        }
    }

    fun editHolding(holding: PortfolioHolding) {
        viewModelScope.launch {
            val price = try {
                stockRepository.getStockPrice(holding.symbol)?.close?.takeIf { it > 0 }
                    ?: holding.currentPrice.takeIf { it > 0 } ?: holding.avgCost
            } catch (_: Exception) {
                holding.avgCost
            }
            val enriched = holding.copy(currentPrice = price)
            val prev = _holdings.value
            _holdings.value = prev.filter { it.symbol != holding.symbol } + enriched
            try {
                repository.addHolding(holding)
                loadHoldings(showLoading = false)
            } catch (e: Exception) {
                _holdings.value = prev
                _error.value = e.message
            }
        }
    }

    fun removeHolding(symbol: String) {
        viewModelScope.launch {
            val prev = _holdings.value
            _holdings.value = prev.filter { it.symbol != symbol }
            try {
                repository.removeHolding(symbol)
                loadHoldings(showLoading = false)
            } catch (e: Exception) {
                _holdings.value = prev
                _error.value = e.message
            }
        }
    }
}
