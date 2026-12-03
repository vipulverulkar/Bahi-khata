package com.bahikhata.app.domain.accounting

import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.InvoiceLineResult
import com.bahikhata.app.domain.model.InvoiceTotals
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * GST calculation engine (pure, UI-independent).
 *
 * Money in paise, quantities in thousandths, GST rates in basis points.
 * Intra-state supplies split tax evenly into CGST/SGST (odd paisa goes to
 * SGST); inter-state supplies carry the whole tax as IGST. Grand totals
 * round to the nearest rupee with an explicit round-off line, per common
 * Indian invoice practice.
 */
object GstEngine {

    /** Standard slabs in basis points (25 = 0.25%). */
    val STANDARD_SLABS_BPS = listOf(0, 25, 300, 500, 1200, 1800, 2800)

    fun slabLabel(bps: Int): String {
        val whole = bps / 100
        val frac = bps % 100
        return if (frac == 0) "$whole%" else "$whole.${frac.toString().padStart(2, '0')}%"
    }

    fun taxableMinor(quantityMilli: Long, rateMinor: Long): Long {
        require(quantityMilli > 0) { "Quantity must be greater than zero" }
        require(rateMinor >= 0) { "Rate cannot be negative" }
        return BigDecimal(quantityMilli)
            .multiply(BigDecimal(rateMinor))
            .divide(BigDecimal(1000), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun lineTaxMinor(taxableMinor: Long, gstRateBps: Int): Long {
        require(taxableMinor >= 0) { "Taxable value cannot be negative" }
        require(gstRateBps >= 0) { "GST rate cannot be negative" }
        return BigDecimal(taxableMinor)
            .multiply(BigDecimal(gstRateBps))
            .divide(BigDecimal(10_000), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun computeLine(item: InvoiceItem, interState: Boolean): InvoiceLineResult {
        val taxable = taxableMinor(item.quantityMilli, item.rateMinor)
        val tax = lineTaxMinor(taxable, item.gstRateBps)
        return if (interState) {
            InvoiceLineResult(item, taxable, 0L, 0L, tax)
        } else {
            val cgst = tax / 2
            InvoiceLineResult(item, taxable, cgst, tax - cgst, 0L)
        }
    }

    fun totals(lines: List<InvoiceLineResult>): InvoiceTotals {
        var subtotal = 0L
        var cgst = 0L
        var sgst = 0L
        var igst = 0L
        for (line in lines) {
            subtotal = Math.addExact(subtotal, line.taxableMinor)
            cgst = Math.addExact(cgst, line.cgstMinor)
            sgst = Math.addExact(sgst, line.sgstMinor)
            igst = Math.addExact(igst, line.igstMinor)
        }
        val gross = Math.addExact(subtotal, Math.addExact(cgst, Math.addExact(sgst, igst)))
        val rounded = Math.round(gross / 100.0) * 100
        return InvoiceTotals(
            subtotalMinor = subtotal,
            cgstMinor = cgst,
            sgstMinor = sgst,
            igstMinor = igst,
            roundOffMinor = rounded - gross,
            grandTotalMinor = rounded
        )
    }

    fun compute(items: List<InvoiceItem>, interState: Boolean): Pair<List<InvoiceLineResult>, InvoiceTotals> {
        require(items.isNotEmpty()) { "Invoice needs at least one item" }
        val lines = items.map { computeLine(it, interState) }
        return lines to totals(lines)
    }

    /** "2025-26" for the financial year containing [millis]. */
    fun financialYear(millis: Long, fyStartMonth: Int): String {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = millis }
        val year = cal.get(java.util.Calendar.YEAR)
        val startYear = if (cal.get(java.util.Calendar.MONTH) + 1 >= fyStartMonth) year else year - 1
        val endYear = (startYear + 1) % 100
        return "$startYear-${endYear.toString().padStart(2, '0')}"
    }

    fun fyShort(financialYear: String): String {
        val parts = financialYear.split("-")
        require(parts.size == 2) { "Bad financial year: $financialYear" }
        return "${parts[0].takeLast(2)}-${parts[1]}"
    }

    /** Parses a decimal quantity ("2", "2.5", "1,000.25") into thousandths. */
    fun parseQuantity(input: String): Long? {
        val normalized = input.trim().replace(",", "")
        if (normalized.isEmpty()) return null
        return try {
            val milli = BigDecimal(normalized)
                .multiply(BigDecimal(1000))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            if (milli <= 0) null else milli
        } catch (e: NumberFormatException) {
            null
        } catch (e: ArithmeticException) {
            null
        }
    }

    /** INV/25-26/0001 style running numbers, sequenced per business + FY. */
    fun invoiceNumber(financialYear: String, sequence: Int): String {
        require(sequence > 0) { "Sequence must be positive" }
        return "INV/${fyShort(financialYear)}/${sequence.toString().padStart(4, '0')}"
    }

    /** "CN/25-26/0001": credit notes keep their own sequence per year. */
    fun creditNoteNumber(financialYear: String, sequence: Int): String {
        require(sequence > 0) { "Sequence must be positive" }
        return "CN/${fyShort(financialYear)}/${sequence.toString().padStart(4, '0')}"
    }

    /** "KACHA/25-26/0001": informal no-GST bills keep their own sequence. */
    fun kachaBillNumber(financialYear: String, sequence: Int): String {
        require(sequence > 0) { "Sequence must be positive" }
        return "KACHA/${fyShort(financialYear)}/${sequence.toString().padStart(4, '0')}"
    }

    private val GSTIN_PATTERN = Regex("^\\d{2}[A-Z]{5}\\d{4}[A-Z][A-Z\\d]Z[A-Z\\d]$")

    /** Structural GSTIN check (format only, not a government lookup). */
    fun isValidGstin(gstin: String): Boolean =
        GSTIN_PATTERN.matches(gstin.trim().uppercase())
}
