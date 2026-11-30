package com.tailorbook.app.receipt

import android.content.Context
import com.tailorbook.app.data.ImageStore
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.data.TailorRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Loads everything for one order and makes + shares the receipt. Fully offline. */
@Singleton
class ReceiptService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: TailorRepository,
    private val settings: SettingsRepository,
    private val images: ImageStore,
    private val generator: ReceiptGenerator,
) {
    suspend fun build(orderId: Long, asImage: Boolean, includeMeasurements: Boolean): File {
        val order = requireNotNull(repo.getOrder(orderId)) { "Order not found" }
        val customer = requireNotNull(repo.getCustomer(order.customerId)) { "Customer not found" }
        val s = settings.current()
        val data = ReceiptData(
            settings = s,
            logoFile = images.file(s.logoPath),
            customer = customer,
            order = order,
            fabric = repo.getFabric(orderId),
            payments = repo.getPayments(orderId),
            measurements = order.measurementSetId?.let { repo.measurementSet(it)?.values }.orEmpty(),
            unit = s.defaultUnit,
            includeMeasurements = includeMeasurements,
        )
        return if (asImage) generator.png(data) else generator.pdf(data)
    }

    suspend fun share(orderId: Long, asImage: Boolean, includeMeasurements: Boolean) {
        val file = build(orderId, asImage, includeMeasurements)
        ShareUtil.share(context, file, if (asImage) "image/png" else "application/pdf")
    }
}
