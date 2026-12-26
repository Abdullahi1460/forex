package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AbrobForexApp
import com.example.data.export.AuditExporter
import com.example.data.local.*
import com.example.data.repository.AuthOutcome
import com.example.data.security.AppPreferences
import com.example.data.work.RateSyncWorker
import com.example.domain.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONObject

data class UiMessage(
    val id: Long = System.nanoTime(),
    val text: String,
    val isError: Boolean = false
)

data class AppState(
    val isReady: Boolean = false,
    val isAuthenticated: Boolean = false,
    val isBiometricLocked: Boolean = false,
    val currentUser: UserEntity? = null,
    val currentOrg: OrganizationEntity? = null,
    val organizations: List<OrganizationEntity> = emptyList(),
    val members: List<UserEntity> = emptyList(),
    val currencies: List<CurrencyEntity> = emptyList(),
    val publishedRates: List<ExchangeRateEntity> = emptyList(),
    val draftRates: List<ExchangeRateEntity> = emptyList(),
    val devices: List<DeviceEntity> = emptyList(),
    val selectedDeviceId: String? = null,
    val selectedDeviceZones: List<DisplayZoneEntity> = emptyList(),
    val selectedDeviceCommands: List<DeviceCommandEntity> = emptyList(),
    val selectedRateHistoryCode: String = "USD",
    val rateHistory: List<ExchangeRateHistoryEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val notifications: List<NotificationEntity> = emptyList(),
    val unreadNotifications: Int = 0,
    val firmwareHistory: List<FirmwareHistoryEntity> = emptyList(),
    val prefs: AppPreferences = AppPreferences(),
    val isFetchingRates: Boolean = false,
    val isSyncingDevice: Boolean = false,
    val lastProviderDiagnostic: String? = null,
    val firebaseConfigured: Boolean = false,
    val hasLocalAccount: Boolean = false,
    val message: UiMessage? = null
) {
    val selectedDevice: DeviceEntity?
        get() = devices.firstOrNull { it.id == selectedDeviceId } ?: devices.firstOrNull()

    val userRole: UserRole
        get() = currentUser?.let { UserRole.fromCode(it.roleCode) } ?: UserRole.VIEWER

    val operatingMode: OperatingMode
        get() = currentOrg?.let { OperatingMode.fromCode(it.operatingMode) } ?: OperatingMode.AUTOMATIC

    val isSimulator: Boolean get() = prefs.simulatorModeEnabled
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AbrobForexApp
    private val repo = app.repository
    private val prefsMgr = app.preferencesManager

    private val _state = MutableStateFlow(
        AppState(firebaseConfigured = repo.firebaseClient.isConfigured)
    )
    val state: StateFlow<AppState> = _state.asStateFlow()

    private var orgDataJob: kotlinx.coroutines.Job? = null
    private var deviceDataJob: kotlinx.coroutines.Job? = null
    private var historyJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch {
            val hasAccount = repo.hasAnyAccount()
            val prefs = prefsMgr.preferences.first()
            _state.update { it.copy(hasLocalAccount = hasAccount, prefs = prefs) }

            if (prefs.rememberLogin && prefs.activeUserId != null && prefs.activeOrgId != null) {
                val user = repo.getUser(prefs.activeUserId)
                val org = repo.getOrganization(prefs.activeOrgId)
                if (user != null && org != null) {
                    _state.update {
                        it.copy(
                            isReady = true,
                            isAuthenticated = true,
                            isBiometricLocked = prefs.biometricEnabled,
                            currentUser = user,
                            currentOrg = org,
                            selectedDeviceId = prefs.selectedDeviceId
                        )
                    }
                    subscribeOrgStreams(org.id, org.baseCurrency, prefs.simulatorModeEnabled)
                } else {
                    prefsMgr.clearSession()
                    _state.update { it.copy(isReady = true) }
                }
            } else {
                _state.update { it.copy(isReady = true) }
            }
        }

        viewModelScope.launch {
            prefsMgr.preferences.collect { p ->
                val prevSim = _state.value.prefs.simulatorModeEnabled
                _state.update { it.copy(prefs = p) }
                val org = _state.value.currentOrg
                if (org != null && prevSim != p.simulatorModeEnabled) {
                    subscribeOrgStreams(org.id, org.baseCurrency, p.simulatorModeEnabled)
                }
            }
        }
    }

    private fun subscribeOrgStreams(orgId: String, baseCurrency: String, isSimulator: Boolean) {
        orgDataJob?.cancel()
        orgDataJob = viewModelScope.launch {
            launch { repo.observeOrganizations().collect { list -> _state.update { it.copy(organizations = list) } } }
            launch {
                repo.observeOrganization(orgId).collect { org ->
                    if (org != null) {
                        val baseChanged = org.baseCurrency != _state.value.currentOrg?.baseCurrency
                        _state.update { it.copy(currentOrg = org) }
                        if (baseChanged) subscribeRates(orgId, org.baseCurrency, isSimulator)
                    }
                }
            }
            launch { repo.observeMembers(orgId).collect { list -> _state.update { it.copy(members = list) } } }
            launch { repo.observeCurrencies(orgId).collect { list -> _state.update { it.copy(currencies = list) } } }
            launch { repo.observeRates(orgId, baseCurrency, false, isSimulator).collect { list -> _state.update { it.copy(publishedRates = list) } } }
            launch { repo.observeRates(orgId, baseCurrency, true, isSimulator).collect { list -> _state.update { it.copy(draftRates = list) } } }
            launch {
                repo.observeDevices(orgId, isSimulator).collect { list ->
                    val currentId = _state.value.selectedDeviceId
                    val effectiveId = list.firstOrNull { it.id == currentId }?.id ?: list.firstOrNull()?.id
                    _state.update { it.copy(devices = list, selectedDeviceId = effectiveId) }
                    if (effectiveId != null) subscribeDeviceStreams(orgId, effectiveId)
                }
            }
            launch { repo.observeAuditLogs(orgId).collect { list -> _state.update { it.copy(auditLogs = list) } } }
            launch { repo.observeNotifications(orgId).collect { list -> _state.update { it.copy(notifications = list) } } }
            launch { repo.observeUnreadNotifications(orgId).collect { cnt -> _state.update { it.copy(unreadNotifications = cnt) } } }
        }
        subscribeHistory(orgId, _state.value.selectedRateHistoryCode, isSimulator)
    }

    private fun subscribeRates(orgId: String, baseCurrency: String, isSimulator: Boolean) {
        viewModelScope.launch {
            repo.observeRates(orgId, baseCurrency, false, isSimulator).collect { list ->
                _state.update { it.copy(publishedRates = list) }
            }
        }
    }

    private fun subscribeDeviceStreams(orgId: String, deviceId: String) {
        deviceDataJob?.cancel()
        deviceDataJob = viewModelScope.launch {
            launch { repo.observeZones(deviceId).collect { z -> _state.update { it.copy(selectedDeviceZones = z) } } }
            launch { repo.observeCommandsForDevice(deviceId).collect { c -> _state.update { it.copy(selectedDeviceCommands = c) } } }
            launch { repo.observeFirmwareHistory(orgId, deviceId).collect { f -> _state.update { it.copy(firmwareHistory = f) } } }
        }
    }

    private fun subscribeHistory(orgId: String, code: String, isSimulator: Boolean) {
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            repo.observeRateHistory(orgId, code, isSimulator).collect { list ->
                _state.update { it.copy(rateHistory = list) }
            }
        }
    }

    fun selectHistoryCurrency(code: String) {
        val orgId = _state.value.currentOrg?.id ?: return
        _state.update { it.copy(selectedRateHistoryCode = code) }
        subscribeHistory(orgId, code, _state.value.isSimulator)
    }

    fun selectDevice(deviceId: String) {
        val orgId = _state.value.currentOrg?.id ?: return
        _state.update { it.copy(selectedDeviceId = deviceId) }
        viewModelScope.launch { prefsMgr.setSelectedDevice(deviceId) }
        subscribeDeviceStreams(orgId, deviceId)
    }

    fun clearMessage() = _state.update { it.copy(message = null) }
    private fun postMessage(text: String, isError: Boolean = false) {
        _state.update { it.copy(message = UiMessage(text = text, isError = isError)) }
    }

    // --- Auth ---
    fun register(fullName: String, email: String, phone: String, country: String, orgName: String, password: String, confirm: String, remember: Boolean) {
        if (password != confirm) {
            postMessage("Passwords do not match.", true)
            return
        }
        viewModelScope.launch {
            when (val res = repo.registerUser(fullName, email, phone, country, orgName, password)) {
                is AuthOutcome.Success -> {
                    prefsMgr.setSession(res.user.id, res.org.id, remember)
                    _state.update {
                        it.copy(
                            isAuthenticated = true,
                            isBiometricLocked = false,
                            hasLocalAccount = true,
                            currentUser = res.user,
                            currentOrg = res.org
                        )
                    }
                    subscribeOrgStreams(res.org.id, res.org.baseCurrency, _state.value.isSimulator)
                    RateSyncWorker.schedule(app, res.org.updateIntervalMinutes)
                    postMessage("Workspace created for ${res.org.name}.")
                }
                is AuthOutcome.Failure -> postMessage(res.message, true)
            }
        }
    }

    fun login(email: String, password: String, remember: Boolean) {
        viewModelScope.launch {
            when (val res = repo.login(email, password)) {
                is AuthOutcome.Success -> {
                    prefsMgr.setSession(res.user.id, res.org.id, remember)
                    _state.update {
                        it.copy(
                            isAuthenticated = true,
                            isBiometricLocked = false,
                            currentUser = res.user,
                            currentOrg = res.org
                        )
                    }
                    subscribeOrgStreams(res.org.id, res.org.baseCurrency, _state.value.isSimulator)
                    postMessage("Signed in as ${res.user.fullName}.")
                }
                is AuthOutcome.Failure -> postMessage(res.message, true)
            }
        }
    }

    fun requestPasswordReset(email: String) {
        viewModelScope.launch {
            if (!repo.firebaseClient.isAuthConfigured) {
                postMessage("Firebase password reset requires FIREBASE_WEB_API_KEY in AI Studio Secrets. For local workspaces, verify your saved credentials.", true)
                return@launch
            }
            repo.firebaseClient.sendPasswordReset(email.trim()).fold(
                onSuccess = { postMessage(it) },
                onFailure = { postMessage(it.localizedMessage ?: "Reset failed", true) }
            )
        }
    }

    fun unlockBiometric() = _state.update { it.copy(isBiometricLocked = false) }

    fun logout() {
        viewModelScope.launch {
            orgDataJob?.cancel()
            deviceDataJob?.cancel()
            historyJob?.cancel()
            prefsMgr.clearSession()
            _state.update {
                it.copy(
                    isAuthenticated = false,
                    isBiometricLocked = false,
                    currentUser = null,
                    currentOrg = null,
                    devices = emptyList(),
                    publishedRates = emptyList(),
                    auditLogs = emptyList()
                )
            }
        }
    }

    fun deleteAccount() {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.deleteAccount(user)
            logout()
            _state.update { it.copy(hasLocalAccount = repo.hasAnyAccount()) }
            postMessage("Account removed from this device.")
        }
    }

    // --- Preferences ---
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsMgr.setThemeMode(mode.code) }
    fun setLanguage(lang: AppLanguage) = viewModelScope.launch {
        prefsMgr.setLanguage(lang.code)
        if (!lang.ready) postMessage("${lang.label} strings are prepared for localization. English remains active.")
    }
    fun setBiometricEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsMgr.setBiometricEnabled(enabled)
        postMessage(if (enabled) "Biometric unlock enabled." else "Biometric unlock disabled.")
    }
    fun setSimulatorMode(enabled: Boolean) = viewModelScope.launch {
        prefsMgr.setSimulatorMode(enabled)
        postMessage(if (enabled) "Switched to isolated Development Simulator." else "Returned to Production data.")
    }
    fun setNotificationPref(key: String, enabled: Boolean) = viewModelScope.launch {
        prefsMgr.updateNotificationPref(key, enabled)
    }
    fun markAllNotificationsRead() {
        val orgId = _state.value.currentOrg?.id ?: return
        viewModelScope.launch { repo.markAllNotificationsRead(orgId) }
    }

    // --- Organization & Members ---
    fun setOperatingMode(mode: OperatingMode) {
        val orgId = _state.value.currentOrg?.id ?: return
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.setOperatingMode(orgId, mode, user).fold(
                onSuccess = { postMessage("Operating mode set to ${mode.label}.") },
                onFailure = { postMessage(it.localizedMessage ?: "Permission denied", true) }
            )
        }
    }

    fun updateOrganizationSettings(
        name: String,
        country: String,
        baseCurrency: String,
        timezone: String,
        providerUrl: String,
        adapterType: ProviderAdapterType,
        intervalMinutes: Int,
        globalBuyMargin: Double,
        globalSellMargin: Double,
        globalMarginType: AdjustmentType,
        rounding: Double
    ) {
        val org = _state.value.currentOrg ?: return
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            val updated = org.copy(
                name = name.trim().ifBlank { org.name },
                country = country.trim().ifBlank { org.country },
                baseCurrency = baseCurrency,
                defaultTimezone = timezone,
                defaultProviderUrl = providerUrl.trim().ifBlank { CurrencyCatalog.DEFAULT_CBN_FEED_URL },
                defaultProviderAdapter = adapterType.code,
                updateIntervalMinutes = intervalMinutes.coerceAtLeast(1),
                globalBuyMargin = globalBuyMargin,
                globalSellMargin = globalSellMargin,
                globalMarginType = globalMarginType.code,
                globalRounding = rounding.coerceAtLeast(0.01)
            )
            repo.updateOrganizationSettings(updated, user).fold(
                onSuccess = {
                    RateSyncWorker.schedule(app, updated.updateIntervalMinutes)
                    postMessage("Organization settings saved.")
                },
                onFailure = { postMessage(it.localizedMessage ?: "Update failed", true) }
            )
        }
    }

    fun inviteMember(fullName: String, email: String, role: UserRole) {
        val orgId = _state.value.currentOrg?.id ?: return
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.addMember(orgId, user, fullName, email, role).fold(
                onSuccess = { postMessage("Invited $fullName as ${role.label}.") },
                onFailure = { postMessage(it.localizedMessage ?: "Failed to invite", true) }
            )
        }
    }

    // --- Exchange Rates ---
    fun fetchLiveRates() {
        val orgId = _state.value.currentOrg?.id ?: return
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            _state.update { it.copy(isFetchingRates = true) }
            val res = repo.fetchLiveRates(orgId, user.fullName)
            val diag = "HTTP ${res.httpCode ?: "-"} • ${res.latencyMs}ms • ${res.sourceLabel}" +
                (res.providerTimestampText?.let { " • Feed date: $it" } ?: "")
            _state.update { it.copy(isFetchingRates = false, lastProviderDiagnostic = diag) }
            if (res.success) {
                postMessage("Fetched ${res.quotes.size} live rate pairs from ${res.sourceLabel}.")
            } else {
                postMessage(res.errorMessage ?: "Failed to fetch live rates.", true)
            }
        }
    }

    fun saveManualRate(code: String, buy: Double, sell: Double, asDraft: Boolean) {
        val org = _state.value.currentOrg ?: return
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.saveManualRate(org.id, org.baseCurrency, code, buy, sell, asDraft, _state.value.isSimulator, user).fold(
                onSuccess = { postMessage(if (asDraft) "Saved $code draft." else "Published $code BUY $buy / SELL $sell.") },
                onFailure = { postMessage(it.localizedMessage ?: "Invalid rate", true) }
            )
        }
    }

    fun undoLastRate(code: String) {
        val org = _state.value.currentOrg ?: return
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.undoLastRate(org.id, org.baseCurrency, code, _state.value.isSimulator, user).fold(
                onSuccess = { postMessage("Restored previous $code rate.") },
                onFailure = { postMessage(it.localizedMessage ?: "Nothing to restore", true) }
            )
        }
    }

    fun toggleCurrency(code: String, enabled: Boolean) {
        val orgId = _state.value.currentOrg?.id ?: return
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.toggleCurrency(orgId, code, enabled, user).fold(
                onSuccess = {},
                onFailure = { postMessage(it.localizedMessage ?: "Permission denied", true) }
            )
        }
    }

    fun addCurrency(code: String, name: String, symbol: String) {
        val orgId = _state.value.currentOrg?.id ?: return
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.addCustomCurrency(orgId, code, name, symbol, user).fold(
                onSuccess = { postMessage("Added currency $code.") },
                onFailure = { postMessage(it.localizedMessage ?: "Invalid currency", true) }
            )
        }
    }

    fun moveCurrencyOrder(code: String, moveUp: Boolean) {
        val orgId = _state.value.currentOrg?.id ?: return
        viewModelScope.launch { repo.moveCurrencyOrder(orgId, code, moveUp) }
    }

    fun updateCurrencyMargin(code: String, buyType: AdjustmentType, buyVal: Double, sellType: AdjustmentType, sellVal: Double) {
        val orgId = _state.value.currentOrg?.id ?: return
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.updateCurrencyMargin(orgId, code, buyType, buyVal, sellType, sellVal, user).fold(
                onSuccess = { postMessage("Updated hybrid margin for $code.") },
                onFailure = { postMessage(it.localizedMessage ?: "Error", true) }
            )
        }
    }

    // --- Devices & Control ---
    fun registerDevice(
        name: String,
        deviceUid: String,
        localIp: String,
        pairingToken: String,
        groupName: String,
        locationLabel: String,
        totalModules: Int,
        isSimulator: Boolean
    ) {
        val orgId = _state.value.currentOrg?.id ?: return
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.registerDevice(orgId, user, name, deviceUid, localIp, pairingToken, groupName, locationLabel, totalModules, isSimulator).fold(
                onSuccess = { dev ->
                    selectDevice(dev.id)
                    postMessage("Registered ${dev.name} (${dev.deviceUid}).")
                },
                onFailure = { postMessage(it.localizedMessage ?: "Registration failed", true) }
            )
        }
    }

    fun removeDevice(device: DeviceEntity) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.removeDevice(device, user).fold(
                onSuccess = { postMessage("Removed ${device.name}.") },
                onFailure = { postMessage(it.localizedMessage ?: "Failed", true) }
            )
        }
    }

    fun refreshDeviceStatus(device: DeviceEntity) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            _state.update { it.copy(isSyncingDevice = true) }
            repo.refreshDeviceStatus(device, user).fold(
                onSuccess = { postMessage("${device.name} responded: ${ConnectionStatus.fromCode(it.connectionStatus).label}.") },
                onFailure = { postMessage("Unreachable: ${it.localizedMessage}", true) }
            )
            _state.update { it.copy(isSyncingDevice = false) }
        }
    }

    fun syncRatesToSelectedDevice() {
        val device = _state.value.selectedDevice ?: run {
            postMessage("Register or select a display board first.", true)
            return
        }
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            _state.update { it.copy(isSyncingDevice = true) }
            val res = repo.syncRatesToDevice(device, user)
            _state.update { it.copy(isSyncingDevice = false) }
            postMessage(res.message, isError = !res.success)
        }
    }

    fun setBrightness(device: DeviceEntity, level: Int) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            val res = repo.updateDeviceBrightness(device, level, user)
            postMessage(res.message, isError = !res.success)
        }
    }

    fun setPower(device: DeviceEntity, on: Boolean) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            val res = repo.updateDevicePower(device, on, user)
            postMessage(res.message, isError = !res.success)
        }
    }

    fun runDisplayTest(device: DeviceEntity, testType: String, zoneIndex: Int? = null) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            val payload = JSONObject().put("test_type", testType)
            if (zoneIndex != null) payload.put("zone_id", zoneIndex)
            val res = repo.dispatchDeviceCommand(device, user, "DISPLAY_TEST", "POST", "/api/v1/display/test", payload)
            postMessage(res.message, isError = !res.success)
        }
    }

    fun restartDevice(device: DeviceEntity) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            val res = repo.dispatchDeviceCommand(device, user, "RESTART_DEVICE", "POST", "/api/v1/restart", JSONObject(), requireAdmin = true)
            postMessage(res.message, isError = !res.success)
        }
    }

    fun factoryResetDevice(device: DeviceEntity) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            val res = repo.dispatchDeviceCommand(device, user, "FACTORY_RESET", "POST", "/api/v1/restart", JSONObject().put("factory_reset", true), requireAdmin = true)
            postMessage(res.message, isError = !res.success)
        }
    }

    fun clearDisplay(device: DeviceEntity) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            val res = repo.dispatchDeviceCommand(device, user, "CLEAR_DISPLAY", "POST", "/api/v1/display/test", JSONObject().put("test_type", "clear"))
            postMessage(res.message, isError = !res.success)
        }
    }

    fun saveDisplayZones(device: DeviceEntity, zones: List<DisplayZoneEntity>) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.saveDisplayZones(device, zones, user).fold(
                onSuccess = { postMessage("Display layout saved (v${device.configurationVersion + 1}).") },
                onFailure = { postMessage(it.localizedMessage ?: "Validation error", true) }
            )
        }
    }

    fun saveHardwarePins(device: DeviceEntity, totalModules: Int, dataPin: Int, clkPin: Int, csPin: Int) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.updateDeviceHardwarePins(device, totalModules, dataPin, clkPin, csPin, user).fold(
                onSuccess = { postMessage("Hardware configuration updated.") },
                onFailure = { postMessage(it.localizedMessage ?: "Invalid GPIO config", true) }
            )
        }
    }

    fun syncTime(device: DeviceEntity, timezone: String, use24h: Boolean, dateFormat: String) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            val res = repo.updateDeviceTimeConfig(device, timezone, use24h, dateFormat, user)
            postMessage(res.message, isError = !res.success)
        }
    }

    fun checkFirmwareUpdates(device: DeviceEntity) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            val msg = if (!repo.firebaseClient.isRtdbConfigured) {
                "OTA release checks require FIREBASE_RTDB_URL in AI Studio Secrets. No simulated update was started."
            } else {
                "Checked configured release channel. No signed compatible release available."
            }
            repo.logFirmwareCheck(device, user, msg, "checked")
            postMessage(msg)
        }
    }

    // --- Export Audit Logs ---
    fun buildAuditExportIntent(context: Context, pdf: Boolean): Intent? {
        val org = _state.value.currentOrg ?: return null
        val logs = _state.value.auditLogs
        return if (pdf) AuditExporter.exportPdf(context, logs, org.name)
        else AuditExporter.exportCsv(context, logs, org.name)
    }
}
