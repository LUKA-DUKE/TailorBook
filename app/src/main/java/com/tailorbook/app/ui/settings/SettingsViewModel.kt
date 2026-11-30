package com.tailorbook.app.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tailorbook.app.R
import com.tailorbook.app.data.AppSettings
import com.tailorbook.app.data.ImageStore
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.data.ThemeMode
import com.tailorbook.app.data.backup.BackupManager
import com.tailorbook.app.data.backup.BackupZip
import com.tailorbook.app.domain.MeasureUnit
import com.tailorbook.app.domain.PhoneValidator
import com.tailorbook.app.domain.PinHasher
import com.tailorbook.app.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class StorageInfo(val dbBytes: Long = 0, val photoBytes: Long = 0, val freeBytes: Long = 0)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: SettingsRepository,
    private val backup: BackupManager,
    val images: ImageStore,
) : ViewModel() {
    val settings: StateFlow<AppSettings?> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val message = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)
    val pendingRestore = MutableStateFlow<BackupZip.Verified?>(null)
    val storage = MutableStateFlow(StorageInfo())

    init { refreshStorage() }

    fun refreshStorage() {
        viewModelScope.launch(Dispatchers.IO) {
            storage.value = StorageInfo(backup.databaseBytes(), images.totalBytes(), context.filesDir.usableSpace)
        }
    }

    fun saveBusiness(name: String, owner: String, phone: String): Boolean {
        val p = if (phone.isBlank()) "" else PhoneValidator.normalize(phone) ?: return false
        viewModelScope.launch { repo.setBusinessInfo(name, owner, p); message.value = context.getString(R.string.saved) }
        return true
    }

    fun setLogo(name: String?) {
        viewModelScope.launch {
            val old = settings.value?.logoPath
            repo.setLogo(name)
            if (old != null && old != name) images.delete(old)
        }
    }

    fun setUnit(u: MeasureUnit) { viewModelScope.launch { repo.setUnit(u) } }
    fun setTheme(t: ThemeMode) { viewModelScope.launch { repo.setTheme(t) } }

    fun setReminders(enabled: Boolean) { viewModelScope.launch { repo.setReminders(enabled) } }
    fun setReminderHour(h: Int) {
        viewModelScope.launch { repo.setReminderHour(h); WorkScheduler.scheduleReminders(context, h, replace = true) }
    }

    // ---- Backup ----
    fun backupTo(uri: Uri) = runBusy {
        val r = backup.backupTo(uri)
        message.value = context.getString(R.string.backup_done, r.customers, r.orders, formatBytes(r.bytes))
    }

    fun verifyRestore(uri: Uri) = runBusy {
        try {
            pendingRestore.value = backup.verify(uri)
        } catch (e: BackupZip.CorruptBackupException) {
            message.value = context.getString(R.string.restore_damaged) + "\n" + (e.message ?: "")
        } catch (e: Exception) {
            message.value = context.getString(R.string.restore_damaged)
        }
    }

    fun applyRestore() {
        val v = pendingRestore.value ?: return
        pendingRestore.value = null
        runBusy {
            backup.applyRestore(v)
            withContext(Dispatchers.Main) { backup.restartApp() }
        }
    }

    fun setAutoBackup(enabled: Boolean) {
        viewModelScope.launch {
            repo.setAutoBackup(enabled)
            WorkScheduler.scheduleAutoBackup(context, enabled)
        }
    }

    fun setAutoBackupFolder(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            repo.setAutoBackupUri(uri.toString())
            repo.setAutoBackup(true)
            WorkScheduler.scheduleAutoBackup(context, true)
            message.value = context.getString(R.string.auto_backup_on)
        }
    }

    fun runAutoBackupNow() = runBusy {
        val uri = settings.value?.autoBackupTreeUri
        val ok = uri != null && backup.autoBackup(Uri.parse(uri))
        message.value = context.getString(if (ok) R.string.backup_done_short else R.string.notif_backup_failed_text)
    }

    // ---- Lock ----
    fun setPin(pin: String) {
        viewModelScope.launch {
            val salt = PinHasher.newSalt()
            val hash = withContext(Dispatchers.Default) { PinHasher.hash(pin, salt) }
            repo.setPin(hash, salt)
            message.value = context.getString(R.string.lock_on)
        }
    }

    fun disableLock() { viewModelScope.launch { repo.disableLock() } }
    fun setBiometric(enabled: Boolean) { viewModelScope.launch { repo.setBiometric(enabled) } }
    fun setLockTimeout(m: Int) { viewModelScope.launch { repo.setLockTimeout(m) } }

    private fun runBusy(block: suspend () -> Unit) {
        viewModelScope.launch {
            busy.value = true
            try { block() } catch (e: Exception) { message.value = e.message ?: context.getString(R.string.something_wrong) }
            finally { busy.value = false; refreshStorage() }
        }
    }

    companion object {
        fun formatBytes(b: Long): String = when {
            b >= 1L shl 30 -> "%.1f GB".format(b / (1024.0 * 1024 * 1024))
            b >= 1L shl 20 -> "%.1f MB".format(b / (1024.0 * 1024))
            else -> "%d KB".format(b / 1024)
        }
    }
}
