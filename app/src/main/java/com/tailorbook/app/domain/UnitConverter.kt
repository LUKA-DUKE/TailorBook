package com.tailorbook.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

enum class MeasureUnit { INCH, CM }

/**
 * Measurements are stored once, in inches (Double). Display converts and rounds:
 * inches to the nearest 0.25, centimetres to the nearest 0.5.
 */
object UnitConverter {
    const val CM_PER_INCH = 2.54

    fun toInches(value: Double, from: MeasureUnit): Double =
        if (from == MeasureUnit.INCH) value else value / CM_PER_INCH

    fun fromInches(inches: Double, to: MeasureUnit): Double =
        if (to == MeasureUnit.INCH) inches else inches * CM_PER_INCH

    fun roundForDisplay(value: Double, unit: MeasureUnit): Double {
        val step = if (unit == MeasureUnit.INCH) 0.25 else 0.5
        return BigDecimal(value / step).setScale(0, RoundingMode.HALF_UP).toDouble() * step
    }

    /** 34.0 -> "34", 34.25 -> "34.25", 86.5 -> "86.5" */
    fun format(inches: Double, unit: MeasureUnit): String {
        val v = roundForDisplay(fromInches(inches, unit), unit)
        return BigDecimal(v).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    }

    fun suffix(unit: MeasureUnit): String = if (unit == MeasureUnit.INCH) "in" else "cm"
}
