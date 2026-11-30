package com.tailorbook.app.ui.entry

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tailorbook.app.data.EntrySave
import com.tailorbook.app.data.ImageStore
import com.tailorbook.app.data.MeasurementSetWithValues
import com.tailorbook.app.data.NewMeasurements
import com.tailorbook.app.data.NewOrder
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.data.TailorRepository
import com.tailorbook.app.data.db.CustomerEntity
import com.tailorbook.app.data.db.FabricDetailEntity
import com.tailorbook.app.domain.Gender
import com.tailorbook.app.domain.MeasureUnit
import com.tailorbook.app.domain.MeasurementTemplates
import com.tailorbook.app.domain.Money
import com.tailorbook.app.domain.NameValidator
import com.tailorbook.app.domain.OrderValidator
import com.tailorbook.app.domain.PhoneValidator
import com.tailorbook.app.domain.UnitConverter
import com.tailorbook.app.receipt.ReceiptService
import com.tailorbook.app.work.DraftPhotos
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface EntryEvent {
    data class DuplicatePhone(val existingId: Long, val existingName: String) : EntryEvent
    data class Saved(val customerId: Long, val orderId: Long?) : EntryEvent
    data class Error(val message: String) : EntryEvent
}

data class EntryUi(
    val loading: Boolean = true,
    val form: EntryForm = EntryForm(),
    val showErrors: Boolean = false,
    val draftSaved: Boolean = false,
    val saving: Boolean = false,
    val customLabelSuggestions: List<String> = emptyList(),
    val event: EntryEvent? = null,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class EntryViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: TailorRepository,
    private val settings: SettingsRepository,
    val images: ImageStore,
    private val receipts: ReceiptService,
) : ViewModel() {

    private val mode = EntryMode.valueOf(savedState.get<String>("mode") ?: EntryMode.NEW.name)
    private val customerId = savedState.get<Long>("customerId")?.takeIf { it > 0 }
    private val setId = savedState.get<Long>("setId")?.takeIf { it > 0 }
    private val resume = savedState.get<Boolean>("resume") ?: false

    private val _ui = MutableStateFlow(EntryUi())
    val ui: StateFlow<EntryUi> = _ui.asStateFlow()

    private val form get() = _ui.value.form

    /** Set once the entry is saved or discarded, so no late draft write brings it back. */
    @Volatile private var closed = false

    init {
        viewModelScope.launch {
            val initial = (if (resume) repo.getDraft(DraftPhotos.ENTRY_KEY)?.let { EntryForm.fromJson(it) } else null)
                ?: buildInitial()
            _ui.update { it.copy(loading = false, form = initial, customLabelSuggestions = repo.customLabels()) }
            // Auto-save the whole form 400 ms after the last change.
            _ui.map { it.form }.distinctUntilChanged().drop(1).debounce(400).collect { f ->
                val st = _ui.value
                if (!closed && !st.saving && st.event !is EntryEvent.Saved) writeDraft(f)
            }
        }
    }

    private suspend fun buildInitial(): EntryForm {
        val s = settings.current()
        val base = EntryForm(mode = mode, unit = s.defaultUnit, createdAt = System.currentTimeMillis())
        if (customerId == null) return base
        val c = repo.getCustomer(customerId) ?: return base
        val g = runCatching { Gender.valueOf(c.gender) }.getOrDefault(Gender.FEMALE)
        var f = base.copy(
            customerId = c.id, name = c.name, phone = PhoneValidator.display(c.phone),
            whatsappSame = c.whatsapp == c.phone, whatsapp = if (c.whatsapp == c.phone) "" else PhoneValidator.display(c.whatsapp),
            gender = g, address = c.address, photo = c.photoPath, template = g,
        )
        if (mode == EntryMode.NEW_ORDER || mode == EntryMode.UPDATE_MEASUREMENTS) {
            val set = setId?.let { repo.measurementSet(it) } ?: repo.latestMeasurementSet(c.id)
            if (set != null) f = f.prefill(set)
        }
        return f
    }

    private fun EntryForm.prefill(set: MeasurementSetWithValues): EntryForm {
        val tpl = runCatching { Gender.valueOf(set.set.template) }.getOrDefault(template)
        val std = set.values.filter { !MeasurementTemplates.isCustom(it.key) }
            .associate { it.key to MValue(UnitConverter.format(it.valueInches, unit), it.valueInches) }
        val cus = set.values.filter { MeasurementTemplates.isCustom(it.key) }
            .map { CustomMeasurement(it.label, MValue(UnitConverter.format(it.valueInches, unit), it.valueInches)) }
        val otherKeys = MeasurementTemplates.forGender(if (tpl == Gender.FEMALE) Gender.MALE else Gender.FEMALE).map { it.key }.toSet() -
            MeasurementTemplates.forGender(tpl).map { it.key }.toSet()
        return copy(
            existingSetId = set.set.id, template = tpl, values = std, customs = cus,
            measurementNotes = set.set.notes, showOtherTemplate = std.keys.any { it in otherKeys },
        )
    }

    // ---------- Editing ----------
    fun edit(transform: (EntryForm) -> EntryForm) = _ui.update { it.copy(form = transform(it.form), draftSaved = false) }

    fun editMeasurements(transform: (EntryForm) -> EntryForm) = edit { transform(it).copy(measurementsChanged = true) }

    fun setMeasurement(key: String, text: String) = editMeasurements { f -> f.copy(values = f.values + (key to f.typed(text))) }

    fun setCustom(index: Int, text: String) = editMeasurements { f ->
        f.copy(customs = f.customs.mapIndexed { i, c -> if (i == index) c.copy(value = f.typed(text)) else c })
    }

    fun addCustom(label: String) {
        val l = label.trim()
        if (l.isEmpty() || form.customs.any { it.label.equals(l, true) }) return
        editMeasurements { it.copy(customs = it.customs + CustomMeasurement(l, MValue())) }
    }

    fun removeCustom(index: Int) = editMeasurements { f -> f.copy(customs = f.customs.filterIndexed { i, _ -> i != index }) }

    fun setUnit(u: MeasureUnit) = edit { it.withUnit(u) }

    fun goTo(step: Step) = edit { f -> f.copy(stepIndex = f.steps.indexOf(step).coerceAtLeast(0)) }

    fun back(): Boolean {
        if (form.stepIndex == 0) return false
        edit { it.copy(stepIndex = it.stepIndex - 1) }
        return true
    }

    fun consumeEvent() = _ui.update { it.copy(event = null) }

    // ---------- Validation ----------
    fun customerErrors(f: EntryForm = form): Map<String, Int> = buildMap {
        if (!NameValidator.isValid(f.name)) put("name", com.tailorbook.app.R.string.err_name)
        if (!PhoneValidator.isValid(f.phone)) put("phone", com.tailorbook.app.R.string.err_phone)
        if (!f.whatsappSame && f.whatsapp.isNotBlank() && !PhoneValidator.isValid(f.whatsapp)) put("whatsapp", com.tailorbook.app.R.string.err_phone)
    }

    fun orderErrors(f: EntryForm = form): Map<String, Int> = buildMap {
        val total = Money.parseNairaToKobo(f.total)
        val deposit = Money.parseNairaToKobo(f.deposit)
        if (total == null || total == 0L) put("total", com.tailorbook.app.R.string.err_total)
        if (deposit == null) put("deposit", com.tailorbook.app.R.string.err_amount)
        if (f.fabricType.isBlank()) put("fabric", com.tailorbook.app.R.string.err_fabric)
        if (f.yards.isNotBlank() && f.yards.replace(',', '.').toDoubleOrNull() == null) put("yards", com.tailorbook.app.R.string.err_amount)
        if (total != null && deposit != null) {
            OrderValidator.validate(total, deposit, f.orderDate, f.deliveryDate).forEach { e ->
                when (e) {
                    OrderValidator.Error.DepositMoreThanTotal -> put("deposit", com.tailorbook.app.R.string.err_deposit)
                    OrderValidator.Error.DeliveryBeforeOrder -> put("delivery", com.tailorbook.app.R.string.err_delivery_before)
                    OrderValidator.Error.MissingDelivery -> put("delivery", com.tailorbook.app.R.string.err_delivery)
                    OrderValidator.Error.NegativeAmount -> put("total", com.tailorbook.app.R.string.err_amount)
                }
            }
        } else if (f.deliveryDate == null) put("delivery", com.tailorbook.app.R.string.err_delivery)
    }

    // ---------- Navigation between steps ----------
    fun next() {
        val f = form
        when (f.step) {
            Step.CUSTOMER -> {
                if (customerErrors().isNotEmpty()) { _ui.update { it.copy(showErrors = true) }; return }
                viewModelScope.launch {
                    val normalized = PhoneValidator.normalize(f.phone)!!
                    val existing = repo.findByPhone(normalized)
                    if (existing != null && existing.id != f.customerId && f.mode == EntryMode.NEW) {
                        _ui.update { it.copy(event = EntryEvent.DuplicatePhone(existing.id, existing.name)) }
                    } else advanceOrSave()
                }
            }
            Step.MEASUREMENTS -> advanceOrSave()
            Step.ORDER -> {
                if (orderErrors().isNotEmpty()) { _ui.update { it.copy(showErrors = true) }; return }
                advanceOrSave()
            }
            Step.SUMMARY -> save()
        }
    }

    /** User chose "Save as new" in the duplicate-phone dialog. */
    fun continueDespiteDuplicate() { consumeEvent(); advanceOrSave() }

    private fun advanceOrSave() {
        val f = form
        if (f.stepIndex >= f.steps.lastIndex) save()
        else _ui.update { it.copy(form = f.copy(stepIndex = f.stepIndex + 1), showErrors = false) }
    }

    // ---------- Save ----------
    private fun save() {
        if (_ui.value.saving) return
        val f = form
        _ui.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val phone = PhoneValidator.normalize(f.phone)
                val customer: CustomerEntity? = if (f.mode == EntryMode.NEW || f.mode == EntryMode.EDIT_CUSTOMER) {
                    val existing = f.customerId?.let { repo.getCustomer(it) }
                    val wa = if (f.whatsappSame || f.whatsapp.isBlank()) phone!! else PhoneValidator.normalize(f.whatsapp)!!
                    (existing ?: CustomerEntity(name = "", phone = "", whatsapp = "", gender = "")).copy(
                        name = f.name.trim(), phone = phone!!, whatsapp = wa, gender = f.gender.name,
                        address = f.address.trim(), photoPath = f.photo,
                    )
                } else null

                val needNewSet = when (f.mode) {
                    EntryMode.NEW, EntryMode.UPDATE_MEASUREMENTS -> true
                    EntryMode.NEW_ORDER -> f.measurementsChanged || f.existingSetId == null
                    EntryMode.EDIT_CUSTOMER -> false
                }
                val measurements = if (needNewSet) buildMeasurements(f) else null

                val order = if (f.mode == EntryMode.NEW || f.mode == EntryMode.NEW_ORDER) NewOrder(
                    style = f.style, orderDate = f.orderDate, deliveryDate = f.deliveryDate!!,
                    totalKobo = Money.parseNairaToKobo(f.total) ?: 0L, depositKobo = Money.parseNairaToKobo(f.deposit) ?: 0L,
                    status = f.status, notes = f.orderNotes,
                    fabric = FabricDetailEntity(
                        orderId = 0, fabricType = f.fabricType, fabricOther = f.fabricOther.trim(), colour = f.colour.trim(),
                        yards = f.yards.replace(',', '.').toDoubleOrNull(), fabricPhotoPath = f.fabricPhoto, stylePhotoPath = f.stylePhoto,
                    ),
                ) else null

                val ids = withContext(NonCancellable) {
                    val saved = repo.saveEntry(
                        EntrySave(
                            customer = customer, existingCustomerId = f.customerId, measurements = measurements,
                            existingSetId = if (needNewSet) null else f.existingSetId, order = order,
                        )
                    )
                    closed = true
                    repo.deleteDraft(DraftPhotos.ENTRY_KEY)
                    saved
                }
                _ui.update { it.copy(saving = false, event = EntryEvent.Saved(ids.customerId, ids.orderId)) }
            } catch (e: Exception) {
                _ui.update { it.copy(saving = false, event = EntryEvent.Error(e.message ?: "Save failed")) }
            }
        }
    }

    private fun buildMeasurements(f: EntryForm): NewMeasurements {
        val keys = MeasurementTemplates.forGender(f.template).map { it.key } +
            (if (f.showOtherTemplate) MeasurementTemplates.forGender(if (f.template == Gender.FEMALE) Gender.MALE else Gender.FEMALE).map { it.key } else emptyList())
        val std = keys.distinct().mapNotNull { k -> f.values[k]?.inches?.let { Triple(k, "", it) } }
        val cus = f.customs.mapNotNull { c -> c.value.inches?.let { Triple(MeasurementTemplates.customKey(c.label), c.label, it) } }
        return NewMeasurements(f.template.name, f.measurementNotes, std + cus)
    }

    // ---------- Drafts ----------
    private suspend fun writeDraft(f: EntryForm) {
        withContext(NonCancellable) { repo.putDraft(DraftPhotos.ENTRY_KEY, f.toJson()) }
        _ui.update { it.copy(draftSaved = true) }
    }

    /** Called on ON_PAUSE so a call or the home button never loses input. */
    fun flushDraft() {
        val s = _ui.value
        if (closed || s.loading || s.saving || s.event is EntryEvent.Saved) return
        viewModelScope.launch { writeDraft(s.form) }
    }

    fun discardDraft() {
        closed = true
        viewModelScope.launch { withContext(NonCancellable) { repo.deleteDraft(DraftPhotos.ENTRY_KEY) } }
    }

    // ---------- Receipt ----------
    fun shareReceipt(orderId: Long, asImage: Boolean, includeMeasurements: Boolean) {
        viewModelScope.launch {
            runCatching { receipts.share(orderId, asImage, includeMeasurements) }
                .onFailure { e -> _ui.update { it.copy(event = EntryEvent.Error(e.message ?: "Receipt failed")) } }
        }
    }
}
