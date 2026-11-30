package com.tailorbook.app.ui.setup

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tailorbook.app.R
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.domain.MeasureUnit
import com.tailorbook.app.domain.NameValidator
import com.tailorbook.app.domain.PhoneValidator
import com.tailorbook.app.ui.components.AppTextField
import com.tailorbook.app.ui.components.BetaBadge
import com.tailorbook.app.ui.components.DesignerCredit
import com.tailorbook.app.ui.components.BigButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SetupViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    fun finish(business: String, owner: String, phone: String, unit: MeasureUnit, onDone: () -> Unit) {
        viewModelScope.launch {
            settings.completeSetup(business, owner, PhoneValidator.normalize(phone) ?: "", unit)
            onDone()
        }
    }
}

/** One-screen first-run setup. Everything can be changed later in Settings. */
@Composable
fun SetupScreen(onDone: () -> Unit, vm: SetupViewModel = hiltViewModel()) {
    var business by rememberSaveable { mutableStateOf("") }
    var owner by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var unit by rememberSaveable { mutableStateOf(MeasureUnit.INCH) }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    val businessOk = NameValidator.isValid(business)
    val phoneOk = phone.isBlank() || PhoneValidator.isValid(phone)

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null,
                    Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primary))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(stringResource(R.string.welcome), style = MaterialTheme.typography.headlineSmall)
                    BetaBadge()
                }
            }
            Text(stringResource(R.string.welcome_text), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            AppTextField(business, { business = it }, stringResource(R.string.business_name_req), capitalization = KeyboardCapitalization.Words,
                error = if (showErrors && !businessOk) stringResource(R.string.err_name) else null)
            AppTextField(owner, { owner = it }, stringResource(R.string.your_name), capitalization = KeyboardCapitalization.Words)
            AppTextField(phone, { phone = it }, stringResource(R.string.your_phone), keyboardType = KeyboardType.Phone,
                error = if (showErrors && !phoneOk) stringResource(R.string.err_phone) else null)
            Text(stringResource(R.string.default_unit), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MeasureUnit.entries.forEach { u ->
                    FilterChip(unit == u, { unit = u }, { Text(stringResource(if (u == MeasureUnit.INCH) R.string.inches else R.string.cm)) },
                        Modifier.heightIn(min = 48.dp))
                }
            }
            Text(stringResource(R.string.offline_promise), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            BigButton(stringResource(R.string.start), onClick = {
                if (businessOk && phoneOk) vm.finish(business, owner, phone, unit, onDone) else showErrors = true
            })
            Text(stringResource(R.string.beta_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            DesignerCredit()
        }
    }
}
