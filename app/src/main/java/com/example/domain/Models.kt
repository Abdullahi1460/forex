package com.example.domain

import kotlin.math.abs
import kotlin.math.roundToLong

enum class UserRole(val code: String, val label: String, val rank: Int) {
    SUPER_ADMIN("super_admin", "Super Administrator", 5),
    ORG_OWNER("org_owner", "Organization Owner", 4),
    ADMIN("admin", "Administrator", 3),
    OPERATOR("operator", "Operator", 2),
    VIEWER("viewer", "Viewer", 1);

    companion object {
        fun fromCode(code: String): UserRole = entries.firstOrNull { it.code == code } ?: VIEWER
    }
}

object RbacPermissions {
    fun canEditRates(role: UserRole): Boolean = role.rank >= UserRole.OPERATOR.rank
    fun canSyncDevices(role: UserRole): Boolean = role.rank >= UserRole.OPERATOR.rank
    fun canManageDevices(role: UserRole): Boolean = role.rank >= UserRole.ADMIN.rank
    fun canManageCurrencies(role: UserRole): Boolean = role.rank >= UserRole.ADMIN.rank
    fun canConfigureHardwarePins(role: UserRole): Boolean = role.rank >= UserRole.ADMIN.rank
    fun canFactoryReset(role: UserRole): Boolean = role.rank >= UserRole.ADMIN.rank
    fun canManageMembers(role: UserRole): Boolean = role.rank >= UserRole.ORG_OWNER.rank
    fun canManageOrgSettings(role: UserRole): Boolean = role.rank >= UserRole.ORG_OWNER.rank
    fun canManageFirmware(role: UserRole): Boolean = role.rank >= UserRole.SUPER_ADMIN.rank
}

enum class OperatingMode(val code: String, val label: String) {
    AUTOMATIC("automatic", "Automatic"),
    MANUAL("manual", "Manual"),
    HYBRID("hybrid", "Hybrid");

    companion object {
        fun fromCode(code: String): OperatingMode = entries.firstOrNull { it.code == code } ?: AUTOMATIC
    }
}

enum class ConnectionStatus(val code: String, val label: String) {
    ONLINE_LOCAL("online_local", "Local Wi-Fi"),
    ONLINE_CLOUD("online_cloud", "Cloud Connected"),
    OFFLINE("offline", "Offline"),
    SUSPENDED("suspended", "Suspended");

    val isOnline: Boolean get() = this == ONLINE_LOCAL || this == ONLINE_CLOUD

    companion object {
        fun fromCode(code: String): ConnectionStatus = entries.firstOrNull { it.code == code } ?: OFFLINE
    }
}

