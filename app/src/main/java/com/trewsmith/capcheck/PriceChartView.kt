package com.trewsmith.capcheck

import android.graphics.Color
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.github.mikephil.charting.charts.CandleStickChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.CandleData
import com.github.mikephil.charting.data.CandleDataSet
import com.github.mikephil.charting.data.CandleEntry
import com.github.mikephil.charting.formatter.ValueFormatter
import com.trewsmith.capcheck.data.model.StockResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PriceChartView(
    data: List<StockResult>,
    xAxisLabel: String,
    isIntradayMinuteCandles: Boolean
) {
    AndroidView(
        modifier = Modifier
            .fillMaxWidth()
            .height(250.dp),
        factory = { context ->
            CandleStickChart(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                description.isEnabled = false
                legend.isEnabled = false
                setTouchEnabled(true)
                isDragEnabled = true
                isDoubleTapToZoomEnabled = true
                setPinchZoom(true)
                setDrawGridBackground(false)
                setScaleEnabled(true)
                setScaleXEnabled(true)
                setScaleYEnabled(true)
                setNoDataText("No candles for this timeframe yet.")
                
                xAxis.apply {
                    position = XAxis.XAxisPosition.BOTTOM
                    setDrawGridLines(false)
                    setDrawAxisLine(true)
                    setDrawLabels(true)
                    textColor = Color.DKGRAY
                    labelRotationAngle = 0f
                    granularity = 1f
                    setAvoidFirstLastClipping(true)
                }
                
                axisLeft.apply {
                    setDrawGridLines(false)
                    setDrawAxisLine(true)
                    setDrawLabels(true)
                    textColor = Color.DKGRAY
                    valueFormatter = object : ValueFormatter() {
                        override fun getFormattedValue(value: Float): String {
                            return "$" + String.format(Locale.US, "%.2f", value)
                        }
                    }
                }
                
                axisRight.isEnabled = false
            }
        },
        update = { chart ->
            if (data.isEmpty()) {
                chart.clear()
                chart.contentDescription = "Candlestick chart. $xAxisLabel. No data."
                chart.invalidate()
                return@AndroidView
            }

            val timeFormatter = if (isIntradayMinuteCandles) {
                SimpleDateFormat("HH:mm", Locale.US)
            } else {
                SimpleDateFormat("MMM d", Locale.US)
            }

            val entries = data.mapIndexed { index, stockResult ->
                CandleEntry(
                    index.toFloat(),
                    stockResult.high.toFloat(),
                    stockResult.low.toFloat(),
                    stockResult.open.toFloat(),
                    stockResult.close.toFloat()
                )
            }
            
            val dataSet = CandleDataSet(entries, "Price").apply {
                setDrawValues(false)
                shadowColor = Color.DKGRAY
                shadowWidth = 0.8f
                decreasingColor = Color.RED
                decreasingPaintStyle = android.graphics.Paint.Style.FILL
                increasingColor = Color.GREEN
                increasingPaintStyle = android.graphics.Paint.Style.FILL
                neutralColor = Color.GRAY
                barSpace = 0.25f
            }
            
            chart.data = CandleData(dataSet)
            chart.xAxis.valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String {
                    val idx = value.toInt()
                    val ts = data.getOrNull(idx)?.timestamp ?: return ""
                    if (ts <= 0L) return ""
                    return timeFormatter.format(Date(ts))
                }
            }
            chart.xAxis.labelCount = if (isIntradayMinuteCandles) 4 else 3
            chart.xAxis.textColor = Color.DKGRAY
            chart.xAxis.axisLineColor = Color.LTGRAY
            chart.axisLeft.axisLineColor = Color.LTGRAY
            chart.contentDescription = "Candlestick chart. X axis: $xAxisLabel. Y axis: Price in dollars."
            chart.setVisibleXRangeMinimum(10f)
            chart.setVisibleXRangeMaximum(120f)
            chart.moveViewToX((entries.size - 1).coerceAtLeast(0).toFloat())
            chart.invalidate()
        }
    )
}
