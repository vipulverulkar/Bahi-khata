package com.bahikhata.app.core.util

import android.content.Context
import com.bahikhata.app.domain.model.LedgerRow
import java.io.File

object CsvExporter {

    fun exportLedger(context: Context, accountId: Long, rows: List<LedgerRow>): File {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "ledger_${accountId}_${System.currentTimeMillis()}.csv")
        file.bufferedWriter().use { out ->
            out.appendLine("date,type,description,debit_paise,credit_paise,running_balance_paise")
            for (row in rows) {
                val tx = row.transaction
                out.appendLine(
                    listOf(
                        DateUtils.formatDay(tx.transactionDate),
                        tx.type.name,
                        (tx.description ?: "").replace(",", ";").replace("\n", " "),
                        row.debit.paise.toString(),
                        row.credit.paise.toString(),
                        row.runningBalance.paise.toString()
                    ).joinToString(",")
                )
            }
        }
        return file
    }
}
