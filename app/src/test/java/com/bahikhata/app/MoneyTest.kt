package com.bahikhata.app

import com.bahikhata.app.core.util.Money
import com.bahikhata.app.core.util.toRupees
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {

    @Test
    fun `parse whole rupees to paise`() {
        assertEquals(Money(5_000_00), Money.parseInput("5000"))
    }

    @Test
    fun `parse decimal rupees to paise`() {
        assertEquals(Money(2_000_50), Money.parseInput("2000.50"))
    }

    @Test
    fun `parse input with comma separators`() {
        assertEquals(Money(1_250_00), Money.parseInput("1,250.00"))
    }

    @Test
    fun `reject zero negative and blank input`() {
        assertNull(Money.parseInput("0"))
        assertNull(Money.parseInput("-50"))
        assertNull(Money.parseInput(""))
        assertNull(Money.parseInput("abc"))
    }

    @Test
    fun `addition is exact`() {
        assertEquals(Money(350_00), Money(100_00) + Money(250_00))
    }

    @Test
    fun `subtraction is exact`() {
        assertEquals(Money(150_00), Money(400_00) - Money(250_00))
    }

    @Test
    fun `toRupees round-trips paise`() {
        assertEquals(0, BigDecimal("2000.50").compareTo(Money(2_000_50).toRupees()))
    }

    @Test
    fun `predicates behave`() {
        assertTrue(Money(1).isPositive())
        assertTrue(Money(-1).isNegative())
        assertTrue(Money.ZERO.isZero())
        assertFalse(Money.ZERO.isPositive())
    }

    @Test(expected = ArithmeticException::class)
    fun `overflow throws instead of wrapping`() {
        Money(Long.MAX_VALUE) + Money(1)
    }
}
