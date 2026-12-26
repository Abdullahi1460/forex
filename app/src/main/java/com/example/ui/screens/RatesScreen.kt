package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.CurrencyEntity
import com.example.domain.*
import com.example.ui.AppState
import com.example.ui.components.*
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun RatesScreen(
    state: AppState,
    onSetMode: (OperatingMode) -> Unit,
    onFetchLiveRates: () -> Unit,
    onSaveManualRate: (code: String, buy: Double, sell: Double, asDraft: Boolean) -> Unit,
    onUndoRate: (code: String) -> Unit,
    onToggleCurrency: (code: String, enabled: Boolean) -> Unit,
    onAddCurrency: (code: String, name: String, symbol: String) -> Unit,
    onMoveCurrency: (code: String, moveUp: Boolean) -> Unit,
    onUpdateMargin: (code: String, buyType: AdjustmentType, buyVal: Double, sellType: AdjustmentType, sellVal: Double) -> Unit,
    onSelectHistoryCurrency: (String) -> Unit,
    onSyncRatesToBoard: () -> Unit
) {
    val sc = LocalStatusColors.current
    val canEdit = RbacPermissions.canEditRates(state.userRole)
    val canManageCcy = RbacPermissions.canManageCurrencies(state.userRole)
    val base = state.currentOrg?.baseCurrency ?: "NGN"
    val rateMap = state.publishedRates.associateBy { it.currencyCode }
    val draftMap = state.draftRates.associateBy { it.currencyCode }

    var editingCurrency by remember { mutableStateOf<CurrencyEntity?>(null) }
    var marginCurrency by remember { mutableStateOf<CurrencyEntity?>(null) }
    var showManageCurrencies by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.isSimulator) {
            item { SimulatorBanner() }
        }

        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Exchange Rates", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Base currency: $base • ${state.currencies.count { it.isEnabled }} active pairs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (canManageCcy) {
                    OutlinedButton(
                        onClick = { showManageCurrencies = true },
                        modifier = Modifier.testTag("manage_currencies_button")
                    ) {
                        Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Currencies")
                    }
                }
            }
        }

        // Operating Mode Segmented Control
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                OperatingMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = state.operatingMode == mode,
                        onClick = { if (canEdit) onSetMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(idx, OperatingMode.entries.size),
                        enabled = canEdit,
                        modifier = Modifier.testTag("rate_mode_${mode.code}")
                    ) {
                        Text(mode.label)
                    }
                }
            }
        }

        // Provider Feed Bar + Disclaimer
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (state.operatingMode) {
                                    OperatingMode.MANUAL -> "Manual Mode — Auto-sync paused"
                                    OperatingMode.HYBRID -> "Hybrid Mode — Feed + Admin Margins"
                                    OperatingMode.AUTOMATIC -> "Automatic Feed — Interval ${state.currentOrg?.updateIntervalMinutes ?: 30}m"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Third-party community JSON feed (not an official direct CBN API).",
                                style = MaterialTheme.typography.labelSmall,
                                color = sc.warning
                            )
                        }
                    }
                    state.lastProviderDiagnostic?.let { diag ->
                        Text(
                            text = diag,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onFetchLiveRates,
                            enabled = !state.isFetchingRates && state.operatingMode != OperatingMode.MANUAL,
                            modifier = Modifier.weight(1f).testTag("fetch_live_rates_button")
                        ) {
                            if (state.isFetchingRates) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isFetchingRates) "Fetching..." else "Fetch Feed")
                        }
                        FilledTonalButton(
                            onClick = onSyncRatesToBoard,
                            enabled = canEdit && !state.isSyncingDevice,
                            modifier = Modifier.weight(1f).testTag("push_rates_to_board_button")
                        ) {
                            Icon(Icons.Rounded.SendToMobile, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Push to Board")
                        }
                    }
                }
            }
        }

        // Historical Trend Chart
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.currencies.filter { it.isEnabled }.forEach { c ->
                        FilterChip(
                            selected = state.selectedRateHistoryCode == c.code,
                            onClick = { onSelectHistoryCurrency(c.code) },
                            label = { Text(c.code) }
                        )
                    }
                }
                RateHistoryChart(
                    currencyCode = state.selectedRateHistoryCode,
                    baseCurrency = base,
                    history = state.rateHistory
                )
            }
        }

        // Currency Rate Rows
        item {
            SectionHeader(title = "Currency Matrix ($base)")
        }
        items(state.currencies.filter { it.isEnabled }, key = { it.code }) { currency ->
            val rate = rateMap[currency.code]
            val draft = draftMap[currency.code]
            val (freshness, isStale) = RateCalculator.freshnessLabel(rate?.updatedAtMs)
            val spread = rate?.let { RateCalculator.spread(it.buyRate, it.sellRate) }
            val spreadPct = rate?.let { RateCalculator.percentageSpread(it.buyRate, it.sellRate) }
            val deltaBuy = rate?.let { RateCalculator.movementDelta(it.buyRate, it.previousBuy) }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = canEdit) { editingCurrency = currency }
                    .testTag("rate_row_${currency.code}")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            CurrencyFlagBadge(currency.code)
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(currency.code, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    if (rate != null) {
                                        StatusPill(
                                            label = if (rate.isManual) "Manual" else rate.mode.replaceFirstChar { it.uppercase() },
                                            color = if (rate.isManual) sc.warning else MaterialTheme.colorScheme.primary,
                                            containerColor = if (rate.isManual) sc.warningContainer else MaterialTheme.colorScheme.primaryContainer,
                                            showDot = false
                                        )
                                    }
                                    if (draft != null) {
                                        StatusPill("DRAFT", sc.warning, sc.warningContainer, showDot = false)
                                    }
                                }
                                Text(currency.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (rate != null) {
                            StatusPill(
                                label = freshness,
                                color = if (isStale) sc.warning else sc.success,
                                containerColor = if (isStale) sc.warningContainer else sc.successContainer
                            )
                        }
                    }

                    if (rate == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "No rate loaded yet — never fabricated.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (canEdit) {
                                TextButton(onClick = { editingCurrency = currency }) { Text("Set Manual") }
                            }
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("BUY $base", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    RateCalculator.formatRate(rate.buyRate, currency.decimalPlaces),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                    color = sc.success,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column {
                                Text("SELL $base", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    RateCalculator.formatRate(rate.sellRate, currency.decimalPlaces),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("SPREAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${RateCalculator.formatRate(spread ?: 0.0, 1)} (${String.format(java.util.Locale.US, "%.2f", spreadPct ?: 0.0)}%)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (rate.referenceBuy != null && state.operatingMode == OperatingMode.HYBRID) {
                            Text(
                                "Ref feed: BUY ${RateCalculator.formatRate(rate.referenceBuy, 1)} / SELL ${RateCalculator.formatRate(rate.referenceSell ?: 0.0, 1)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val moveText = when {
                                deltaBuy == null -> "Source: ${rate.sourceName}"
                                deltaBuy > 0 -> "▲ +${RateCalculator.formatRate(deltaBuy, 1)} vs prev"
                                deltaBuy < 0 -> "▼ ${RateCalculator.formatRate(deltaBuy, 1)} vs prev"
                                else -> "— Unchanged vs prev"
                            }
                            Text(moveText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (canEdit) {
                                Row {
                                    if (state.operatingMode == OperatingMode.HYBRID) {
                                        TextButton(onClick = { marginCurrency = currency }) { Text("Margins") }
                                    }
                                    if (rate.previousBuy != null) {
                                        TextButton(onClick = { onUndoRate(currency.code) }) { Text("Undo") }
                                    }
                                    TextButton(onClick = { editingCurrency = currency }) { Text("Edit") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Manual Rate Editor Dialog
    editingCurrency?.let { cur ->
        val existing = draftMap[cur.code] ?: rateMap[cur.code]
        var buyText by remember(cur.code) { mutableStateOf(existing?.buyRate?.toString().orEmpty()) }
        var sellText by remember(cur.code) { mutableStateOf(existing?.sellRate?.toString().orEmpty()) }
        var validationError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editingCurrency = null },
            title = { Text("Edit ${cur.code} / $base Rate") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Publishing in Manual Mode prevents automatic feeds from overwriting these values.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = buyText,
                        onValueChange = { buyText = it; validationError = null },
                        label = { Text("Buying Rate ($base)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("manual_buy_input")
                    )
                    OutlinedTextField(
                        value = sellText,
                        onValueChange = { sellText = it; validationError = null },
                        label = { Text("Selling Rate ($base)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("manual_sell_input")
                    )
                    validationError?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    val b = buyText.toDoubleOrNull()
                    val s = sellText.toDoubleOrNull()
                    if (b == null || s == null || b <= 0 || s < b) {
                        validationError = "Enter valid positive rates with SELL >= BUY."
                    } else {
                        onSaveManualRate(cur.code, b, s, true)
                        editingCurrency = null
                    }
                }) { Text("Save Draft") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val b = buyText.toDoubleOrNull()
                        val s = sellText.toDoubleOrNull()
                        if (b == null || s == null || b <= 0 || s < b) {
                            validationError = "Enter valid positive rates with SELL >= BUY."
                        } else {
                            onSaveManualRate(cur.code, b, s, false)
                            editingCurrency = null
                        }
                    },
                    modifier = Modifier.testTag("publish_manual_rate_button")
                ) { Text("Publish Rate") }
            }
        )
    }

    // Hybrid Margin Dialog
    marginCurrency?.let { cur ->
        var buyType by remember { mutableStateOf(AdjustmentType.fromCode(cur.buyMarginType ?: "fixed")) }
        var sellType by remember { mutableStateOf(AdjustmentType.fromCode(cur.sellMarginType ?: "fixed")) }
        var buyVal by remember { mutableStateOf((cur.buyMarginValue ?: 0.0).toString()) }
        var sellVal by remember { mutableStateOf((cur.sellMarginValue ?: 0.0).toString()) }
        AlertDialog(
            onDismissRequest = { marginCurrency = null },
            title = { Text("${cur.code} Hybrid Margins") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Applied on top of incoming provider reference rates.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = buyVal,
                        onValueChange = { buyVal = it },
                        label = { Text("BUY adjustment (${if (buyType == AdjustmentType.PERCENT) "%" else base})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = buyType == AdjustmentType.FIXED, onClick = { buyType = AdjustmentType.FIXED }, label = { Text("Fixed $base") })
                        FilterChip(selected = buyType == AdjustmentType.PERCENT, onClick = { buyType = AdjustmentType.PERCENT }, label = { Text("Percent %") })
                    }
                    OutlinedTextField(
                        value = sellVal,
                        onValueChange = { sellVal = it },
                        label = { Text("SELL adjustment (${if (sellType == AdjustmentType.PERCENT) "%" else base})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = sellType == AdjustmentType.FIXED, onClick = { sellType = AdjustmentType.FIXED }, label = { Text("Fixed $base") })
                        FilterChip(selected = sellType == AdjustmentType.PERCENT, onClick = { sellType = AdjustmentType.PERCENT }, label = { Text("Percent %") })
                    }
                }
            },
            dismissButton = { TextButton(onClick = { marginCurrency = null }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    onUpdateMargin(cur.code, buyType, buyVal.toDoubleOrNull() ?: 0.0, sellType, sellVal.toDoubleOrNull() ?: 0.0)
                    marginCurrency = null
                }) { Text("Save Margins") }
            }
        )
    }

    // Manage / Add / Reorder Currencies Dialog
    if (showManageCurrencies) {
        var newCode by remember { mutableStateOf("") }
        var newName by remember { mutableStateOf("") }
        var newSymbol by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showManageCurrencies = false },
            title = { Text("Manage Currencies") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Add Custom Currency", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(value = newCode, onValueChange = { newCode = it.take(3) }, label = { Text("ISO") }, singleLine = true, modifier = Modifier.weight(0.7f))
                                OutlinedTextField(value = newSymbol, onValueChange = { newSymbol = it.take(4) }, label = { Text("Sym") }, singleLine = true, modifier = Modifier.weight(0.7f))
                            }
                            OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Currency name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Button(
                                onClick = {
                                    onAddCurrency(newCode, newName, newSymbol)
                                    newCode = ""; newName = ""; newSymbol = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Add Currency") }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                        }
                    }
                    items(state.currencies, key = { it.code }) { c ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Checkbox(checked = c.isEnabled, onCheckedChange = { onToggleCurrency(c.code, it) })
                                Text("${c.code} — ${c.name}", style = MaterialTheme.typography.bodySmall)
                            }
                            Row {
                                IconButton(onClick = { onMoveCurrency(c.code, true) }) {
                                    Icon(Icons.Rounded.ArrowUpward, "Move up", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onMoveCurrency(c.code, false) }) {
                                    Icon(Icons.Rounded.ArrowDownward, "Move down", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showManageCurrencies = false }) { Text("Done") } }
        )
    }
}
