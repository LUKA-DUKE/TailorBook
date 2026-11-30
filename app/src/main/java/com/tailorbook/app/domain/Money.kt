package com.tailorbook.app.domain

import java.text.NumberFormat
import java.util.Locale

/** Money is kept as whole kobo (Long) to avoid floating-point errors. ₦1 = 100 kobo. */
object Money {
    /** "12,500" or "12500" -> 1_250_000 kobo. Returns null for invalid input. Empty -> 0. */
    fun parseNairaToKobo(text: String): Long? {
        val t = text.replace(",", "").replace("₦", "").trim()
        if (t.isEmpty()) return 0L
        if (!t.all { it.isDigit() }) return null
        if (t.length > 12) return null
        return t.toLong() * 100
    }

    fun format(kobo: Long): String {
        val naira = kobo / 100
        val nf = NumberFormat.getIntegerInstance(Locale.US)
        val sign = if (naira < 0) "-" else ""
        return "$sign₦${nf.format(kotlin.math.abs(naira))}"
    }

    /** For edit fields: 1_250_000 -> "12500" */
    fun toInputText(kobo: Long): String = if (kobo == 0L) "" else (kobo / 100).toString()

    /** Balance is never negative; overpayment is shown as zero balance. */
    fun balance(totalKobo: Long, paidKobo: Long): Long = (totalKobo - paidKobo).coerceAtLeast(0L)

    fun balance(totalKobo: Long, payments: List<Long>): Long = balance(totalKobo, payments.sum())
}
