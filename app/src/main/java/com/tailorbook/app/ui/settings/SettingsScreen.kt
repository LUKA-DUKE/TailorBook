@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tailorbook.app.ui.settings

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tailorbook.app.BuildConfig
import com.tailorbook.app.R
import com.tailorbook.app.data.ThemeMode
import com.tailorbook.app.domain.Dates
import com.tailorbook.app.domain.MeasureUnit
import com.tailorbook.app.domain.PhoneValidator
import com.tailorbook.app.domain.PinHasher
import com.tailorbook.app.ui.components.AppTextField
import com.tailorbook.app.ui.components.BigButton
import com.tailorbook.app.ui.components.BigOutlinedButton
import com.tailorbook.app.ui.components.ConfirmDialog
import com.tailorbook.app.ui.components.KeyValue
import com.tailorbook.app.ui.components.SectionCard
import com.tailorbook.app.data.ImageStore
import com.tailorbook.app.ui.components.LocalPhoto
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.result.PickVisualMediaRequest

@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val pendingRestore by vm.pendingRestore.collectAsStateWithLifecycle()
    val storage by vm.storage.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pinDialog by remember { mutableStateOf(false) }
    var confirmBackupFirst by remember { mutableStateOf(false) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.message.value = null } }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let(vm::backupTo) }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::verifyRestore) }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(vm::setAutoBackupFolder) }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.settings)) },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        val st = s ?: return@Scaffold
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

            // ---- Business ----
            SectionCard(stringResource(R.string.business_info)) {
                var name by remember(st.businessName) { mutableStateOf(st.businessName) }
                var owner by remember(st.ownerName) { mutableStateOf(st.ownerName) }
                var phone by remember(st.ownerPhone) { mutableStateOf(if (st.ownerPhone.isBlank()) "" else PhoneValidator.display(st.ownerPhone)) }
                var phoneError by remember { mutableStateOf(false) }
                AppTextField(name, { name = it }, stringResource(R.string.business_name))
                AppTextField(owner, { owner = it }, stringResource(R.string.your_name))
                AppTextField(phone, { phone = it; phoneError = false }, stringResource(R.string.your_phone), keyboardType = KeyboardType.Phone,
                    error = if (phoneError) stringResource(R.string.err_phone) else null)
                BigButton(stringResource(R.string.save), onClick = { phoneError = !vm.saveBusiness(name, owner, phone) })
                Spacer(Modifier.height(8.dp))
                LogoPicker(vm.images, st.logoPath, st.businessName, vm::setLogo)
            }

            // ---- Preferences ----
            SectionCard(stringResource(R.string.preferences)) {
                Text(stringResource(R.string.default_unit), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeasureUnit.entries.forEach { u ->
                        FilterChip(st.defaultUnit == u, { vm.setUnit(u) }, { Text(stringResource(if (u == MeasureUnit.INCH) R.string.inches else R.string.cm)) },
                            Modifier.heightIn(min = 48.dp))
                    }
                }
                Text(stringResource(R.string.theme), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { t ->
                        val label = when (t) { ThemeMode.SYSTEM -> R.string.theme_system; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark }
                        FilterChip(st.theme == t, { vm.setTheme(t) }, { Text(stringResource(label)) }, Modifier.heightIn(min = 48.dp))
                    }
                }
            }

            // ---- Reminders ----
            SectionCard(stringResource(R.string.reminders)) {
                SwitchRow(stringResource(R.string.reminders_daily), st.remindersEnabled) { on ->
                    vm.setReminders(on)
                    if (on && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (st.remindersEnabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.reminder_time, "%02d:00".format(st.reminderHour)), Modifier.weight(1f))
                        TextButton(onClick = {
                            TimePickerDialog(context, { _, h, _ -> vm.setReminderHour(h) }, st.reminderHour, 0, true).show()
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.change)) }
                    }
                }
                Text(stringResource(R.string.battery_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // ---- Backup ----
            SectionCard(stringResource(R.string.backup_restore)) {
                Text(
                    if (st.lastBackupAt > 0) stringResource(R.string.last_backup, Dates.formatMillis(st.lastBackupAt)) else stringResource(R.string.never_backed_up),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (st.lastBackupAt == 0L || System.currentTimeMillis() - st.lastBackupAt > 14L * 86_400_000) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                BigButton(stringResource(R.string.backup_now), onClick = { createBackup.launch(BackupFileName.name()) }, enabled = !busy)
                Spacer(Modifier.height(8.dp))
                BigOutlinedButton(stringResource(R.string.restore), onClick = { confirmBackupFirst = true }, enabled = !busy)
                Spacer(Modifier.height(8.dp))
                SwitchRow(stringResource(R.string.auto_backup_weekly), st.autoBackupEnabled) { on ->
                    if (on && st.autoBackupTreeUri == null) pickFolder.launch(null) else vm.setAutoBackup(on)
                }
                if (st.autoBackupEnabled) {
                    Row {
                        TextButton(onClick = { pickFolder.launch(null) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.change_folder)) }
                        TextButton(onClick = vm::runAutoBackupNow, modifier = Modifier.heightIn(min = 48.dp), enabled = !busy) { Text(stringResource(R.string.run_now)) }
                    }
                }
                Text(stringResource(R.string.backup_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // ---- Security ----
            SectionCard(stringResource(R.string.app_lock)) {
                SwitchRow(stringResource(R.string.app_lock_pin), st.lockEnabled) { on -> if (on) pinDialog = true else vm.disableLock() }
                if (st.lockEnabled) {
                    val canBio = remember {
                        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
                    }
                    if (canBio) SwitchRow(stringResource(R.string.use_fingerprint), st.biometricEnabled, vm::setBiometric)
                    Text(stringResource(R.string.lock_after), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 2, 5, 15).forEach { m ->
                            FilterChip(st.lockTimeoutMinutes == m, { vm.setLockTimeout(m) },
                                { Text(if (m == 0) stringResource(R.string.immediately) else stringResource(R.string.n_minutes, m)) },
                                Modifier.heightIn(min = 48.dp))
                        }
                    }
                    Text(stringResource(R.string.pin_forgot_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // ---- Storage ----
            SectionCard(stringResource(R.string.storage)) {
                KeyValue(stringResource(R.string.storage_db), SettingsViewModel.formatBytes(storage.dbBytes))
                KeyValue(stringResource(R.string.storage_photos), SettingsViewModel.formatBytes(storage.photoBytes))
                KeyValue(stringResource(R.string.storage_free), SettingsViewModel.formatBytes(storage.freeBytes),
                    if (storage.freeBytes in 1 until 300L * 1024 * 1024) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified)
            }

            SectionCard(stringResource(R.string.about)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(8.dp))
                    com.tailorbook.app.ui.components.BetaBadge()
                }
                Text(stringResource(R.string.about_line, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.beta_note), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                com.tailorbook.app.ui.components.DesignerCredit()
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmBackupFirst) {
        ConfirmDialog(
            title = stringResource(R.string.restore),
            text = stringResource(R.string.restore_warning),
            confirm = stringResource(R.string.choose_file),
            onConfirm = { confirmBackupFirst = false; openBackup.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) },
            onDismiss = { confirmBackupFirst = false },
        )
    }

    pendingRestore?.let { v ->
        ConfirmDialog(
            title = stringResource(R.string.restore_confirm_title),
            text = stringResource(R.string.restore_confirm_text, Dates.formatMillis(v.meta.createdAtMillis), v.meta.customerCount, v.meta.orderCount, v.photoCount),
            confirm = stringResource(R.string.restore_now),
            onConfirm = vm::applyRestore,
            onDismiss = { vm.pendingRestore.value = null },
        )
    }

    if (pinDialog) PinSetupDialog(onDismiss = { pinDialog = false }, onSet = { pinDialog = false; vm.setPin(it) })
}

private object BackupFileName {
    fun name(): String = "TailorBook-backup-" + java.time.LocalDate.now() + ".zip"
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LogoPicker(images: ImageStore, logo: String?, businessName: String, onLogo: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { scope.launch { images.import(it, maxEdge = 256, maxBytes = 60 * 1024)?.let(onLogo) } }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        LocalPhoto(images, logo, 56.dp, businessName.ifBlank { "TB" })
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(stringResource(R.string.logo), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.logo_hint), style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.choose)) }
        if (logo != null) TextButton(onClick = { onLogo(null) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.remove)) }
    }
}

@Composable
private fun PinSetupDialog(onDismiss: () -> Unit, onSet: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val mismatch = confirm.length == 4 && confirm != pin
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_pin)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(4) }, label = { Text(stringResource(R.string.new_pin)) },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                OutlinedTextField(confirm, { confirm = it.filter(Char::isDigit).take(4) }, label = { Text(stringResource(R.string.confirm_pin)) },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(), isError = mismatch,
                    supportingText = { if (mismatch) Text(stringResource(R.string.pin_mismatch)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                Text(stringResource(R.string.pin_forgot_hint), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSet(pin) }, enabled = PinHasher.isValidPin(pin) && pin == confirm) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
