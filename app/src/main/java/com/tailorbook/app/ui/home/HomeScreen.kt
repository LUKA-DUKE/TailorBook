@file:OptIn(ExperimentalMaterial3Api::class)

package com.tailorbook.app.ui.home

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tailorbook.app.R
import com.tailorbook.app.data.db.CustomerListRow
import com.tailorbook.app.domain.Dates
import com.tailorbook.app.domain.Money
import com.tailorbook.app.domain.PhoneValidator
import com.tailorbook.app.ui.components.BetaBadge
import com.tailorbook.app.ui.components.ConfirmDialog
import com.tailorbook.app.ui.components.DesignerCredit
import com.tailorbook.app.ui.components.LocalPhoto
import com.tailorbook.app.ui.components.StatusPill
import com.tailorbook.app.work.Notifications

@Composable
fun HomeScreen(
    initialFilter: String?,
    onNewCustomer: (resumeDraft: Boolean) -> Unit,
    onOpenCustomer: (Long) -> Unit,
    onSettings: () -> Unit,
    onSummary: () -> Unit,
    vm: HomeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val draft by vm.draft.collectAsStateWithLifecycle()
    var draftDialogDismissed by rememberSaveable { mutableStateOf(false) }
    var askedNotif by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) { vm.refreshDraft(); onPauseOrDispose { } }
    LaunchedEffect(initialFilter) {
        initialFilter?.let { f -> HomeFilter.entries.firstOrNull { it.name == f }?.let { vm.filter.value = it } }
    }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(settings?.remindersEnabled) {
        if (!askedNotif && settings?.remindersEnabled == true && Build.VERSION.SDK_INT >= 33 && !Notifications.canPost(context)) {
            askedNotif = true
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(settings?.businessName?.ifBlank { null } ?: stringResource(R.string.app_name),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(8.dp))
                        BetaBadge(onDark = true)
                    }
                },
                actions = {
                    IconButton(onClick = onSummary, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Default.BarChart, stringResource(R.string.business_summary))
                    }
                    IconButton(onClick = onSettings, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Default.Settings, stringResource(R.string.settings))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onNewCustomer(false) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(stringResource(R.string.new_customer), style = MaterialTheme.typography.labelLarge) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            item(key = "tiles") {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(stringResource(R.string.tile_due_week), stats.dueWeek.toString(), filter == HomeFilter.DUE_WEEK,
                            MaterialTheme.colorScheme.primary, Modifier.weight(1f)) { vm.toggleFilter(HomeFilter.DUE_WEEK) }
                        StatTile(stringResource(R.string.tile_overdue), stats.overdue.toString(), filter == HomeFilter.OVERDUE,
                            MaterialTheme.colorScheme.error, Modifier.weight(1f)) { vm.toggleFilter(HomeFilter.OVERDUE) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(stringResource(R.string.tile_unpaid), Money.format(stats.unpaidKobo), filter == HomeFilter.UNPAID,
                            MaterialTheme.colorScheme.secondary, Modifier.weight(1f)) { vm.toggleFilter(HomeFilter.UNPAID) }
                        StatTile(stringResource(R.string.tile_ready), stats.ready.toString(), filter == HomeFilter.READY,
                            Color(0xFFB26A00), Modifier.weight(1f)) { vm.toggleFilter(HomeFilter.READY) }
                    }
                    OutlinedTextField(
                        value = query, onValueChange = { vm.query.value = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { vm.query.value = "" }) { Icon(Icons.Default.Clear, stringResource(R.string.clear)) }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                    )
                    filter?.let {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.filter_on, rows?.size ?: 0), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.filter.value = null }) { Text(stringResource(R.string.show_all)) }
                        }
                    }
                }
            }
            val list = rows
            when {
                list == null -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                list.isEmpty() -> item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(if (query.isBlank() && filter == null) R.string.empty_customers else R.string.no_customer_found),
                            style = MaterialTheme.typography.bodyLarge)
                        if (query.isNotBlank()) {
                            TextButton(onClick = { onNewCustomer(false) }) { Text(stringResource(R.string.add_as_new, query)) }
                        }
                    }
                }
                else -> items(list, key = { it.customer.id }) { row ->
                    CustomerRow(vm, row) { onOpenCustomer(row.customer.id) }
                    HorizontalDivider(Modifier.padding(start = 76.dp))
                }
            }
            item(key = "credit") { DesignerCredit(Modifier.padding(top = 16.dp)) }
        }
    }

    val d = draft
    if (d != null && !draftDialogDismissed) {
        ConfirmDialog(
            title = stringResource(R.string.resume_title),
            text = stringResource(R.string.resume_text, d.customerName),
            confirm = stringResource(R.string.continue_entry),
            onConfirm = { draftDialogDismissed = true; onNewCustomer(true) },
            dismiss = stringResource(R.string.discard),
            onDismissButton = { draftDialogDismissed = true; vm.discardDraft() },
            onDismiss = { draftDialogDismissed = true },
        )
    } else if (settings?.let { it.setupDone && !it.batteryGuideShown } == true) {
        ConfirmDialog(
            title = stringResource(R.string.battery_title),
            text = stringResource(R.string.battery_text),
            confirm = stringResource(R.string.open_settings),
            onConfirm = {
                vm.batteryGuideSeen()
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)))
                }
            },
            dismiss = stringResource(R.string.later),
            onDismiss = { vm.batteryGuideSeen() },
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, selected: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier.heightIn(min = 72.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) color.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(16.dp),
        border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, color) else null,
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CustomerRow(vm: HomeViewModel, row: CustomerListRow, onClick: () -> Unit) {
    val today = Dates.today()
    val c = row.customer
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 72.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LocalPhoto(vm.images, c.photoPath, 52.dp, c.name)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(PhoneValidator.display(c.phone), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            row.nextDue?.let { due ->
                val overdue = due < today
                Text(
                    stringResource(if (overdue) R.string.overdue_since else R.string.due_on, Dates.format(due)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (overdue) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (row.balanceKobo > 0) Text(Money.format(row.balanceKobo), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
            if (row.readyOrders > 0) StatusPill(stringResource(R.string.status_ready), Color(0xFFB26A00))
        }
    }
}
