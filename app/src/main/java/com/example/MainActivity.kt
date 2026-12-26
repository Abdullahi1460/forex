package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.ThemeMode
import com.example.ui.MainViewModel
import com.example.ui.screens.*
import com.example.ui.theme.AbrobForexTheme

enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    HOME("Home", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_home"),
    RATES("Rates", Icons.Rounded.CurrencyExchange, Icons.Outlined.CurrencyExchange, "nav_rates"),
    DEVICES("Devices", Icons.Rounded.DeveloperBoard, Icons.Outlined.DeveloperBoard, "nav_devices"),
    ACTIVITY("Activity", Icons.Rounded.History, Icons.Outlined.History, "nav_activity"),
    PROFILE("Profile", Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile")
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val vm: MainViewModel = viewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            val themeMode = ThemeMode.fromCode(state.prefs.themeMode)
            val snackbarHostState = remember { SnackbarHostState() }
            val context = LocalContext.current

            LaunchedEffect(state.message?.id) {
                state.message?.let { msg ->
                    snackbarHostState.showSnackbar(msg.text, duration = SnackbarDuration.Short)
                    vm.clearMessage()
                }
            }

            AbrobForexTheme(themeMode = themeMode) {
                if (!state.isReady) {
                    Box(modifier = Modifier.fillMaxSize())
                } else if (!state.isAuthenticated) {
                    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { _ ->
                        AuthScreen(
                            firebaseConfigured = state.firebaseConfigured,
                            hasLocalAccount = state.hasLocalAccount,
                            onLogin = vm::login,
                            onRegister = vm::register,
                            onForgotPassword = vm::requestPasswordReset
                        )
                    }
                } else if (state.isBiometricLocked) {
                    BiometricLockScreen(
                        orgName = state.currentOrg?.name ?: "Organization",
                        userName = state.currentUser?.fullName ?: "User",
                        onUnlockClick = {
                            triggerBiometricUnlock(
                                activity = this,
                                onSuccess = { vm.unlockBiometric() }
                            )
                        },
                        onLogoutClick = vm::logout
                    )
                } else {
                    var activeTab by remember { mutableStateOf(MainTab.HOME) }
                    var detailDeviceId by remember { mutableStateOf<String?>(null) }
                    var openWizardOnDevices by remember { mutableStateOf(false) }

                    val detailDevice = detailDeviceId?.let { id -> state.devices.firstOrNull { it.id == id } }

                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        contentWindowInsets = WindowInsets.safeDrawing
                    ) { innerPadding ->
                        if (detailDevice != null) {
                            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                                DeviceDetailScreen(
                                    device = detailDevice,
                                    state = state,
                                    onBack = { detailDeviceId = null },
                                    onRefreshStatus = { vm.refreshDeviceStatus(detailDevice) },
                                    onSyncRates = { vm.selectDevice(detailDevice.id); vm.syncRatesToSelectedDevice() },
                                    onSetBrightness = { vm.setBrightness(detailDevice, it) },
                                    onSetPower = { vm.setPower(detailDevice, it) },
                                    onRunTest = { type, z -> vm.runDisplayTest(detailDevice, type, z) },
                                    onClearDisplay = { vm.clearDisplay(detailDevice) },
                                    onRestart = { vm.restartDevice(detailDevice) },
                                    onFactoryReset = { vm.factoryResetDevice(detailDevice) },
                                    onRemove = { vm.removeDevice(detailDevice) },
                                    onSaveZones = { vm.saveDisplayZones(detailDevice, it) },
                                    onSaveHardwarePins = { m, d, c, cs -> vm.saveHardwarePins(detailDevice, m, d, c, cs) },
                                    onSyncTime = { tz, h24, fmt -> vm.syncTime(detailDevice, tz, h24, fmt) },
                                    onCheckFirmware = { vm.checkFirmwareUpdates(detailDevice) }
                                )
                            }
                        } else {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                val useRail = maxWidth >= 600.dp
                                val content: @Composable (Modifier) -> Unit = { mod ->
                                    Box(modifier = mod) {
                                        when (activeTab) {
                                            MainTab.HOME -> HomeScreen(
                                                state = state,
                                                onNavigateRates = { activeTab = MainTab.RATES },
                                                onNavigateDevices = { activeTab = MainTab.DEVICES },
                                                onNavigateActivity = { activeTab = MainTab.ACTIVITY },
                                                onOpenDeviceDetail = { id -> vm.selectDevice(id); detailDeviceId = id },
                                                onOpenAddDevice = { openWizardOnDevices = true; activeTab = MainTab.DEVICES },
                                                onSelectDevice = vm::selectDevice,
                                                onFetchRates = vm::fetchLiveRates,
                                                onSyncNow = vm::syncRatesToSelectedDevice,
                                                onSetMode = vm::setOperatingMode,
                                                onDisplayTest = {
                                                    state.selectedDevice?.let { vm.runDisplayTest(it, "all_leds") }
                                                        ?: run { openWizardOnDevices = true; activeTab = MainTab.DEVICES }
                                                },
                                                onMarkAllRead = vm::markAllNotificationsRead
                                            )
                                            MainTab.RATES -> RatesScreen(
                                                state = state,
                                                onSetMode = vm::setOperatingMode,
                                                onFetchLiveRates = vm::fetchLiveRates,
                                                onSaveManualRate = vm::saveManualRate,
                                                onUndoRate = vm::undoLastRate,
                                                onToggleCurrency = vm::toggleCurrency,
                                                onAddCurrency = vm::addCurrency,
                                                onMoveCurrency = vm::moveCurrencyOrder,
                                                onUpdateMargin = vm::updateCurrencyMargin,
                                                onSelectHistoryCurrency = vm::selectHistoryCurrency,
                                                onSyncRatesToBoard = vm::syncRatesToSelectedDevice
                                            )
                                            MainTab.DEVICES -> DevicesScreen(
                                                state = state,
                                                onToggleSimulator = vm::setSimulatorMode,
                                                onOpenDeviceDetail = { id -> vm.selectDevice(id); detailDeviceId = id },
                                                onRegisterDevice = vm::registerDevice,
                                                onRefreshStatus = vm::refreshDeviceStatus,
                                                showAddWizardInitial = openWizardOnDevices,
                                                onWizardDismissed = { openWizardOnDevices = false }
                                            )
                                            MainTab.ACTIVITY -> ActivityScreen(
                                                state = state,
                                                onExportCsv = {
                                                    vm.buildAuditExportIntent(context, pdf = false)?.let { context.startActivity(it) }
                                                },
                                                onExportPdf = {
                                                    vm.buildAuditExportIntent(context, pdf = true)?.let { context.startActivity(it) }
                                                }
                                            )
                                            MainTab.PROFILE -> ProfileScreen(
                                                state = state,
                                                onSetTheme = vm::setThemeMode,
                                                onSetLanguage = vm::setLanguage,
                                                onSetBiometric = vm::setBiometricEnabled,
                                                onSetNotificationPref = vm::setNotificationPref,
                                                onUpdateOrgSettings = vm::updateOrganizationSettings,
                                                onInviteMember = vm::inviteMember,
                                                onLogout = vm::logout,
                                                onDeleteAccount = vm::deleteAccount
                                            )
                                        }
                                    }
                                }

                                if (useRail) {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        NavigationRail {
                                            Spacer(Modifier.height(12.dp))
                                            MainTab.entries.forEach { tab ->
                                                val selected = activeTab == tab
                                                NavigationRailItem(
                                                    selected = selected,
                                                    onClick = { activeTab = tab },
                                                    icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, tab.label) },
                                                    label = { Text(tab.label) },
                                                    modifier = Modifier.testTag(tab.tag)
                                                )
                                            }
                                        }
                                        content(Modifier.weight(1f).fillMaxHeight())
                                    }
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        content(Modifier.weight(1f).fillMaxWidth())
                                        NavigationBar(windowInsets = WindowInsets(0.dp)) {
                                            MainTab.entries.forEach { tab ->
                                                val selected = activeTab == tab
                                                NavigationBarItem(
                                                    selected = selected,
                                                    onClick = { activeTab = tab },
                                                    icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, tab.label) },
                                                    label = { Text(tab.label, maxLines = 1) },
                                                    modifier = Modifier.testTag(tab.tag)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun triggerBiometricUnlock(activity: FragmentActivity, onSuccess: () -> Unit) {
        val manager = BiometricManager.from(activity)
        val canAuth = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onSuccess() // Gracefully fall back if device lacks biometric hardware
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock FX Display Board")
            .setSubtitle("Authenticate to manage currency display boards")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }
}
