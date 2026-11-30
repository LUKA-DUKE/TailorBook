@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tailorbook.app.ui.order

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tailorbook.app.R
import com.tailorbook.app.data.ImageStore
import com.tailorbook.app.data.TailorRepository
import com.tailorbook.app.data.db.FabricDetailEntity
import com.tailorbook.app.data.db.OrderRow
import com.tailorbook.app.data.db.PaymentEntity
import com.tailorbook.app.domain.Dates
import com.tailorbook.app.domain.Money
import com.tailorbook.app.domain.OrderStatus
import com.tailorbook.app.receipt.ReceiptService
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.ui.Contact
import com.tailorbook.app.ui.components.ClickableField
import com.tailorbook.app.ui.components.showDatePicker
import androidx.compose.ui.platform.LocalContext
import com.tailorbook.app.ui.components.BigButton
import com.tailorbook.app.ui.components.BigOutlinedButton
import com.tailorbook.app.ui.components.ConfirmDialog
import com.tailorbook.app.ui.components.KeyValue
import com.tailorbook.app.ui.components.LocalPhoto
import com.tailorbook.app.ui.components.SavedChip
import com.tailorbook.app.ui.components.SectionCard
import com.tailorbook.app.ui.statusLabelRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OrderDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: TailorRepository,
    private val receipts: ReceiptService,
    private val settings: SettingsRepository,
    val images: ImageStore,
) : ViewModel() {
    private val orderId: Long = checkNotNull(savedState.get<Long>("orderId"))
    val order: StateFlow<OrderRow?> = repo.observeOrder(orderId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val fabric: StateFlow<FabricDetailEntity?> = repo.observeFabric(orderId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val payments: StateFlow<List<PaymentEntity>> = repo.observePayments(orderId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val saved = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)

    private fun flash() { viewModelScope.launch { saved.value = true; delay(1500); saved.value = false } }

    fun setStatus(s: OrderStatus) { viewModelScope.launch { repo.setStatus(orderId, s); flash() } }
    fun markDelivered(settle: Boolean) { viewModelScope.launch { repo.markDelivered(orderId, settle); flash() } }
    fun addPayment(kobo: Long) { viewModelScope.launch { repo.addPayment(orderId, kobo); flash() } }
    fun updateDetails(style: String, deliveryDate: Long, totalKobo: Long, notes: String) {
        viewModelScope.launch { repo.updateOrderDetails(orderId, style, deliveryDate, totalKobo, notes); flash() }
    }

    /** Builds the "your outfit is ready" WhatsApp message, then hands it to [send]. */
    fun readyMessage(context: android.content.Context, send: (phone: String, message: String) -> Unit) {
        viewModelScope.launch {
            val r = order.value ?: return@launch
            val c = repo.getCustomer(r.order.customerId) ?: return@launch
            val business = settings.current().businessName.ifBlank { context.getString(R.string.app_name) }
            val outfit = r.order.style.ifBlank { context.getString(R.string.your_outfit) }
            val balance = Money.balance(r.order.totalKobo, r.paidKobo)
            val first = c.name.trim().substringBefore(' ')
            val msg = if (balance > 0) context.getString(R.string.ready_message_balance, first, outfit, business, Money.format(balance))
                else context.getString(R.string.ready_message_paid, first, outfit, business)
            send(c.whatsapp, msg)
        }
    }

    fun share(asImage: Boolean, includeMeasurements: Boolean) {
        viewModelScope.launch {
            runCatching { receipts.share(orderId, asImage, includeMeasurements) }.onFailure { error.value = it.message }
        }
    }
}

@Composable
fun OrderDetailScreen(onBack: () -> Unit, vm: OrderDetailViewModel = hiltViewModel()) {
    val row by vm.order.collectAsStateWithLifecycle()
    val fabric by vm.fabric.collectAsStateWithLifecycle()
    val payments by vm.payments.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var payOpen by remember { mutableStateOf(false) }
    var deliverOpen by remember { mutableStateOf(false) }
    var includeMeasurements by remember { mutableStateOf(true) }
    var editOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(error) { error?.let { snackbar.showSnackbar(it); vm.error.value = null } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(row?.let { stringResource(R.string.order_n, it.order.id) } ?: "") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = { SavedChip(saved, Modifier.padding(end = 8.dp)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        val r = row ?: return@Scaffold
        val o = r.order
        val status = OrderStatus.parse(o.status)
        val balance = Money.balance(o.totalKobo, r.paidKobo)
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(r.customerName, style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.label_status), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OrderStatus.entries.forEach { s ->
                    FilterChip(
                        selected = status == s,
                        onClick = { if (s == OrderStatus.DELIVERED && balance > 0) deliverOpen = true else if (s == OrderStatus.DELIVERED) vm.markDelivered(false) else vm.setStatus(s) },
                        label = { Text(stringResource(statusLabelRes(s))) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            SectionCard(stringResource(R.string.money)) {
                KeyValue(stringResource(R.string.label_total), Money.format(o.totalKobo))
                KeyValue(stringResource(R.string.label_paid), Money.format(r.paidKobo))
                KeyValue(stringResource(R.string.label_balance),
                    if (balance == 0L) stringResource(R.string.paid_badge) else Money.format(balance),
                    if (balance == 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                if (payments.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.payments), style = MaterialTheme.typography.labelLarge)
                    payments.forEach { p -> KeyValue(Dates.formatMillis(p.paidAt) + if (p.note.isNotBlank()) " · ${p.note}" else "", Money.format(p.amountKobo)) }
                }
                if (balance > 0) {
                    Spacer(Modifier.height(8.dp))
                    BigOutlinedButton(stringResource(R.string.add_payment), onClick = { payOpen = true })
                }
            }
            SectionCard(stringResource(R.string.step_order)) {
                if (o.style.isNotBlank()) KeyValue(stringResource(R.string.label_style), o.style)
                fabric?.let { f ->
                    KeyValue(stringResource(R.string.label_fabric), if (f.fabricType == "Other") f.fabricOther.ifBlank { "Other" } else f.fabricType)
                    if (f.colour.isNotBlank()) KeyValue(stringResource(R.string.label_colour), f.colour)
                    f.yards?.let { KeyValue(stringResource(R.string.label_yards), it.toString().removeSuffix(".0")) }
                }
                KeyValue(stringResource(R.string.label_order_date), Dates.format(o.orderDate))
                KeyValue(stringResource(R.string.label_delivery_date), Dates.format(o.deliveryDate),
                    if (Dates.isOverdue(o.deliveryDate, status)) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified)
                if (o.notes.isNotBlank()) KeyValue(stringResource(R.string.label_notes), o.notes)
                fabric?.let { f ->
                    if (f.fabricPhotoPath != null || f.stylePhotoPath != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            f.fabricPhotoPath?.let { LocalPhoto(vm.images, it, 120.dp, "F", circle = false) }
                            f.stylePhotoPath?.let { LocalPhoto(vm.images, it, 120.dp, "S", circle = false) }
                        }
                    }
                }
            }
            BigButton(
                stringResource(if (status == OrderStatus.READY) R.string.tell_customer_ready else R.string.message_customer_whatsapp),
                onClick = { vm.readyMessage(context) { phone, msg -> Contact.whatsApp(context, phone, if (status == OrderStatus.READY) msg else null) } },
            )
            BigOutlinedButton(stringResource(R.string.edit_order), onClick = { editOpen = true })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = includeMeasurements, onCheckedChange = { includeMeasurements = it })
                Text(stringResource(R.string.include_measurements))
            }
            BigButton(stringResource(R.string.share_pdf), onClick = { vm.share(false, includeMeasurements) })
            BigOutlinedButton(stringResource(R.string.share_image), onClick = { vm.share(true, includeMeasurements) })
            Text(stringResource(R.string.share_offline_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
        }
    }

    if (payOpen) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { payOpen = false },
            title = { Text(stringResource(R.string.add_payment)) },
            text = {
                OutlinedTextField(text, { v -> text = v.filter(Char::isDigit).take(10) }, label = { Text(stringResource(R.string.amount)) },
                    prefix = { Text("₦") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                TextButton(onClick = { Money.parseNairaToKobo(text)?.let { if (it > 0) vm.addPayment(it) }; payOpen = false },
                    enabled = text.isNotBlank()) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { payOpen = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    val current = row
    if (editOpen && current != null) {
        val o = current.order
        var style by remember { mutableStateOf(o.style) }
        var total by remember { mutableStateOf(Money.toInputText(o.totalKobo)) }
        var notes by remember { mutableStateOf(o.notes) }
        var delivery by remember { mutableStateOf(o.deliveryDate) }
        val totalKobo = Money.parseNairaToKobo(total)
        val valid = totalKobo != null && totalKobo > 0 && delivery >= o.orderDate
        AlertDialog(
            onDismissRequest = { editOpen = false },
            title = { Text(stringResource(R.string.edit_order)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(style, { style = it }, label = { Text(stringResource(R.string.field_style)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ClickableField(stringResource(R.string.field_delivery_date_req), Dates.format(delivery), onClick = {
                        showDatePicker(context, delivery, o.orderDate) { delivery = it }
                    })
                    OutlinedTextField(total, { v -> total = v.filter(Char::isDigit).take(10) }, label = { Text(stringResource(R.string.field_total_req)) },
                        prefix = { Text("₦") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = totalKobo == null || totalKobo == 0L, modifier = Modifier.fillMaxWidth())
                    if (totalKobo != null && totalKobo < current.paidKobo) {
                        Text(stringResource(R.string.total_below_paid, Money.format(current.paidKobo)), color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(notes, { notes = it.take(500) }, label = { Text(stringResource(R.string.field_order_notes)) }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.updateDetails(style, delivery, totalKobo!!, notes); editOpen = false }, enabled = valid) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editOpen = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (deliverOpen) {
        ConfirmDialog(
            title = stringResource(R.string.mark_delivered),
            text = stringResource(R.string.mark_balance_paid),
            confirm = stringResource(R.string.yes_paid),
            onConfirm = { deliverOpen = false; vm.markDelivered(true) },
            dismiss = stringResource(R.string.no_still_owing),
            onDismissButton = { deliverOpen = false; vm.markDelivered(false) },
            onDismiss = { deliverOpen = false },
        )
    }
}
