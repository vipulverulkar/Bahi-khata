package com.bahikhata.app.core.util

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream

/**
 * A finished report as rows of text, shared by the screen, CSV and PDF so
 * all three always show the same numbers.
 */
data class ReportTable(
    val title: String,
    val subtitle: String,
    /** Label/value lines shown above the table (totals, opening balance…). */
    val summary: List<Pair<String, String>>,
    val headers: List<String>,
    val rows: List<List<String>>,
    val footer: List<String>? = null,
    val notes: List<String> = emptyList()
)

object ReportExport {

    private fun sharedDir(context: Context) = File(context.cacheDir, "shared").apply { mkdirs() }

    private fun fileStem(table: ReportTable): String =
        table.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "report" }

    /** RFC 4180 quoting; a UTF-8 BOM so Excel shows ₹ and Hindi correctly. */
    fun csv(context: Context, table: ReportTable): File {
        val file = File(sharedDir(context), "${fileStem(table)}_${System.currentTimeMillis()}.csv")
        fun cell(v: String) = if (v.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + v.replace("\"", "\"\"") + "\""
        } else v
        file.bufferedWriter(Charsets.UTF_8).use { out ->
            out.write("﻿")
            out.appendLine(cell(table.title))
            out.appendLine(cell(table.subtitle))
            table.summary.forEach { (k, v) -> out.appendLine(cell(k) + "," + cell(v)) }
            out.appendLine()
            out.appendLine(table.headers.joinToString(",") { cell(it) })
            table.rows.forEach { row -> out.appendLine(row.joinToString(",") { cell(it) }) }
            table.footer?.let { out.appendLine(it.joinToString(",") { c -> cell(c) }) }
            table.notes.forEach { out.appendLine(cell(it)) }
        }
        return file
    }

    /** A4 portrait, columns sized to fit, wrapping onto new pages. */
    fun pdf(context: Context, businessName: String, table: ReportTable): File {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val usable = pageWidth - 2 * margin
        val document = PdfDocument()
        val title = Paint().apply { textSize = 16f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val bold = Paint().apply { textSize = 9.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val body = Paint().apply { textSize = 9.5f }
        val small = Paint().apply { textSize = 8.5f }
        var pageNo = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNo).create())
        var y = margin + 4f

        fun ensure(height: Float) {
            if (y + height > pageHeight - margin) {
                document.finishPage(page)
                pageNo += 1
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNo).create())
                y = margin + 4f
            }
        }
        fun text(t: String, paint: Paint, gap: Float) {
            ensure(gap)
            page.canvas.drawText(t, margin, y, paint)
            y += gap
        }

        text(businessName, bold, 14f)
        text(table.title, title, 20f)
        text(table.subtitle, small, 16f)
        table.summary.forEach { (k, v) -> text("$k: $v", body, 13f) }
        y += 6f

        // First column gets the leftover width; the others are sized to content.
        val cols = table.headers.size
        val sample = (listOf(table.headers) + table.rows.take(200) + listOfNotNull(table.footer))
        val natural = (0 until cols).map { c ->
            sample.maxOf { r -> body.measureText(r.getOrElse(c) { "" }) } + 8f
        }
        val others = natural.drop(1).sum().coerceAtMost(usable * 0.72f)
        val widths = if (cols == 1) listOf(usable) else {
            val scale = if (natural.drop(1).sum() > 0) others / natural.drop(1).sum() else 1f
            listOf(usable - others) + natural.drop(1).map { it * scale }
        }
        fun row(cells: List<String>, paint: Paint) {
            ensure(13f)
            var x = margin
            cells.forEachIndexed { i, raw ->
                val w = widths.getOrElse(i) { 40f } - 4f
                val n = paint.breakText(raw, true, w, null)
                val shown = if (n < raw.length) raw.take((n - 1).coerceAtLeast(0)) + "…" else raw
                // Numbers line up on the right.
                val right = i > 0
                val dx = if (right) w - paint.measureText(shown) else 0f
                page.canvas.drawText(shown, x + dx, y, paint)
                x += widths.getOrElse(i) { 40f }
            }
            y += 13f
        }
        row(table.headers, bold)
        page.canvas.drawLine(margin, y - 10f, pageWidth - margin, y - 10f, small)
        table.rows.forEach { row(it, body) }
        table.footer?.let {
            page.canvas.drawLine(margin, y - 10f, pageWidth - margin, y - 10f, small)
            row(it, bold)
        }
        y += 6f
        table.notes.forEach { text(it, small, 12f) }
        document.finishPage(page)
        val file = File(sharedDir(context), "${fileStem(table)}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        return file
    }
}
