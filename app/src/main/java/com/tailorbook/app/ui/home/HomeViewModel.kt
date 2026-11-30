package com.tailorbook.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tailorbook.app.data.AppSettings
import com.tailorbook.app.data.ImageStore
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.data.TailorRepository
import com.tailorbook.app.data.db.CustomerListRow
import com.tailorbook.app.domain.Dates
import com.tailorbook.app.ui.entry.EntryForm
import com.tailorbook.app.work.DraftPhotos
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class HomeFilter { DUE_WEEK, OVERDUE, UNPAID, READY }

data class HomeStats(val dueWeek: Int = 0, val overdue: Int = 0, val unpaidKobo: Long = 0, val unpaidCount: Int = 0, val ready: Int = 0, val customers: Int = 0)

data class DraftInfo(val customerName: String)

fun CustomerListRow.matches(f: HomeFilter, today: Long): Boolean = when (f) {
    HomeFilter.DUE_WEEK -> nextDue != null && nextDue in today..(today + 7)
    HomeFilter.OVERDUE -> nextDue != null && nextDue < today
    HomeFilter.UNPAID -> balanceKobo > 0
    HomeFilter.READY -> readyOrders > 0
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repo: TailorRepository,
    private val settingsRepo: SettingsRepository,
    val images: ImageStore,
) : ViewModel() {
    val query = MutableStateFlow("")
    val filter = MutableStateFlow<HomeFilter?>(null)
    val draft = MutableStateFlow<DraftInfo?>(null)

    val settings: StateFlow<AppSettings?> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val all = repo.observeCustomerList("").stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val stats: StateFlow<HomeStats> = all.map { rows ->
        val today = Dates.today()
        val list = rows.orEmpty()
        HomeStats(
            dueWeek = list.count { it.matches(HomeFilter.DUE_WEEK, today) },
            overdue = list.count { it.matches(HomeFilter.OVERDUE, today) },
            unpaidKobo = list.sumOf { it.balanceKobo },
            unpaidCount = list.count { it.balanceKobo > 0 },
            ready = list.count { it.readyOrders > 0 },
            customers = list.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeStats())

    val rows: StateFlow<List<CustomerListRow>?> = combine(
        query.debounce(150).flatMapLatest { repo.observeCustomerList(it) },
        filter,
    ) { list, f ->
        val today = Dates.today()
        if (f == null) list else list.filter { it.matches(f, today) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun refreshDraft() {
        viewModelScope.launch {
            val json = repo.getDraft(DraftPhotos.ENTRY_KEY)
            draft.value = json?.let { EntryForm.fromJson(it) }?.let { DraftInfo(it.name.ifBlank { "—" }) }
        }
    }

    fun discardDraft() {
        viewModelScope.launch { repo.deleteDraft(DraftPhotos.ENTRY_KEY); draft.value = null }
    }

    fun toggleFilter(f: HomeFilter) { filter.value = if (filter.value == f) null else f }

    fun batteryGuideSeen() { viewModelScope.launch { settingsRepo.setBatteryGuideShown() } }
}
