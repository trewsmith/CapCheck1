package com.trewsmith.capcheck

import com.trewsmith.capcheck.data.model.PortfolioHolding
import com.trewsmith.capcheck.data.model.StockResult

internal fun mergePortfolioValueSeries(
    holdings: List<PortfolioHolding>,
    barsBySymbol: Map<String, List<StockResult>>
): List<Pair<Long, Double>> {
    if (holdings.isEmpty()) return emptyList()
    val sortedBars = holdings.associate { h ->
        h.symbol to (barsBySymbol[h.symbol].orEmpty().sortedBy { it.timestamp })
    }
    val allTs = sortedBars.values.flatMap { bars -> bars.map { it.timestamp } }.distinct().sorted()
    if (allTs.isEmpty()) return emptyList()
    val out = mutableListOf<Pair<Long, Double>>()
    for (ts in allTs) {
        var total = 0.0
        var ok = true
        for (h in holdings) {
            val bars = sortedBars[h.symbol].orEmpty()
            val px = bars.lastOrNull { it.timestamp <= ts }?.close
            if (px == null) {
                ok = false
                break
            }
            total += px * h.shares
        }
        if (ok) out.add(ts to total)
    }
    return out
}
