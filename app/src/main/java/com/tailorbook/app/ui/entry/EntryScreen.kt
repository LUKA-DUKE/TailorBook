@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tailorbook.app.ui.entry

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tailorbook.app.R
import com.tailorbook.app.domain.Dates
import com.tailorbook.app.domain.FABRIC_TYPES
import com.tailorbook.app.domain.Gender
import com.tailorbook.app.domain.MeasureUnit
import com.tailorbook.app.domain.MeasurementTemplates
import com.tailorbook.app.domain.MeasurementValidator
import com.tailorbook.app.domain.Money
import com.tailorbook.app.domain.OrderStatus
import com.tailorbook.app.domain.RangeCheck
import com.tailorbook.app.domain.STYLE_SUGGESTIONS
import com.tailorbook.app.domain.UnitConverter
import com.tailorbook.app.ui.components.AppTextField
import com.tailorbook.app.ui.components.BigButton
import com.tailorbook.app.ui.components.BigOutlinedButton
import com.tailorbook.app.ui.components.ClickableField
import com.tailorbook.app.ui.components.ConfirmDialog
import com.tailorbook.app.ui.components.KeyValue
import com.tailorbook.app.ui.components.PhotoPickerRow
import com.tailorbook.app.ui.components.SavedChip
import com.tailorbook.app.ui.components.SectionCard
import com.tailorbook.app.ui.components.showDatePicker
import com.tailorbook.app.ui.measurementLabelRes
import com.tailorbook.app.ui.statusLabelRes

