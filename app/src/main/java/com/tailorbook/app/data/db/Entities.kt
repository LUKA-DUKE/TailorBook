package com.tailorbook.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "customers",
    indices = [Index("name"), Index("phone")],
)
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Normalised +234XXXXXXXXXX */
    val phone: String,
    val whatsapp: String,
    /** "FEMALE" / "MALE" */
    val gender: String,
    val address: String = "",
    val photoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val archived: Boolean = false,
)

/** A dated snapshot of a customer's measurements. Orders point at one snapshot. */
@Entity(
    tableName = "measurement_sets",
    foreignKeys = [ForeignKey(
        entity = CustomerEntity::class, parentColumns = ["id"], childColumns = ["customerId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("customerId")],
)
data class MeasurementSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    /** The template used: "FEMALE" / "MALE" */
    val template: String,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "measurement_values",
    foreignKeys = [ForeignKey(
        entity = MeasurementSetEntity::class, parentColumns = ["id"], childColumns = ["setId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("setId")],
)
data class MeasurementValueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val setId: Long,
    /** Standard key (e.g. "bust") or "custom:<label>" */
    val key: String,
    /** Display label for custom keys; empty for standard keys (label comes from strings.xml). */
    val label: String = "",
    /** Always stored in inches. */
    val valueInches: Double,
    val sortOrder: Int,
)

@Entity(
    tableName = "orders",
    foreignKeys = [
        ForeignKey(entity = CustomerEntity::class, parentColumns = ["id"], childColumns = ["customerId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = MeasurementSetEntity::class, parentColumns = ["id"], childColumns = ["measurementSetId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("customerId"), Index("measurementSetId"), Index("deliveryDate"), Index("status")],
)
data class OrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val measurementSetId: Long?,
    val style: String,
    /** LocalDate.toEpochDay() */
    val orderDate: Long,
    val deliveryDate: Long,
    val totalKobo: Long,
    /** OrderStatus name */
    val status: String,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "fabric_details",
    foreignKeys = [ForeignKey(
        entity = OrderEntity::class, parentColumns = ["id"], childColumns = ["orderId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index(value = ["orderId"], unique = true)],
)
data class FabricDetailEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val fabricType: String,
    val fabricOther: String = "",
    val colour: String = "",
    val yards: Double? = null,
    val fabricPhotoPath: String? = null,
    val stylePhotoPath: String? = null,
)

/** Deposit is stored as the first payment. Balance = total − sum(payments). */
@Entity(
    tableName = "payments",
    foreignKeys = [ForeignKey(
        entity = OrderEntity::class, parentColumns = ["id"], childColumns = ["orderId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("orderId")],
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val amountKobo: Long,
    val paidAt: Long = System.currentTimeMillis(),
    val note: String = "",
)

/** Auto-saved unfinished form, so nothing is lost on a power cut or call. */
@Entity(tableName = "drafts")
data class DraftEntity(
    @PrimaryKey val key: String,
    val json: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

// ---------- Query result types ----------

data class CustomerListRow(
    @Embedded val customer: CustomerEntity,
    @ColumnInfo(name = "nextDue") val nextDue: Long?,
    @ColumnInfo(name = "balanceKobo") val balanceKobo: Long,
    @ColumnInfo(name = "openOrders") val openOrders: Int,
    @ColumnInfo(name = "readyOrders") val readyOrders: Int,
)

data class OrderRow(
    @Embedded val order: OrderEntity,
    @ColumnInfo(name = "paidKobo") val paidKobo: Long,
    @ColumnInfo(name = "customerName") val customerName: String,
)

data class DueOrder(
    val id: Long,
    val customerName: String,
    val deliveryDate: Long,
    val status: String,
)

data class LabelCount(val label: String, val count: Int)
