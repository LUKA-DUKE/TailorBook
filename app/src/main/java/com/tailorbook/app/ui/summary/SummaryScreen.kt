@file:OptIn(ExperimentalMaterial3Api::class)

package com.tailorbook.app.ui.summary

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tailorbook.app.R
import com.tailorbook.app.data.MonthSummary
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.data.TailorRepository
import com.tailorbook.app.domain.Money
import com.tailorbook.app.ui.components.BigButton
import com.tailorbook.app.ui.components.DesignerCredit
import com.tailorbook.app.ui.components.KeyValue
import com.tailorbook.app.ui.components.SectionCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class SummaryViewModel @Inject constructor(
    private val repo: TailorRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val month = MutableStateFlow(YearMonth.now())
    val summary = MutableStateFlow<MonthSummary?>(null)

    init { load() }

    fun shift(by: Long) {
        val next = month.value.plusMonths(by)
        if (next.isAfter(YearMonth.now())) return
        month.value = next
        load()
    }

    private fun load() {
        val m = month.value
        summary.value = null
        viewModelScope.launch { summary.value = repo.monthSummary(m) }
    }

    fun shareText(context: Context) {
        val s = summary.value ?: return
        viewModelScope.launch {
            val business = settings.current().businessName.ifBlank { context.getString(R.string.app_name) }
            val text = context.getString(
                R.string.summary_share_text, business, monthLabel(s.month),
                s.ordersTaken, Money.format(s.ordersValueKobo), Money.format(s.receivedKobo),
                s.delivered, s.newCustomers, Money.format(s.outstandingKobo),
            )
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(send, context.getString(R.string.share_summary)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)
fun monthLabel(m: YearMonth): String = m.format(monthFmt)

@Composable
fun SummaryScreen(onBack: () -> Unit, vm: SummaryViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val month by vm.month.collectAsStateWithLifecycle()
    val s by vm.summary.collectAsStateWithLifecycle()

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.business_summary)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
    }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.shift(-1) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_month))
                }
                Text(monthLabel(month), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.shift(1) }, enabled = month.isBefore(YearMonth.now()), modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_month))
                }
            }
            val sum = s
            if (sum == null) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigStat(stringResource(R.string.money_received), Money.format(sum.receivedKobo), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                BigStat(stringResource(R.string.orders_taken), sum.ordersTaken.toString(), MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
            }
            SectionCard(stringResource(R.string.this_month)) {
                KeyValue(stringResource(R.string.value_of_orders), Money.format(sum.ordersValueKobo))
                KeyValue(stringResource(R.string.money_received), Money.format(sum.receivedKobo))
                KeyValue(stringResource(R.string.orders_delivered), sum.delivered.toString())
                KeyValue(stringResource(R.string.new_customers), sum.newCustomers.toString())
            }
            SectionCard(stringResource(R.string.still_owed_all)) {
                Text(Money.format(sum.outstandingKobo), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    color = if (sum.outstandingKobo > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.still_owed_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (sum.topStyles.isNotEmpty()) SectionCard(stringResource(R.string.popular_styles)) {
                sum.topStyles.forEach { KeyValue(it.label, it.count.toString()) }
            }
            if (sum.topFabrics.isNotEmpty()) SectionCard(stringResource(R.string.popular_fabrics)) {
                sum.topFabrics.forEach { KeyValue(it.label, it.count.toString()) }
            }
            BigButton(stringResource(R.string.share_summary), onClick = { vm.shareText(context) })
            Spacer(Modifier.height(8.dp))
            DesignerCredit()
        }
    }
}

@Composable
private fun BigStat(label: String, value: String, color: Color, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f)),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
            Text(label, style = MaterialTheme.typography.bodySmall)
        }
    }
}
