package com.tailorbook.app.domain

/**
 * Nigerian phone number rules.
 * Accepts 08031234567, 0803 123 4567, +2348031234567, 2348031234567.
 * Mobile prefixes: 070x, 080x, 081x, 090x, 091x (MTN, Glo, Airtel, 9mobile).
 */
object PhoneValidator {
    private val pattern = Regex("^(?:\\+?234|0)([789][01]\\d{8})$")

    private fun clean(input: String): String = input.filter { it.isDigit() || it == '+' }

    fun isValid(input: String): Boolean = pattern.matches(clean(input))

    /** Returns +234XXXXXXXXXX or null if invalid. */
    fun normalize(input: String): String? {
        val m = pattern.matchEntire(clean(input)) ?: return null
        return "+234" + m.groupValues[1]
    }

    /** +2348031234567 -> 0803 123 4567 */
    fun display(normalized: String): String {
        val local = normalize(normalized)?.let { "0" + it.removePrefix("+234") } ?: return normalized
        return "${local.substring(0, 4)} ${local.substring(4, 7)} ${local.substring(7)}"
    }

    /** International digits without + for WhatsApp-style links (not used for networking). */
    fun digitsOnly(normalized: String): String = normalized.removePrefix("+")
}

object NameValidator {
    fun isValid(name: String): Boolean = name.trim().length >= 2
}

/** Result of a plausibility check. Warnings never block saving. */
enum class RangeCheck { OK, EMPTY, UNUSUAL, INVALID }

object MeasurementValidator {
    /** value is in inches. */
    fun check(key: String, valueInches: Double?): RangeCheck {
        if (valueInches == null) return RangeCheck.EMPTY
        if (valueInches <= 0.0 || valueInches.isNaN()) return RangeCheck.INVALID
        val range = MeasurementTemplates.rangeFor(key) ?: return RangeCheck.OK
        return if (valueInches in range) RangeCheck.OK else RangeCheck.UNUSUAL
    }

    /** Parses user input in the given unit, returns inches or null. Accepts "34", "34.5", "34,5". */
    fun parseToInches(text: String, unit: MeasureUnit): Double? {
        val t = text.trim().replace(',', '.')
        if (t.isEmpty()) return null
        val v = t.toDoubleOrNull() ?: return null
        if (v <= 0 || v > 1000) return null
        return UnitConverter.toInches(v, unit)
    }
}

object OrderValidator {
    sealed interface Error {
        data object DepositMoreThanTotal : Error
        data object DeliveryBeforeOrder : Error
        data object MissingDelivery : Error
        data object NegativeAmount : Error
    }

    fun validate(totalKobo: Long, depositKobo: Long, orderEpochDay: Long, deliveryEpochDay: Long?): List<Error> {
        val errors = mutableListOf<Error>()
        if (totalKobo < 0 || depositKobo < 0) errors += Error.NegativeAmount
        if (depositKobo > totalKobo) errors += Error.DepositMoreThanTotal
        if (deliveryEpochDay == null) errors += Error.MissingDelivery
        else if (deliveryEpochDay < orderEpochDay) errors += Error.DeliveryBeforeOrder
        return errors
    }
}