enum class ThemeMode(val code: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromCode(code: String): ThemeMode = entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

enum class AppLanguage(val code: String, val label: String, val ready: Boolean) {
    EN("en", "English", true),
    HA("ha", "Hausa (Prepared)", false),
    FR("fr", "Français (Prepared)", false),
    AR("ar", "العربية (Prepared)", false);

    companion object {
        fun fromCode(code: String): AppLanguage = entries.firstOrNull { it.code == code } ?: EN
    }
}

enum class ProviderAdapterType(val code: String, val label: String) {
    CBN_GITHUB_JSON("cbn_github_json", "Third-Party CBN GitHub Feed"),
    STANDARD_NESTED_RATES("standard_nested_rates", "Standard Nested JSON ({rates:{CODE:{buy,sell}}})"),
    FLAT_CURRENCY_MAP("flat_currency_map", "Flat Currency Map");

    companion object {
        fun fromCode(code: String): ProviderAdapterType = entries.firstOrNull { it.code == code } ?: CBN_GITHUB_JSON
    }
}

enum class AdjustmentType(val code: String, val label: String) {
    FIXED("fixed", "Fixed"),
    PERCENT("percent", "Percent (%)");

    companion object {
        fun fromCode(code: String): AdjustmentType = entries.firstOrNull { it.code == code } ?: FIXED
    }
}

data class CurrencyDef(
    val code: String,
    val name: String,
    val symbol: String,
    val countryCode: String,
    val defaultEnabled: Boolean = true,
    val defaultOrder: Int = 0
)

object CurrencyCatalog {
    const val DEFAULT_BASE_CURRENCY = "NGN"
    const val DEFAULT_CBN_FEED_URL =
        "https://raw.githubusercontent.com/bukunmialuko/cbn-rates/main/data/latest.json"

    val baseCurrencies = listOf("NGN", "USD", "GBP", "EUR", "GHS", "ZAR", "AED", "XOF")

    val supportedCurrencies = listOf(
        CurrencyDef("USD", "United States Dollar", "$", "US", true, 0),
        CurrencyDef("GBP", "British Pound Sterling", "£", "GB", true, 1),
        CurrencyDef("EUR", "Euro", "€", "EU", true, 2),
        CurrencyDef("CAD", "Canadian Dollar", "C$", "CA", true, 3),
        CurrencyDef("JPY", "Japanese Yen", "¥", "JP", true, 4),
        CurrencyDef("SAR", "Saudi Riyal", "﷼", "SA", true, 5),
        CurrencyDef("CHF", "Swiss Franc", "CHF", "CH", true, 6),
        CurrencyDef("CNY", "Chinese Yuan", "¥", "CN", true, 7),
        CurrencyDef("ZAR", "South African Rand", "R", "ZA", true, 8),
        CurrencyDef("GHS", "Ghanaian Cedi", "₵", "GH", true, 9),
        CurrencyDef("AED", "UAE Dirham", "د.إ", "AE", false, 10),
        CurrencyDef("AUD", "Australian Dollar", "A$", "AU", false, 11),
        CurrencyDef("SGD", "Singapore Dollar", "S$", "SG", false, 12),
        CurrencyDef("XOF", "West African CFA Franc", "CFA", "SN", false, 13)
    )
}

data class CanonicalOrientation(
    val rotation: Int,
    val flipHorizontal: Boolean,
    val flipVertical: Boolean
)

/**
 * Single source of truth for MD_Parola orientation so PA_FLIP_UD and PA_FLIP_LR
 * are never double-applied when rotation == 180 is used alongside explicit flip flags.
 */
object OrientationHelper {
    fun normalize(rotation: Int, flipHorizontal: Boolean, flipVertical: Boolean): CanonicalOrientation {
        return if (rotation == 180) {
            CanonicalOrientation(rotation = 180, flipHorizontal = true, flipVertical = true)
        } else {
            if (flipHorizontal && flipVertical) {
                CanonicalOrientation(rotation = 180, flipHorizontal = true, flipVertical = true)
            } else {
                CanonicalOrientation(rotation = 0, flipHorizontal = flipHorizontal, flipVertical = flipVertical)
            }
        }
    }

    /** Exact MD_Parola flags to apply once on ESP32 firmware. */
    fun toParolaFlags(orientation: CanonicalOrientation): Pair<Boolean, Boolean> {
        val norm = normalize(orientation.rotation, orientation.flipHorizontal, orientation.flipVertical)
        return norm.flipHorizontal to norm.flipVertical
    }
}

object RateCalculator {
    fun spread(buy: Double, sell: Double): Double = sell - buy

    fun percentageSpread(buy: Double, sell: Double): Double {
        if (buy <= 0.0) return 0.0
        return ((sell - buy) / buy) * 100.0
    }

    fun applyMargin(
        referenceRate: Double,
        type: AdjustmentType,
        value: Double,
        roundingIncrement: Double = 0.5
    ): Double {
        if (referenceRate <= 0.0) return 0.0
        val raw = when (type) {
            AdjustmentType.FIXED -> referenceRate + value
            AdjustmentType.PERCENT -> referenceRate * (1.0 + value / 100.0)
        }
        val safeInc = if (roundingIncrement > 0.0) roundingIncrement else 0.01
        val rounded = (raw / safeInc).roundToLong() * safeInc
        return rounded.coerceAtLeast(0.01)
    }

    fun movementDelta(current: Double, previous: Double?): Double? {
        if (previous == null || previous <= 0.0) return null
        val diff = current - previous
        return if (abs(diff) < 0.0001) 0.0 else diff
    }

    fun formatRate(value: Double, decimalPlaces: Int = 2, thousandsSep: Boolean = true): String {
        val pattern = if (thousandsSep) "%,.${decimalPlaces.coerceIn(0, 4)}f" else "%.${decimalPlaces.coerceIn(0, 4)}f"
        return String.format(java.util.Locale.US, pattern, value)
    }

    fun freshnessLabel(updatedAtMs: Long?, nowMs: Long = System.currentTimeMillis(), maxStaleMinutes: Int = 60): Pair<String, Boolean> {
        if (updatedAtMs == null || updatedAtMs <= 0L) return "No data" to true
        val diffMin = ((nowMs - updatedAtMs).coerceAtLeast(0L) / 60_000L)
        val isStale = diffMin >= maxStaleMinutes
        val text = when {
            diffMin < 1 -> "Just now"
            diffMin < 60 -> "${diffMin}m ago"
            diffMin < 1440 -> "${diffMin / 60}h ago"
            else -> "${diffMin / 1440}d ago"
        }
        return text to isStale
    }
}

data class ZoneRange(
    val zoneIndex: Int,
    val label: String,
    val startModule: Int,
    val endModule: Int,
    val enabled: Boolean
)

object ZoneValidator {
    /**
     * Validates that enabled display zones fit within totalModules and do not overlap.
     * Returns null when valid, or a descriptive validation error message.
     */
    fun validateRanges(zones: List<ZoneRange>, totalModules: Int): String? {
        if (totalModules < 4) return "Total MAX7219 modules must be at least 4."
        val active = zones.filter { it.enabled }.sortedBy { it.startModule }
        for (z in active) {
            if (z.startModule < 0 || z.endModule < z.startModule) {
                return "Zone ${z.zoneIndex} (${z.label}) has an invalid module range (${z.startModule}–${z.endModule})."
            }
            if (z.endModule >= totalModules) {
                return "Zone ${z.zoneIndex} (${z.label}) exceeds total module count ($totalModules)."
            }
        }
        for (i in 0 until active.size - 1) {
            val a = active[i]
            val b = active[i + 1]
            if (a.endModule >= b.startModule) {
                return "Zone ${a.zoneIndex} (${a.startModule}–${a.endModule}) overlaps with Zone ${b.zoneIndex} (${b.startModule}–${b.endModule})."
            }
        }
        return null
    }

    /**
     * Rough character-fit check for FC-16 8×8 LED matrices (~1.35 condensed digits per 8px module).
     */
    fun checkTextFit(formattedText: String, moduleCount: Int): Boolean {
        val maxChars = (moduleCount * 1.6).toInt().coerceAtLeast(1)
        return formattedText.replace(",", "").length <= maxChars + 1
    }

    fun validateGpioPins(dataPin: Int, clkPin: Int, csPin: Int): String? {
        val pins = listOf(dataPin, clkPin, csPin)
        if (pins.any { it < 0 || it > 39 }) return "ESP32 GPIO pins must be between 0 and 39."
        if (pins.toSet().size != 3) return "DATA, CLK, and CS pins must be distinct GPIOs."
        val inputOnly = setOf(34, 35, 36, 39)
        if (pins.any { it in inputOnly }) return "GPIOs 34–39 are input-only on ESP32 and cannot drive MAX7219 outputs."
        return null
    }
}
