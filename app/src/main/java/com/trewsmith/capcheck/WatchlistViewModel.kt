package com.trewsmith.capcheck

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trewsmith.capcheck.data.WatchlistRepository
import com.trewsmith.capcheck.data.StockRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Collections

data class WatchlistEntry(
    val symbol: String, 
    val currentPrice: Double? = null,
    val dailyChangePercent: Double? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val order: Long = 0L
)

enum class WatchlistSortOrder {
    CUSTOM, A_Z, DATE_ADDED
}

class WatchlistViewModel : ViewModel() {

    private val repository = WatchlistRepository()
    private val stockRepository = StockRepository()

    private val _rawWatchlist = MutableStateFlow<List<WatchlistEntry>>(emptyList())
    
    private val _sortOrder = MutableStateFlow(WatchlistSortOrder.CUSTOM)
    val sortOrder: StateFlow<WatchlistSortOrder> = _sortOrder

    val watchlist: StateFlow<List<WatchlistEntry>> = combine(_rawWatchlist, _sortOrder) { list, order ->
        when (order) {
            WatchlistSortOrder.CUSTOM -> list.sortedBy { it.order }
            WatchlistSortOrder.A_Z -> list.sortedBy { it.symbol }
            WatchlistSortOrder.DATE_ADDED -> list.sortedByDescending { it.addedAt }
        }
    }.let { flow ->
        val stateFlow = MutableStateFlow<List<WatchlistEntry>>(emptyList())
        viewModelScope.launch {
            flow.collect { stateFlow.value = it }
        }
        stateFlow
    }

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        loadWatchlist()
    }

    fun setSortOrder(order: WatchlistSortOrder) {
        _sortOrder.value = order
    }

    fun loadWatchlist(showLoading: Boolean = true) {
        if (showLoading) _isLoading.value = true
        viewModelScope.launch {
            try {
                val items = repository.getWatchlist()
                val entries = items.map { item ->
                    val quote = stockRepository.getStockPrice(item.symbol)
                    val price = quote?.close
                    val dailyPercent = quote?.let {
                        if (it.open != 0.0) ((it.close - it.open) / it.open) * 100 else null
                    }
                    WatchlistEntry(
                        symbol = item.symbol,
                        currentPrice = price,
                        dailyChangePercent = dailyPercent,
                        addedAt = item.addedAt,
                        order = item.order
                    )
                }
                _rawWatchlist.value = entries
                _error.value = null
            } catch (e: Exception) {
                _error.value = e.message
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun reorderWatchlist(from: Int, to: Int) {
        if (_sortOrder.value != WatchlistSortOrder.CUSTOM) return
        val currentList = _rawWatchlist.value.toMutableList()
        if (from in currentList.indices && to in currentList.indices) {
            Collections.swap(currentList, from, to)
            _rawWatchlist.value = currentList
            viewModelScope.launch {
                try {
                    repository.updateOrder(_rawWatchlist.value.map { it.symbol })
                } catch (e: Exception) {
                    _error.value = e.message
                }
            }
        }
    }

    fun addToWatchlist(symbol: String, name: String) {
        viewModelScope.launch {
            val prev = _rawWatchlist.value
            val nextOrder = (prev.maxOfOrNull { it.order } ?: -1L) + 1L
            val quote = try {
                stockRepository.getStockPrice(symbol)
            } catch (_: Exception) {
                null
            }
            val dailyPercent = quote?.let {
                if (it.open != 0.0) ((it.close - it.open) / it.open) * 100 else null
            }
            val provisional = WatchlistEntry(
                symbol = symbol,
                currentPrice = quote?.close,
                dailyChangePercent = dailyPercent,
                addedAt = System.currentTimeMillis(),
                order = nextOrder
            )
            _rawWatchlist.value = prev.filter { it.symbol != symbol } + provisional
            try {
                repository.addToWatchlist(symbol, name)
                loadWatchlist(showLoading = false)
            } catch (e: Exception) {
                _rawWatchlist.value = prev
                _error.value = e.message
            }
        }
    }

    fun removeFromWatchlist(symbol: String) {
        viewModelScope.launch {
            val prev = _rawWatchlist.value
            _rawWatchlist.value = prev.filter { it.symbol != symbol }
            try {
                repository.removeFromWatchlist(symbol)
                loadWatchlist(showLoading = false)
            } catch (e: Exception) {
                _rawWatchlist.value = prev
                _error.value = e.message
            }
        }
    }
}
