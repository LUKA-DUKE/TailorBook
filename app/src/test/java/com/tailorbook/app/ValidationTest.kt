package com.tailorbook.app

import com.tailorbook.app.domain.MeasurementValidator
import com.tailorbook.app.domain.NameValidator
import com.tailorbook.app.domain.PhoneValidator
import com.tailorbook.app.domain.PinHasher
import com.tailorbook.app.domain.RangeCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidationTest {
    @Test fun acceptsNigerianFormats() {
        listOf("08031234567", "0803 123 4567", "+2348031234567", "2348031234567", "07011112222", "09151234567")
            .forEach { assertTrue(it, PhoneValidator.isValid(it)) }
    }

    @Test fun rejectsBadNumbers() {
        listOf("0803123456", "080312345678", "06031234567", "08231234567", "12345", "", "+447911123456")
            .forEach { assertFalse(it, PhoneValidator.isValid(it)) }
    }

    @Test fun normalizesAndDisplays() {
        assertEquals("+2348031234567", PhoneValidator.normalize("0803 123 4567"))
        assertEquals("0803 123 4567", PhoneValidator.display("+2348031234567"))
        assertNull(PhoneValidator.normalize("123"))
    }

    @Test fun nameNeedsTwoLetters() {
        assertTrue(NameValidator.isValid("Ada"))
        assertFalse(NameValidator.isValid(" A "))
    }

    @Test fun plausibleRangesWarnButAllow() {
        assertEquals(RangeCheck.OK, MeasurementValidator.check("bust", 36.0))
        assertEquals(RangeCheck.UNUSUAL, MeasurementValidator.check("bust", 120.0))
        assertEquals(RangeCheck.EMPTY, MeasurementValidator.check("bust", null))
        assertEquals(RangeCheck.OK, MeasurementValidator.check("custom:wrapper", 80.0))
    }

    @Test fun pinHashVerifies() {
        val salt = PinHasher.newSalt()
        val h = PinHasher.hash("1234", salt)
        assertTrue(PinHasher.verify("1234", salt, h))
        assertFalse(PinHasher.verify("4321", salt, h))
        assertFalse(PinHasher.isValidPin("12a4"))
    }
}
