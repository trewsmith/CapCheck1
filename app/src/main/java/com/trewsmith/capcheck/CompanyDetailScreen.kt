package com.trewsmith.capcheck

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.trewsmith.capcheck.data.model.CompanyFundamentals
import com.trewsmith.capcheck.data.model.AlertDirection
import com.trewsmith.capcheck.data.model.PriceAlert
import com.trewsmith.capcheck.data.model.StockResult
import com.trewsmith.capcheck.data.model.TickerDetails
import kotlin.math.abs
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanyDetailScreen(
    stock: StockResult,
    isQuoteLoading: Boolean = false,
    tickerDetails: TickerDetails?,
    fundamentals: CompanyFundamentals,
    onEnsureMetaLoaded: () -> Unit,
    onBack: () -> Unit,
    onAddToWatchlist: () -> Unit,
    portfolioViewModel: PortfolioViewModel,
    aiViewModel: AiViewModel,
    isInWatchlist: Boolean,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    priceAlert: PriceAlert?,
    onUpsertPriceAlert: (targetPrice: Double, direction: AlertDirection) -> Unit,
    onRemovePriceAlert: () -> Unit,
    priceHistory: List<StockResult>,
    selectedRange: String,
    onRangeSelected: (String) -> Unit,
    candleTimespan: String,
    candleMultiplier: Int,
    onCandleSizeSelected: (multiplier: Int, timespan: String) -> Unit
) {
    val context = LocalContext.current
    var showAddPortfolioDialog by remember { mutableStateOf(false) }
    var selectedMetricForAi by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showCandlestickInfo by remember { mutableStateOf(false) }
    var showAlertDialog by remember { mutableStateOf(false) }
    var showAlertManageDialog by remember { mutableStateOf(false) }
    
    Scaffold(
        topBar = {
            CapCheckTopBar(
                title = stock.symbol ?: "Detail",
                showBackButton = true,
                onBackClick = onBack,
                actions = {
                    IconButton(onClick = {
                        if (priceAlert != null) showAlertManageDialog = true else showAlertDialog = true
                    }) {
                        Icon(
                            if (priceAlert != null) Icons.Default.Notifications else Icons.Default.NotificationsNone,
                            contentDescription = "Set Price Alert"
                        )
                    }
                    IconButton(onClick = onToggleBookmark) {
                        Icon(
                            if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Bookmark"
                        )
                    }
                    IconButton(onClick = {
                        val formattedPrice = FormatUtils.formatPrice(stock.close)
                        val sendIntent: Intent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, "${stock.symbol} is trading at $formattedPrice — checked on CapCheck")
                            type = "text/plain"
                        }
                        val shareIntent = Intent.createChooser(sendIntent, "Share stock details")
                        context.startActivity(shareIntent)
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Share stock details")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                Column {
                    Text(
                        text = stock.symbol ?: "Unknown",
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text(
                        text = when {
                            isQuoteLoading && tickerDetails == null -> "Loading…"
                            else -> tickerDetails?.name?.takeIf { it.isNotBlank() } ?: (stock.symbol ?: "")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isQuoteLoading && stock.close == 0.0) {
                            CircularProgressIndicator(modifier = Modifier.size(36.dp), strokeWidth = 3.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Fetching price…",
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        } else {
                            Text(
                                text = if (stock.close > 0.0) FormatUtils.formatPrice(stock.close) else "No data",
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            if (stock.close > 0.0 && stock.open > 0.0 && stock.close > stock.open) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Price up", tint = MaterialTheme.colorScheme.tertiary)
                            } else if (stock.close > 0.0 && stock.open > 0.0 && stock.close < stock.open) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Price down", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    if (!(isQuoteLoading && stock.close == 0.0) && stock.close > 0.0 && stock.open > 0.0) {
                        val dayChange = stock.close - stock.open
                        val dayPercent = if (stock.open != 0.0) (dayChange / stock.open) * 100 else 0.0
                        Text(
                            text = "${if (dayChange >= 0) "+" else "-"}${FormatUtils.formatPrice(abs(dayChange))} (${String.format(Locale.US, "%.2f", abs(dayPercent))}%)",
                            color = if (dayChange >= 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("1D", "1W", "1M", "3M", "1Y", "5Y").forEach { range ->
                            FilterChip(
                                selected = selectedRange == range,
                                onClick = { onRangeSelected(range) },
                                label = { Text(range) }
                            )
                        }
                        IconButton(onClick = { showCandlestickInfo = true }) {
                            Icon(Icons.Default.Info, contentDescription = "Candlesticks & timeframes info")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Candle",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                        listOf(
                            Triple(1, "minute", "1m"),
                            Triple(5, "minute", "5m"),
                            Triple(15, "minute", "15m"),
                            Triple(1, "hour", "1h"),
                            Triple(1, "day", "1D")
                        ).forEach { (m, t, label) ->
                            val isAllowed = TimeframePolicy.isCandleAllowedForRange(
                                range = selectedRange,
                                candleMultiplier = m,
                                candleTimespan = t
                            )
                            FilterChip(
                                selected = candleMultiplier == m && candleTimespan == t,
                                onClick = { onCandleSizeSelected(m, t) },
                                label = { Text(label) },
                                enabled = isAllowed
                            )
                        }
                    }

                    val isIntraday = candleTimespan == "minute" || candleTimespan == "hour"
                    val xAxisLabel = if (isIntraday) "Time (HH:mm)" else "Date (MMM d)"
                    PriceChartView(
                        data = priceHistory,
                        xAxisLabel = xAxisLabel,
                        isIntradayMinuteCandles = isIntraday
                    )
                    Text(
                        text = "Range: $selectedRange   •   Candle: ${candleMultiplier}${candleTimespan.take(1)}   •   X: $xAxisLabel   •   Y: Price (USD)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )

                    val allowedNow = TimeframePolicy.isCandleAllowedForRange(selectedRange, candleMultiplier, candleTimespan)
                    if (!allowedNow) {
                        Text(
                            text = "That candle size is too granular for $selectedRange. Pick a larger candle (e.g. 1h/1D) to avoid huge downloads.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            item {
                val metrics = listOf(
                    "Market Cap" to (
                        (tickerDetails?.marketCap ?: fundamentals.marketCap)
                            ?.takeIf { it > 0 }
                            ?.let { FormatUtils.formatVolume(it) }
                            ?: "N/A"
                    ),
                    "P/E Ratio" to formatRatio(fundamentals.peRatio),
                    "EPS" to formatRatio(fundamentals.eps),
                    "Revenue" to (fundamentals.revenue?.let { FormatUtils.formatVolume(it) } ?: "N/A"),
                    "EBITDA" to (fundamentals.ebitda?.let { FormatUtils.formatVolume(it) } ?: "N/A"),
                    "Debt/Equity" to formatRatio(fundamentals.debtToEquity),
                    "52W High" to (fundamentals.week52High?.let { FormatUtils.formatPrice(it) } ?: "N/A"),
                    "52W Low" to (fundamentals.week52Low?.let { FormatUtils.formatPrice(it) } ?: "N/A"),
                    "Volume" to FormatUtils.formatVolume(stock.volume),
                    "Beta" to formatRatio(fundamentals.beta)
                )

                Column {
                    Text("Key Metrics", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))

                    fun requestMetricExplanation(label: String, value: String) {
                        selectedMetricForAi = label to value
                        onEnsureMetaLoaded()
                        aiViewModel.explainMetric(
                            metricName = label,
                            value = value,
                            companyName = tickerDetails?.name ?: stock.symbol ?: "",
                            ticker = stock.symbol ?: "",
                            tickerDetails = tickerDetails,
                            fundamentals = fundamentals,
                            stock = stock
                        )
                    }
                    
                    metrics.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (label, value) ->
                                Card(
                                    modifier = Modifier
                                        .weight(1f),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                            Spacer(modifier = Modifier.weight(1f))
                                            IconButton(
                                                onClick = { requestMetricExplanation(label, value) },
                                                modifier = Modifier.size(20.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Info,
                                                    contentDescription = "Explain $label",
                                                    modifier = Modifier.size(14.dp),
                                                    tint = Color.Gray
                                                )
                                            }
                                        }
                                        Text(
                                            text = value,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clickable {
                                                requestMetricExplanation(label, value)
                                            }
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onAddToWatchlist,
                        modifier = Modifier.weight(1f),
                        enabled = !isInWatchlist
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isInWatchlist) "In Watchlist" else "Watchlist")
                    }
                    Button(
                        onClick = { showAddPortfolioDialog = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Portfolio")
                    }
                }
            }
        }
    }

    selectedMetricForAi?.let { metric ->
        val explanation by aiViewModel.explanation.collectAsStateWithLifecycle()
        val isAiLoading by aiViewModel.isLoading.collectAsStateWithLifecycle()

        CapCheckBottomSheet(
            title = "About ${metric.first}",
            onDismiss = { selectedMetricForAi = null }
        ) {
            if (isAiLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            } else {
                val parsed = parseExplanationSections(explanation)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExplanationSection("Context", parsed.context)
                        ExplanationSection("Why it matters", parsed.whyItMatters)
                        ExplanationSection("What to watch", parsed.whatToWatch)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = { selectedMetricForAi = null }, modifier = Modifier.fillMaxWidth()) {
                    Text("Got it")
                }
            }
        }
    }

    if (showAddPortfolioDialog) {
        var shares by remember { mutableStateOf("") }
        var avgCost by remember { mutableStateOf(stock.close.toString()) }
        var notes by remember { mutableStateOf("") }
        var isFetchingPrice by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddPortfolioDialog = false },
            title = { Text("Add to Portfolio") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = shares, onValueChange = { shares = it }, label = { Text("Shares") })
                    OutlinedTextField(
                        value = avgCost,
                        onValueChange = { avgCost = it },
                        label = { Text("Avg Cost") },
                        trailingIcon = {
                            if (isFetchingPrice) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                IconButton(onClick = {
                                    isFetchingPrice = true
                                }) {
                                    Icon(Icons.Default.FileDownload, contentDescription = "Use live price")
                                }
                            }
                        }
                    )
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val s = shares.toDoubleOrNull() ?: 0.0
                    val a = avgCost.toDoubleOrNull() ?: stock.close
                    portfolioViewModel.addHolding(stock.symbol ?: "", "", s, a, notes)
                    showAddPortfolioDialog = false
                }) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddPortfolioDialog = false }) {
                    Text("Cancel")
                }
            }
        )

        LaunchedEffect(isFetchingPrice) {
            if (!isFetchingPrice) return@LaunchedEffect
            val symbol = stock.symbol ?: run {
                isFetchingPrice = false
                return@LaunchedEffect
            }
            val price = withContext(Dispatchers.IO) {
                try {
                    com.trewsmith.capcheck.data.StockRepository().getStockPrice(symbol)?.close
                } catch (_: Exception) {
                    null
                }
            }
            if (price != null) {
                avgCost = String.format(Locale.US, "%.2f", price)
            }
            isFetchingPrice = false
        }
    }

    if (showCandlestickInfo) {
        AlertDialog(
            onDismissRequest = { showCandlestickInfo = false },
            title = { Text("Candlesticks & timeframes") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "A candlestick shows price movement over a fixed time period (a timeframe). " +
                            "Each candle has:"
                    )
                    Text("• Open: price at the start of the timeframe")
                    Text("• Close: price at the end of the timeframe")
                    Text("• High/Low: highest/lowest price during the timeframe")
                    Text(
                        "Timeframes change what each candle represents. For example, 1m candles show " +
                            "minute-by-minute movement, while 1D/1W/1M/1Y ranges usually use larger candles " +
                            "(hour/day) to stay readable."
                    )
                    Text("Tip: Range controls how much history you see; Candle controls how detailed each candle is.")
                }
            },
            confirmButton = {
                Button(onClick = { showCandlestickInfo = false }) {
                    Text("Got it")
                }
            }
        )
    }

    if (showAlertDialog) {
        var direction by remember { mutableStateOf(AlertDirection.ABOVE) }
        var targetPrice by remember { mutableStateOf(String.format(Locale.US, "%.2f", stock.close)) }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAlertDialog = false },
            title = { Text("Add price alert") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = direction == AlertDirection.ABOVE,
                            onClick = { direction = AlertDirection.ABOVE },
                            label = { Text("Above") }
                        )
                        FilterChip(
                            selected = direction == AlertDirection.BELOW,
                            onClick = { direction = AlertDirection.BELOW },
                            label = { Text("Below") }
                        )
                    }
                    OutlinedTextField(
                        value = targetPrice,
                        onValueChange = { targetPrice = it },
                        label = { Text("Target price (USD)") }
                    )
                    Text(
                        text = "You’ll get an Android notification when ${stock.symbol} crosses this level.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val p = targetPrice.toDoubleOrNull()
                    if (p == null || p <= 0.0) {
                        error = "Enter a valid target price."
                        return@Button
                    }
                    onUpsertPriceAlert(p, direction)
                    showAlertDialog = false
                }) { Text("Save alert") }
            },
            dismissButton = {
                TextButton(onClick = { showAlertDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAlertManageDialog && priceAlert != null) {
        var direction by remember(priceAlert.symbol) { mutableStateOf(priceAlert.direction) }
        var targetPrice by remember(priceAlert.symbol) { mutableStateOf(String.format(Locale.US, "%.2f", priceAlert.targetPrice)) }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAlertManageDialog = false },
            title = { Text("Manage price alert") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = direction == AlertDirection.ABOVE,
                            onClick = { direction = AlertDirection.ABOVE },
                            label = { Text("Above") }
                        )
                        FilterChip(
                            selected = direction == AlertDirection.BELOW,
                            onClick = { direction = AlertDirection.BELOW },
                            label = { Text("Below") }
                        )
                    }
                    OutlinedTextField(
                        value = targetPrice,
                        onValueChange = { targetPrice = it },
                        label = { Text("Target price (USD)") }
                    )
                    Text(
                        text = "Current alert: ${priceAlert.symbol} ${priceAlert.direction.name.lowercase()} ${String.format(Locale.US, "%.2f", priceAlert.targetPrice)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val p = targetPrice.toDoubleOrNull()
                    if (p == null || p <= 0.0) {
                        error = "Enter a valid target price."
                        return@Button
                    }
                    onUpsertPriceAlert(p, direction)
                    showAlertManageDialog = false
                }) { Text("Update") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        onRemovePriceAlert()
                        showAlertManageDialog = false
                    }) { Text("Remove") }
                    TextButton(onClick = { showAlertManageDialog = false }) { Text("Cancel") }
                }
            }
        )
    }
}

