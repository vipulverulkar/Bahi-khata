package com.bahikhata.app

import com.bahikhata.app.domain.accounting.GstEngine
import com.bahikhata.app.domain.model.InvoiceItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GstEngineTest {

    private fun item(
        desc: String = "Widget",
        qtyMilli: Long = 2000L,
        rateMinor: Long = 10_000L,
        bps: Int = 1800
    ) = InvoiceItem(
        description = desc,
        quantityMilli = qtyMilli,
        rateMinor = rateMinor,
        gstRateBps = bps
    )

    @Test
    fun `taxable is quantity times rate`() {
        assertEquals(20_000L, GstEngine.taxableMinor(2000L, 10_000L))
        assertEquals(333L, GstEngine.taxableMinor(1000L, 333L))
    }

    @Test
    fun `rejects bad quantity and rate`() {
        try {
            GstEngine.taxableMinor(0L, 100L)
            assert(false) { "expected failure" }
        } catch (e: IllegalArgumentException) {
            // expected
        }
        try {
            GstEngine.taxableMinor(1000L, -1L)
            assert(false) { "expected failure" }
        } catch (e: IllegalArgumentException) {
            // expected
        }
        assertEquals(null, GstEngine.parseQuantity(""))
        assertEquals(null, GstEngine.parseQuantity("0"))
        assertEquals(null, GstEngine.parseQuantity("abc"))
        assertEquals(2500L, GstEngine.parseQuantity("2.5"))
        assertEquals(1_000_250L, GstEngine.parseQuantity("1,000.25"))
    }

    @Test
    fun `intra-state splits tax into cgst and sgst`() {
        // 2 x Rs.100 @18% = Rs.200 taxable, Rs.36 tax -> 18 + 18.
        val line = GstEngine.computeLine(item(), interState = false)
        assertEquals(20_000L, line.taxableMinor)
        assertEquals(1_800L, line.cgstMinor)
        assertEquals(1_800L, line.sgstMinor)
        assertEquals(0L, line.igstMinor)
    }

    @Test
    fun `odd paisa goes to sgst`() {
        // Taxable Rs.10.01 @18% = Rs.1.8018 -> Rs.1.80; split 90/90.
        val even = GstEngine.computeLine(
            item(qtyMilli = 1000L, rateMinor = 1_001L), interState = false
        )
        assertEquals(90L, even.cgstMinor)
        assertEquals(90L, even.sgstMinor)
        // Taxable Rs.1 @5% = Rs.0.05 -> 5p; split 2/3.
        val odd = GstEngine.computeLine(
            item(qtyMilli = 1000L, rateMinor = 100L, bps = 500), interState = false
        )
        assertEquals(2L, odd.cgstMinor)
        assertEquals(3L, odd.sgstMinor)
        assertEquals(5L, odd.taxMinor)
    }

    @Test
    fun `inter-state carries whole tax as igst`() {
        val line = GstEngine.computeLine(item(), interState = true)
        assertEquals(0L, line.cgstMinor)
        assertEquals(0L, line.sgstMinor)
        assertEquals(3_600L, line.igstMinor)
    }

    @Test
    fun `totals round grand to nearest rupee`() {
        // Subtotal Rs.100.00 + tax Rs.0.05 = 10005p -> rounds to 10000p, off -5p.
        val (_, totals) = GstEngine.compute(
            listOf(item(qtyMilli = 1000L, rateMinor = 10_000L, bps = 5)),
            interState = false
        )
        assertEquals(10_000L, totals.subtotalMinor)
        assertEquals(5L, totals.taxMinor)
        assertEquals(-5L, totals.roundOffMinor)
        assertEquals(10_000L, totals.grandTotalMinor)
    }

    @Test
    fun `slab labels format correctly`() {
        assertEquals("18%", GstEngine.slabLabel(1800))
        assertEquals("0%", GstEngine.slabLabel(0))
        assertEquals("0.25%", GstEngine.slabLabel(25))
        assertEquals("5%", GstEngine.slabLabel(500))
    }

    @Test
    fun `financial year and numbering`() {
        val cal = java.util.Calendar.getInstance().apply {
            clear()
            set(2025, java.util.Calendar.JUNE, 15)
        }
        assertEquals("2025-26", GstEngine.financialYear(cal.timeInMillis, 4))
        val calJan = java.util.Calendar.getInstance().apply {
            clear()
            set(2026, java.util.Calendar.JANUARY, 5)
        }
        // January still belongs to the FY that started April 2025.
        assertEquals("2025-26", GstEngine.financialYear(calJan.timeInMillis, 4))
        // Calendar-year businesses start in January.
        assertEquals("2026-27", GstEngine.financialYear(calJan.timeInMillis, 1))
        assertEquals("INV/25-26/0001", GstEngine.invoiceNumber("2025-26", 1))
        assertEquals("INV/25-26/0042", GstEngine.invoiceNumber("2025-26", 42))
    }

    @Test
    fun `gstin validation`() {
        assertTrue(GstEngine.isValidGstin("27AAPCS1234F1Z5"))
        assertTrue(GstEngine.isValidGstin(" 27aapcs1234f1z5 "))
        assertFalse(GstEngine.isValidGstin(""))
        assertFalse(GstEngine.isValidGstin("27AAPCS1234F1Z"))
        assertFalse(GstEngine.isValidGstin("27aapcs1234f1a5"))
    }
}
