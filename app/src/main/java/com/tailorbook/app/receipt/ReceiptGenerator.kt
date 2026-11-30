package com.tailorbook.app.receipt

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.tailorbook.app.R
import com.tailorbook.app.data.AppSettings
import com.tailorbook.app.data.db.CustomerEntity
import com.tailorbook.app.data.db.FabricDetailEntity
import com.tailorbook.app.data.db.MeasurementValueEntity
import com.tailorbook.app.data.db.OrderEntity
import com.tailorbook.app.data.db.PaymentEntity
import com.tailorbook.app.domain.Dates
import com.tailorbook.app.domain.MeasureUnit
import com.tailorbook.app.domain.Money
import com.tailorbook.app.domain.OrderStatus
import com.tailorbook.app.domain.PhoneValidator
import com.tailorbook.app.domain.UnitConverter
import com.tailorbook.app.ui.measurementLabel
import com.tailorbook.app.ui.statusLabel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class ReceiptData(
    val settings: AppSettings,
    val logoFile: File?,
    val customer: CustomerEntity,
    val order: OrderEntity,
    val fabric: FabricDetailEntity?,
    val payments: List<PaymentEntity>,
    val measurements: List<MeasurementValueEntity>,
    val unit: MeasureUnit,
    val includeMeasurements: Boolean,
)

/**
 * Draws the receipt with Android's built-in PdfDocument / Canvas. No third-party library,
 * no network. The same drawing code makes an A5 PDF or a PNG image.
 */
@Singleton
class ReceiptGenerator @Inject constructor(@ApplicationContext private val context: Context) {

    // A5 at 72 dpi = 420 x 595 points.
    private val pageW = 420
    private val pageH = 595
    private val margin = 28f