private fun formatRatio(value: Double?): String {
    return if (value == null) "N/A" else String.format(Locale.US, "%.2f", value)
}

internal data class ExplanationParts(
    val context: String,
    val whyItMatters: String,
    val whatToWatch: String
)

private enum class ExplanationSection {
    Context, Why, Watch, None
}

internal fun parseExplanationSections(raw: String?): ExplanationParts {
    if (raw.isNullOrBlank()) {
        return ExplanationParts("Generating explanation...", "", "")
    }

    val contextLines = mutableListOf<String>()
    val whyLines = mutableListOf<String>()
    val watchLines = mutableListOf<String>()

    var current = ExplanationSection.None

    fun pushLine(target: MutableList<String>, line: String) {
        val trimmed = line.trimEnd()
        if (trimmed.isNotBlank() || target.isNotEmpty()) target.add(trimmed)
    }

    for (rawLine in raw.lines()) {
        val line = rawLine.trim()
        when {
            line.startsWith("Context:", ignoreCase = true) -> {
                current = ExplanationSection.Context
                pushLine(contextLines, line.substringAfter(":").trim())
            }
            line.startsWith("Why it matters:", ignoreCase = true) -> {
                current = ExplanationSection.Why
                pushLine(whyLines, line.substringAfter(":").trim())
            }
            line.startsWith("What to watch:", ignoreCase = true) -> {
                current = ExplanationSection.Watch
                pushLine(watchLines, line.substringAfter(":").trim())
            }
            else -> {
                when (current) {
                    ExplanationSection.Context -> pushLine(contextLines, rawLine)
                    ExplanationSection.Why -> pushLine(whyLines, rawLine)
                    ExplanationSection.Watch -> pushLine(watchLines, rawLine)
                    ExplanationSection.None -> {
                        // ignore until we see a section header; we fall back to raw below
                    }
                }
            }
        }
    }

    val context = contextLines.joinToString("\n").trim()
    val why = whyLines.joinToString("\n").trim()
    val watch = watchLines.joinToString("\n").trim()

    if (context.isBlank() && why.isBlank() && watch.isBlank()) return ExplanationParts(raw.trim(), "", "")
    return ExplanationParts(context, why, watch)
}

@Composable
private fun ExplanationSection(title: String, text: String) {
    if (text.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}
