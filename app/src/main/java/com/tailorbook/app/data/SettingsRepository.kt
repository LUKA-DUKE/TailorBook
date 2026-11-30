package com.tailorbook.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tailorbook.app.domain.MeasureUnit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val setupDone: Boolean = false,
    val businessName: String = "",
    val ownerName: String = "",
    val ownerPhone: String = "",
    val logoPath: String? = null,
    val defaultUnit: MeasureUnit = MeasureUnit.INCH,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val remindersEnabled: Boolean = true,
    val reminderHour: Int = 8,
    val autoBackupEnabled: Boolean = false,
    val autoBackupTreeUri: String? = null,
    val lastBackupAt: Long = 0L,
    val lockEnabled: Boolean = false,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val biometricEnabled: Boolean = false,
    val lockTimeoutMinutes: Int = 2,
    val batteryGuideShown: Boolean = false,
    val nextReceiptNo: Long = 1L,
)

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private object K {
        val setupDone = booleanPreferencesKey("setup_done")
        val businessName = stringPreferencesKey("business_name")
        val ownerName = stringPreferencesKey("owner_name")
        val ownerPhone = stringPreferencesKey("owner_phone")
        val logoPath = stringPreferencesKey("logo_path")
        val unit = stringPreferencesKey("unit")
        val theme = stringPreferencesKey("theme")
        val reminders = booleanPreferencesKey("reminders")
        val reminderHour = intPreferencesKey("reminder_hour")
        val autoBackup = booleanPreferencesKey("auto_backup")
        val autoBackupUri = stringPreferencesKey("auto_backup_uri")
        val lastBackup = longPreferencesKey("last_backup")
        val lockEnabled = booleanPreferencesKey("lock_enabled")
        val pinHash = stringPreferencesKey("pin_hash")
        val pinSalt = stringPreferencesKey("pin_salt")
        val biometric = booleanPreferencesKey("biometric")
        val lockTimeout = intPreferencesKey("lock_timeout")
        val batteryGuide = booleanPreferencesKey("battery_guide")
        val receiptNo = longPreferencesKey("receipt_no")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            setupDone = p[K.setupDone] ?: false,
            businessName = p[K.businessName] ?: "",
            ownerName = p[K.ownerName] ?: "",
            ownerPhone = p[K.ownerPhone] ?: "",
            logoPath = p[K.logoPath],
            defaultUnit = runCatching { MeasureUnit.valueOf(p[K.unit] ?: "INCH") }.getOrDefault(MeasureUnit.INCH),
            theme = runCatching { ThemeMode.valueOf(p[K.theme] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            remindersEnabled = p[K.reminders] ?: true,
            reminderHour = p[K.reminderHour] ?: 8,
            autoBackupEnabled = p[K.autoBackup] ?: false,
            autoBackupTreeUri = p[K.autoBackupUri],
            lastBackupAt = p[K.lastBackup] ?: 0L,
            lockEnabled = p[K.lockEnabled] ?: false,
            pinHash = p[K.pinHash],
            pinSalt = p[K.pinSalt],
            biometricEnabled = p[K.biometric] ?: false,
            lockTimeoutMinutes = p[K.lockTimeout] ?: 2,
            batteryGuideShown = p[K.batteryGuide] ?: false,
            nextReceiptNo = p[K.receiptNo] ?: 1L,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun completeSetup(business: String, owner: String, phone: String, unit: MeasureUnit) {
        context.dataStore.edit {
            it[K.businessName] = business.trim()
            it[K.ownerName] = owner.trim()
            it[K.ownerPhone] = phone
            it[K.unit] = unit.name
            it[K.setupDone] = true
        }
    }

    suspend fun setBusinessInfo(business: String, owner: String, phone: String) =
        context.dataStore.edit {
            it[K.businessName] = business.trim(); it[K.ownerName] = owner.trim(); it[K.ownerPhone] = phone
        }

    suspend fun setLogo(path: String?) = context.dataStore.edit {
        if (path == null) it.remove(K.logoPath) else it[K.logoPath] = path
    }

    suspend fun setUnit(unit: MeasureUnit) = context.dataStore.edit { it[K.unit] = unit.name }
    suspend fun setTheme(t: ThemeMode) = context.dataStore.edit { it[K.theme] = t.name }
    suspend fun setReminders(enabled: Boolean) = context.dataStore.edit { it[K.reminders] = enabled }
    suspend fun setReminderHour(h: Int) = context.dataStore.edit { it[K.reminderHour] = h.coerceIn(0, 23) }
    suspend fun setAutoBackup(enabled: Boolean) = context.dataStore.edit { it[K.autoBackup] = enabled }
    suspend fun setAutoBackupUri(uri: String?) = context.dataStore.edit {
        if (uri == null) it.remove(K.autoBackupUri) else it[K.autoBackupUri] = uri
    }
    suspend fun setLastBackup(millis: Long) = context.dataStore.edit { it[K.lastBackup] = millis }
    suspend fun setBatteryGuideShown() = context.dataStore.edit { it[K.batteryGuide] = true }

    suspend fun setPin(hash: String, salt: String) = context.dataStore.edit {
        it[K.pinHash] = hash; it[K.pinSalt] = salt; it[K.lockEnabled] = true
    }

    suspend fun disableLock() = context.dataStore.edit {
        it.remove(K.pinHash); it.remove(K.pinSalt); it[K.lockEnabled] = false; it[K.biometric] = false
    }

    suspend fun setBiometric(enabled: Boolean) = context.dataStore.edit { it[K.biometric] = enabled }
    suspend fun setLockTimeout(minutes: Int) = context.dataStore.edit { it[K.lockTimeout] = minutes }

    /** Atomically takes the next receipt number. */
    suspend fun takeReceiptNo(): Long {
        var taken = 1L
        context.dataStore.edit {
            taken = it[K.receiptNo] ?: 1L
            it[K.receiptNo] = taken + 1
        }
        return taken
    }
}
