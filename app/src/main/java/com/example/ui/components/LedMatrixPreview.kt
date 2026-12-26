package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.DisplayZoneEntity
import com.example.data.local.ExchangeRateEntity
import com.example.domain.RateCalculator
import com.example.ui.theme.LedAmberOn
import com.example.ui.theme.LedBezel
import com.example.ui.theme.LedCellOff
import com.example.ui.theme.LedRedOn
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoFontFamily

// Minimal crisp 5x7 dot-matrix glyphs for MAX7219 FC-16 preview
private val GLYPHS: Map<Char, List<String>> = mapOf(
    '0' to listOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
    '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
    '2' to listOf("01110", "10001", "00001", "00110", "01000", "10000", "11111"),
    '3' to listOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
    '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
    '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
    '6' to listOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
    '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
    '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
    '9' to listOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
    '.' to listOf("00000", "00000", "00000", "00000", "00000", "01100", "01100"),
    '-' to listOf("00000", "00000", "00000", "11111", "00000", "00000", "00000"),
    ':' to listOf("00000", "01100", "01100", "00000", "01100", "01100", "00000"),
    ' ' to listOf("00000", "00000", "00000", "00000", "00000", "00000", "00000")
)

/**
 * Realistic MAX7219 FC-16 dot-matrix board preview showing paired BUY/SELL rows,
 * module index bands, 180-degree rotation indicator, and dynamic brightness (0..15).
 */