    suspend fun pdf(data: ReceiptData): File = withContext(Dispatchers.Default) {
        val doc = PdfDocument()
        // A5 page; long receipts (many measurements) use a taller single page instead of splitting.
        val height = maxOf(pageH, (measureHeight(data) + margin).toInt())
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, height, 1).create())
        draw(page.canvas, data, pageW.toFloat())
        doc.finishPage(page)
        val file = outFile(data, "pdf")
        try {
            FileOutputStream(file).use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
        file
    }

    suspend fun png(data: ReceiptData): File = withContext(Dispatchers.Default) {
        val scale = 2f // 840 px wide, sharp on WhatsApp, still small.
        val h = maxOf(pageH.toFloat(), measureHeight(data) + margin)
        val bmp = Bitmap.createBitmap((pageW * scale).toInt(), (h * scale).toInt(), Bitmap.Config.RGB_565)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        c.scale(scale, scale)
        draw(c, data, pageW.toFloat())
        val file = outFile(data, "png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        file
    }

    private fun outFile(data: ReceiptData, ext: String): File {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3_600_000) it.delete() }
        val safeName = data.customer.name.replace(Regex("[^A-Za-z0-9]+"), "_").take(30)
        return File(dir, "Receipt_${data.order.id}_$safeName.$ext")
    }

    private fun measureHeight(data: ReceiptData): Float {
        // Recorder canvas: run the drawing on a throwaway bitmap-free canvas to get the height.
        val probe = HeightProbe()
        draw(probe, data, pageW.toFloat())
        return probe.maxY
    }

    private class HeightProbe : Canvas() {
        var maxY = 0f
        override fun drawText(text: String, x: Float, y: Float, paint: Paint) { if (y > maxY) maxY = y }
        override fun drawLine(startX: Float, startY: Float, stopX: Float, stopY: Float, paint: Paint) { if (stopY > maxY) maxY = stopY }
        override fun drawRect(rect: RectF, paint: Paint) { if (rect.bottom > maxY) maxY = rect.bottom }
        override fun drawRoundRect(rect: RectF, rx: Float, ry: Float, paint: Paint) { if (rect.bottom > maxY) maxY = rect.bottom }
        override fun drawCircle(cx: Float, cy: Float, radius: Float, paint: Paint) { if (cy + radius > maxY) maxY = cy + radius }
        override fun drawBitmap(bitmap: Bitmap, src: android.graphics.Rect?, dst: RectF, paint: Paint?) { if (dst.bottom > maxY) maxY = dst.bottom }
    }

    private fun draw(c: Canvas, d: ReceiptData, width: Float) {
        val brand = Color.parseColor("#0B6E4F")
        val ink = Color.parseColor("#1C1B1A")
        val muted = Color.parseColor("#5F5B55")
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 17f; typeface = Typeface.DEFAULT_BOLD }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 10.5f }
        val bold = Paint(body).apply { typeface = Typeface.DEFAULT_BOLD }
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = muted; textSize = 9f }
        val head = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brand; textSize = 10f; typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.08f }
        val line = Paint().apply { color = Color.parseColor("#DDD8CF"); strokeWidth = 0.8f }
        val right = Paint(body).apply { textAlign = Paint.Align.RIGHT }
        val rightBold = Paint(bold).apply { textAlign = Paint.Align.RIGHT; textSize = 12f }

        var y = margin
        val s = d.settings
        val businessName = s.businessName.ifBlank { context.getString(R.string.app_name) }

        // Header: logo (or initials) + business name + contact
        val logoSize = 44f
        val logo = d.logoFile?.let { BitmapFactory.decodeFile(it.path) }
        if (logo != null) {
            c.drawBitmap(logo, null, RectF(margin, y, margin + logoSize, y + logoSize), null)
        } else {
            val circle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brand }
            c.drawCircle(margin + logoSize / 2, y + logoSize / 2, logoSize / 2, circle)
            val initials = businessName.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
            val ip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
            c.drawText(initials, margin + logoSize / 2, y + logoSize / 2 + 6f, ip)
        }
        val tx = margin + logoSize + 12f
        c.drawText(businessName, tx, y + 16f, title)
        val contact = listOf(s.ownerName, s.ownerPhone.takeIf { it.isNotBlank() }?.let { PhoneValidator.display(it) })
            .filterNotNull().filter { it.isNotBlank() }.joinToString("  ·  ")
        c.drawText(contact, tx, y + 31f, small)
        y += logoSize + 14f

        c.drawText(context.getString(R.string.receipt_title), margin, y, head)
        c.drawText(context.getString(R.string.receipt_no, d.order.id), width - margin, y, Paint(small).apply { textAlign = Paint.Align.RIGHT })
        y += 6f; c.drawLine(margin, y, width - margin, y, line); y += 16f

        fun row(label: String, value: String) {
            c.drawText(label, margin, y, small)
            c.drawText(value, margin + 100f, y, body)
            y += 15f
        }

        row(context.getString(R.string.label_customer), d.customer.name)
        row(context.getString(R.string.label_phone), PhoneValidator.display(d.customer.phone))
        row(context.getString(R.string.label_order_date), Dates.format(d.order.orderDate))
        row(context.getString(R.string.label_delivery_date), Dates.format(d.order.deliveryDate))
        row(context.getString(R.string.label_status), statusLabel(context, OrderStatus.parse(d.order.status)))
        y += 4f

        c.drawText(context.getString(R.string.receipt_order_details), margin, y, head)
        y += 6f; c.drawLine(margin, y, width - margin, y, line); y += 16f
        row(context.getString(R.string.label_style), d.order.style.ifBlank { "-" })
        d.fabric?.let { f ->
            val fabricName = if (f.fabricType == "Other" && f.fabricOther.isNotBlank()) f.fabricOther else f.fabricType
            row(context.getString(R.string.label_fabric), fabricName)
            if (f.colour.isNotBlank()) row(context.getString(R.string.label_colour), f.colour)
            f.yards?.let { row(context.getString(R.string.label_yards), UnitConverter.format(it, MeasureUnit.INCH)) }
        }
        if (d.order.notes.isNotBlank()) row(context.getString(R.string.label_notes), d.order.notes.take(60))
        y += 4f

        if (d.includeMeasurements && d.measurements.isNotEmpty()) {
            c.drawText(context.getString(R.string.receipt_measurements, UnitConverter.suffix(d.unit)), margin, y, head)
            y += 6f; c.drawLine(margin, y, width - margin, y, line); y += 15f
            val colW = (width - 2 * margin) / 2
            d.measurements.forEachIndexed { i, m ->
                val x = margin + (i % 2) * colW
                c.drawText(measurementLabel(context, m.key, m.label), x, y, small)
                c.drawText(UnitConverter.format(m.valueInches, d.unit), x + colW - 12f, y, right)
                if (i % 2 == 1 || i == d.measurements.lastIndex) y += 14f
            }
            y += 4f
        }

        // Money box
        val paid = d.payments.sumOf { it.amountKobo }
        val balance = Money.balance(d.order.totalKobo, paid)
        y += 4f
        val boxTop = y
        val box = RectF(margin, boxTop, width - margin, boxTop + 70f)
        c.drawRoundRect(box, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1EEE7") })
        y += 20f
        c.drawText(context.getString(R.string.label_total), margin + 12f, y, body)
        c.drawText(Money.format(d.order.totalKobo), width - margin - 12f, y, right); y += 18f
        c.drawText(context.getString(R.string.label_paid), margin + 12f, y, body)
        c.drawText(Money.format(paid), width - margin - 12f, y, right); y += 20f
        c.drawText(context.getString(R.string.label_balance), margin + 12f, y, bold)
        c.drawText(
            if (balance == 0L) context.getString(R.string.paid_in_full) else Money.format(balance),
            width - margin - 12f, y,
            Paint(rightBold).apply { color = if (balance == 0L) brand else Color.parseColor("#B3261E") },
        )
        y = box.bottom + 20f

        c.drawText(context.getString(R.string.receipt_thanks), width / 2, y, Paint(small).apply { textAlign = Paint.Align.CENTER })
        y += 12f
        c.drawText(context.getString(R.string.receipt_generated, Dates.formatMillis(System.currentTimeMillis())), width / 2, y, Paint(small).apply { textAlign = Paint.Align.CENTER; textSize = 8f })
    }
}
