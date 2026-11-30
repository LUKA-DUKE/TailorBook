package com.tailorbook.app.data

import androidx.room.withTransaction
import com.tailorbook.app.data.db.AppDatabase
import com.tailorbook.app.data.db.CustomerEntity
import com.tailorbook.app.data.db.CustomerListRow
import com.tailorbook.app.data.db.DraftEntity
import com.tailorbook.app.data.db.FabricDetailEntity
import com.tailorbook.app.data.db.MeasurementSetEntity
import com.tailorbook.app.data.db.MeasurementValueEntity
import com.tailorbook.app.data.db.OrderEntity
import com.tailorbook.app.data.db.OrderRow
import com.tailorbook.app.data.db.PaymentEntity
import com.tailorbook.app.domain.OrderStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class MeasurementSetWithValues(val set: MeasurementSetEntity, val values: List<MeasurementValueEntity>)

/** Everything the entry wizard saves, in one transaction. Null parts are skipped. */
data class EntrySave(
    val customer: CustomerEntity?,              // null = keep existing customer (existingCustomerId)
    val existingCustomerId: Long?,
    val measurements: NewMeasurements?,         // null = reuse existingSetId
    val existingSetId: Long?,
    val order: NewOrder?,                       // null = no order (e.g. update measurements only)
)

data class NewMeasurements(val template: String, val notes: String, val values: List<Triple<String, String, Double>>)

data class NewOrder(
    val style: String,
    val orderDate: Long,
    val deliveryDate: Long,
    val totalKobo: Long,
    val depositKobo: Long,
    val status: OrderStatus,
    val notes: String,
    val fabric: FabricDetailEntity,             // orderId filled in on save
)

data class MonthSummary(
    val month: java.time.YearMonth,
    val ordersTaken: Int,
    val ordersValueKobo: Long,
    val receivedKobo: Long,
    val delivered: Int,
    val newCustomers: Int,
    val outstandingKobo: Long,
    val topStyles: List<com.tailorbook.app.data.db.LabelCount>,
    val topFabrics: List<com.tailorbook.app.data.db.LabelCount>,
)

data class SavedIds(val customerId: Long, val setId: Long?, val orderId: Long?)

