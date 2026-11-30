package com.tailorbook.app.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class OrderStatus {
    PENDING, IN_PROGRESS, READY, DELIVERED;

    fun next(): OrderStatus = entries.getOrElse(ordinal + 1) { DELIVERED }

    companion object {
        fun parse(s: String?): OrderStatus = entries.firstOrNull { it.name == s } ?: PENDING
    }
}

val FABRIC_TYPES = listOf(
    "Ankara", "Lace", "Aso-Oke", "Adire", "Silk", "Chiffon", "Cotton",
    "Senator", "Brocade/Damask", "Satin", "Jersey", "Other",
)

val STYLE_SUGGESTIONS = listOf(
    "Buba & Iro", "Gown", "Skirt & Blouse", "Kaftan", "Agbada", "Senator",
    "Trouser", "Jumpsuit", "Iro & Buba", "Shirt", "Native (Top & Trouser)",
)

object Dates {
    private val fmt = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.UK)
    fun today(): Long = LocalDate.now().toEpochDay()
    fun format(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(fmt)
    fun formatMillis(millis: Long): String =
        java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(fmt)

    fun isOverdue(deliveryEpochDay: Long, status: OrderStatus, today: Long = today()): Boolean =
        status != OrderStatus.DELIVERED && deliveryEpochDay < today

    fun isDueWithin(deliveryEpochDay: Long, status: OrderStatus, days: Int, today: Long = today()): Boolean =
        status != OrderStatus.DELIVERED && deliveryEpochDay in today..(today + days)
}
