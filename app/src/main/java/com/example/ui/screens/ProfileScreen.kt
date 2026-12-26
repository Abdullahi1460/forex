package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.*
import com.example.ui.AppState
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun ProfileScreen(
    state: AppState,
    onSetTheme: (ThemeMode) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetBiometric: (Boolean) -> Unit,
    onSetNotificationPref: (key: String, enabled: Boolean) -> Unit,
    onUpdateOrgSettings: (
        name: String,
        country: String,
        baseCurrency: String,
        timezone: String,
        providerUrl: String,
        adapter: ProviderAdapterType,
        intervalMinutes: Int,
        globalBuyMargin: Double,
        globalSellMargin: Double,
        globalMarginType: AdjustmentType,
        rounding: Double
    ) -> Unit,
    onInviteMember: (fullName: String, email: String, role: UserRole) -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    val sc = LocalStatusColors.current
    val user = state.currentUser
    val org = state.currentOrg
    val canManageOrg = RbacPermissions.canManageOrgSettings(state.userRole)
    val canManageMembers = RbacPermissions.canManageMembers(state.userRole)

    var showOrgDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var notifStatus by remember { mutableStateOf<String?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifStatus = if (granted) "System notifications enabled." else "Notifications denied — in-app alerts remain active."
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // User Identity Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = (user?.fullName?.take(2) ?: "AB").uppercase(),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(user?.fullName ?: "Operator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(user?.email ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(state.userRole.label, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, showDot = false)
                            StatusPill(
                                label = if (state.firebaseConfigured) "RTDB" else "Local",
                                color = if (state.firebaseConfigured) sc.success else sc.info,
                                containerColor = if (state.firebaseConfigured) sc.successContainer else sc.infoContainer,
                                showDot = false
                            )
                        }
                    }
                }
            }
        }

        // Organization Summary
        item {
            SectionHeader(
                title = "Organization Settings",
                trailingText = if (canManageOrg) "Edit" else null,
                onTrailingClick = if (canManageOrg) ({ showOrgDialog = true }) else null
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProfileLine("Organization", org?.name ?: "—")
                    ProfileLine("Base Currency", org?.baseCurrency ?: "NGN")
                    ProfileLine("Default Time Zone", org?.defaultTimezone ?: "Africa/Lagos")
                    ProfileLine("Auto Interval", "${org?.updateIntervalMinutes ?: 30} min")
                    ProfileLine("Team Members", "${state.members.size}")
                    ProfileLine("Firebase RTDB", if (state.firebaseConfigured) "Configured" else "Unconfigured (Local)")
                }
            }
        }

        // Team Members
        if (canManageMembers) {
            item {
                SectionHeader(title = "Employees & Roles", trailingText = "Invite", onTrailingClick = { showInviteDialog = true })
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.members.forEach { m ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(m.fullName, style = MaterialTheme.typography.titleSmall)
                                    Text(m.email, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(
                                    label = UserRole.fromCode(m.roleCode).label,
                                    color = MaterialTheme.colorScheme.primary,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    showDot = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Appearance & Localization
        item {
            SectionHeader(title = "Appearance & Language")
            Spacer(Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Theme Mode", style = MaterialTheme.typography.titleSmall)
                    val activeTheme = ThemeMode.fromCode(state.prefs.themeMode)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = activeTheme == mode,
                                onClick = { onSetTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size),
                                modifier = Modifier.testTag("theme_${mode.code}")
                            ) { Text(mode.label) }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Text("Language (Localization Ready)", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppLanguage.entries.take(2).forEach { lang ->
                            FilterChip(
                                selected = state.prefs.languageCode == lang.code,
                                onClick = { onSetLanguage(lang) },
                                label = { Text(lang.label.substringBefore(" ")) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppLanguage.entries.drop(2).forEach { lang ->
                            FilterChip(
                                selected = state.prefs.languageCode == lang.code,
                                onClick = { onSetLanguage(lang) },
                                label = { Text(lang.label.substringBefore(" ")) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Security & Notifications
        item {
            SectionHeader(title = "Security & Notifications")
            Spacer(Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToggleRow("Biometric app unlock", state.prefs.biometricEnabled, onSetBiometric)
                    ToggleRow("Device offline alerts", state.prefs.notifyDeviceOffline) { onSetNotificationPref("offline", it) }
                    ToggleRow("Rate updates", state.prefs.notifyRatesUpdated) { onSetNotificationPref("rates_updated", it) }
                    ToggleRow("Rate feed failures", state.prefs.notifyRatesFailed) { onSetNotificationPref("rates_failed", it) }
                    ToggleRow("Stale rate warnings", state.prefs.notifyRatesStale) { onSetNotificationPref("rates_stale", it) }
                    ToggleRow("Configuration results", state.prefs.notifyConfigResult) { onSetNotificationPref("config", it) }
                    ToggleRow("Firmware notices", state.prefs.notifyFirmware) { onSetNotificationPref("firmware", it) }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        OutlinedButton(
                            onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Enable System Push Permission")
                        }
                    }
                    notifStatus?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                }
            }
        }

        // About & Session Actions
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Digital Foreign Exchange Display Board v1.0", style = MaterialTheme.typography.titleSmall)
                    Text("By Saudat Bello Adamu • Department of Banking and Finance • Hussaini Adamu Federal Polytechnic, Kazaure, Jigawa State (2026)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = onLogout,
                        modifier = Modifier.fillMaxWidth().testTag("logout_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                    TextButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = sc.danger),
                        modifier = Modifier.align(Alignment.CenterHorizontally).testTag("delete_account_button")
                    ) { Text("Delete Account") }
                }
            }
        }
    }

    if (showOrgDialog && org != null) {
        var name by remember { mutableStateOf(org.name) }
        var country by remember { mutableStateOf(org.country) }
        var baseCurrency by remember { mutableStateOf(org.baseCurrency) }
        var tz by remember { mutableStateOf(org.defaultTimezone) }
        var providerUrl by remember { mutableStateOf(org.defaultProviderUrl) }
        var interval by remember { mutableStateOf(org.updateIntervalMinutes.toString()) }
        var buyMargin by remember { mutableStateOf(org.globalBuyMargin.toString()) }
        var sellMargin by remember { mutableStateOf(org.globalSellMargin.toString()) }
        var rounding by remember { mutableStateOf(org.globalRounding.toString()) }

        AlertDialog(
            onDismissRequest = { showOrgDialog = false },
            title = { Text("Organization & Feed Settings") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Organization name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("Country") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = baseCurrency, onValueChange = { baseCurrency = it.uppercase().take(3) }, label = { Text("Base currency (e.g. NGN)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = tz, onValueChange = { tz = it }, label = { Text("Default timezone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = providerUrl, onValueChange = { providerUrl = it }, label = { Text("Rate provider JSON URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = interval, onValueChange = { interval = it.filter(Char::isDigit) }, label = { Text("Update interval (minutes)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = buyMargin, onValueChange = { buyMargin = it }, label = { Text("Global BUY margin") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sellMargin, onValueChange = { sellMargin = it }, label = { Text("Global SELL margin") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = rounding, onValueChange = { rounding = it }, label = { Text("Rounding increment") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showOrgDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    onUpdateOrgSettings(
                        name, country, baseCurrency, tz, providerUrl,
                        ProviderAdapterType.fromCode(org.defaultProviderAdapter),
                        interval.toIntOrNull() ?: 30,
                        buyMargin.toDoubleOrNull() ?: 0.0,
                        sellMargin.toDoubleOrNull() ?: 0.0,
                        AdjustmentType.fromCode(org.globalMarginType),
                        rounding.toDoubleOrNull() ?: 0.5
                    )
                    showOrgDialog = false
                }) { Text("Save") }
            }
        )
    }

    if (showInviteDialog) {
        var name by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var role by remember { mutableStateOf(UserRole.OPERATOR) }
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text("Invite Organization Member") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Role", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(UserRole.ADMIN, UserRole.OPERATOR, UserRole.VIEWER).forEach { r ->
                            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r.label.substringBefore(" ")) })
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showInviteDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    onInviteMember(name, email, role)
                    showInviteDialog = false
                }) { Text("Invite") }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete Account?") },
            text = { Text("This removes your user account from this device and signs you out immediately.") },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = { confirmDelete = false; onDeleteAccount() },
                    colors = ButtonDefaults.buttonColors(containerColor = sc.danger)
                ) { Text("Delete") }
            }
        )
    }
}

@Composable
private fun ProfileLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
