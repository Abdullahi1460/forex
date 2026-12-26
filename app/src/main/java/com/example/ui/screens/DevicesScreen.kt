package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.domain.ConnectionStatus
import com.example.domain.RbacPermissions
import com.example.ui.AppState
import com.example.ui.components.*
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun DevicesScreen(
    state: AppState,
    onToggleSimulator: (Boolean) -> Unit,
    onOpenDeviceDetail: (String) -> Unit,
    onRegisterDevice: (name: String, uid: String, ip: String, token: String, group: String, location: String, modules: Int, isSimulator: Boolean) -> Unit,
    onRefreshStatus: (com.example.data.local.DeviceEntity) -> Unit,
    showAddWizardInitial: Boolean = false,
    onWizardDismissed: () -> Unit = {}
) {
    val sc = LocalStatusColors.current
    val canManage = RbacPermissions.canManageDevices(state.userRole)
    var search by remember { mutableStateOf("") }
    var showWizard by remember(showAddWizardInitial) { mutableStateOf(showAddWizardInitial) }

    val filtered = remember(state.devices, search) {
        if (search.isBlank()) state.devices
        else state.devices.filter {
            it.name.contains(search, true) ||
                it.deviceUid.contains(search, true) ||
                it.groupName.contains(search, true) ||
                it.locationLabel.contains(search, true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Display Boards", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${state.devices.size} ${if (state.isSimulator) "simulator" else "registered"} ESP32 units",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (canManage) {
                    Button(
                        onClick = { showWizard = true },
                        modifier = Modifier.testTag("add_device_button")
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add")
                    }
                }
            }
        }

        // Isolated Simulator Toggle Card
        item {
            Surface(
                color = if (state.isSimulator) sc.warningContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (state.isSimulator) sc.warning else MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Rounded.Science,
                            contentDescription = null,
                            tint = if (state.isSimulator) sc.warning else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column {
                            Text("Development Simulator Mode", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Isolated sandbox for testing without ESP32 hardware.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = state.isSimulator,
                        onCheckedChange = onToggleSimulator,
                        modifier = Modifier.testTag("simulator_mode_switch")
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search name, ID, group, or branch...") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("device_search_input")
            )
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.DeveloperBoard,
                    title = if (state.isSimulator) "No simulator boards yet" else "No production boards registered",
                    description = if (state.isSimulator) "Launch the guided onboarding wizard to add a clearly labeled SIMULATOR board for testing."
                    else "Use the 9-step onboarding wizard to pair an ESP32 MAX7219 display board via local Wi-Fi or manual ID.",
                    actionLabel = if (canManage) "Launch Onboarding Wizard" else null,
                    onAction = if (canManage) ({ showWizard = true }) else null
                )
            }
        } else {
            items(filtered, key = { it.id }) { device ->
                val status = ConnectionStatus.fromCode(device.connectionStatus)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDeviceDetail(device.id) }
                        .testTag("device_card_${device.deviceUid}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(device.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${device.deviceUid} • ${device.groupName}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ConnectionBadge(status, device.isSimulator)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("IP: ${device.localIp ?: "—"}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Modules: ${device.totalModules}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("FW: ${device.firmwareVersion ?: "Unreported"}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Last heartbeat: ${formatTimestamp(device.lastHeartbeatMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { onRefreshStatus(device) }) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Ping")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWizard) {
        DeviceOnboardingWizardDialog(
            isSimulator = state.isSimulator,
            orgName = state.currentOrg?.name ?: "Organization",
            onDismiss = {
                showWizard = false
                onWizardDismissed()
            },
            onComplete = { name, uid, ip, token, group, loc, modules ->
                onRegisterDevice(name, uid, ip, token, group, loc, modules, state.isSimulator)
                showWizard = false
                onWizardDismissed()
            }
        )
    }
}

@Composable
private fun DeviceOnboardingWizardDialog(
    isSimulator: Boolean,
    orgName: String,
    onDismiss: () -> Unit,
    onComplete: (name: String, uid: String, ip: String, token: String, group: String, loc: String, modules: Int) -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(1) }
    var deviceUid by remember { mutableStateOf(if (isSimulator) "SIM-ESP32-001" else "") }
    var localIp by remember { mutableStateOf("") }
    var wifiSsid by remember { mutableStateOf("") }
    var wifiPass by remember { mutableStateOf("") } // Ephemeral in-memory only; NEVER persisted!
    var pairingToken by remember { mutableStateOf("") }
    var deviceName by remember { mutableStateOf(if (isSimulator) "Lobby Sandbox Board" else "") }
    var groupName by remember { mutableStateOf("Main Floor") }
    var locationLabel by remember { mutableStateOf("") }
    var totalModules by remember { mutableStateOf("24") }
    var cameraPermissionMsg by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraPermissionMsg = if (granted) {
            "Camera permission granted. Enter the printed QR payload ID below or attach an ML Kit barcode module for live scanning."
        } else {
            "Camera permission denied. Enter the ESP32 Device ID manually."
        }
    }

    val totalSteps = 5 // Compact grouped view covering all 9 onboarding phases
    AlertDialog(
        onDismissRequest = {
            wifiPass = ""
            onDismiss()
        },
        title = {
            Column {
                Text(
                    if (isSimulator) "Add Simulator Board" else "ESP32 Onboarding Wizard",
                    style = MaterialTheme.typography.titleLarge
                )
                Text("Step $step of $totalSteps", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LinearProgressIndicator(progress = { step.toFloat() / totalSteps }, modifier = Modifier.fillMaxWidth())
                when (step) {
                    1 -> {
                        Text("1–2. Identify Board & Pairing Code", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Enter the unique hardware Device ID (not MAC-only) or request camera access for QR label onboarding.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                if (granted) cameraPermissionMsg = "Camera ready — QR scanner requires barcode SDK integration; manual ID entry works immediately."
                                else cameraLauncher.launch(Manifest.permission.CAMERA)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Request Camera for QR")
                        }
                        cameraPermissionMsg?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                        OutlinedTextField(value = deviceUid, onValueChange = { deviceUid = it.uppercase() }, label = { Text("Unique Device ID *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("wiz_uid_input"))
                        OutlinedTextField(value = pairingToken, onValueChange = { pairingToken = it }, label = { Text("Device Pairing Token (Keystore)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    }
                    2 -> {
                        Text("3–4. Wi-Fi Provisioning (Local AP)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Connect your phone to the ESP32 AP and send network credentials directly over /api/v1/wifi/configure. Wi-Fi passwords are NEVER saved to the cloud or logs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(value = localIp, onValueChange = { localIp = it }, label = { Text("Board Local IP (e.g. 192.168.1.45)") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("wiz_ip_input"))
                        OutlinedTextField(value = wifiSsid, onValueChange = { wifiSsid = it }, label = { Text("Target Wi-Fi SSID (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = wifiPass, onValueChange = { wifiPass = it }, label = { Text("Wi-Fi Password (never stored)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    }
                    3 -> {
                        Text("5–6. Organization & Location", style = MaterialTheme.typography.titleSmall)
                        Text("Assign board to $orgName.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(value = deviceName, onValueChange = { deviceName = it }, label = { Text("Board Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("wiz_name_input"))
                        OutlinedTextField(value = groupName, onValueChange = { groupName = it }, label = { Text("Device Group") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = locationLabel, onValueChange = { locationLabel = it }, label = { Text("Branch / Lobby Location") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    4 -> {
                        Text("7. MAX7219 Hardware Layout", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Prototype default: 24 FC-16 modules (6 zones: USD/GBP/EUR BUY & SELL) with GBP row automatically rotated 180° (PA_FLIP_UD + PA_FLIP_LR). Expandable to 10+ currencies in Layout Designer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = totalModules,
                            onValueChange = { totalModules = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Total MAX7219 Modules") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Default ESP32 Pins: DATA=23, CLK=18, CS=5", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    5 -> {
                        Text("8–9. Ready to Register", style = MaterialTheme.typography.titleSmall)
                        Text("Review board details before saving to your organization:", style = MaterialTheme.typography.bodySmall)
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Name: ${deviceName.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                                Text("UID: ${deviceUid.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                                Text("IP: ${localIp.ifBlank { "Unset (offline)" }}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                                Text("Modules: ${totalModules.ifBlank { "24" }} • GPIOs 23/18/5", style = MaterialTheme.typography.bodySmall)
                                Text("Sandbox: ${if (isSimulator) "SIMULATOR" else "PRODUCTION"}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (step > 1) step-- else { wifiPass = ""; onDismiss() }
            }) { Text(if (step > 1) "Back" else "Cancel") }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (step < totalSteps) {
                        step++
                    } else {
                        wifiPass = "" // Clear ephemeral password immediately
                        onComplete(
                            deviceName.ifBlank { deviceUid },
                            deviceUid,
                            localIp,
                            pairingToken,
                            groupName,
                            locationLabel,
                            totalModules.toIntOrNull()?.coerceAtLeast(4) ?: 24
                        )
                    }
                },
                enabled = (step != 1 || deviceUid.isNotBlank()) && (step != 3 || deviceName.isNotBlank()),
                modifier = Modifier.testTag("wiz_next_button")
            ) {
                Text(if (step < totalSteps) "Next" else "Complete Setup")
            }
        }
    )
}
