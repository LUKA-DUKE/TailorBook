package com.tailorbook.app

import com.tailorbook.app.domain.Gender
import com.tailorbook.app.domain.MeasureUnit
import com.tailorbook.app.domain.OrderStatus
import com.tailorbook.app.ui.entry.CustomMeasurement
import com.tailorbook.app.ui.entry.EntryForm
import com.tailorbook.app.ui.entry.EntryMode
import com.tailorbook.app.ui.entry.MValue
import com.tailorbook.app.work.DraftPhotos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A half-filled form must come back exactly after a power cut (draft JSON round trip). */
class DraftRecoveryTest {
    private val form = EntryForm(
        mode = EntryMode.NEW, stepIndex = 2, name = "Adebisi Okafor", phone = "0803 123 4567",
        whatsappSame = false, whatsapp = "0905 555 1234", gender = Gender.FEMALE, photo = "abc.jpg",
        unit = MeasureUnit.CM, values = mapOf("bust" to MValue("91.5", 36.02), "waist" to MValue("", null)),
        customs = listOf(CustomMeasurement("Wrapper length", MValue("100", 39.37))),
        fabricType = "Ankara", yards = "6", fabricPhoto = "f.jpg", total = "25000", deposit = "10000",
        deliveryDate = 20_000L, status = OrderStatus.IN_PROGRESS,
    )

    @Test fun roundTrip() {
        assertEquals(form, EntryForm.fromJson(form.toJson()))
    }

    @Test fun corruptDraftIsIgnoredNotCrashing() {
        assertNull(EntryForm.fromJson("{not json"))
    }

    @Test fun draftPhotosAreProtectedFromCleanup() {
        assertEquals(setOf("abc.jpg", "f.jpg"), DraftPhotos.fromDraft(form.toJson()))
    }

    @Test fun unitToggleDoesNotDrift() {
        val inches = form.withUnit(MeasureUnit.INCH)
        val back = inches.withUnit(MeasureUnit.CM)
        assertEquals(36.02, back.values["bust"]!!.inches!!, 1e-9)
    }
}
