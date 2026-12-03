package com.bahikhata.app.core.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract

/**
 * Picks one phone number from the system contacts app. The picker grants
 * temporary access to the chosen row only, so READ_CONTACTS isn't needed.
 */
object ContactPicker {

    fun intent(): Intent = Intent(Intent.ACTION_PICK).apply {
        type = ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
    }

    /** (display name, phone) of the picked row, or null if it can't be read. */
    fun read(context: Context, uri: Uri): Pair<String, String?>? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null, null, null
        )?.use { c ->
            if (!c.moveToFirst()) return@use null
            val name = c.getString(0).orEmpty().trim()
            val phone = c.getString(1)?.let(::normalizePhone)
            if (name.isEmpty() && phone == null) null else name to phone
        }
    }.getOrNull()

    /** Keeps digits and a leading +; drops spaces, dashes and brackets. */
    fun normalizePhone(raw: String): String? {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        return if (trimmed.startsWith("+")) "+$digits" else digits
    }
}
