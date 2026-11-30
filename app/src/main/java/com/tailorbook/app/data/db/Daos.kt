package com.tailorbook.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {
    @Insert suspend fun insert(c: CustomerEntity): Long
    @Update suspend fun update(c: CustomerEntity)

    @Query("SELECT * FROM customers WHERE id = :id")
    fun observe(id: Long): Flow<CustomerEntity?>

    @Query("SELECT * FROM customers WHERE id = :id")
    suspend fun get(id: Long): CustomerEntity?

    @Query("SELECT * FROM customers WHERE phone = :phone AND archived = 0 LIMIT 1")
    suspend fun findByPhone(phone: String): CustomerEntity?

    @Query("UPDATE customers SET archived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("SELECT COUNT(*) FROM customers WHERE archived = 0")
    suspend fun count(): Int

    /**
     * Customer list with next delivery date, total unpaid balance and order counts.
     * Searching by digits also matches phone numbers stored as +234XXXXXXXXXX.
     */
    @Query(
        """
        SELECT c.*,
          (SELECT MIN(o.deliveryDate) FROM orders o WHERE o.customerId = c.id AND o.status != 'DELIVERED') AS nextDue,
          (SELECT IFNULL(SUM(MAX(o.totalKobo - IFNULL((SELECT SUM(p.amountKobo) FROM payments p WHERE p.orderId = o.id), 0), 0)), 0)
             FROM orders o WHERE o.customerId = c.id) AS balanceKobo,
          (SELECT COUNT(*) FROM orders o WHERE o.customerId = c.id AND o.status != 'DELIVERED') AS openOrders,
          (SELECT COUNT(*) FROM orders o WHERE o.customerId = c.id AND o.status = 'READY') AS readyOrders
        FROM customers c
        WHERE c.archived = 0
          AND (:q = '' OR c.name LIKE '%' || :q || '%' OR (:digits != '' AND c.phone LIKE '%' || :digits || '%'))
        ORDER BY CASE WHEN nextDue IS NULL THEN 1 ELSE 0 END, nextDue, c.name COLLATE NOCASE
        """
    )
    fun observeList(q: String, digits: String): Flow<List<CustomerListRow>>
}

@Dao
interface MeasurementDao {
    @Insert suspend fun insertSet(s: MeasurementSetEntity): Long
    @Insert suspend fun insertValues(v: List<MeasurementValueEntity>)

    @Query("SELECT * FROM measurement_sets WHERE customerId = :customerId ORDER BY createdAt DESC")
    fun observeSets(customerId: Long): Flow<List<MeasurementSetEntity>>

    @Query("SELECT * FROM measurement_sets WHERE id = :id")
    suspend fun getSet(id: Long): MeasurementSetEntity?

    @Query("SELECT * FROM measurement_sets WHERE customerId = :customerId ORDER BY createdAt DESC LIMIT 1")
    suspend fun latestSet(customerId: Long): MeasurementSetEntity?

    @Query("SELECT * FROM measurement_values WHERE setId = :setId ORDER BY sortOrder")
    suspend fun values(setId: Long): List<MeasurementValueEntity>

    @Query("SELECT * FROM measurement_values WHERE setId IN (:setIds) ORDER BY sortOrder")
    fun observeValues(setIds: List<Long>): Flow<List<MeasurementValueEntity>>

    /** Custom measurement names used before, for suggestion chips. */
    @Query("SELECT DISTINCT label FROM measurement_values WHERE `key` LIKE 'custom:%' AND label != '' ORDER BY label LIMIT 30")
    suspend fun customLabels(): List<String>
}

@Dao
interface OrderDao {
    @Insert suspend fun insert(o: OrderEntity): Long
    @Update suspend fun update(o: OrderEntity)

    @Insert suspend fun insertFabric(f: FabricDetailEntity): Long
    @Update suspend fun updateFabric(f: FabricDetailEntity)

    @Insert suspend fun insertPayment(p: PaymentEntity): Long

    @Query("SELECT * FROM orders WHERE id = :id")
    suspend fun get(id: Long): OrderEntity?

    @Query("SELECT * FROM fabric_details WHERE orderId = :orderId")
    suspend fun fabric(orderId: Long): FabricDetailEntity?

    @Query("SELECT * FROM fabric_details WHERE orderId = :orderId")
    fun observeFabric(orderId: Long): Flow<FabricDetailEntity?>

    @Query("SELECT * FROM payments WHERE orderId = :orderId ORDER BY paidAt")
    fun observePayments(orderId: Long): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE orderId = :orderId ORDER BY paidAt")
    suspend fun payments(orderId: Long): List<PaymentEntity>

    @Query(
        """
        SELECT o.*, IFNULL((SELECT SUM(p.amountKobo) FROM payments p WHERE p.orderId = o.id), 0) AS paidKobo,
               c.name AS customerName
        FROM orders o JOIN customers c ON c.id = o.customerId
        WHERE o.customerId = :customerId
        ORDER BY o.orderDate DESC, o.id DESC
        """
    )
    fun observeForCustomer(customerId: Long): Flow<List<OrderRow>>

    @Query(
        """
        SELECT o.*, IFNULL((SELECT SUM(p.amountKobo) FROM payments p WHERE p.orderId = o.id), 0) AS paidKobo,
               c.name AS customerName
        FROM orders o JOIN customers c ON c.id = o.customerId
        WHERE o.id = :id
        """
    )
    fun observeRow(id: Long): Flow<OrderRow?>

    @Query("UPDATE orders SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: String)

    @Query("SELECT COUNT(*) FROM orders")
    suspend fun count(): Int

    /** For the daily reminder: open orders due on or before :untilDay. */
    @Query(
        """
        SELECT o.id AS id, c.name AS customerName, o.deliveryDate AS deliveryDate, o.status AS status
        FROM orders o JOIN customers c ON c.id = o.customerId
        WHERE o.status != 'DELIVERED' AND c.archived = 0 AND o.deliveryDate <= :untilDay
        ORDER BY o.deliveryDate
        """
    )
    suspend fun dueUntil(untilDay: Long): List<DueOrder>

    // ---- Monthly summary ----
    @Query("SELECT COUNT(*) FROM orders WHERE orderDate BETWEEN :fromDay AND :toDay")
    suspend fun ordersCountBetween(fromDay: Long, toDay: Long): Int

    @Query("SELECT IFNULL(SUM(totalKobo), 0) FROM orders WHERE orderDate BETWEEN :fromDay AND :toDay")
    suspend fun ordersValueBetween(fromDay: Long, toDay: Long): Long

    @Query("SELECT IFNULL(SUM(amountKobo), 0) FROM payments WHERE paidAt BETWEEN :fromMillis AND :toMillis")
    suspend fun paymentsBetween(fromMillis: Long, toMillis: Long): Long

    @Query("SELECT COUNT(*) FROM orders WHERE status = 'DELIVERED' AND deliveryDate BETWEEN :fromDay AND :toDay")
    suspend fun deliveredBetween(fromDay: Long, toDay: Long): Int

    @Query("SELECT COUNT(*) FROM customers WHERE createdAt BETWEEN :fromMillis AND :toMillis")
    suspend fun newCustomersBetween(fromMillis: Long, toMillis: Long): Int

    @Query(
        """
        SELECT IFNULL(SUM(MAX(o.totalKobo - IFNULL((SELECT SUM(p.amountKobo) FROM payments p WHERE p.orderId = o.id), 0), 0)), 0)
        FROM orders o JOIN customers c ON c.id = o.customerId WHERE c.archived = 0
        """
    )
    suspend fun outstandingTotal(): Long

    @Query("SELECT style AS label, COUNT(*) AS count FROM orders WHERE orderDate BETWEEN :fromDay AND :toDay AND style != '' GROUP BY style ORDER BY count DESC LIMIT 5")
    suspend fun topStylesBetween(fromDay: Long, toDay: Long): List<LabelCount>

    @Query("SELECT f.fabricType AS label, COUNT(*) AS count FROM fabric_details f JOIN orders o ON o.id = f.orderId WHERE o.orderDate BETWEEN :fromDay AND :toDay GROUP BY f.fabricType ORDER BY count DESC LIMIT 5")
    suspend fun topFabricsBetween(fromDay: Long, toDay: Long): List<LabelCount>

    @Query("SELECT fabricPhotoPath FROM fabric_details WHERE fabricPhotoPath IS NOT NULL UNION SELECT stylePhotoPath FROM fabric_details WHERE stylePhotoPath IS NOT NULL UNION SELECT photoPath FROM customers WHERE photoPath IS NOT NULL")
    suspend fun allPhotoPaths(): List<String>
}

@Dao
interface DraftDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(d: DraftEntity)
    @Query("SELECT * FROM drafts WHERE `key` = :key") suspend fun get(key: String): DraftEntity?
    @Query("DELETE FROM drafts WHERE `key` = :key") suspend fun delete(key: String)
}
