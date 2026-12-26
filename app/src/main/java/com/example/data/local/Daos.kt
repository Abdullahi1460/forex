package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface OrganizationDao {
    @Query("SELECT * FROM organizations ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<OrganizationEntity>>

    @Query("SELECT * FROM organizations WHERE id = :orgId LIMIT 1")
    fun observeById(orgId: String): Flow<OrganizationEntity?>

    @Query("SELECT * FROM organizations WHERE id = :orgId LIMIT 1")
    suspend fun getById(orgId: String): OrganizationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(org: OrganizationEntity)
}

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE organizationId = :orgId ORDER BY createdAt ASC")
    fun observeMembers(orgId: String): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE email = :email LIMIT 1")
    suspend fun getByEmail(email: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): UserEntity?

    @Query("SELECT COUNT(*) FROM users")
    suspend fun countAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(user: UserEntity)

    @Query("DELETE FROM users WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CurrencyDao {
    @Query("SELECT * FROM currencies WHERE organizationId = :orgId ORDER BY sortOrder ASC")
    fun observeCurrencies(orgId: String): Flow<List<CurrencyEntity>>

    @Query("SELECT * FROM currencies WHERE organizationId = :orgId ORDER BY sortOrder ASC")
    suspend fun getCurrencies(orgId: String): List<CurrencyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CurrencyEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CurrencyEntity)

    @Query("DELETE FROM currencies WHERE organizationId = :orgId AND code = :code")
    suspend fun delete(orgId: String, code: String)
}

@Dao
interface ExchangeRateDao {
    @Query(
        "SELECT * FROM exchange_rates WHERE organizationId = :orgId AND baseCurrency = :base " +
            "AND isDraft = :isDraft AND isSimulator = :isSimulator ORDER BY currencyCode ASC"
    )
    fun observeRates(
        orgId: String,
        base: String,
        isDraft: Boolean,
        isSimulator: Boolean
    ): Flow<List<ExchangeRateEntity>>

    @Query(
        "SELECT * FROM exchange_rates WHERE organizationId = :orgId AND baseCurrency = :base " +
            "AND isDraft = 0 AND isSimulator = :isSimulator"
    )
    suspend fun getPublishedRates(
        orgId: String,
        base: String,
        isSimulator: Boolean
    ): List<ExchangeRateEntity>

    @Query(
        "SELECT * FROM exchange_rates WHERE organizationId = :orgId AND baseCurrency = :base " +
            "AND currencyCode = :code AND isDraft = 0 AND isSimulator = :isSimulator LIMIT 1"
    )
    suspend fun getRate(
        orgId: String,
        base: String,
        code: String,
        isSimulator: Boolean
    ): ExchangeRateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rate: ExchangeRateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rates: List<ExchangeRateEntity>)

    @Query(
        "DELETE FROM exchange_rates WHERE organizationId = :orgId AND baseCurrency = :base " +
            "AND isDraft = 1 AND isSimulator = :isSimulator"
    )
    suspend fun clearDrafts(orgId: String, base: String, isSimulator: Boolean)

    @Query(
        "SELECT * FROM exchange_rate_history WHERE organizationId = :orgId AND currencyCode = :code " +
            "AND isSimulator = :isSimulator ORDER BY recordedAtMs ASC LIMIT 120"
    )
    fun observeHistory(
        orgId: String,
        code: String,
        isSimulator: Boolean
    ): Flow<List<ExchangeRateHistoryEntity>>

    @Insert
    suspend fun insertHistory(entry: ExchangeRateHistoryEntity)
}

@Dao
interface DeviceDao {
    @Query(
        "SELECT * FROM devices WHERE organizationId = :orgId AND isSimulator = :isSimulator " +
            "ORDER BY registeredAtMs DESC"
    )
    fun observeDevices(orgId: String, isSimulator: Boolean): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE id = :deviceId LIMIT 1")
    fun observeDevice(deviceId: String): Flow<DeviceEntity?>

    @Query("SELECT * FROM devices WHERE id = :deviceId LIMIT 1")
    suspend fun getDevice(deviceId: String): DeviceEntity?

    @Query("SELECT * FROM devices WHERE organizationId = :orgId AND isSimulator = :isSimulator")
    suspend fun getDevices(orgId: String, isSimulator: Boolean): List<DeviceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: DeviceEntity)

    @Update
    suspend fun update(device: DeviceEntity)

    @Query("DELETE FROM devices WHERE id = :deviceId")
    suspend fun deleteById(deviceId: String)

    @Query("SELECT * FROM display_zones WHERE deviceId = :deviceId ORDER BY zoneIndex ASC")
    fun observeZones(deviceId: String): Flow<List<DisplayZoneEntity>>

    @Query("SELECT * FROM display_zones WHERE deviceId = :deviceId ORDER BY zoneIndex ASC")
    suspend fun getZones(deviceId: String): List<DisplayZoneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertZones(zones: List<DisplayZoneEntity>)

    @Query("DELETE FROM display_zones WHERE deviceId = :deviceId")
    suspend fun deleteZonesForDevice(deviceId: String)
}

@Dao
interface CommandDao {
    @Query("SELECT * FROM device_commands WHERE organizationId = :orgId ORDER BY createdAtMs DESC LIMIT 100")
    fun observeCommands(orgId: String): Flow<List<DeviceCommandEntity>>

    @Query("SELECT * FROM device_commands WHERE deviceId = :deviceId ORDER BY createdAtMs DESC LIMIT 50")
    fun observeCommandsForDevice(deviceId: String): Flow<List<DeviceCommandEntity>>

    @Query("SELECT * FROM device_commands WHERE deviceId = :deviceId AND status = 'queued' ORDER BY createdAtMs ASC")
    suspend fun getQueuedForDevice(deviceId: String): List<DeviceCommandEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreDuplicate(cmd: DeviceCommandEntity): Long

    @Update
    suspend fun update(cmd: DeviceCommandEntity)
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs WHERE organizationId = :orgId ORDER BY createdAtMs DESC LIMIT 500")
    fun observeLogs(orgId: String): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE organizationId = :orgId ORDER BY createdAtMs DESC")
    suspend fun getAllForOrg(orgId: String): List<AuditLogEntity>

    // Append-only: no update or delete methods exposed for audit trail immutability.
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun append(log: AuditLogEntity)
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications WHERE organizationId = :orgId ORDER BY createdAtMs DESC LIMIT 100")
    fun observeAll(orgId: String): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE organizationId = :orgId AND isRead = 0")
    fun observeUnreadCount(orgId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: NotificationEntity)

    @Query("UPDATE notifications SET isRead = 1 WHERE organizationId = :orgId")
    suspend fun markAllRead(orgId: String)

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: String)
}

@Dao
interface FirmwareDao {
    @Query("SELECT * FROM firmware_history WHERE organizationId = :orgId AND deviceId = :deviceId ORDER BY startedAtMs DESC")
    fun observeHistory(orgId: String, deviceId: String): Flow<List<FirmwareHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: FirmwareHistoryEntity)
}
