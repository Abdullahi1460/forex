package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "organizations")
data class OrganizationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val contactEmail: String = "",
    val contactPhone: String = "",
    val country: String = "Nigeria",
    val baseCurrency: String = "NGN",
    val defaultTimezone: String = "Africa/Lagos",
    val defaultProviderUrl: String = "https://raw.githubusercontent.com/bukunmialuko/cbn-rates/main/data/latest.json",
    val defaultProviderAdapter: String = "cbn_github_json",
    val updateIntervalMinutes: Int = 30,
    val operatingMode: String = "automatic",
    val globalMarginType: String = "fixed",
    val globalBuyMargin: Double = 0.0,
    val globalSellMargin: Double = 0.0,
    val globalRounding: Double = 0.5,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "users",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val fullName: String,
    val email: String,
    val phoneNumber: String = "",
    val country: String = "Nigeria",
    val roleCode: String = "org_owner",
    val passwordHash: String = "", // PBKDF2-SHA256 salted hash for local workspace accounts only
    val isEmailVerified: Boolean = false,
    val isLocalAccount: Boolean = true,
    val status: String = "active",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "currencies",
    primaryKeys = ["organizationId", "code"]
)
data class CurrencyEntity(
    val organizationId: String,
    val code: String,
    val name: String,
    val symbol: String,
    val countryCode: String,
    val isEnabled: Boolean = true,
    val sortOrder: Int = 0,
    val decimalPlaces: Int = 1,
    val buyMarginType: String? = null,
    val buyMarginValue: Double? = null,
    val sellMarginType: String? = null,
    val sellMarginValue: Double? = null
)

@Entity(
    tableName = "exchange_rates",
    primaryKeys = ["organizationId", "baseCurrency", "currencyCode", "isDraft", "isSimulator"]
)
data class ExchangeRateEntity(
    val organizationId: String,
    val baseCurrency: String,
    val currencyCode: String,
    val buyRate: Double,
    val sellRate: Double,
    val referenceBuy: Double? = null,
    val referenceSell: Double? = null,
    val previousBuy: Double? = null,
    val previousSell: Double? = null,
    val mode: String,
    val sourceName: String,
    val sourceTimestampText: String? = null,
    val sourceTimestampMs: Long? = null,
    val syncedTimestampMs: Long? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isManual: Boolean = false,
    val isDraft: Boolean = false,
    val isSimulator: Boolean = false
)

@Entity(
    tableName = "exchange_rate_history",
    indices = [Index(value = ["organizationId", "currencyCode", "recordedAtMs"])]
)
data class ExchangeRateHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val organizationId: String,
    val baseCurrency: String,
    val currencyCode: String,
    val buyRate: Double,
    val sellRate: Double,
    val mode: String,
    val sourceName: String,
    val isSimulator: Boolean = false,
    val recordedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "devices",
    indices = [Index(value = ["organizationId", "isSimulator"])]
)
data class DeviceEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val deviceUid: String,
    val name: String,
    val hardwareModel: String = "FXDB-ESP32-FC16",
    val serialNumber: String? = null,
    val macAddress: String? = null,
    val localIp: String? = null,
    val firmwareVersion: String? = null,
    val hardwareRevision: String? = null,
    val groupName: String = "Main Floor",
    val locationLabel: String = "",
    val totalModules: Int = 24,
    val dataPin: Int = 23,
    val clkPin: Int = 18,
    val csPin: Int = 5,
    val operatingMode: String = "automatic",
    val connectionStatus: String = "offline",
    val wifiRssi: Int? = null,
    val uptimeSeconds: Long? = null,
    val freeHeapBytes: Long? = null,
    val globalBrightness: Int = 6,
    val dayBrightness: Int = 10,
    val nightBrightness: Int = 2,
    val scheduleEnabled: Boolean = false,
    val autoBrightnessEnabled: Boolean = false,
    val displayPowerOn: Boolean = true,
    val timezone: String = "Africa/Lagos",
    val use24hClock: Boolean = true,
    val dateFormat: String = "DD MMM YYYY",
    val scrollMode: Boolean = false,
    val scrollSpeed: Int = 40,
    val supportsOta: Boolean = true,
    val supportsRtc: Boolean = false,
    val supportsLightSensor: Boolean = false,
    val supportsBatteryMonitor: Boolean = false,
    val supportsZoneBrightness: Boolean = false,
    val lastHeartbeatMs: Long? = null,
    val lastSyncMs: Long? = null,
    val lastTimeSyncMs: Long? = null,
    val configurationVersion: Int = 1,
    val isSimulator: Boolean = false,
    val registeredAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "display_zones",
    indices = [Index(value = ["deviceId", "zoneIndex"], unique = true)]
)
data class DisplayZoneEntity(
    @PrimaryKey val id: String,
    val deviceId: String,
    val zoneIndex: Int,
    val zoneKind: String = "currency_rate", // currency_rate | date | time | header
    val currencyCode: String? = null,
    val rateType: String? = null, // buy | sell
    val startModule: Int,
    val endModule: Int,
    val rotation: Int = 0, // 0 or 180
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val brightness: Int? = null,
    val decimalPlaces: Int = 1,
    val alignment: String = "center", // left | center | right
    val showSymbol: Boolean = false,
    val thousandsSeparator: Boolean = false,
    val leadingZeros: Boolean = false,
    val isEnabled: Boolean = true
)

@Entity(
    tableName = "device_commands",
    indices = [Index(value = ["commandId"], unique = true)]
)
data class DeviceCommandEntity(
    @PrimaryKey val commandId: String,
    val organizationId: String,
    val deviceId: String,
    val commandType: String,
    val payloadJson: String,
    val status: String = "queued", // queued | sent | acked | failed | expired
    val retryCount: Int = 0,
    val maxRetries: Int = 3,
    val responseMessage: String? = null,
    val expiresAtMs: Long,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["organizationId", "createdAtMs"])]
)
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val userId: String?,
    val userName: String,
    val deviceId: String?,
    val deviceName: String?,
    val eventType: String,
    val currencyCode: String? = null,
    val previousValue: String? = null,
    val newValue: String? = null,
    val result: String, // success | failure | pending
    val commandReference: String? = null,
    val failureReason: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "notifications",
    indices = [Index(value = ["organizationId", "createdAtMs"])]
)
data class NotificationEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val eventType: String,
    val title: String,
    val body: String,
    val severity: String = "info", // info | warning | error | success
    val isRead: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "firmware_history")
data class FirmwareHistoryEntity(
    @PrimaryKey val id: String,
    val organizationId: String,
    val deviceId: String,
    val fromVersion: String?,
    val toVersion: String,
    val status: String,
    val message: String,
    val startedAtMs: Long = System.currentTimeMillis()
)
