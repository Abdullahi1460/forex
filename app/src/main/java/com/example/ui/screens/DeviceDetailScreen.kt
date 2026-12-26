package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.DeviceEntity
import com.example.data.local.DisplayZoneEntity
import com.example.domain.ConnectionStatus
import com.example.domain.OrientationHelper
import com.example.domain.RbacPermissions
import com.example.ui.AppState
import com.example.ui.components.*
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoFontFamily
import java.util.UUID

private enum class DetailTab(val label: String) {
    CONTROL("Control"),
    LAYOUT("LED Layout"),
    DATETIME("Date/Time"),
    DIAGNOSTICS("Diag & OTA")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceDetailScreen(
    device: DeviceEntity,
    state: AppState,
    onBack: () -> Unit,
    onRefreshStatus: () -> Unit,
    onSyncRates: () -> Unit,
    onSetBrightness: (Int) -> Unit,
    onSetPower: (Boolean) -> Unit,
    onRunTest: (type: String, zoneIndex: Int?) -> Unit,
    onClearDisplay: () -> Unit,
    onRestart: () -> Unit,
    onFactoryReset: () -> Unit,
    onRemove: () -> Unit,
    onSaveZones: (List<DisplayZoneEntity>) -> Unit,
    onSaveHardwarePins: (modules: Int, data: Int, clk: Int, cs: Int) -> Unit,
    onSyncTime: (tz: String, use24h: Boolean, dateFmt: String) -> Unit,
    onCheckFirmware: () -> Unit
) {
    BackHandler { onBack() }

    val sc = LocalStatusColors.current
    val canAdmin = RbacPermissions.canManageDevices(state.userRole)
    val canSync = RbacPermissions.canSyncDevices(state.userRole)
    var activeTab by remember { mutableStateOf(DetailTab.CONTROL) }
    var brightnessDraft by remember(device.id, device.globalBrightness) { mutableFloatStateOf(device.globalBrightness.toFloat()) }
    var showModuleIndices by remember { mutableStateOf(true) }
    var selectedZoneId by remember { mutableStateOf<String?>(null) }

    var editableZones by remember(state.selectedDeviceZones) { mutableStateOf(state.selectedDeviceZones) }
    var modCountText by remember(device.totalModules) { mutableStateOf(device.totalModules.toString()) }
    var dataPinText by remember(device.dataPin) { mutableStateOf(device.dataPin.toString()) }
    var clkPinText by remember(device.clkPin) { mutableStateOf(device.clkPin.toString()) }
    var csPinText by remember(device.csPin) { mutableStateOf(device.csPin.toString()) }

    var tz by remember(device.timezone) { mutableStateOf(device.timezone) }
    var use24h by remember(device.use24hClock) { mutableStateOf(device.use24hClock) }
    var dateFmt by remember(device.dateFormat) { mutableStateOf(device.dateFormat) }

    var confirmRestart by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(device.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(device.deviceUid, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("device_detail_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                actions = {
                    ConnectionBadge(ConnectionStatus.fromCode(device.connectionStatus), device.isSimulator)
                    Spacer(Modifier.width(12.dp))
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(selectedTabIndex = activeTab.ordinal) {
                DetailTab.entries.forEach { tab ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        text = { Text(tab.label, maxLines = 1) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (device.isSimulator) {
                    item { SimulatorBanner() }
                }

                when (activeTab) {
                    DetailTab.CONTROL -> {
                        item {
                            LedMatrixBoardPreview(
                                baseCurrency = state.currentOrg?.baseCurrency ?: "NGN",
                                zones = state.selectedDeviceZones,
                                rates = state.publishedRates,
                                brightness = brightnessDraft.toInt(),
                                powerOn = device.displayPowerOn,
                                showModuleIndices = false,
                                isPreviewSimulated = device.isSimulator || state.publishedRates.isEmpty()
                            )
                        }

                        // Brightness & Power Card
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
                                        Text("Display Power", style = MaterialTheme.typography.titleSmall)
                                        Switch(
                                            checked = device.displayPowerOn,
                                            onCheckedChange = onSetPower,
                                            enabled = canSync,
                                            modifier = Modifier.testTag("display_power_switch")
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("LED Intensity (MAX7219)", style = MaterialTheme.typography.titleSmall)
                                        Text("${brightnessDraft.toInt()} / 15", style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.primary)
                                    }
                                    Slider(
                                        value = brightnessDraft,
                                        onValueChange = { brightnessDraft = it },
                                        onValueChangeFinished = { if (canSync) onSetBrightness(brightnessDraft.toInt()) },
                                        valueRange = 0f..15f,
                                        steps = 14,
                                        enabled = canSync,
                                        modifier = Modifier.testTag("brightness_slider")
                                    )
                                    Text(
                                        "Daytime: ${device.dayBrightness}/15 • Nighttime: ${device.nightBrightness}/15 • Auto light sensor: ${if (device.supportsLightSensor) "Installed" else "Not reported"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Operations Grid
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(onClick = onSyncRates, enabled = canSync, modifier = Modifier.weight(1f).testTag("ctrl_sync_rates")) {
                                        Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Sync Rates")
                                    }
                                    FilledTonalButton(onClick = onRefreshStatus, modifier = Modifier.weight(1f).testTag("ctrl_refresh_status")) {
                                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Refresh")
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(onClick = { onRunTest("all_leds", null) }, enabled = canSync, modifier = Modifier.weight(1f)) {
                                        Text("Test All LEDs")
                                    }
                                    OutlinedButton(onClick = onClearDisplay, enabled = canSync, modifier = Modifier.weight(1f)) {
                                        Text("Clear Display")
                                    }
                                }
                            }
                        }

                        // Telemetry (only reported fields!)
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Reported Telemetry", style = MaterialTheme.typography.titleSmall)
                                    InfoLine("Local IP", device.localIp ?: "Not set")
                                    InfoLine("Wi-Fi RSSI", device.wifiRssi?.let { "$it dBm" } ?: "Not reported")
                                    InfoLine("Uptime", formatUptime(device.uptimeSeconds))
                                    InfoLine("Free Heap", device.freeHeapBytes?.let { "${it / 1024} KB" } ?: "Not reported")
                                    InfoLine("Firmware", device.firmwareVersion ?: "Not reported")
                                    InfoLine("Config Version", "v${device.configurationVersion}")
                                    InfoLine("Last Heartbeat", formatTimestamp(device.lastHeartbeatMs))
                                    InfoLine("Last Rate Sync", formatTimestamp(device.lastSyncMs))
                                }
                            }
                        }

                        // Maintenance / Destructive Actions
                        if (canAdmin) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, sc.danger.copy(alpha = 0.4f)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Maintenance & Danger Zone", style = MaterialTheme.typography.titleSmall, color = sc.danger)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            OutlinedButton(onClick = { confirmRestart = true }, modifier = Modifier.weight(1f)) {
                                                Text("Restart")
                                            }
                                            OutlinedButton(
                                                onClick = { confirmReset = true },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = sc.danger),
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Factory Reset") }
                                        }
                                        TextButton(
                                            onClick = { confirmRemove = true },
                                            colors = ButtonDefaults.textButtonColors(contentColor = sc.danger),
                                            modifier = Modifier.align(Alignment.End)
                                        ) { Text("Remove Board from Organization") }
                                    }
                                }
                            }
                        }
                    }

                    DetailTab.LAYOUT -> {

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Interactive Matrix Preview", style = MaterialTheme.typography.titleMedium)
                                FilterChip(
                                    selected = showModuleIndices,
                                    onClick = { showModuleIndices = !showModuleIndices },
                                    label = { Text("Module #") }
                                )
                            }
                        }
                        item {
                            LedMatrixBoardPreview(
                                baseCurrency = state.currentOrg?.baseCurrency ?: "NGN",
                                zones = editableZones,
                                rates = state.publishedRates,
                                brightness = device.globalBrightness,
                                powerOn = device.displayPowerOn,
                                showModuleIndices = showModuleIndices,
                                isPreviewSimulated = device.isSimulator || state.publishedRates.isEmpty(),
                                highlightedZoneId = selectedZoneId,
                                onZoneClick = { z ->
                                    selectedZoneId = z.id
                                    if (canSync) onRunTest("zone", z.zoneIndex)
                                }
                            )
                        }

                        if (canAdmin) {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            val nextIdx = (editableZones.maxOfOrNull { it.zoneIndex } ?: -1) + 1
                                            val nextStart = (editableZones.maxOfOrNull { it.endModule } ?: -1) + 1
                                            val newZone = DisplayZoneEntity(
                                                id = UUID.randomUUID().toString(),
                                                deviceId = device.id,
                                                zoneIndex = nextIdx,
                                                zoneKind = "currency_rate",
                                                currencyCode = "CAD",
                                                rateType = if (nextIdx % 2 == 0) "buy" else "sell",
                                                startModule = nextStart,
                                                endModule = nextStart + 3
                                            )
                                            editableZones = editableZones + newZone
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add Zone")
                                    }
                                    Button(
                                        onClick = { onSaveZones(editableZones) },
                                        modifier = Modifier.weight(1f).testTag("save_zones_button")
                                    ) { Text("Save Layout") }
                                }
                            }
                        }

                        items(editableZones, key = { it.id }) { zone ->
                            val isFlipped = zone.rotation == 180
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, if (selectedZoneId == zone.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Zone ${zone.zoneIndex} • ${zone.currencyCode ?: zone.zoneKind.uppercase()} ${zone.rateType?.uppercase().orEmpty()}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "M${zone.startModule}–${zone.endModule}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilterChip(
                                            selected = isFlipped,
                                            onClick = {
                                                if (!canAdmin) return@FilterChip
                                                val norm = OrientationHelper.normalize(if (isFlipped) 0 else 180, !isFlipped, !isFlipped)
                                                editableZones = editableZones.map {
                                                    if (it.id == zone.id) it.copy(rotation = norm.rotation, flipHorizontal = norm.flipHorizontal, flipVertical = norm.flipVertical)
                                                    else it
                                                }
                                            },
                                            label = { Text(if (isFlipped) "180° Rotated (PA_FLIP)" else "Normal 0°") }
                                        )
                                        FilterChip(
                                            selected = zone.rateType == "buy",
                                            onClick = {
                                                if (!canAdmin) return@FilterChip
                                                editableZones = editableZones.map {
                                                    if (it.id == zone.id) it.copy(rateType = if (it.rateType == "buy") "sell" else "buy")
                                                    else it
                                                }
                                            },
                                            label = { Text("Type: ${zone.rateType?.uppercase() ?: "INFO"}") }
                                        )
                                        if (canAdmin) {
                                            AssistChip(
                                                onClick = { editableZones = editableZones.filterNot { it.id == zone.id } },
                                                label = { Text("Remove") },
                                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(16.dp)) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Advanced GPIO Pin Configuration (Admin only)
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Advanced Hardware & ESP32 GPIOs", style = MaterialTheme.typography.titleSmall)
                                    Text("Prototype defaults: 24 modules, DATA=23, CLK=18, CS=5.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(value = modCountText, onValueChange = { modCountText = it.filter(Char::isDigit) }, label = { Text("Modules") }, enabled = canAdmin, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = dataPinText, onValueChange = { dataPinText = it.filter(Char::isDigit) }, label = { Text("DATA") }, enabled = canAdmin, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = clkPinText, onValueChange = { clkPinText = it.filter(Char::isDigit) }, label = { Text("CLK") }, enabled = canAdmin, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = csPinText, onValueChange = { csPinText = it.filter(Char::isDigit) }, label = { Text("CS") }, enabled = canAdmin, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                                    }
                                    if (canAdmin) {
                                        FilledTonalButton(
                                            onClick = {
                                                onSaveHardwarePins(
                                                    modCountText.toIntOrNull() ?: 24,
                                                    dataPinText.toIntOrNull() ?: 23,
                                                    clkPinText.toIntOrNull() ?: 18,
                                                    csPinText.toIntOrNull() ?: 5
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text("Validate & Save Hardware Config") }
                                    }
                                }
                            }
                        }
                    }

                    DetailTab.DATETIME -> {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Date, Time & NTP Synchronization", style = MaterialTheme.typography.titleMedium)
                                    OutlinedTextField(value = tz, onValueChange = { tz = it }, label = { Text("Time Zone (Default Africa/Lagos, UTC+1)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = dateFmt, onValueChange = { dateFmt = it }, label = { Text("Date Format") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("24-Hour Clock Format", style = MaterialTheme.typography.bodyMedium)
                                        Switch(checked = use24h, onCheckedChange = { use24h = it })
                                    }
                                    InfoLine("RTC Module", if (device.supportsRtc) "Detected" else "Not reported")
                                    InfoLine("Last Time Sync", formatTimestamp(device.lastTimeSyncMs))
                                    Button(
                                        onClick = { onSyncTime(tz, use24h, dateFmt) },
                                        enabled = canSync,
                                        modifier = Modifier.fillMaxWidth().testTag("sync_time_button")
                                    ) {
                                        Icon(Icons.Rounded.Schedule, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Synchronize NTP Time")
                                    }
                                }
                            }
                        }
                    }

                    DetailTab.DIAGNOSTICS -> {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Firmware & OTA Management", style = MaterialTheme.typography.titleMedium)
                                    InfoLine("Installed Version", device.firmwareVersion ?: "Unreported")
                                    InfoLine("Hardware Model", device.hardwareModel)
                                    InfoLine("OTA Verification", "Signed SHA-256 required")
                                    Text(
                                        "Updates are blocked unless the device confirms hardware compatibility. Simulated OTA success is strictly disabled.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(onClick = onCheckFirmware, modifier = Modifier.fillMaxWidth()) {
                                        Icon(Icons.Rounded.SystemUpdate, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Check Compatibility & Releases")
                                    }
                                }
                            }
                        }
                        item {
                            SectionHeader(title = "Command Queue & Acknowledgements")
                        }
                        if (state.selectedDeviceCommands.isEmpty()) {
                            item {
                                Text("No commands dispatched to this board yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            items(state.selectedDeviceCommands, key = { it.commandId }) { cmd ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(cmd.commandType, style = MaterialTheme.typography.labelLarge)
                                            StatusPill(
                                                label = cmd.status.uppercase(),
                                                color = when (cmd.status) {
                                                    "acked" -> sc.success
                                                    "failed" -> sc.danger
                                                    else -> sc.warning
                                                },
                                                containerColor = when (cmd.status) {
                                                    "acked" -> sc.successContainer
                                                    "failed" -> sc.dangerContainer
                                                    else -> sc.warningContainer
                                                },
                                                showDot = false
                                            )
                                        }
                                        Text(cmd.responseMessage ?: "Awaiting device acknowledgement", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("ID: ${cmd.commandId.take(12)} • ${formatTimestamp(cmd.updatedAtMs)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmRestart) {
        AlertDialog(
            onDismissRequest = { confirmRestart = false },
            title = { Text("Restart ${device.name}?") },
            text = { Text("The LED display will briefly blank while the ESP32 reboots and restores NVS state.") },
            dismissButton = { TextButton(onClick = { confirmRestart = false }) { Text("Cancel") } },
            confirmButton = { Button(onClick = { onRestart(); confirmRestart = false }) { Text("Restart") } }
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Factory Reset?") },
            text = { Text("This clears NVS pairing tokens and Wi-Fi settings on the physical ESP32 board. Administrator authorization is required.") },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = { onFactoryReset(); confirmReset = false },
                    colors = ButtonDefaults.buttonColors(containerColor = sc.danger)
                ) { Text("Confirm Reset") }
            }
        )
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove ${device.name}?") },
            text = { Text("Removes this board and its Keystore token from the app. Physical NVS data on the ESP32 is unaffected.") },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = { onRemove(); confirmRemove = false; onBack() },
                    colors = ButtonDefaults.buttonColors(containerColor = sc.danger)
                ) { Text("Remove") }
            }
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.Medium)
    }
}
