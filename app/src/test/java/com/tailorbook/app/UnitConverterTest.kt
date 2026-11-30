package com.tailorbook.app

import com.tailorbook.app.domain.MeasureUnit
import com.tailorbook.app.domain.MeasurementValidator
import com.tailorbook.app.domain.UnitConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnitConverterTest {
    @Test fun inchToCm() {
        assertEquals(86.36, UnitConverter.fromInches(34.0, MeasureUnit.CM), 1e-9)
        assertEquals("86.5", UnitConverter.format(34.0, MeasureUnit.CM))
    }

    @Test fun cmToInch() {
        assertEquals(10.0, UnitConverter.toInches(25.4, MeasureUnit.CM), 1e-9)
    }

    @Test fun roundTripHasNoDrift() {
        // Stored value never changes when only the display unit is toggled.
        val stored = 34.25
        repeat(10) {
            UnitConverter.format(stored, MeasureUnit.CM)
            UnitConverter.format(stored, MeasureUnit.INCH)
        }
        assertEquals("34.25", UnitConverter.format(stored, MeasureUnit.INCH))
    }

    @Test fun roundsToQuarterInch() {
        assertEquals("34.25", UnitConverter.format(34.2, MeasureUnit.INCH))
        assertEquals("34", UnitConverter.format(34.1, MeasureUnit.INCH))
    }

    @Test fun parsesInputInEitherUnit() {
        assertEquals(34.5, MeasurementValidator.parseToInches("34,5", MeasureUnit.INCH)!!, 1e-9)
        assertEquals(10.0, MeasurementValidator.parseToInches("25.4", MeasureUnit.CM)!!, 1e-9)
        assertNull(MeasurementValidator.parseToInches("", MeasureUnit.INCH))
        assertNull(MeasurementValidator.parseToInches("-3", MeasureUnit.INCH))
        assertNull(MeasurementValidator.parseToInches("abc", MeasureUnit.INCH))
    }
}