@Composable
fun LedMatrixBoardPreview(
    baseCurrency: String,
    zones: List<DisplayZoneEntity>,
    rates: List<ExchangeRateEntity>,
    brightness: Int,
    powerOn: Boolean,
    showModuleIndices: Boolean,
    isPreviewSimulated: Boolean,
    highlightedZoneId: String? = null,
    onZoneClick: ((DisplayZoneEntity) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val sc = LocalStatusColors.current
    val rateMap = rates.associateBy { it.currencyCode }
    val alphaFactor = if (!powerOn) 0.08f else (0.30f + (brightness.coerceIn(0, 15) / 15f) * 0.70f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = LedBezel,
        border = BorderStroke(1.5.dp, Color(0xFF1F2A3C)),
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
                        text = "FOREIGN EXCHANGE — $baseCurrency RATES",
                        style = MaterialTheme.typography.labelSmall,
                        color = LedAmberOn.copy(alpha = if (powerOn) 0.9f else 0.35f),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "MAX7219 FC-16 • Intensity $brightness/15 • ${if (powerOn) "ON" else "STANDBY"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B)
                    )
                }
                if (isPreviewSimulated) {
                    StatusPill(
                        label = "PREVIEW",
                        color = sc.warning,
                        containerColor = Color(0xFF2B2110),
                        showDot = false
                    )
                }
            }

            // Column Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("ZONE / CCY", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B), modifier = Modifier.weight(0.95f))
                Text("BUY $baseCurrency", style = MaterialTheme.typography.labelSmall, color = LedAmberOn.copy(alpha = 0.75f), modifier = Modifier.weight(1.2f))
                Text("SELL $baseCurrency", style = MaterialTheme.typography.labelSmall, color = LedRedOn.copy(alpha = 0.75f), modifier = Modifier.weight(1.2f))
            }

            val enabledZones = zones.filter { it.isEnabled }.sortedBy { it.startModule }
            if (enabledZones.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No active display zones configured.", color = Color(0xFF64748B), style = MaterialTheme.typography.bodySmall)
                }
            } else {
                // Group currency pairs nicely in pairs of rows
                val rows = enabledZones.chunked(2)
                rows.forEach { pair ->
                    val first = pair.first()
                    val second = pair.getOrNull(1)
                    val code = first.currencyCode ?: first.zoneKind.uppercase()
                    val isRotated = first.rotation == 180 || second?.rotation == 180
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(0.95f)) {
                            Text(
                                text = code,
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                color = Color(0xFFE2E8F0),
                                fontWeight = FontWeight.Bold
                            )
                            if (isRotated) {
                                Text(
                                    text = "180° FLIP",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedAmberOn.copy(alpha = 0.9f)
                                )
                            } else if (showModuleIndices) {
                                Text(
                                    text = "M${first.startModule}-${second?.endModule ?: first.endModule}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                        pair.forEach { zone ->
                            val rateVal = zone.currencyCode?.let { cc ->
                                val r = rateMap[cc]
                                when (zone.rateType) {
                                    "buy" -> r?.buyRate
                                    "sell" -> r?.sellRate
                                    else -> null
                                }
                            }
                            val text = when {
                                !powerOn -> "      "
                                zone.zoneKind == "date" -> "2312"
                                zone.zoneKind == "time" -> "14:30"
                                rateVal != null -> RateCalculator.formatRate(rateVal, zone.decimalPlaces, thousandsSep = false)
                                else -> "----"
                            }
                            val ledColor = if (zone.rateType == "buy") LedAmberOn else LedRedOn
                            val isSelected = highlightedZoneId == zone.id
                            Column(
                                modifier = Modifier
                                    .weight(1.2f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) Color(0xFF1D2C45) else Color(0xFF0C121D))
                                    .clickable(enabled = onZoneClick != null) { onZoneClick?.invoke(zone) }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                DotMatrixPanelCanvas(
                                    text = text,
                                    ledColor = ledColor.copy(alpha = alphaFactor),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(24.dp)
                                )
                                if (showModuleIndices) {
                                    Text(
                                        text = "Z${zone.zoneIndex} [${zone.startModule}..${zone.endModule}]${if (zone.rotation == 180) " ↻" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1.2f))
                        }
                    }
                }
            }

            // Authentic Info Panel from the fabricated board diagram (600 × 900 × 50 mm)
            Surface(
                color = Color(0xFF0C121D),
                border = BorderStroke(1.dp, Color(0xFF1F2A3C)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "• OTHER CURRENCY RATES AVAILABLE ON REQUEST.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                    Text(
                        text = "• RATES ARE SUBJECT TO CHANGE WITHOUT NOTICE.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                    Text(
                        text = "• COINS ARE NOT ACCEPTED.   (600 × 900 × 50 mm)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        }
    }
}

@Composable
private fun DotMatrixPanelCanvas(
    text: String,
    ledColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val displayStr = text.take(7)
        val totalCols = (displayStr.length * 6).coerceAtLeast(24)
        val totalRows = 7
        val cellW = size.width / totalCols
        val cellH = size.height / totalRows
        val radius = (minOf(cellW, cellH) * 0.36f).coerceAtLeast(1.1f)

        // Draw subtle unlit matrix cells across the panel
        drawUnlitGrid(totalRows, totalCols, cellW, cellH, radius)

        // Center characters horizontally
        val usedCols = displayStr.length * 6 - 1
        val startCol = ((totalCols - usedCols) / 2).coerceAtLeast(0)
        displayStr.forEachIndexed { idx, ch ->
            val glyph = GLYPHS[ch] ?: GLYPHS[' ']!!
            val baseCol = startCol + idx * 6
            for (r in 0 until 7) {
                val rowBits = glyph[r]
                for (c in 0 until 5) {
                    if (rowBits[c] == '1') {
                        val cx = (baseCol + c + 0.5f) * cellW
                        val cy = (r + 0.5f) * cellH
                        drawCircle(color = ledColor.copy(alpha = ledColor.alpha * 0.25f), radius = radius * 1.45f, center = Offset(cx, cy))
                        drawCircle(color = ledColor, radius = radius, center = Offset(cx, cy))
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawUnlitGrid(rows: Int, cols: Int, cellW: Float, cellH: Float, radius: Float) {
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            drawCircle(
                color = LedCellOff,
                radius = radius * 0.85f,
                center = Offset((c + 0.5f) * cellW, (r + 0.5f) * cellH)
            )
        }
    }
}
