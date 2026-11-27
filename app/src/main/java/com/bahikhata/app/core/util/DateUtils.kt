package com.bahikhata.app.core.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtils {

    fun formatDay(
        millis: Long,
        locale: Locale = Locale.getDefault(),
        pattern: String = "dd MMM yyyy"
    ): String = try {
        SimpleDateFormat(pattern, locale).format(Date(millis))
    } catch (e: IllegalArgumentException) {
        SimpleDateFormat("dd MMM yyyy", locale).format(Date(millis))
    }

    fun formatDayTime(millis: Long, locale: Locale = Locale.getDefault()): String =
        SimpleDateFormat("dd MMM yyyy, hh:mm a", locale).format(Date(millis))

    fun startOfToday(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun startOfDay(millis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /** Last millisecond of the local day containing [millis]. */
    fun endOfDay(millis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = startOfDay(millis)
        cal.add(Calendar.DAY_OF_MONTH, 1)
        return cal.timeInMillis - 1
    }

    fun formatMonthYear(millis: Long, locale: Locale = Locale.getDefault()): String =
        SimpleDateFormat("MMM yy", locale).format(Date(millis))
}