@Composable
fun EntryScreen(
    onClose: () -> Unit,
    onFinished: (customerId: Long) -> Unit,
    onOpenCustomer: (customerId: Long) -> Unit,
    vm: EntryViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val form = ui.form
    val snackbar = remember { SnackbarHostState() }
    var askDiscard by remember { mutableStateOf(false) }
    var shareFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var savedCustomer by rememberSaveable { mutableStateOf<Long?>(null) }

    // Save the draft immediately when the app goes to the background (call, home button).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) vm.flushDraft() }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    BackHandler(enabled = !ui.loading && shareFor == null) { if (!vm.back()) askDiscard = true }

    LaunchedEffect(ui.event) {
        when (val e = ui.event) {
            is EntryEvent.Saved -> {
                vm.consumeEvent()
                if (e.orderId != null) { savedCustomer = e.customerId; shareFor = e.orderId } else onFinished(e.customerId)
            }
            is EntryEvent.Error -> { snackbar.showSnackbar(e.message); vm.consumeEvent() }
            else -> Unit
        }
    }

    val titleRes = when (form.mode) {
        EntryMode.NEW -> R.string.title_new_customer
        EntryMode.NEW_ORDER -> R.string.title_new_order
        EntryMode.UPDATE_MEASUREMENTS -> R.string.title_update_measurements
        EntryMode.EDIT_CUSTOMER -> R.string.title_edit_customer
    }
    val stepTitle = when (form.step) {
        Step.CUSTOMER -> R.string.step_customer
        Step.MEASUREMENTS -> R.string.step_measurements
        Step.ORDER -> R.string.step_order
        Step.SUMMARY -> R.string.step_summary
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(stringResource(titleRes), style = MaterialTheme.typography.titleLarge)
                            Text(
                                if (form.steps.size > 1) stringResource(R.string.step_x_of_y, form.stepIndex + 1, form.steps.size, stringResource(stepTitle))
                                else stringResource(stepTitle),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { if (!vm.back()) askDiscard = true }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                        }
                    },
                    actions = {
                        if (ui.draftSaved) Text(stringResource(R.string.draft_saved), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 12.dp))
                    },
                )
                if (form.steps.size > 1) {
                    LinearProgressIndicator(progress = { (form.stepIndex + 1f) / form.steps.size }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (form.stepIndex > 0) BigOutlinedButton(stringResource(R.string.back), onClick = { vm.back() }, modifier = Modifier.weight(1f))
                    val last = form.stepIndex == form.steps.lastIndex
                    BigButton(
                        text = stringResource(if (last) R.string.save else R.string.next),
                        onClick = vm::next, enabled = !ui.saving && !ui.loading, modifier = Modifier.weight(1.4f),
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        if (ui.loading) {
            Column(Modifier.fillMaxSize().padding(pad), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (form.step) {
                Step.CUSTOMER -> CustomerStep(vm, form, ui.showErrors)
                Step.MEASUREMENTS -> MeasurementStep(vm, form, ui.customLabelSuggestions)
                Step.ORDER -> OrderStep(vm, form, ui.showErrors)
                Step.SUMMARY -> SummaryStep(vm, form)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (askDiscard) {
        ConfirmDialog(
            title = stringResource(R.string.leave_entry_title),
            text = stringResource(R.string.leave_entry_text),
            confirm = stringResource(R.string.keep_draft),
            onConfirm = { askDiscard = false; vm.flushDraft(); onClose() },
            dismiss = stringResource(R.string.discard),
            onDismissButton = { askDiscard = false; vm.discardDraft(); onClose() },
            onDismiss = { askDiscard = false },
        )
    }

    (ui.event as? EntryEvent.DuplicatePhone)?.let { d ->
        ConfirmDialog(
            title = stringResource(R.string.duplicate_title),
            text = stringResource(R.string.duplicate_text, d.existingName),
            confirm = stringResource(R.string.open_existing),
            onConfirm = { vm.consumeEvent(); vm.discardDraft(); onOpenCustomer(d.existingId) },
            dismiss = stringResource(R.string.save_as_new),
            onDismissButton = { vm.continueDespiteDuplicate() },
            onDismiss = { vm.consumeEvent() },
        )
    }

    shareFor?.let { orderId ->
        var includeMeasurements by remember { mutableStateOf(true) }
        val done = { shareFor = null; savedCustomer?.let(onFinished) }
        AlertDialog(
            onDismissRequest = { done() },
            title = { Row(verticalAlignment = Alignment.CenterVertically) { SavedChip(true) } },
            text = {
                Column {
                    Text(stringResource(R.string.share_now_question), style = MaterialTheme.typography.bodyLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = includeMeasurements, onCheckedChange = { includeMeasurements = it })
                        Text(stringResource(R.string.include_measurements))
                    }
                    Spacer(Modifier.height(8.dp))
                    BigButton(stringResource(R.string.share_pdf), onClick = { vm.shareReceipt(orderId, false, includeMeasurements); done() })
                    Spacer(Modifier.height(8.dp))
                    BigOutlinedButton(stringResource(R.string.share_image), onClick = { vm.shareReceipt(orderId, true, includeMeasurements); done() })
                }
            },
            confirmButton = { TextButton(onClick = { done() }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.later)) } },
        )
    }
}

// ----------------------------------------------------------------------------------------
@Composable
private fun CustomerStep(vm: EntryViewModel, f: EntryForm, showErrors: Boolean) {
    val errors = if (showErrors) vm.customerErrors(f) else emptyMap()
    AppTextField(f.name, { v -> vm.edit { it.copy(name = v) } }, stringResource(R.string.field_full_name_req),
        error = errors["name"]?.let { stringResource(it) }, capitalization = KeyboardCapitalization.Words)
    AppTextField(f.phone, { v -> vm.edit { it.copy(phone = v) } }, stringResource(R.string.field_phone_req),
        error = errors["phone"]?.let { stringResource(it) }, keyboardType = KeyboardType.Phone)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(R.string.whatsapp_same), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = f.whatsappSame, onCheckedChange = { v -> vm.edit { it.copy(whatsappSame = v) } })
    }
    if (!f.whatsappSame) {
        AppTextField(f.whatsapp, { v -> vm.edit { it.copy(whatsapp = v) } }, stringResource(R.string.field_whatsapp),
            error = errors["whatsapp"]?.let { stringResource(it) }, keyboardType = KeyboardType.Phone)
    }
    Text(stringResource(R.string.field_gender), style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Gender.entries.forEach { g ->
            FilterChip(
                selected = f.gender == g,
                onClick = { vm.edit { it.copy(gender = g, template = if (it.values.isEmpty()) g else it.template) } },
                label = { Text(stringResource(if (g == Gender.FEMALE) R.string.female else R.string.male)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
    AppTextField(f.address, { v -> vm.edit { it.copy(address = v) } }, stringResource(R.string.field_address),
        singleLine = false, imeAction = ImeAction.Default)
    PhotoPickerRow(vm.images, stringResource(R.string.customer_photo), f.photo, { p -> vm.edit { it.copy(photo = p) } }, fallbackText = f.name)
    if (f.createdAt > 0) {
        Text(stringResource(R.string.date_registered, Dates.formatMillis(f.createdAt)), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ----------------------------------------------------------------------------------------
@Composable
private fun MeasurementStep(vm: EntryViewModel, f: EntryForm, suggestions: List<String>) {
    var addOpen by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.unit), style = MaterialTheme.typography.labelLarge)
        MeasureUnit.entries.forEach { u ->
            FilterChip(selected = f.unit == u, onClick = { vm.setUnit(u) },
                label = { Text(stringResource(if (u == MeasureUnit.INCH) R.string.inches else R.string.cm)) },
                modifier = Modifier.heightIn(min = 48.dp))
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.template), style = MaterialTheme.typography.labelLarge)
        Gender.entries.forEach { g ->
            FilterChip(selected = f.template == g, onClick = { vm.editMeasurements { it.copy(template = g) } },
                label = { Text(stringResource(if (g == Gender.FEMALE) R.string.female else R.string.male)) },
                modifier = Modifier.heightIn(min = 48.dp))
        }
    }
    Text(stringResource(R.string.measurements_hint, f.filledMeasurementCount()), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)

    val primary = MeasurementTemplates.forGender(f.template)
    val other = MeasurementTemplates.forGender(if (f.template == Gender.FEMALE) Gender.MALE else Gender.FEMALE)
        .filter { o -> primary.none { it.key == o.key } }
    val keys = primary.map { it.key } + (if (f.showOtherTemplate) other.map { it.key } else emptyList())
    val lastIndex = keys.lastIndex + f.customs.size

    keys.forEachIndexed { i, key ->
        MeasurementRow(
            label = measurementLabelRes(key)?.let { stringResource(it) } ?: key,
            value = f.values[key] ?: MValue(), key = key, unit = f.unit,
            last = i == lastIndex, onChange = { vm.setMeasurement(key, it) },
        )
    }
    TextButton(onClick = { vm.editMeasurements { it.copy(showOtherTemplate = !it.showOtherTemplate) } }, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(if (f.showOtherTemplate) R.string.hide_other_template else R.string.show_other_template))
    }

    f.customs.forEachIndexed { i, c ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                MeasurementRow(c.label, c.value, MeasurementTemplates.customKey(c.label), f.unit, keys.size + i == lastIndex) { vm.setCustom(i, it) }
            }
            IconButton(onClick = { vm.removeCustom(i) }) { Icon(Icons.Default.Delete, stringResource(R.string.remove)) }
        }
    }
    BigOutlinedButton("+ " + stringResource(R.string.add_custom_measurement), onClick = { addOpen = true })

    AppTextField(f.measurementNotes, { v -> vm.editMeasurements { it.copy(measurementNotes = v.take(500)) } },
        stringResource(R.string.field_notes), singleLine = false, minLines = 2, imeAction = ImeAction.Default)

    if (addOpen) {
        var label by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addOpen = false },
            title = { Text(stringResource(R.string.add_custom_measurement)) },
            text = {
                Column {
                    OutlinedTextField(label, { label = it }, label = { Text(stringResource(R.string.measurement_name)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                    if (suggestions.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            suggestions.forEach { s -> FilterChip(selected = false, onClick = { label = s }, label = { Text(s) }) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.addCustom(label); addOpen = false }, enabled = label.isNotBlank()) { Text(stringResource(R.string.add)) }
            },
            dismissButton = { TextButton(onClick = { addOpen = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun MeasurementRow(label: String, value: MValue, key: String, unit: MeasureUnit, last: Boolean, onChange: (String) -> Unit) {
    val check = when {
        value.text.isNotBlank() && value.inches == null -> RangeCheck.INVALID
        else -> MeasurementValidator.check(key, value.inches)
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        OutlinedTextField(
            value = value.text,
            onValueChange = { t -> onChange(t.filter { it.isDigit() || it == '.' || it == ',' }.take(6)) },
            modifier = Modifier.width(132.dp),
            singleLine = true,
            suffix = { Text(UnitConverter.suffix(unit)) },
            isError = check == RangeCheck.INVALID,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = if (last) ImeAction.Done else ImeAction.Next),
            textStyle = MaterialTheme.typography.bodyLarge,
        )
    }
    if (check == RangeCheck.UNUSUAL) {
        Text(stringResource(R.string.warn_unusual), color = androidx.compose.ui.graphics.Color(0xFFB26A00), style = MaterialTheme.typography.bodySmall)
    }
}

// ----------------------------------------------------------------------------------------
@Composable
private fun OrderStep(vm: EntryViewModel, f: EntryForm, showErrors: Boolean) {
    val context = LocalContext.current
    val errors = if (showErrors) vm.orderErrors(f) else emptyMap()

    Text(stringResource(R.string.field_fabric_type_req), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FABRIC_TYPES.forEach { t ->
            FilterChip(selected = f.fabricType == t, onClick = { vm.edit { it.copy(fabricType = t) } }, label = { Text(t) },
                modifier = Modifier.heightIn(min = 48.dp))
        }
    }
    errors["fabric"]?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    if (f.fabricType == "Other") {
        AppTextField(f.fabricOther, { v -> vm.edit { it.copy(fabricOther = v) } }, stringResource(R.string.field_fabric_other))
    }
    AppTextField(f.style, { v -> vm.edit { it.copy(style = v) } }, stringResource(R.string.field_style))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        STYLE_SUGGESTIONS.take(8).forEach { s ->
            FilterChip(selected = f.style == s, onClick = { vm.edit { it.copy(style = s) } }, label = { Text(s) })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppTextField(f.colour, { v -> vm.edit { it.copy(colour = v) } }, stringResource(R.string.field_colour), modifier = Modifier.weight(1f))
        AppTextField(f.yards, { v -> vm.edit { it.copy(yards = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5)) } },
            stringResource(R.string.field_yards), keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f),
            error = errors["yards"]?.let { stringResource(it) })
    }
    PhotoPickerRow(vm.images, stringResource(R.string.fabric_photo), f.fabricPhoto, { p -> vm.edit { it.copy(fabricPhoto = p) } })
    PhotoPickerRow(vm.images, stringResource(R.string.style_photo), f.stylePhoto, { p -> vm.edit { it.copy(stylePhoto = p) } })

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            ClickableField(stringResource(R.string.field_order_date), Dates.format(f.orderDate), onClick = {
                showDatePicker(context, f.orderDate, null) { d -> vm.edit { it.copy(orderDate = d) } }
            })
        }
        Column(Modifier.weight(1f)) {
            ClickableField(stringResource(R.string.field_delivery_date_req), f.deliveryDate?.let { Dates.format(it) } ?: "",
                onClick = { showDatePicker(context, f.deliveryDate ?: (f.orderDate + 7), f.orderDate) { d -> vm.edit { it.copy(deliveryDate = d) } } },
                error = errors["delivery"]?.let { stringResource(it) })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(7 to R.string.in_1_week, 14 to R.string.in_2_weeks, 21 to R.string.in_3_weeks).forEach { (days, label) ->
            FilterChip(selected = f.deliveryDate == f.orderDate + days, onClick = { vm.edit { it.copy(deliveryDate = it.orderDate + days) } },
                label = { Text(stringResource(label)) }, modifier = Modifier.heightIn(min = 48.dp))
        }
    }

    val total = Money.parseNairaToKobo(f.total) ?: 0L
    val deposit = Money.parseNairaToKobo(f.deposit) ?: 0L
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppTextField(f.total, { v -> vm.edit { it.copy(total = v.filter(Char::isDigit).take(10)) } }, stringResource(R.string.field_total_req),
            prefix = "₦", keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f), error = errors["total"]?.let { stringResource(it) })
        AppTextField(f.deposit, { v -> vm.edit { it.copy(deposit = v.filter(Char::isDigit).take(10)) } }, stringResource(R.string.field_deposit),
            prefix = "₦", keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f), error = errors["deposit"]?.let { stringResource(it) })
    }
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.label_balance), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(Money.format(Money.balance(total, deposit)), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
    Text(stringResource(R.string.label_status), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OrderStatus.entries.filter { it != OrderStatus.DELIVERED }.forEach { s ->
            FilterChip(selected = f.status == s, onClick = { vm.edit { it.copy(status = s) } }, label = { Text(stringResource(statusLabelRes(s))) },
                modifier = Modifier.heightIn(min = 48.dp))
        }
    }
    AppTextField(f.orderNotes, { v -> vm.edit { it.copy(orderNotes = v.take(500)) } }, stringResource(R.string.field_order_notes),
        singleLine = false, minLines = 2, imeAction = ImeAction.Default)
}

// ----------------------------------------------------------------------------------------
@Composable
private fun SummaryStep(vm: EntryViewModel, f: EntryForm) {
    val editButton: @Composable (Step) -> Unit = { step ->
        TextButton(onClick = { vm.goTo(step) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.edit)) }
    }
    if (Step.CUSTOMER in f.steps) {
        SectionCard(stringResource(R.string.step_customer), action = { editButton(Step.CUSTOMER) }) {
            KeyValue(stringResource(R.string.label_name), f.name)
            KeyValue(stringResource(R.string.label_phone), f.phone)
            if (!f.whatsappSame && f.whatsapp.isNotBlank()) KeyValue(stringResource(R.string.field_whatsapp), f.whatsapp)
            KeyValue(stringResource(R.string.field_gender), stringResource(if (f.gender == Gender.FEMALE) R.string.female else R.string.male))
            if (f.address.isNotBlank()) KeyValue(stringResource(R.string.field_address), f.address)
        }
    } else {
        SectionCard(stringResource(R.string.step_customer)) { KeyValue(stringResource(R.string.label_name), f.name) }
    }
    SectionCard(stringResource(R.string.step_measurements) + " (" + UnitConverter.suffix(f.unit) + ")", action = { editButton(Step.MEASUREMENTS) }) {
        val filled = f.values.filter { it.value.inches != null }
        if (filled.isEmpty() && f.customs.none { it.value.inches != null }) Text(stringResource(R.string.no_measurements))
        filled.forEach { (k, v) -> KeyValue(measurementLabelRes(k)?.let { stringResource(it) } ?: k, v.text) }
        f.customs.filter { it.value.inches != null }.forEach { KeyValue(it.label, it.value.text) }
        if (f.measurementNotes.isNotBlank()) KeyValue(stringResource(R.string.field_notes), f.measurementNotes)
    }
    SectionCard(stringResource(R.string.step_order), action = { editButton(Step.ORDER) }) {
        val total = Money.parseNairaToKobo(f.total) ?: 0L
        val deposit = Money.parseNairaToKobo(f.deposit) ?: 0L
        KeyValue(stringResource(R.string.label_fabric), if (f.fabricType == "Other") f.fabricOther.ifBlank { "Other" } else f.fabricType)
        if (f.style.isNotBlank()) KeyValue(stringResource(R.string.label_style), f.style)
        if (f.colour.isNotBlank()) KeyValue(stringResource(R.string.label_colour), f.colour)
        if (f.yards.isNotBlank()) KeyValue(stringResource(R.string.label_yards), f.yards)
        KeyValue(stringResource(R.string.label_order_date), Dates.format(f.orderDate))
        KeyValue(stringResource(R.string.label_delivery_date), f.deliveryDate?.let { Dates.format(it) } ?: "-")
        KeyValue(stringResource(R.string.label_status), stringResource(statusLabelRes(f.status)))
        KeyValue(stringResource(R.string.label_total), Money.format(total))
        KeyValue(stringResource(R.string.field_deposit), Money.format(deposit))
        KeyValue(stringResource(R.string.label_balance), Money.format(Money.balance(total, deposit)), MaterialTheme.colorScheme.error)
    }
}
