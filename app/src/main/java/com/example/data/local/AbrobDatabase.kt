package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        OrganizationEntity::class,
        UserEntity::class,
        CurrencyEntity::class,
        ExchangeRateEntity::class,
        ExchangeRateHistoryEntity::class,
        DeviceEntity::class,
        DisplayZoneEntity::class,
        DeviceCommandEntity::class,
        AuditLogEntity::class,
        NotificationEntity::class,
        FirmwareHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AbrobDatabase : RoomDatabase() {
    abstract fun organizationDao(): OrganizationDao
    abstract fun userDao(): UserDao
    abstract fun currencyDao(): CurrencyDao
    abstract fun exchangeRateDao(): ExchangeRateDao
    abstract fun deviceDao(): DeviceDao
    abstract fun commandDao(): CommandDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun notificationDao(): NotificationDao
    abstract fun firmwareDao(): FirmwareDao

    companion object {
        @Volatile
        private var INSTANCE: AbrobDatabase? = null

        fun getInstance(context: Context): AbrobDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AbrobDatabase::class.java,
                    "abrob_forex_db"
                )
                    .fallbackToDestructiveMigration(false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
