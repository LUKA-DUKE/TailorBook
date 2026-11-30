package com.tailorbook.app.ui.lock

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tailorbook.app.R
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.domain.PinHasher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Activity-scoped lock state. The PIN and fingerprint never leave the phone. */
@HiltViewModel
class LockViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    /** null = not decided yet (first frame), so the home screen never flashes before the lock. */
    private val _locked = MutableStateFlow<Boolean?>(null)
    val locked = _locked.asStateFlow()
    private var backgroundAt = 0L
    private var firstStart = true

    /** Called from Activity.onStart. */
    fun onForeground() {
        viewModelScope.launch {
            val s = settings.current()
            if (!s.lockEnabled || s.pinHash == null) { _locked.value = false; firstStart = false; return@launch }
            val elapsed = SystemClock.elapsedRealtime() - backgroundAt
            if (firstStart || elapsed >= s.lockTimeoutMinutes * 60_000L) _locked.value = true
            firstStart = false
        }
    }

    fun onBackground() { backgroundAt = SystemClock.elapsedRealtime() }

    suspend fun checkPin(pin: String): Boolean {
        val s = settings.current()
        val ok = s.pinHash != null && s.pinSalt != null &&
            withContext(Dispatchers.Default) { PinHasher.verify(pin, s.pinSalt, s.pinHash) }
        if (ok) _locked.value = false
        return ok
    }

    fun unlockedByBiometric() { _locked.value = false }

    suspend fun biometricEnabled(): Boolean = settings.current().biometricEnabled
}

@Composable
fun LockScreen(activity: FragmentActivity, vm: LockViewModel) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableIntStateOf(0) }
    var waitUntil by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var error by remember { mutableStateOf(false) }
    var bioEnabled by remember { mutableStateOf(false) }
    val title = stringResource(R.string.unlock_title)
    val usePin = stringResource(R.string.use_pin)

    fun showBiometric() {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { vm.unlockedByBiometric() }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .setNegativeButtonText(usePin)
                .build()
        )
    }

    LaunchedEffect(Unit) {
        bioEnabled = vm.biometricEnabled() &&
            BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        if (bioEnabled) showBiometric()
    }
    LaunchedEffect(waitUntil) {
        while (SystemClock.elapsedRealtime() < waitUntil) { now = SystemClock.elapsedRealtime(); delay(500) }
        now = SystemClock.elapsedRealtime()
    }
    LaunchedEffect(pin) {
        if (pin.length == 4) {
            if (!vm.checkPin(pin)) {
                error = true; wrong++
                if (wrong % 5 == 0) waitUntil = SystemClock.elapsedRealtime() + 30_000
                delay(400); pin = ""
            }
        }
    }
    val waiting = now < waitUntil
    BackHandler { activity.moveTaskToBack(true) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Default.Lock, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { i ->
                    Box(Modifier.size(18.dp).clip(CircleShape).background(
                        if (i < pin.length) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                when {
                    waiting -> stringResource(R.string.wait_seconds, ((waitUntil - now) / 1000 + 1).toInt())
                    error -> stringResource(R.string.wrong_pin)
                    else -> " "
                },
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(16.dp))
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "bio", "0", "del")
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    row.forEach { k ->
                        Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                            when (k) {
                                "bio" -> if (bioEnabled) IconButton(onClick = { showBiometric() }, modifier = Modifier.size(76.dp)) {
                                    Icon(Icons.Default.Fingerprint, stringResource(R.string.use_fingerprint), Modifier.size(36.dp))
                                }
                                "del" -> IconButton(onClick = { pin = pin.dropLast(1) }, modifier = Modifier.size(76.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.Backspace, stringResource(R.string.delete))
                                }
                                else -> FilledTonalButton(
                                    onClick = { if (!waiting && pin.length < 4) { error = false; pin += k } },
                                    modifier = Modifier.size(76.dp), shape = CircleShape, enabled = !waiting,
                                ) { Text(k, style = MaterialTheme.typography.headlineSmall) }
                            }
                        }
                    }
                }
            }
        }
    }
}
