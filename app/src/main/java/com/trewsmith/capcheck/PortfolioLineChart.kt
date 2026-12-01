package com.trewsmith.capcheck

import android.graphics.Color
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.ValueFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PortfolioLineChart(points: List<Pair<Long, Double>>, label: String) {
    if (points.size < 2) return

    AndroidView(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        factory = { context ->
            LineChart(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                description.isEnabled = false
                legend.isEnabled = false
                axisRight.isEnabled = false
                setTouchEnabled(true)
                isDragEnabled = true
                setScaleEnabled(true)
                setPinchZoom(true)
                setDrawGridBackground(false)
                xAxis.apply {
                    position = XAxis.XAxisPosition.BOTTOM
                    setDrawGridLines(false)
                    granularity = 1f
                    textColor = Color.DKGRAY
                }
                axisLeft.apply {
                    setDrawGridLines(false)
                    textColor = Color.DKGRAY
                    valueFormatter = object : ValueFormatter() {
                        override fun getFormattedValue(value: Float): String {
                            return "$" + String.format(Locale.US, "%.0f", value)
                        }
                    }
                }
            }
        },
        update = { chart ->
            val sorted = points.sortedBy { it.first }
            val fmt = SimpleDateFormat("MMM d", Locale.US)
            val entries = sorted.mapIndexed { index, pair ->
                Entry(index.toFloat(), pair.second.toFloat())
            }
            val set = LineDataSet(entries, label).apply {
                color = Color.parseColor("#2E7D32")
                setDrawCircles(false)
                lineWidth = 2f
                setDrawValues(false)
                mode = LineDataSet.Mode.LINEAR
            }
            chart.xAxis.valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String {
                    val idx = value.toInt().coerceIn(0, sorted.lastIndex)
                    return fmt.format(Date(sorted[idx].first))
                }
            }
            chart.data = LineData(set)
            chart.xAxis.labelCount = 4
            chart.setExtraOffsets(8f, 8f, 8f, 8f)
            chart.invalidate()
        }
    )
}
