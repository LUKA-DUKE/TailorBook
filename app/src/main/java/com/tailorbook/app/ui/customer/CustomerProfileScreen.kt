@file:OptIn(ExperimentalMaterial3Api::class)

package com.tailorbook.app.ui.customer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalContext
import com.tailorbook.app.ui.Contact
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tailorbook.app.R
import com.tailorbook.app.data.ImageStore
import com.tailorbook.app.data.MeasurementSetWithValues
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.data.TailorRepository
import com.tailorbook.app.data.db.CustomerEntity
import com.tailorbook.app.data.db.OrderRow
import com.tailorbook.app.domain.Dates
import com.tailorbook.app.domain.MeasureUnit
import com.tailorbook.app.domain.Money
import com.tailorbook.app.domain.OrderStatus
import com.tailorbook.app.domain.PhoneValidator
import com.tailorbook.app.domain.UnitConverter
import com.tailorbook.app.ui.components.BigButton
import com.tailorbook.app.ui.components.BigOutlinedButton
import com.tailorbook.app.ui.components.ConfirmDialog
import com.tailorbook.app.ui.components.KeyValue
import com.tailorbook.app.ui.components.LocalPhoto
import com.tailorbook.app.ui.components.SectionCard
import com.tailorbook.app.ui.components.StatusPill
import com.tailorbook.app.ui.measurementLabelRes
import com.tailorbook.app.ui.statusColor
import com.tailorbook.app.ui.statusLabelRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CustomerProfileViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: TailorRepository,
    settings: SettingsRepository,
    val images: ImageStore,
) : ViewModel() {
    val customerId: Long = checkNotNull(savedState.get<Long>("customerId"))
    val customer: StateFlow<CustomerEntity?> = repo.observeCustomer(customerId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val sets: StateFlow<List<MeasurementSetWithValues>> = repo.observeMeasurementSets(customerId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val orders: StateFlow<List<OrderRow>?> = repo.observeOrdersForCustomer(customerId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val unit: StateFlow<MeasureUnit> = settings.settings.map { it.defaultUnit }.stateIn(viewModelScope, SharingStarted.Eagerly, MeasureUnit.INCH)

    fun archive(onDone: () -> Unit) { viewModelScope.launch { repo.archiveCustomer(customerId, true); onDone() } }
}

@Composable
fun CustomerProfileScreen(
    onBack: () -> Unit,
    onNewOrder: (customerId: Long, setId: Long?) -> Unit,
    onUpdateMeasurements: (Long) -> Unit,
    onEditCustomer: (Long) -> Unit,
    onOpenOrder: (Long) -> Unit,
    vm: CustomerProfileViewModel = hiltViewModel(),
) {
    val customer by vm.customer.collectAsStateWithLifecycle()
    val sets by vm.sets.collectAsStateWithLifecycle()
    val orders by vm.orders.collectAsStateWithLifecycle()
    val unit by vm.unit.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var confirmArchive by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(customer?.name ?: "") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            actions = {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.edit_customer)) }, onClick = { menu = false; onEditCustomer(vm.customerId) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.archive_customer)) }, onClick = { menu = false; confirmArchive = true })
                }
            },
        )
    }) { pad ->
        val c = customer ?: return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LocalPhoto(vm.images, c.photoPath, 80.dp, c.name)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(c.name, style = MaterialTheme.typography.headlineSmall)
                        Text(PhoneValidator.display(c.phone), style = MaterialTheme.typography.bodyLarge)
                        if (c.whatsapp != c.phone) Text(stringResource(R.string.whatsapp_x, PhoneValidator.display(c.whatsapp)), style = MaterialTheme.typography.bodySmall)
                        if (c.address.isNotBlank()) Text(c.address, style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.date_registered, Dates.formatMillis(c.createdAt)), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                val context = LocalContext.current
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { Contact.call(context, c.phone) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Icon(Icons.Default.Call, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.call))
                    }
                    OutlinedButton(onClick = { Contact.whatsApp(context, c.whatsapp) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Chat, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.whatsapp))
                    }
                }
            }
            item { BigButton(stringResource(R.string.new_order_with_measurements), onClick = { onNewOrder(c.id, sets.firstOrNull()?.set?.id) }) }
            item {
                val latest = sets.firstOrNull()
                SectionCard(
                    title = stringResource(R.string.measurements_title, UnitConverter.suffix(unit)),
                    action = { TextButton(onClick = { onUpdateMeasurements(c.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.update)) } },
                ) {
                    if (latest == null) Text(stringResource(R.string.no_measurements))
                    else MeasurementList(latest, unit)
                }
            }
            if (sets.size > 1) {
                item {
                    TextButton(onClick = { showHistory = !showHistory }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(if (showHistory) R.string.hide_history else R.string.show_history, sets.size - 1))
                    }
                }
                if (showHistory) items(sets.drop(1), key = { "set" + it.set.id }) { s ->
                    SectionCard(Dates.formatMillis(s.set.createdAt), action = {
                        TextButton(onClick = { onNewOrder(c.id, s.set.id) }) { Text(stringResource(R.string.use_for_order)) }
                    }) { MeasurementList(s, unit) }
                }
            }
            item { Text(stringResource(R.string.order_history), style = MaterialTheme.typography.titleMedium) }
            val list = orders.orEmpty()
            if (list.isEmpty()) item { Text(stringResource(R.string.no_orders)) }
            items(list, key = { "order" + it.order.id }) { o -> OrderListItem(o) { onOpenOrder(o.order.id) } }
            item { Spacer(Modifier.heightIn(min = 24.dp)); BigOutlinedButton(stringResource(R.string.update_measurements), onClick = { onUpdateMeasurements(c.id) }) }
        }
    }

    if (confirmArchive) {
        ConfirmDialog(
            title = stringResource(R.string.archive_customer),
            text = stringResource(R.string.archive_text),
            confirm = stringResource(R.string.archive),
            onConfirm = { confirmArchive = false; vm.archive(onBack) },
            onDismiss = { confirmArchive = false },
        )
    }
}

@Composable
private fun MeasurementList(s: MeasurementSetWithValues, unit: MeasureUnit) {
    Text(Dates.formatMillis(s.set.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    s.values.forEach { v ->
        KeyValue(measurementLabelRes(v.key)?.let { stringResource(it) } ?: v.label, UnitConverter.format(v.valueInches, unit) + " " + UnitConverter.suffix(unit))
    }
    if (s.set.notes.isNotBlank()) KeyValue(stringResource(R.string.field_notes), s.set.notes)
}

@Composable
private fun OrderListItem(o: OrderRow, onClick: () -> Unit) {
    val status = OrderStatus.parse(o.order.status)
    val balance = Money.balance(o.order.totalKobo, o.paidKobo)
    val overdue = Dates.isOverdue(o.order.deliveryDate, status)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp).padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(o.order.style.ifBlank { stringResource(R.string.order_n, o.order.id) }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            StatusPill(stringResource(statusLabelRes(status)), statusColor(status))
        }
        Row {
            Text(
                stringResource(if (overdue) R.string.overdue_since else R.string.due_on, Dates.format(o.order.deliveryDate)),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f),
                color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                if (balance == 0L) stringResource(R.string.paid_badge) else stringResource(R.string.balance_x, Money.format(balance)),
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                color = if (balance == 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}
