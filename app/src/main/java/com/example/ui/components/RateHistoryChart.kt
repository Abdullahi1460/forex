package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.data.local.ExchangeRateHistoryEntity
import com.example.domain.RateCalculator
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun RateHistoryChart(
    currencyCode: String,
    baseCurrency: String,
    history: List<ExchangeRateHistoryEntity>,
    modifier: Modifier = Modifier
) {
    val sc = LocalStatusColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "$currencyCode / $baseCurrency History",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Actual stored rate snapshots (${history.size})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill("BUY", sc.success, sc.successContainer)
                    StatusPill("SELL", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
                }
            }

            if (history.size < 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ShowChart, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Fetch or publish at least 2 rates to plot trend data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val minVal = history.minOf { minOf(it.buyRate, it.sellRate) }
                val maxVal = history.maxOf { maxOf(it.buyRate, it.sellRate) }
                val range = (maxVal - minVal).takeIf { it > 0.0001 } ?: 1.0
                val gridColor = MaterialTheme.colorScheme.outline
                val sellColor = MaterialTheme.colorScheme.primary
                val buyColor = sc.success

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    // Horizontal grid lines
                    for (i in 0..3) {
                        val y = size.height * (i / 3f)
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    }
                    val stepX = size.width / (history.size - 1).coerceAtLeast(1)
                    val buyPath = Path()
                    val sellPath = Path()
                    history.forEachIndexed { idx, pt ->
                        val x = idx * stepX
                        val buyY = size.height - ((pt.buyRate - minVal) / range).toFloat() * (size.height - 16f) - 8f
                        val sellY = size.height - ((pt.sellRate - minVal) / range).toFloat() * (size.height - 16f) - 8f
                        if (idx == 0) {
                            buyPath.moveTo(x, buyY)
                            sellPath.moveTo(x, sellY)
                        } else {
                            buyPath.lineTo(x, buyY)
                            sellPath.lineTo(x, sellY)
                        }
                        drawCircle(buyColor, radius = 3.5f, center = Offset(x, buyY))
                        drawCircle(sellColor, radius = 3.5f, center = Offset(x, sellY))
                    }
                    drawPath(buyPath, buyColor, style = Stroke(width = 3f, cap = StrokeCap.Round))
                    drawPath(sellPath, sellColor, style = Stroke(width = 3f, cap = StrokeCap.Round))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Low: ${RateCalculator.formatRate(minVal, 1)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "High: ${RateCalculator.formatRate(maxVal, 1)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