@Singleton
class TailorRepository @Inject constructor(
    private val db: AppDatabase,
    private val images: ImageStore,
) {
    private val customers = db.customers()
    private val measurements = db.measurements()
    private val orders = db.orders()
    private val drafts = db.drafts()

    fun observeCustomerList(query: String): Flow<List<CustomerListRow>> {
        val q = query.trim()
        var digits = q.filter { it.isDigit() }
        if (digits.startsWith("0")) digits = digits.drop(1) // 0803… matches +234803…
        return customers.observeList(q, digits)
    }

    fun observeCustomer(id: Long) = customers.observe(id)
    suspend fun getCustomer(id: Long) = customers.get(id)
    suspend fun findByPhone(phone: String) = customers.findByPhone(phone)
    suspend fun updateCustomer(c: CustomerEntity) = customers.update(c)
    suspend fun archiveCustomer(id: Long, archived: Boolean) = customers.setArchived(id, archived)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMeasurementSets(customerId: Long): Flow<List<MeasurementSetWithValues>> =
        measurements.observeSets(customerId).flatMapLatest { sets ->
            if (sets.isEmpty()) flowOf(emptyList())
            else measurements.observeValues(sets.map { it.id }).map { values ->
                val byId = values.groupBy { it.setId }
                sets.map { MeasurementSetWithValues(it, byId[it.id].orEmpty()) }
            }
        }

    suspend fun measurementSet(setId: Long): MeasurementSetWithValues? {
        val s = measurements.getSet(setId) ?: return null
        return MeasurementSetWithValues(s, measurements.values(setId))
    }

    suspend fun latestMeasurementSet(customerId: Long): MeasurementSetWithValues? =
        measurements.latestSet(customerId)?.let { MeasurementSetWithValues(it, measurements.values(it.id)) }

    suspend fun customLabels(): List<String> = measurements.customLabels()

    fun observeOrdersForCustomer(customerId: Long): Flow<List<OrderRow>> = orders.observeForCustomer(customerId)
    fun observeOrder(id: Long): Flow<OrderRow?> = orders.observeRow(id)
    fun observeFabric(orderId: Long) = orders.observeFabric(orderId)
    fun observePayments(orderId: Long) = orders.observePayments(orderId)
    suspend fun getOrder(id: Long) = orders.get(id)
    suspend fun getFabric(orderId: Long) = orders.fabric(orderId)
    suspend fun getPayments(orderId: Long) = orders.payments(orderId)

    /** Edits the main order details after saving. Payments are kept as they are. */
    suspend fun updateOrderDetails(orderId: Long, style: String, deliveryDate: Long, totalKobo: Long, notes: String) {
        val o = orders.get(orderId) ?: return
        orders.update(o.copy(style = style.trim(), deliveryDate = deliveryDate, totalKobo = totalKobo, notes = notes.trim()))
    }

    suspend fun setStatus(orderId: Long, status: OrderStatus) = orders.setStatus(orderId, status.name)

    suspend fun addPayment(orderId: Long, amountKobo: Long, note: String = "") {
        if (amountKobo > 0) orders.insertPayment(PaymentEntity(orderId = orderId, amountKobo = amountKobo, note = note))
    }

    /** Marks delivered and, if asked, records the remaining balance as paid. One transaction. */
    suspend fun markDelivered(orderId: Long, settleBalance: Boolean) = db.withTransaction {
        val o = orders.get(orderId) ?: return@withTransaction
        if (settleBalance) {
            val paid = orders.payments(orderId).sumOf { it.amountKobo }
            val remaining = o.totalKobo - paid
            if (remaining > 0) orders.insertPayment(PaymentEntity(orderId = orderId, amountKobo = remaining, note = "Balance on delivery"))
        }
        orders.setStatus(orderId, OrderStatus.DELIVERED.name)
    }

    /** Saves customer + measurements + order + fabric + deposit atomically: all or nothing. */
    suspend fun saveEntry(e: EntrySave): SavedIds = db.withTransaction {
        val customerId = when {
            e.customer != null && e.customer.id == 0L -> customers.insert(e.customer)
            e.customer != null -> { customers.update(e.customer); e.customer.id }
            else -> requireNotNull(e.existingCustomerId) { "Customer missing" }
        }

        val setId: Long? = if (e.measurements != null && e.measurements.values.isNotEmpty()) {
            val id = measurements.insertSet(
                MeasurementSetEntity(customerId = customerId, template = e.measurements.template, notes = e.measurements.notes.trim())
            )
            measurements.insertValues(e.measurements.values.mapIndexed { i, (key, label, inches) ->
                MeasurementValueEntity(setId = id, key = key, label = label, valueInches = inches, sortOrder = i)
            })
            id
        } else e.existingSetId

        val orderId: Long? = e.order?.let { o ->
            val id = orders.insert(
                OrderEntity(
                    customerId = customerId, measurementSetId = setId, style = o.style.trim(),
                    orderDate = o.orderDate, deliveryDate = o.deliveryDate, totalKobo = o.totalKobo,
                    status = o.status.name, notes = o.notes.trim(),
                )
            )
            orders.insertFabric(o.fabric.copy(id = 0, orderId = id))
            if (o.depositKobo > 0) orders.insertPayment(PaymentEntity(orderId = id, amountKobo = o.depositKobo, note = "Deposit"))
            id
        }
        SavedIds(customerId, setId, orderId)
    }

    /** Figures for one calendar month (fully offline). */
    suspend fun monthSummary(month: java.time.YearMonth): MonthSummary {
        val zone = java.time.ZoneId.systemDefault()
        val fromDay = month.atDay(1).toEpochDay()
        val toDay = month.atEndOfMonth().toEpochDay()
        val fromMs = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val toMs = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        return MonthSummary(
            month = month,
            ordersTaken = orders.ordersCountBetween(fromDay, toDay),
            ordersValueKobo = orders.ordersValueBetween(fromDay, toDay),
            receivedKobo = orders.paymentsBetween(fromMs, toMs),
            delivered = orders.deliveredBetween(fromDay, toDay),
            newCustomers = orders.newCustomersBetween(fromMs, toMs),
            outstandingKobo = orders.outstandingTotal(),
            topStyles = orders.topStylesBetween(fromDay, toDay),
            topFabrics = orders.topFabricsBetween(fromDay, toDay),
        )
    }

    suspend fun counts(): Pair<Int, Int> = customers.count() to orders.count()

    // ---- Drafts ----
    suspend fun getDraft(key: String): String? = drafts.get(key)?.json
    suspend fun putDraft(key: String, json: String) = drafts.put(DraftEntity(key, json))
    suspend fun deleteDraft(key: String) = drafts.delete(key)

    suspend fun cleanOrphanPhotos(extraKeep: Set<String>) {
        images.cleanOrphans(orders.allPhotoPaths().toSet() + extraKeep)
    }
}
