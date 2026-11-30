package com.tailorbook.app

import com.tailorbook.app.domain.Money
import com.tailorbook.app.domain.OrderValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BalanceTest {
    @Test fun balanceIsTotalMinusPayments() {
        assertEquals(750_000L, Money.balance(1_250_000L, listOf(500_000L)))
        assertEquals(0L, Money.balance(1_250_000L, listOf(500_000L, 750_000L)))
    }

    @Test fun overpaymentNeverGoesNegative() {
        assertEquals(0L, Money.balance(100_000L, 150_000L))
    }

    @Test fun parsesNairaToKobo() {
        assertEquals(1_250_000L, Money.parseNairaToKobo("12,500"))
        assertEquals(1_250_000L, Money.parseNairaToKobo("₦12500"))
        assertEquals(0L, Money.parseNairaToKobo(""))
        assertNull(Money.parseNairaToKobo("12.5"))
        assertNull(Money.parseNairaToKobo("abc"))
    }

    @Test fun formatsNaira() {
        assertEquals("₦12,500", Money.format(1_250_000L))
        assertEquals("₦0", Money.format(0L))
    }

    @Test fun depositCannotExceedTotal() {
        val errs = OrderValidator.validate(100_000L, 200_000L, 10, 12)
        assertTrue(errs.contains(OrderValidator.Error.DepositMoreThanTotal))
    }

    @Test fun deliveryCannotBeBeforeOrder() {
        val errs = OrderValidator.validate(100_000L, 0L, 10, 9)
        assertTrue(errs.contains(OrderValidator.Error.DeliveryBeforeOrder))
        assertTrue(OrderValidator.validate(100_000L, 50_000L, 10, 10).isEmpty())
    }
}
