package com.example.data.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.abrobDataStore: DataStore<Preferences> by preferencesDataStore(name = "abrob_prefs")

data class AppPreferences(
    val activeUserId: String? = null,
    val activeOrgId: String? = null,
    val rememberLogin: Boolean = true,
    val biometricEnabled: Boolean = false,
    val themeMode: String = "system",
    val languageCode: String = "en",
    val simulatorModeEnabled: Boolean = false,
    val selectedDeviceId: String? = null,
    val notifyDeviceOffline: Boolean = true,
    val notifyRatesUpdated: Boolean = true,
    val notifyRatesFailed: Boolean = true,
    val notifyRatesStale: Boolean = true,
    val notifyConfigResult: Boolean = true,
    val notifyFirmware: Boolean = true,
    val notifySecurity: Boolean = true
)

class PreferencesManager(private val context: Context) {
    private object Keys {
        val ACTIVE_USER_ID = stringPreferencesKey("active_user_id")
        val ACTIVE_ORG_ID = stringPreferencesKey("active_org_id")
        val REMEMBER_LOGIN = booleanPreferencesKey("remember_login")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val SIMULATOR_MODE = booleanPreferencesKey("simulator_mode")
        val SELECTED_DEVICE_ID = stringPreferencesKey("selected_device_id")
        val NOTIFY_OFFLINE = booleanPreferencesKey("notify_offline")
        val NOTIFY_RATES_UPDATED = booleanPreferencesKey("notify_rates_updated")
        val NOTIFY_RATES_FAILED = booleanPreferencesKey("notify_rates_failed")
        val NOTIFY_RATES_STALE = booleanPreferencesKey("notify_rates_stale")
        val NOTIFY_CONFIG = booleanPreferencesKey("notify_config")
        val NOTIFY_FIRMWARE = booleanPreferencesKey("notify_firmware")
        val NOTIFY_SECURITY = booleanPreferencesKey("notify_security")
    }

    val preferences: Flow<AppPreferences> = context.abrobDataStore.data.map { p ->
        AppPreferences(
            activeUserId = p[Keys.ACTIVE_USER_ID],
            activeOrgId = p[Keys.ACTIVE_ORG_ID],
            rememberLogin = p[Keys.REMEMBER_LOGIN] ?: true,
            biometricEnabled = p[Keys.BIOMETRIC_ENABLED] ?: false,
            themeMode = p[Keys.THEME_MODE] ?: "system",
            languageCode = p[Keys.LANGUAGE_CODE] ?: "en",
            simulatorModeEnabled = p[Keys.SIMULATOR_MODE] ?: false,
            selectedDeviceId = p[Keys.SELECTED_DEVICE_ID],
            notifyDeviceOffline = p[Keys.NOTIFY_OFFLINE] ?: true,
            notifyRatesUpdated = p[Keys.NOTIFY_RATES_UPDATED] ?: true,
            notifyRatesFailed = p[Keys.NOTIFY_RATES_FAILED] ?: true,
            notifyRatesStale = p[Keys.NOTIFY_RATES_STALE] ?: true,
            notifyConfigResult = p[Keys.NOTIFY_CONFIG] ?: true,
            notifyFirmware = p[Keys.NOTIFY_FIRMWARE] ?: true,
            notifySecurity = p[Keys.NOTIFY_SECURITY] ?: true
        )
    }

    suspend fun setSession(userId: String, orgId: String, remember: Boolean) {
        context.abrobDataStore.edit { p ->
            p[Keys.ACTIVE_USER_ID] = userId
            p[Keys.ACTIVE_ORG_ID] = orgId
            p[Keys.REMEMBER_LOGIN] = remember
        }
    }

    suspend fun clearSession() {
        context.abrobDataStore.edit { p ->
            p.remove(Keys.ACTIVE_USER_ID)
            p.remove(Keys.ACTIVE_ORG_ID)
            p.remove(Keys.SELECTED_DEVICE_ID)
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.abrobDataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setLanguage(code: String) {
        context.abrobDataStore.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.abrobDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setSimulatorMode(enabled: Boolean) {
        context.abrobDataStore.edit {
            it[Keys.SIMULATOR_MODE] = enabled
            it.remove(Keys.SELECTED_DEVICE_ID)
        }
    }

    suspend fun setSelectedDevice(deviceId: String?) {
        context.abrobDataStore.edit {
            if (deviceId == null) it.remove(Keys.SELECTED_DEVICE_ID)
            else it[Keys.SELECTED_DEVICE_ID] = deviceId
        }
    }

    suspend fun updateNotificationPref(keyName: String, enabled: Boolean) {
        val key = when (keyName) {
            "offline" -> Keys.NOTIFY_OFFLINE
            "rates_updated" -> Keys.NOTIFY_RATES_UPDATED
            "rates_failed" -> Keys.NOTIFY_RATES_FAILED
            "rates_stale" -> Keys.NOTIFY_RATES_STALE
            "config" -> Keys.NOTIFY_CONFIG
            "firmware" -> Keys.NOTIFY_FIRMWARE
            "security" -> Keys.NOTIFY_SECURITY
            else -> return
        }
        context.abrobDataStore.edit { it[key] = enabled }
    }
}
