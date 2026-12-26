package com.example.data.repository

import com.example.data.local.*
import com.example.data.network.Esp32ApiClient
import com.example.data.network.Esp32CommandResult
import com.example.data.network.ExchangeRateProviderService
import com.example.data.network.FirebaseRtdbClient
import com.example.data.network.ProviderFetchResult
import com.example.data.security.KeystoreManager
import com.example.domain.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.util.UUID

sealed class AuthOutcome {
    data class Success(val user: UserEntity, val org: OrganizationEntity) : AuthOutcome()
    data class Failure(val message: String) : AuthOutcome()
}

class AbrobRepository(
    private val db: AbrobDatabase,
    private val keystore: KeystoreManager,
    val rateProvider: ExchangeRateProviderService = ExchangeRateProviderService(),
    val esp32Client: Esp32ApiClient = Esp32ApiClient(),
    val firebaseClient: FirebaseRtdbClient = FirebaseRtdbClient()
) {
    private val orgDao = db.organizationDao()
    private val userDao = db.userDao()
    private val currencyDao = db.currencyDao()
    private val rateDao = db.exchangeRateDao()
    private val deviceDao = db.deviceDao()
    private val commandDao = db.commandDao()
    private val auditDao = db.auditLogDao()
    private val notificationDao = db.notificationDao()
    private val firmwareDao = db.firmwareDao()

    // Reactive streams
    fun observeOrganizations(): Flow<List<OrganizationEntity>> = orgDao.observeAll()
    fun observeOrganization(orgId: String): Flow<OrganizationEntity?> = orgDao.observeById(orgId)
    fun observeMembers(orgId: String): Flow<List<UserEntity>> = userDao.observeMembers(orgId)
    fun observeCurrencies(orgId: String): Flow<List<CurrencyEntity>> = currencyDao.observeCurrencies(orgId)
    fun observeRates(orgId: String, base: String, isDraft: Boolean, isSimulator: Boolean): Flow<List<ExchangeRateEntity>> =
        rateDao.observeRates(orgId, base, isDraft, isSimulator)
    fun observeRateHistory(orgId: String, code: String, isSimulator: Boolean): Flow<List<ExchangeRateHistoryEntity>> =
        rateDao.observeHistory(orgId, code, isSimulator)
    fun observeDevices(orgId: String, isSimulator: Boolean): Flow<List<DeviceEntity>> =
        deviceDao.observeDevices(orgId, isSimulator)
    fun observeDevice(deviceId: String): Flow<DeviceEntity?> = deviceDao.observeDevice(deviceId)
    fun observeZones(deviceId: String): Flow<List<DisplayZoneEntity>> = deviceDao.observeZones(deviceId)
    fun observeCommands(orgId: String): Flow<List<DeviceCommandEntity>> = commandDao.observeCommands(orgId)
    fun observeCommandsForDevice(deviceId: String): Flow<List<DeviceCommandEntity>> = commandDao.observeCommandsForDevice(deviceId)
    fun observeAuditLogs(orgId: String): Flow<List<AuditLogEntity>> = auditDao.observeLogs(orgId)
    fun observeNotifications(orgId: String): Flow<List<NotificationEntity>> = notificationDao.observeAll(orgId)
    fun observeUnreadNotifications(orgId: String): Flow<Int> = notificationDao.observeUnreadCount(orgId)
    fun observeFirmwareHistory(orgId: String, deviceId: String): Flow<List<FirmwareHistoryEntity>> =
        firmwareDao.observeHistory(orgId, deviceId)

    suspend fun getOrganization(orgId: String): OrganizationEntity? = orgDao.getById(orgId)
    suspend fun getUser(userId: String): UserEntity? = userDao.getById(userId)
    suspend fun getAllAuditLogs(orgId: String): List<AuditLogEntity> = auditDao.getAllForOrg(orgId)
    suspend fun hasAnyAccount(): Boolean = userDao.countAll() > 0

    // --- Authentication & Organization Setup ---
    suspend fun registerUser(
        fullName: String,
        email: String,
        phone: String,
        country: String,
        orgName: String,
        password: String
    ): AuthOutcome {
        val cleanEmail = email.trim().lowercase()
        if (fullName.isBlank() || cleanEmail.isBlank() || orgName.isBlank()) {
            return AuthOutcome.Failure("Full name, email, and organization name are required.")
        }
        if (password.length < 8) {
            return AuthOutcome.Failure("Password must be at least 8 characters.")
        }
        val existing = userDao.getByEmail(cleanEmail)
        if (existing != null) {
            return AuthOutcome.Failure("An account with this email already exists on this device.")
        }

        var userId = UUID.randomUUID().toString()
        var isLocal = true
        if (firebaseClient.isConfigured) {
            val remote = firebaseClient.signUp(cleanEmail, password)
            if (!remote.success) {
                return AuthOutcome.Failure(remote.errorMessage ?: "Firebase registration failed.")
            }
            userId = remote.userId ?: userId
            remote.idToken?.let { keystore.saveSessionToken(it) }
            isLocal = false
        }

        val orgId = UUID.randomUUID().toString()
        val org = OrganizationEntity(
            id = orgId,
            name = orgName.trim(),
            contactEmail = cleanEmail,
            contactPhone = phone.trim(),
            country = country.trim().ifBlank { "Nigeria" },
            baseCurrency = CurrencyCatalog.DEFAULT_BASE_CURRENCY
        )
        val role = if (isLocal) UserRole.ORG_OWNER else UserRole.ORG_OWNER
        val user = UserEntity(
            id = userId,
            organizationId = orgId,
            fullName = fullName.trim(),
            email = cleanEmail,
            phoneNumber = phone.trim(),
            country = country.trim().ifBlank { "Nigeria" },
            roleCode = role.code,
            passwordHash = if (isLocal) KeystoreManager.hashPassword(password) else "",
            isEmailVerified = !isLocal,
            isLocalAccount = isLocal
        )
        orgDao.upsert(org)
        userDao.upsert(user)
        seedCurrencyCatalog(orgId)
        appendAudit(
            orgId = orgId,
            user = user,
            eventType = "USER_REGISTERED",
            result = "success",
            newValue = "${user.fullName} (${role.label})"
        )
        notify(
            orgId = orgId,
            eventType = "welcome",
            title = "Organization ready",
            body = "${org.name} initialized with ${CurrencyCatalog.supportedCurrencies.count { it.defaultEnabled }} active currencies.",
            severity = "success"
        )
        return AuthOutcome.Success(user, org)
    }

    suspend fun login(email: String, password: String): AuthOutcome {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || password.isBlank()) {
            return AuthOutcome.Failure("Enter both email and password.")
        }
        if (firebaseClient.isConfigured) {
            val remote = firebaseClient.signIn(cleanEmail, password)
            if (remote.success) {
                remote.idToken?.let { keystore.saveSessionToken(it) }
                val localUser = userDao.getByEmail(cleanEmail)
                if (localUser != null) {
                    val org = orgDao.getById(localUser.organizationId)
                    if (org != null) {
                        appendAudit(org.id, localUser, "USER_LOGIN", "success", newValue = "Firebase Auth")
                        return AuthOutcome.Success(localUser, org)
                    }
                }
            }
        }
        val user = userDao.getByEmail(cleanEmail)
            ?: return AuthOutcome.Failure("Account not found. Register a new workspace first.")
        if (user.isLocalAccount && !KeystoreManager.verifyPassword(password, user.passwordHash)) {
            appendAudit(user.organizationId, user, "LOGIN_FAILED", "failure", failureReason = "Invalid credentials")
            return AuthOutcome.Failure("Invalid email or password.")
        }
        val org = orgDao.getById(user.organizationId)
            ?: return AuthOutcome.Failure("Organization record not found.")
        appendAudit(org.id, user, "USER_LOGIN", "success", newValue = if (user.isLocalAccount) "Local workspace" else "Cloud session")
        return AuthOutcome.Success(user, org)
    }

    suspend fun deleteAccount(user: UserEntity) {
        appendAudit(user.organizationId, user, "ACCOUNT_DELETED", "success", previousValue = user.email)
        keystore.clearSessionToken()
        userDao.deleteById(user.id)
    }

    suspend fun seedCurrencyCatalog(orgId: String) {
        val existing = currencyDao.getCurrencies(orgId)
        if (existing.isNotEmpty()) return
        val items = CurrencyCatalog.supportedCurrencies.map { def ->
            CurrencyEntity(
                organizationId = orgId,
                code = def.code,
                name = def.name,
                symbol = def.symbol,
                countryCode = def.countryCode,
                isEnabled = def.defaultEnabled,
                sortOrder = def.defaultOrder,
                decimalPlaces = 1
            )
        }
        currencyDao.upsertAll(items)
    }

    suspend fun updateOrganizationSettings(org: OrganizationEntity, user: UserEntity): Result<Unit> {
        if (!RbacPermissions.canManageOrgSettings(UserRole.fromCode(user.roleCode))) {
            return Result.failure(SecurityException("Only Organization Owners or Super Admins can edit organization settings."))
        }
        orgDao.upsert(org)
        appendAudit(org.id, user, "ORG_SETTINGS_UPDATED", "success", newValue = "${org.name} • Base ${org.baseCurrency} • ${org.updateIntervalMinutes}m")
        return Result.success(Unit)
    }

    suspend fun setOperatingMode(orgId: String, mode: OperatingMode, user: UserEntity): Result<Unit> {
        if (!RbacPermissions.canEditRates(UserRole.fromCode(user.roleCode))) {
            return Result.failure(SecurityException("Viewers cannot change operating mode."))
        }
        val org = orgDao.getById(orgId) ?: return Result.failure(IllegalStateException("Organization missing"))
        val prev = org.operatingMode
        orgDao.upsert(org.copy(operatingMode = mode.code))
        appendAudit(orgId, user, "MODE_CHANGED", "success", previousValue = prev, newValue = mode.code)
        return Result.success(Unit)
    }

    suspend fun addMember(
        orgId: String,
        actor: UserEntity,
        fullName: String,
        email: String,
        role: UserRole
    ): Result<Unit> {
        if (!RbacPermissions.canManageMembers(UserRole.fromCode(actor.roleCode))) {
            return Result.failure(SecurityException("Insufficient permission to invite members."))
        }
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || fullName.isBlank()) {
            return Result.failure(IllegalArgumentException("Name and email are required."))
        }
        val member = UserEntity(
            id = UUID.randomUUID().toString(),
            organizationId = orgId,
            fullName = fullName.trim(),
            email = cleanEmail,
            roleCode = role.code,
            status = "invited",
            isLocalAccount = true
        )
        userDao.upsert(member)
        appendAudit(orgId, actor, "MEMBER_INVITED", "success", newValue = "$cleanEmail (${role.label})")
        return Result.success(Unit)
    }

    // --- Currencies ---
    suspend fun toggleCurrency(orgId: String, code: String, enabled: Boolean, user: UserEntity): Result<Unit> {
        if (!RbacPermissions.canManageCurrencies(UserRole.fromCode(user.roleCode))) {
            return Result.failure(SecurityException("Admin permission required to manage currencies."))
        }
        val all = currencyDao.getCurrencies(orgId)
        val item = all.firstOrNull { it.code == code } ?: return Result.failure(IllegalArgumentException("Currency not found"))
        currencyDao.upsert(item.copy(isEnabled = enabled))
        appendAudit(orgId, user, "CURRENCY_TOGGLED", "success", currencyCode = code, newValue = if (enabled) "enabled" else "disabled")
        return Result.success(Unit)
    }

    suspend fun addCustomCurrency(orgId: String, code: String, name: String, symbol: String, user: UserEntity): Result<Unit> {
        if (!RbacPermissions.canManageCurrencies(UserRole.fromCode(user.roleCode))) {
            return Result.failure(SecurityException("Admin permission required."))
        }
        val cleanCode = code.trim().uppercase()
        if (cleanCode.length != 3) return Result.failure(IllegalArgumentException("Currency code must be 3 letters (e.g., AED)."))
        val nextOrder = (currencyDao.getCurrencies(orgId).maxOfOrNull { it.sortOrder } ?: -1) + 1
        currencyDao.upsert(
            CurrencyEntity(
                organizationId = orgId,
                code = cleanCode,
                name = name.trim().ifBlank { cleanCode },
                symbol = symbol.trim().ifBlank { cleanCode },
                countryCode = cleanCode.take(2),
                isEnabled = true,
                sortOrder = nextOrder
            )
        )
        appendAudit(orgId, user, "CURRENCY_ADDED", "success", currencyCode = cleanCode, newValue = name)
        return Result.success(Unit)
    }

    suspend fun updateCurrencyMargin(
        orgId: String,
        code: String,
        buyType: AdjustmentType,
        buyVal: Double,
        sellType: AdjustmentType,
        sellVal: Double,
        user: UserEntity
    ): Result<Unit> {
        if (!RbacPermissions.canEditRates(UserRole.fromCode(user.roleCode))) {
            return Result.failure(SecurityException("Insufficient permission."))
        }
        val item = currencyDao.getCurrencies(orgId).firstOrNull { it.code == code }
            ?: return Result.failure(IllegalArgumentException("Currency missing"))
        currencyDao.upsert(
            item.copy(
                buyMarginType = buyType.code,
                buyMarginValue = buyVal,
                sellMarginType = sellType.code,
                sellMarginValue = sellVal
            )
        )
        appendAudit(orgId, user, "HYBRID_MARGIN_UPDATED", "success", currencyCode = code, newValue = "BUY $buyVal (${buyType.code}), SELL $sellVal (${sellType.code})")
        return Result.success(Unit)
    }

    suspend fun moveCurrencyOrder(orgId: String, code: String, moveUp: Boolean) {
        val list = currencyDao.getCurrencies(orgId).sortedBy { it.sortOrder }.toMutableList()
        val idx = list.indexOfFirst { it.code == code }
        if (idx < 0) return
        val target = if (moveUp) idx - 1 else idx + 1
        if (target !in list.indices) return
        val tmp = list[idx]
        list[idx] = list[target]
        list[target] = tmp
        currencyDao.upsertAll(list.mapIndexed { i, c -> c.copy(sortOrder = i) })
    }

    // --- Exchange Rates ---
    suspend fun fetchLiveRates(orgId: String, userName: String = "System"): ProviderFetchResult {
        val org = orgDao.getById(orgId) ?: return ProviderFetchResult(
            success = false,
            sourceLabel = "Unknown",
            errorMessage = "Organization missing."
        )
        val mode = OperatingMode.fromCode(org.operatingMode)
        if (mode == OperatingMode.MANUAL) {
            return ProviderFetchResult(
                success = false,
                sourceLabel = "Manual Mode Active",
                errorMessage = "Automatic sync is paused while Manual Mode is active to prevent overwriting manual rates."
            )
        }
        val adapter = ProviderAdapterType.fromCode(org.defaultProviderAdapter)
        val result = rateProvider.fetchRates(org.defaultProviderUrl, adapter)
        if (!result.success) {
            appendAudit(
                orgId = orgId,
                userId = null,
                userName = userName,
                eventType = "RATE_FETCH_FAILED",
                result = "failure",
                failureReason = result.errorMessage
            )
            notify(
                orgId = orgId,
                eventType = "rates_failed",
                title = "Rate feed unreachable",
                body = result.errorMessage ?: "Retaining last valid cached rates.",
                severity = "warning"
            )
            return result
        }

        val now = System.currentTimeMillis()
        val currencies = currencyDao.getCurrencies(orgId).associateBy { it.code }
        val toSave = mutableListOf<ExchangeRateEntity>()
        for (q in result.quotes) {
            val prev = rateDao.getRate(orgId, org.baseCurrency, q.currencyCode, isSimulator = false)
            val cDef = currencies[q.currencyCode]
            val finalBuy: Double
            val finalSell: Double
            if (mode == OperatingMode.HYBRID) {
                val bType = AdjustmentType.fromCode(cDef?.buyMarginType ?: org.globalMarginType)
                val bVal = cDef?.buyMarginValue ?: org.globalBuyMargin
                val sType = AdjustmentType.fromCode(cDef?.sellMarginType ?: org.globalMarginType)
                val sVal = cDef?.sellMarginValue ?: org.globalSellMargin
                finalBuy = RateCalculator.applyMargin(q.buyRate, bType, bVal, org.globalRounding)
                finalSell = RateCalculator.applyMargin(q.sellRate, sType, sVal, org.globalRounding)
            } else {
                finalBuy = q.buyRate
                finalSell = q.sellRate
            }
            toSave.add(
                ExchangeRateEntity(
                    organizationId = orgId,
                    baseCurrency = org.baseCurrency,
                    currencyCode = q.currencyCode,
                    buyRate = finalBuy,
                    sellRate = finalSell,
                    referenceBuy = q.buyRate,
                    referenceSell = q.sellRate,
                    previousBuy = prev?.buyRate,
                    previousSell = prev?.sellRate,
                    mode = mode.code,
                    sourceName = result.sourceLabel,
                    sourceTimestampText = result.providerTimestampText,
                    sourceTimestampMs = now,
                    updatedAtMs = now,
                    isManual = false,
                    isDraft = false,
                    isSimulator = false
                )
            )
            rateDao.insertHistory(
                ExchangeRateHistoryEntity(
                    organizationId = orgId,
                    baseCurrency = org.baseCurrency,
                    currencyCode = q.currencyCode,
                    buyRate = finalBuy,
                    sellRate = finalSell,
                    mode = mode.code,
                    sourceName = result.sourceLabel,
                    isSimulator = false,
                    recordedAtMs = now
                )
            )
        }
        rateDao.upsertAll(toSave)
        appendAudit(
            orgId = orgId,
            userId = null,
            userName = userName,
            eventType = "RATES_FETCHED",
            result = "success",
            newValue = "${toSave.size} pairs from ${result.sourceLabel}"
        )
        notify(
            orgId = orgId,
            eventType = "rates_updated",
            title = "Exchange rates updated",
            body = "Retrieved ${toSave.size} currency pairs (${mode.label} mode). Verify source timestamp before board push.",
            severity = "success"
        )
        return result
    }

    suspend fun saveManualRate(
        orgId: String,
        baseCurrency: String,
        code: String,
        buy: Double,
        sell: Double,
        asDraft: Boolean,
        isSimulator: Boolean,
        user: UserEntity
    ): Result<Unit> {
        if (!RbacPermissions.canEditRates(UserRole.fromCode(user.roleCode))) {
            return Result.failure(SecurityException("You do not have permission to edit exchange rates."))
        }
        if (buy <= 0.0 || sell <= 0.0 || !buy.isFinite() || !sell.isFinite()) {
            return Result.failure(IllegalArgumentException("BUY and SELL rates must be positive numbers."))
        }
        if (sell < buy) {
            return Result.failure(IllegalArgumentException("SELL rate cannot be lower than BUY rate."))
        }
        val prev = rateDao.getRate(orgId, baseCurrency, code, isSimulator)
        val now = System.currentTimeMillis()
        val entity = ExchangeRateEntity(
            organizationId = orgId,
            baseCurrency = baseCurrency,
            currencyCode = code,
            buyRate = buy,
            sellRate = sell,
            referenceBuy = prev?.referenceBuy,
            referenceSell = prev?.referenceSell,
            previousBuy = prev?.buyRate,
            previousSell = prev?.sellRate,
            mode = OperatingMode.MANUAL.code,
            sourceName = if (isSimulator) "Simulator Manual Entry" else "Manual Entry",
            sourceTimestampMs = now,
            updatedAtMs = now,
            isManual = true,
            isDraft = asDraft,
            isSimulator = isSimulator
        )
        rateDao.upsert(entity)
        if (!asDraft) {
            rateDao.insertHistory(
                ExchangeRateHistoryEntity(
                    organizationId = orgId,
                    baseCurrency = baseCurrency,
                    currencyCode = code,
                    buyRate = buy,
                    sellRate = sell,
                    mode = OperatingMode.MANUAL.code,
                    sourceName = entity.sourceName,
                    isSimulator = isSimulator,
                    recordedAtMs = now
                )
            )
            appendAudit(
                orgId = orgId,
                user = user,
                eventType = "RATE_MANUAL_PUBLISH",
                currencyCode = code,
                previousValue = prev?.let { "BUY ${it.buyRate} / SELL ${it.sellRate}" },
                newValue = "BUY $buy / SELL $sell",
                result = "success"
            )
        }
        return Result.success(Unit)
    }

    suspend fun undoLastRate(orgId: String, baseCurrency: String, code: String, isSimulator: Boolean, user: UserEntity): Result<Unit> {
        if (!RbacPermissions.canEditRates(UserRole.fromCode(user.roleCode))) {
            return Result.failure(SecurityException("Permission denied."))
        }
        val current = rateDao.getRate(orgId, baseCurrency, code, isSimulator)
            ?: return Result.failure(IllegalArgumentException("No rate found."))
        val pb = current.previousBuy
        val ps = current.previousSell
        if (pb == null || ps == null || pb <= 0 || ps <= 0) {
            return Result.failure(IllegalStateException("No previous rate available to restore."))
        }
        rateDao.upsert(
            current.copy(
                buyRate = pb,
                sellRate = ps,
                previousBuy = current.buyRate,
                previousSell = current.sellRate,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        appendAudit(
            orgId = orgId,
            user = user,
            eventType = "RATE_RESTORED",
            currencyCode = code,
            previousValue = "BUY ${current.buyRate} / SELL ${current.sellRate}",
            newValue = "BUY $pb / SELL $ps",
            result = "success"
        )
        return Result.success(Unit)
    }

    // --- Devices & Zones ---
    suspend fun registerDevice(
        orgId: String,
        user: UserEntity,
        name: String,
        deviceUid: String,
        localIp: String?,
        pairingToken: String?,
        groupName: String,
        locationLabel: String,
        totalModules: Int,
        isSimulator: Boolean
    ): Result<DeviceEntity> {
        if (!RbacPermissions.canManageDevices(UserRole.fromCode(user.roleCode))) {
            return Result.failure(SecurityException("Admin permission required to register devices."))
        }
        if (name.isBlank() || deviceUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Device name and unique Device ID are required."))
        }
        val id = UUID.randomUUID().toString()
        val device = DeviceEntity(
            id = id,
            organizationId = orgId,
            deviceUid = deviceUid.trim().uppercase(),
            name = name.trim(),
            localIp = localIp?.trim()?.takeIf { it.isNotBlank() },
            groupName = groupName.trim().ifBlank { "Main Floor" },
            locationLabel = locationLabel.trim(),
            totalModules = totalModules.coerceAtLeast(4),
            connectionStatus = if (isSimulator) ConnectionStatus.ONLINE_LOCAL.code else ConnectionStatus.OFFLINE.code,
            firmwareVersion = if (isSimulator) "SIM-1.0.0" else null,
            lastHeartbeatMs = if (isSimulator) System.currentTimeMillis() else null,
            isSimulator = isSimulator
        )
        deviceDao.upsert(device)
        if (!pairingToken.isNullOrBlank()) {
            keystore.saveDeviceToken(id, pairingToken.trim())
        }
        // Default 6-zone prototype configuration matching hardware spec (GBP row rotated 180°)
        val zones = buildDefaultPrototypeZones(id, totalModules.coerceAtLeast(4))
        deviceDao.upsertZones(zones)
        appendAudit(
            orgId = orgId,
            user = user,
            deviceId = id,
            deviceName = device.name,
            eventType = if (isSimulator) "SIMULATOR_DEVICE_CREATED" else "DEVICE_REGISTERED",
            result = "success",
            newValue = "${device.deviceUid} (${device.totalModules} modules)"
        )
        return Result.success(device)
    }

    private fun buildDefaultPrototypeZones(deviceId: String, totalModules: Int): List<DisplayZoneEntity> {
        val defs = listOf(
            Triple("USD", "buy", 0),
            Triple("USD", "sell", 0),
            Triple("GBP", "buy", 180),
            Triple("GBP", "sell", 180),
            Triple("EUR", "buy", 0),
            Triple("EUR", "sell", 0)
        )
        val result = mutableListOf<DisplayZoneEntity>()
        defs.forEachIndexed { idx, (code, type, rot) ->
            val start = idx * 4
            val end = start + 3
            if (end < totalModules) {
                val norm = OrientationHelper.normalize(rot, rot == 180, rot == 180)
                result.add(
                    DisplayZoneEntity(
                        id = UUID.randomUUID().toString(),
                        deviceId = deviceId,
                        zoneIndex = idx,
                        zoneKind = "currency_rate",
                        currencyCode = code,
                        rateType = type,
                        startModule = start,
                        endModule = end,
                        rotation = norm.rotation,
                        flipHorizontal = norm.flipHorizontal,
                        flipVertical = norm.flipVertical
                    )
                )
            }
        }
        return result
    }

    suspend fun removeDevice(device: DeviceEntity, user: UserEntity): Result<Unit> {
        if (!RbacPermissions.canManageDevices(UserRole.fromCode(user.roleCode))) {
            return Result.failure(SecurityException("Admin permission required to remove devices."))
        }
        keystore.deleteDeviceToken(device.id)
        deviceDao.deleteZonesForDevice(device.id)
        deviceDao.deleteById(device.id)
        appendAudit(device.organizationId, user, "DEVICE_REMOVED", "success", device.id, device.name, previousValue = device.deviceUid)
        return Result.success(Unit)
    }

    suspend fun refreshDeviceStatus(device: DeviceEntity, user: UserEntity): Result<DeviceEntity> {
        if (device.isSimulator) {
            val updated = device.copy(
                connectionStatus = ConnectionStatus.ONLINE_LOCAL.code,
                lastHeartbeatMs = System.currentTimeMillis(),
                wifiRssi = -54,
                uptimeSeconds = (device.uptimeSeconds ?: 1200L) + 15L,
                freeHeapBytes = 198_420L,
                firmwareVersion = "SIM-1.0.0"
            )
            deviceDao.update(updated)
            return Result.success(updated)
        }
        val ip = device.localIp
        if (ip.isNullOrBlank()) {
            val offline = device.copy(connectionStatus = ConnectionStatus.OFFLINE.code)
            deviceDao.update(offline)
            return Result.failure(IllegalStateException("No local IP configured for ${device.name}."))
        }
        val token = keystore.getDeviceToken(device.id)
        val statusRes = esp32Client.getStatus(ip, token)
        return statusRes.fold(
            onSuccess = { s ->
                val updated = device.copy(
                    connectionStatus = if (s.online) ConnectionStatus.ONLINE_LOCAL.code else ConnectionStatus.OFFLINE.code,
                    wifiRssi = s.wifiRssi ?: device.wifiRssi,
                    uptimeSeconds = s.uptimeSeconds ?: device.uptimeSeconds,
                    freeHeapBytes = s.freeHeapBytes ?: device.freeHeapBytes,
                    globalBrightness = s.brightness ?: device.globalBrightness,
                    displayPowerOn = s.powerOn ?: device.displayPowerOn,
                    firmwareVersion = s.firmwareVersion ?: device.firmwareVersion,
                    configurationVersion = s.configVersion ?: device.configurationVersion,
                    lastHeartbeatMs = System.currentTimeMillis()
                )
                deviceDao.update(updated)
                Result.success(updated)
            },
            onFailure = { err ->
                val offline = device.copy(connectionStatus = ConnectionStatus.OFFLINE.code)
                deviceDao.update(offline)
                appendAudit(device.organizationId, user, "DEVICE_PING_FAILED", "failure", device.id, device.name, failureReason = err.localizedMessage)
                Result.failure(err)
            }
        )
    }

    suspend fun dispatchDeviceCommand(
        device: DeviceEntity,
        user: UserEntity,
        commandType: String,
        method: String,
        path: String,
        payloadJson: JSONObject,
        requireAdmin: Boolean = false,
        commandIdOverride: String? = null
    ): Esp32CommandResult {
        val role = UserRole.fromCode(user.roleCode)
        val allowed = if (requireAdmin) RbacPermissions.canManageDevices(role) else RbacPermissions.canSyncDevices(role)
        if (!allowed) {
            return Esp32CommandResult(false, "", "forbidden", message = "Your role (${role.label}) lacks permission for $commandType.")
        }
        val cmdId = commandIdOverride ?: UUID.randomUUID().toString()
        val payloadWithId = payloadJson.put("command_id", cmdId).toString()
        val cmdEntity = DeviceCommandEntity(
            commandId = cmdId,
            organizationId = device.organizationId,
            deviceId = device.id,
            commandType = commandType,
            payloadJson = payloadWithId,
            status = "queued",
            expiresAtMs = System.currentTimeMillis() + 30 * 60_000L
        )
        commandDao.insertIgnoreDuplicate(cmdEntity)

        if (device.isSimulator) {
            commandDao.update(cmdEntity.copy(status = "acked", responseMessage = "SIMULATOR: acknowledged in sandbox", updatedAtMs = System.currentTimeMillis()))
            appendAudit(device.organizationId, user, commandType, "success", device.id, device.name, commandRef = cmdId, newValue = "SIMULATOR ACK")
            return Esp32CommandResult(true, cmdId, "applied_simulator", device.configurationVersion, "Applied in isolated Simulator sandbox.")
        }

        val ip = device.localIp
        if (ip.isNullOrBlank()) {
            commandDao.update(cmdEntity.copy(status = "queued", responseMessage = "Queued — no local IP reachable", updatedAtMs = System.currentTimeMillis()))
            appendAudit(device.organizationId, user, commandType, "pending", device.id, device.name, commandRef = cmdId, failureReason = "Device offline / no IP configured")
            return Esp32CommandResult(false, cmdId, "queued", message = "Command queued safely. Device has no reachable local IP.")
        }

        val token = keystore.getDeviceToken(device.id)
        val res = esp32Client.sendCommand(ip, token, method, path, cmdId, payloadWithId)
        val newStatus = if (res.success) "acked" else "failed"
        commandDao.update(cmdEntity.copy(status = newStatus, retryCount = 1, responseMessage = res.message, updatedAtMs = System.currentTimeMillis()))
        appendAudit(
            orgId = device.organizationId,
            user = user,
            deviceId = device.id,
            deviceName = device.name,
            eventType = commandType,
            result = if (res.success) "success" else "failure",
            commandRef = cmdId,
            newValue = if (res.success) res.message else null,
            failureReason = if (!res.success) res.message else null
        )
        return res
    }

    suspend fun syncRatesToDevice(device: DeviceEntity, user: UserEntity): Esp32CommandResult {
        val role = UserRole.fromCode(user.roleCode)
        if (!RbacPermissions.canSyncDevices(role)) {
            return Esp32CommandResult(false, "", "forbidden", message = "Your role (${role.label}) lacks permission for SYNC_RATES.")
        }
        val org = orgDao.getById(device.organizationId)
            ?: return Esp32CommandResult(false, "", "error", message = "Organization missing.")
        val rates = rateDao.getPublishedRates(device.organizationId, org.baseCurrency, device.isSimulator)
        if (rates.isEmpty()) {
            return Esp32CommandResult(false, "", "no_rates", message = "No exchange rates available to push. Fetch live rates or enter manual rates first.")
        }
        val ratesObj = JSONObject()
        for (r in rates) {
            ratesObj.put(
                r.currencyCode,
                JSONObject().put("buy", r.buyRate).put("sell", r.sellRate)
            )
        }
        val cmdId = UUID.randomUUID().toString()
        val payload = JSONObject()
            .put("command_id", cmdId)
            .put("mode", org.operatingMode)
            .put("base_currency", org.baseCurrency)
            .put("rates", ratesObj)
        // Mirror live rate snapshot to Firebase RTDB when configured (never mixes simulator records)
        if (!device.isSimulator && firebaseClient.isRtdbConfigured) {
            val token = keystore.getSessionToken()
            firebaseClient.pushRates(device.organizationId, org.baseCurrency, org.operatingMode, ratesObj, token)
            firebaseClient.pushDeviceCommand(device.organizationId, device.id, cmdId, payload.toString(), token)
        }
        val res = dispatchDeviceCommand(device, user, "SYNC_RATES", "PUT", "/api/v1/rates", payload, commandIdOverride = cmdId)
        if (res.success) {
            val now = System.currentTimeMillis()
            deviceDao.update(device.copy(lastSyncMs = now, configurationVersion = res.configVersion ?: device.configurationVersion))
            rates.forEach { rateDao.upsert(it.copy(syncedTimestampMs = now)) }
        }
        return res
    }

    suspend fun saveDisplayZones(device: DeviceEntity, zones: List<DisplayZoneEntity>, user: UserEntity): Result<Unit> {
        if (!RbacPermissions.canManageDevices(UserRole.fromCode(user.roleCode))) {
            return Result.failure(SecurityException("Admin permission required to edit display zones."))
        }
        val error = ZoneValidator.validateRanges(
            zones.map { ZoneRange(it.zoneIndex, it.currencyCode ?: it.zoneKind, it.startModule, it.endModule, it.isEnabled) },
            device.totalModules
        )
        if (error != null) return Result.failure(IllegalArgumentException(error))
        // Canonicalize orientation so flip flags and rotation are never double-applied
        val normalized = zones.map { z ->
            val norm = OrientationHelper.normalize(z.rotation, z.flipHorizontal, z.flipVertical)
            z.copy(rotation = norm.rotation, flipHorizontal = norm.flipHorizontal, flipVertical = norm.flipVertical)
        }
        deviceDao.deleteZonesForDevice(device.id)
        deviceDao.upsertZones(normalized)
        deviceDao.update(device.copy(configurationVersion = device.configurationVersion + 1))
        appendAudit(device.organizationId, user, "ZONES_UPDATED", "success", device.id, device.name, newValue = "${normalized.size} zones configured")
        return Result.success(Unit)
    }

    suspend fun updateDeviceBrightness(device: DeviceEntity, level: Int, user: UserEntity): Esp32CommandResult {
        val safeLevel = level.coerceIn(0, 15)
        deviceDao.update(device.copy(globalBrightness = safeLevel))
        return dispatchDeviceCommand(
            device, user, "SET_BRIGHTNESS", "PUT", "/api/v1/display/brightness",
            JSONObject().put("brightness", safeLevel)
        )
    }

    suspend fun updateDevicePower(device: DeviceEntity, powerOn: Boolean, user: UserEntity): Esp32CommandResult {
        deviceDao.update(device.copy(displayPowerOn = powerOn))
        return dispatchDeviceCommand(
            device, user, "SET_POWER", "PUT", "/api/v1/display/power",
            JSONObject().put("power_on", powerOn)
        )
    }

    suspend fun updateDeviceHardwarePins(device: DeviceEntity, totalModules: Int, dataPin: Int, clkPin: Int, csPin: Int, user: UserEntity): Result<Unit> {
        if (!RbacPermissions.canConfigureHardwarePins(UserRole.fromCode(user.roleCode))) {
            return Result.failure(SecurityException("Only Administrators can modify ESP32 GPIO pins."))
        }
        val err = ZoneValidator.validateGpioPins(dataPin, clkPin, csPin)
        if (err != null) return Result.failure(IllegalArgumentException(err))
        if (totalModules < 4) return Result.failure(IllegalArgumentException("Module count must be at least 4."))
        deviceDao.update(device.copy(totalModules = totalModules, dataPin = dataPin, clkPin = clkPin, csPin = csPin))
        appendAudit(device.organizationId, user, "HARDWARE_PINS_UPDATED", "success", device.id, device.name, newValue = "Modules=$totalModules DATA=$dataPin CLK=$clkPin CS=$csPin")
        return Result.success(Unit)
    }

    suspend fun updateDeviceTimeConfig(device: DeviceEntity, timezone: String, use24h: Boolean, dateFormat: String, user: UserEntity): Esp32CommandResult {
        deviceDao.update(device.copy(timezone = timezone, use24hClock = use24h, dateFormat = dateFormat))
        val res = dispatchDeviceCommand(
            device, user, "SYNC_TIME", "POST", "/api/v1/sync/time",
            JSONObject().put("timezone", timezone).put("use_24h", use24h).put("date_format", dateFormat)
        )
        if (res.success) {
            deviceDao.update(device.copy(timezone = timezone, use24hClock = use24h, dateFormat = dateFormat, lastTimeSyncMs = System.currentTimeMillis()))
        }
        return res
    }

    suspend fun logFirmwareCheck(device: DeviceEntity, user: UserEntity, message: String, status: String) {
        firmwareDao.insert(
            FirmwareHistoryEntity(
                id = UUID.randomUUID().toString(),
                organizationId = device.organizationId,
                deviceId = device.id,
                fromVersion = device.firmwareVersion,
                toVersion = "N/A",
                status = status,
                message = message
            )
        )
        appendAudit(device.organizationId, user, "FIRMWARE_CHECK", if (status == "failed") "failure" else "pending", device.id, device.name, newValue = message)
    }

    // --- Notifications ---
    suspend fun markAllNotificationsRead(orgId: String) = notificationDao.markAllRead(orgId)

    private suspend fun notify(orgId: String, eventType: String, title: String, body: String, severity: String) {
        notificationDao.insert(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                eventType = eventType,
                title = title,
                body = body,
                severity = severity
            )
        )
    }

    private suspend fun appendAudit(
        orgId: String,
        user: UserEntity,
        eventType: String,
        result: String,
        deviceId: String? = null,
        deviceName: String? = null,
        currencyCode: String? = null,
        previousValue: String? = null,
        newValue: String? = null,
        commandRef: String? = null,
        failureReason: String? = null
    ) {
        appendAudit(orgId, user.id, user.fullName, eventType, result, deviceId, deviceName, currencyCode, previousValue, newValue, commandRef, failureReason)
    }

    private suspend fun appendAudit(
        orgId: String,
        userId: String?,
        userName: String,
        eventType: String,
        result: String,
        deviceId: String? = null,
        deviceName: String? = null,
        currencyCode: String? = null,
        previousValue: String? = null,
        newValue: String? = null,
        commandRef: String? = null,
        failureReason: String? = null
    ) {
        auditDao.append(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                organizationId = orgId,
                userId = userId,
                userName = userName,
                deviceId = deviceId,
                deviceName = deviceName,
                eventType = eventType,
                currencyCode = currencyCode,
                previousValue = previousValue,
                newValue = newValue,
                result = result,
                commandReference = commandRef,
                failureReason = failureReason
            )
        )
    }
}
