package com.bahikhata.app.core.util

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.bahikhata.app.domain.accounting.GstEngine
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.Invoice
import com.bahikhata.app.domain.model.LedgerRow
import java.io.File
import java.io.FileOutputStream

/**
 * Statement/receipt PDF generation using the framework PdfDocument API
 * (no extra dependency, works fully offline). Heavy work must be called
 * off the main thread by callers.
 */
object PdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36

    fun generateInvoice(
        context: Context,
        business: Business,
        invoice: Invoice
    ): File {
        val document = PdfDocument()
        val titlePaint = Paint().apply {
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerPaint = Paint().apply {
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint().apply { textSize = 11f }
        val smallPaint = Paint().apply { textSize = 9f }

        var pageNumber = 1
        var page = document.startPage(pageInfo(pageNumber))
        drawLogoIfPresent(page.canvas, business)
        var y = MARGIN.toFloat()

        fun newPageIfNeeded(required: Float) {
            if (y + required > PAGE_HEIGHT - MARGIN) {
                document.finishPage(page)
                pageNumber += 1
                page = document.startPage(pageInfo(pageNumber))
                y = MARGIN.toFloat()
            }
        }

        fun drawLine(text: String, paint: Paint, gap: Float = 16f) {
            newPageIfNeeded(gap + 8f)
            page.canvas.drawText(text, MARGIN.toFloat(), y, paint)
            y += gap
        }

        drawLine(business.name, titlePaint, 22f)
        val isKacha = invoice.kind == com.bahikhata.app.domain.model.InvoiceKind.KACHA_BILL
        if (!isKacha) business.gstin?.let { drawLine("GSTIN: $it", smallPaint, 14f) }
        val isCreditNote = invoice.kind == com.bahikhata.app.domain.model.InvoiceKind.CREDIT_NOTE
        drawLine(
            when {
                isCreditNote -> "CREDIT NOTE"
                isKacha -> "KACHA BILL (no GST)"
                else -> "TAX INVOICE"
            }, headerPaint, 20f
        )
        drawLine((if (isCreditNote) "Credit note: " else "Bill: ") + invoice.invoiceNumber, bodyPaint)
        invoice.originalInvoiceNumber?.let { drawLine("Against invoice: $it", bodyPaint) }
        invoice.accountName?.let { drawLine("Bill to: $it", bodyPaint) }
        drawLine("Date: ${DateUtils.formatDay(invoice.issueDate)}", bodyPaint)
        invoice.dueDate?.let { drawLine("Due: ${DateUtils.formatDay(it)}", bodyPaint) }
        if (!isKacha) {
            invoice.placeOfSupply?.let { drawLine("Place of supply: $it", bodyPaint) }
            drawLine(
                if (invoice.isInterState) "Tax: IGST" else "Tax: CGST + SGST",
                bodyPaint
            )
        }
        y += 6f
        drawLine("Item                 Qty      Rate     Taxable        Tax      Total", headerPaint)
        val currency = business.currencyCode
        for (item in invoice.items) {
            val line = GstEngine.computeLine(
                item,
                invoice.isInterState
            )
            val qty = item.quantityMilli / 1000.0
            val row = "%-20s %6.3f %9s %9s %9s %10s".format(
                item.description.take(20),
                qty,
                CurrencyFormatter.format(item.rateMinor, currency),
                CurrencyFormatter.format(line.taxableMinor, currency),
                CurrencyFormatter.format(line.taxMinor, currency),
                CurrencyFormatter.format(line.lineTotalMinor, currency)
            )
            drawLine(row, smallPaint, 14f)
        }
        y += 6f
        val t = invoice.totals
        drawLine("Subtotal: ${CurrencyFormatter.format(t.subtotalMinor, currency)}", bodyPaint)
        if (!isKacha) {
            if (invoice.isInterState) {
                drawLine("IGST: ${CurrencyFormatter.format(t.igstMinor, currency)}", bodyPaint)
            } else {
                drawLine("CGST: ${CurrencyFormatter.format(t.cgstMinor, currency)}", bodyPaint)
                drawLine("SGST: ${CurrencyFormatter.format(t.sgstMinor, currency)}", bodyPaint)
            }
        }
        if (t.roundOffMinor != 0L) {
            drawLine("Round off: ${CurrencyFormatter.format(t.roundOffMinor, currency)}", bodyPaint)
        }
        drawLine(
            "Grand total: ${CurrencyFormatter.format(t.grandTotalMinor, currency)}",
            headerPaint
        )
        drawLine(
            "Generated: ${DateUtils.formatDayTime(System.currentTimeMillis())}",
            smallPaint
        )
        document.finishPage(page)

        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "invoice_${invoice.id}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        return file
    }

    fun generateStatement(
        context: Context,
        business: Business,
        account: Account,
        rows: List<LedgerRow>,
        periodLabel: String,
        openingPaise: Long,
        closingPaise: Long
    ): File {
        val document = PdfDocument()
        val titlePaint = Paint().apply {
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerPaint = Paint().apply {
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint().apply { textSize = 11f }
        val smallPaint = Paint().apply { textSize = 9f }

        var pageNumber = 1
        var page = document.startPage(pageInfo(pageNumber))
        var y = MARGIN.toFloat()

        fun newPageIfNeeded(required: Float) {
            if (y + required > PAGE_HEIGHT - MARGIN) {
                document.finishPage(page)
                pageNumber += 1
                page = document.startPage(pageInfo(pageNumber))
                y = MARGIN.toFloat()
            }
        }

        fun drawLine(text: String, paint: Paint, gap: Float = 16f) {
            newPageIfNeeded(gap + 8f)
            page.canvas.drawText(text, MARGIN.toFloat(), y, paint)
            y += gap
        }

        drawLogoIfPresent(page.canvas, business)
        drawLine(business.name, titlePaint, 22f)
        business.address?.let { drawLine(it, smallPaint, 14f) }
        business.gstin?.let { drawLine("GSTIN: $it", smallPaint, 14f) }
        drawLine("Statement of Account", headerPaint, 20f)
        drawLine("Account: ${account.name}", bodyPaint)
        account.phone?.let { drawLine("Phone: $it", bodyPaint) }
        drawLine("Period: $periodLabel", bodyPaint)
        drawLine(
            "Opening: ${CurrencyFormatter.format(openingPaise, business.currencyCode)}",
            bodyPaint
        )
        y += 6f
        drawLine("Date        Details              Debit        Credit       Balance", headerPaint)

        for (row in rows) {
            val date = DateUtils.formatDay(row.transaction.transactionDate)
            val detail = (row.transaction.description ?: row.transaction.type.name).take(20)
            val line = "%-11s %-20s %10s %10s %11s".format(
                date,
                detail,
                moneyOrBlank(row.debit.paise, business.currencyCode),
                moneyOrBlank(row.credit.paise, business.currencyCode),
                CurrencyFormatter.format(row.runningBalance.paise, business.currencyCode)
            )
            drawLine(line, smallPaint, 14f)
        }
        y += 6f
        drawLine(
            "Closing: ${CurrencyFormatter.format(closingPaise, business.currencyCode)}",
            headerPaint
        )
        drawLine(
            "Generated: ${DateUtils.formatDayTime(System.currentTimeMillis())}",
            smallPaint
        )
        document.finishPage(page)

        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "statement_${account.id}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        return file
    }

    private fun pageInfo(pageNumber: Int): PdfDocument.PageInfo =
        PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()

    /** Draws the business logo top-right when one is set; never fails the PDF. */
    private fun drawLogoIfPresent(canvas: android.graphics.Canvas, business: Business) {
        val path = business.logoPath ?: return
        try {
            val file = File(path)
            if (!file.exists()) return
            val options = android.graphics.BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            android.graphics.BitmapFactory.decodeFile(path, options)
            if (options.outWidth <= 0 || options.outHeight <= 0) return
            val targetHeight = 64
            var sample = 1
            while (options.outHeight / (sample * 2) >= targetHeight) sample *= 2
            val decode = android.graphics.BitmapFactory.Options().apply {
                inSampleSize = sample
            }
            val bitmap = android.graphics.BitmapFactory.decodeFile(path, decode) ?: return
            val scale = targetHeight.toFloat() / bitmap.height
            val w = bitmap.width * scale
            val left = PAGE_WIDTH - MARGIN - w
            val dst = android.graphics.RectF(
                left.toFloat(), MARGIN.toFloat(),
                (PAGE_WIDTH - MARGIN).toFloat(), (MARGIN + targetHeight).toFloat()
            )
            canvas.drawBitmap(bitmap, null, dst, Paint())
            bitmap.recycle()
        } catch (e: Exception) {
            // A corrupt logo must never break statement generation.
        }
    }

    private fun moneyOrBlank(paise: Long, currency: String): String =
        if (paise == 0L) "-" else CurrencyFormatter.format(paise, currency)
}
