package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ConnectionStatus
import com.example.domain.OperatingMode
import com.example.domain.RateCalculator
import com.example.ui.AppState
import com.example.ui.components.*
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: AppState,
    onNavigateRates: () -> Unit,
    onNavigateDevices: () -> Unit,
    onNavigateActivity: () -> Unit,
    onOpenDeviceDetail: (String) -> Unit,
    onOpenAddDevice: () -> Unit,
    onSelectDevice: (String) -> Unit,
    onFetchRates: () -> Unit,
    onSyncNow: () -> Unit,
    onSetMode: (OperatingMode) -> Unit,
    onDisplayTest: () -> Unit,
    onMarkAllRead: () -> Unit
) {
    val sc = LocalStatusColors.current
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showDevicePicker by remember { mutableStateOf(false) }

    val onlineCount = state.devices.count { ConnectionStatus.fromCode(it.connectionStatus).isOnline }
    val offlineCount = state.devices.size - onlineCount
    val attentionCount = state.devices.count {
        val status = ConnectionStatus.fromCode(it.connectionStatus)
        !status.isOnline || (it.wifiRssi != null && it.wifiRssi < -80)
    }
    val activeCurrencyCount = state.currencies.count { it.isEnabled }
    val latestRateSync = state.publishedRates.maxOfOrNull { it.updatedAtMs }
    val latestDeviceSync = state.devices.mapNotNull { it.lastSyncMs }.maxOrNull()
    val nextScheduledLabel = state.currentOrg?.let { org ->
        if (state.operatingMode == OperatingMode.MANUAL) "Paused (Manual)"
        else "Every ${org.updateIntervalMinutes}m"
    } ?: "—"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (state.isSimulator) {
            item { SimulatorBanner() }
        }

        // Welcome Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Welcome, ${state.currentUser?.fullName?.substringBefore(" ") ?: "Operator"}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = state.currentOrg?.name ?: "Organization",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        StatusPill(
                            label = state.userRole.label,
                            color = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            showDot = false
                        )
                    }
                }
                BadgedBox(
                    badge = {
                        if (state.unreadNotifications > 0) {
                            Badge { Text(state.unreadNotifications.coerceAtMost(99).toString()) }
                        }
                    }
                ) {
                    IconButton(
                        onClick = { showNotificationsSheet = true },
                        modifier = Modifier.testTag("notifications_button")
                    ) {
                        Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                    }
                }
            }
        }

        // KPI Grid (2x2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiTile(
                        label = "Registered Boards",
                        value = state.devices.size.toString(),
                        accent = MaterialTheme.colorScheme.primary,
                        icon = Icons.Rounded.DeveloperBoard,
                        subtitle = if (state.isSimulator) "Simulator sandbox" else "Production fleet",
                        modifier = Modifier.weight(1f)
                    )
                    KpiTile(
                        label = "Online Boards",
                        value = onlineCount.toString(),
                        accent = sc.success,
                        icon = Icons.Rounded.Wifi,
                        subtitle = "Verified heartbeat",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiTile(
                        label = "Offline Boards",
                        value = offlineCount.toString(),
                        accent = sc.danger,
                        icon = Icons.Rounded.WifiOff,
                        subtitle = "Unreachable",
                        modifier = Modifier.weight(1f)
                    )
                    KpiTile(
                        label = "Attention",
                        value = attentionCount.toString(),
                        accent = sc.warning,
                        icon = Icons.Rounded.WarningAmber,
                        subtitle = "$activeCurrencyCount active currencies",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Operating Mode & Sync Status Strip
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("Rate Mode & Sync", style = MaterialTheme.typography.titleSmall)
                        }
                        StatusPill(
                            label = "${state.operatingMode.label} Mode",
                            color = if (state.operatingMode == OperatingMode.MANUAL) sc.warning else MaterialTheme.colorScheme.primary,
                            containerColor = if (state.operatingMode == OperatingMode.MANUAL) sc.warningContainer else MaterialTheme.colorScheme.primaryContainer
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Provider Feed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatTimestamp(latestRateSync), style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Board Sync", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatTimestamp(latestDeviceSync), style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Schedule", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(nextScheduledLabel, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily))
                        }
                    }
                }
            }
        }

        // Selected Device Switcher Card
        item {
            SectionHeader(title = "Selected Display Board", trailingText = if (state.devices.size > 1) "Switch" else "Manage", onTrailingClick = {
                if (state.devices.size > 1) showDevicePicker = true else onNavigateDevices()
            })
        }
        item {
            val selected = state.selectedDevice
            if (selected == null) {
                EmptyStatePanel(
                    icon = Icons.Rounded.DeveloperBoard,
                    title = if (state.isSimulator) "No simulator boards yet" else "No ESP32 boards registered",
                    description = if (state.isSimulator) "Create a sandbox display board to test LED zone layouts and rate publishing without physical hardware."
                    else "Pair an FX Display Board (ESP32) over local Wi-Fi or QR code to monitor live telemetry and publish rates.",
                    actionLabel = "Add Device",
                    onAction = onOpenAddDevice
                )
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDeviceDetail(selected.id) }
                        .testTag("selected_device_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(selected.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${selected.deviceUid} • ${selected.totalModules} MAX7219 modules",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ConnectionBadge(
                                status = ConnectionStatus.fromCode(selected.connectionStatus),
                                isSimulator = selected.isSimulator
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("IP: ${selected.localIp ?: "Not set"}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Brightness: ${selected.globalBrightness}/15", style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = onSyncNow,
                                enabled = !state.isSyncingDevice,
                                modifier = Modifier.weight(1f).testTag("home_sync_board_button")
                            ) {
                                Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync Now")
                            }
                            OutlinedButton(
                                onClick = { onOpenDeviceDetail(selected.id) },
                                modifier = Modifier.weight(1f).testTag("home_configure_board_button")
                            ) {
                                Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Configure")
                            }
                        }
                    }
                }
            }
        }

        // Quick Actions Horizontal Row
        item {
            SectionHeader(title = "Quick Actions")
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionChip("Add Device", Icons.Rounded.AddBox, onOpenAddDevice, "qa_add_device")
                QuickActionChip("Fetch Rates", Icons.Rounded.CloudDownload, onFetchRates, "qa_fetch_rates")
                QuickActionChip("Manual Mode", Icons.Rounded.Edit, { onSetMode(OperatingMode.MANUAL) }, "qa_manual_mode")
                QuickActionChip("Auto Mode", Icons.Rounded.Autorenew, { onSetMode(OperatingMode.AUTOMATIC) }, "qa_auto_mode")
                QuickActionChip("Display Test", Icons.Rounded.GridOn, onDisplayTest, "qa_display_test")
            }
        }

        // Latest Rates Compact Table
        item {
            SectionHeader(
                title = "Latest Rates (${state.currentOrg?.baseCurrency ?: "NGN"})",
                trailingText = "Manage",
                onTrailingClick = onNavigateRates
            )
        }
        if (state.publishedRates.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.CurrencyExchange,
                    title = "No exchange rates loaded",
                    description = "Tap Fetch Rates to retrieve live data from the configured provider feed, or enter manual BUY/SELL rates in the Rates tab.",
                    actionLabel = if (state.isFetchingRates) "Fetching..." else "Fetch Live Rates",
                    onAction = onFetchRates
                )
            }
        } else {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("PAIR", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.1f))
                            Text("BUY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text("SELL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text("SPREAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.8f))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        state.publishedRates.take(6).forEachIndexed { i, r ->
                            val spread = RateCalculator.spread(r.buyRate, r.sellRate)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1.1f)
                                ) {
                                    CurrencyFlagBadge(r.currencyCode, modifier = Modifier.size(26.dp))
                                    Column {
                                        Text(r.currencyCode, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Text(if (r.isManual) "Manual" else "Auto", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Text(
                                    RateCalculator.formatRate(r.buyRate, 1),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = sc.success,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    RateCalculator.formatRate(r.sellRate, 1),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    RateCalculator.formatRate(spread, 1),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(0.8f)
                                )
                            }
                            if (i < minOf(state.publishedRates.size, 6) - 1) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }

        // Recent Activity
        item {
            SectionHeader(title = "Recent Activity", trailingText = "View All", onTrailingClick = onNavigateActivity)
        }
        if (state.auditLogs.isEmpty()) {
            item {
                Text(
                    "No activity recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(state.auditLogs.take(4), key = { it.id }) { log ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.eventType.replace("_", " "), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${log.userName} • ${formatTimestamp(log.createdAtMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            label = log.result.uppercase(),
                            color = when (log.result) {
                                "success" -> sc.success
                                "failure" -> sc.danger
                                else -> sc.warning
                            },
                            containerColor = when (log.result) {
                                "success" -> sc.successContainer
                                "failure" -> sc.dangerContainer
                                else -> sc.warningContainer
                            },
                            showDot = false
                        )
                    }
                }
            }
        }
    }

    if (showNotificationsSheet) {
        ModalBottomSheet(onDismissRequest = { showNotificationsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Notifications", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onMarkAllRead) { Text("Mark all read") }
                }
                if (state.notifications.isEmpty()) {
                    Text("No notifications yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    state.notifications.take(15).forEach { n ->
                        Surface(
                            color = if (n.isRead) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(n.title, style = MaterialTheme.typography.titleSmall)
                                Text(n.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatTimestamp(n.createdAtMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDevicePicker) {
        AlertDialog(
            onDismissRequest = { showDevicePicker = false },
            title = { Text("Select Display Board") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.devices.forEach { d ->
                        Surface(
                            color = if (d.id == state.selectedDeviceId) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().clickable {
                                onSelectDevice(d.id)
                                showDevicePicker = false
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(d.name, style = MaterialTheme.typography.titleSmall)
                                    Text(d.deviceUid, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily))
                                }
                                ConnectionBadge(ConnectionStatus.fromCode(d.connectionStatus), d.isSimulator)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDevicePicker = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
