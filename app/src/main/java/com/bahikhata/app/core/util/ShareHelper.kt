package com.bahikhata.app.core.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

object ShareHelper {

    fun sharedFileUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun shareFile(context: Context, file: File, mimeType: String) {
        val uri = sharedFileUri(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }

    /**
     * wa.me needs the international form. A plain 10-digit (or 0-prefixed)
     * number is taken as Indian, the app's home market.
     */
    fun whatsAppDigits(phone: String?): String {
        val digits = phone?.filter { it.isDigit() }.orEmpty()
        return when {
            digits.length == 10 -> "91$digits"
            digits.length == 11 && digits.startsWith("0") -> "91" + digits.drop(1)
            else -> digits
        }
    }

    fun openSms(context: Context, phone: String?, message: String) {
        val to = phone?.filter { it.isDigit() || it == '+' }.orEmpty()
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$to")).apply {
            putExtra("sms_body", message)
        }
        context.startActivity(intent)
    }

    fun openWhatsApp(context: Context, phone: String?, message: String) {
        val digits = whatsAppDigits(phone)
        val base = if (digits.isNotBlank()) {
            "https://wa.me/$digits?text=${Uri.encode(message)}"
        } else {
            "https://wa.me/?text=${Uri.encode(message)}"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(base))
        context.startActivity(Intent.createChooser(intent, null))
    }

    fun viewFile(context: Context, file: File, mimeType: String) {
        val uri = sharedFileUri(context, file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }

    fun shareText(context: Context, message: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }
}
