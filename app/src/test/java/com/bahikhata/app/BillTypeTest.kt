package com.bahikhata.app

import com.bahikhata.app.domain.accounting.GstEngine
import com.bahikhata.app.domain.accounting.ReportsEngine
import com.bahikhata.app.domain.model.Invoice
import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.InvoiceKind
import com.bahikhata.app.domain.model.InvoiceStatus
import com.bahikhata.app.domain.model.InvoiceTotals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BillTypeTest {

    private fun item(gstBps: Int = 1800) = InvoiceItem(
        description = "Item",
        hsnCode = "1234",
        quantityMilli = 2000L,
        rateMinor = 10_000L,
        gstRateBps = gstBps
    )

    private fun invoice(
        kind: InvoiceKind,
        subtotal: Long,
        tax: Long,
        items: List<InvoiceItem> = emptyList()
    ) = Invoice(
        uuid = "i", businessId = 1, invoiceNumber = "X", financialYear = "2025-26",
        issueDate = 0L, status = InvoiceStatus.ISSUED, kind = kind, items = items,
        totals = InvoiceTotals(subtotal, tax / 2, tax - tax / 2, 0, 0, subtotal + tax)
    )

    @Test
    fun kachaBillNumberFormat() {
        assertEquals("KACHA/25-26/0001", GstEngine.kachaBillNumber("2025-26", 1))
        assertEquals("KACHA/25-26/0042", GstEngine.kachaBillNumber("2025-26", 42))
    }

    @Test
    fun kachaComputeHasNoTax() {
        // Even a pakka line computes zero tax once the rate is forced to 0.
        val (lines, totals) = GstEngine.compute(listOf(item(0)), false)
        assertEquals(20_000L, totals.subtotalMinor)
        assertEquals(0L, totals.taxMinor)
        assertEquals(20_000L, totals.grandTotalMinor)
        assertEquals(1, lines.size)
    }

    @Test
    fun profitLossIncludesKachaButGstSummaryExcludesIt() {
        val pakkaItems = listOf(item(1800))
        val kachaItems = listOf(item(0))
        val invoices = listOf(
            invoice(InvoiceKind.INVOICE, 20_000L, 3_600L, pakkaItems),
            invoice(InvoiceKind.KACHA_BILL, 10_000L, 0L, kachaItems)
        )
        val pl = ReportsEngine.profitLoss(invoices, emptyList()) { null }
        assertEquals(30_000L, pl.salesMinor)
        assertEquals(3_600L, pl.gstCollectedMinor)
        assertEquals(2, pl.invoiceCount)

        val gst = ReportsEngine.gstSummary(invoices)
        assertEquals(1, gst.invoiceCount)
        assertTrue(gst.rows.all { it.gstRateBps != 0 || it.taxableMinor == 20_000L })
        // Only the 18% pakka line counts.
        assertEquals(listOf(1800), gst.rows.map { it.gstRateBps })
    }
}
