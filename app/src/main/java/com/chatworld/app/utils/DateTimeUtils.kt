package com.chatworld.app.utils

import java.text.SimpleDateFormat
import java.util.*

object DateTimeUtils {
    private val todayFmt   = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val weekFmt    = SimpleDateFormat("EEE", Locale.getDefault())
    private val yearFmt    = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    private val fullFmt    = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault())
    private val separatorFmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault())

    fun formatTime(ts: Long): String {
        val now = System.currentTimeMillis()
        return when {
            isSameDay(now, ts)  -> todayFmt.format(Date(ts))
            isSameWeek(now, ts) -> weekFmt.format(Date(ts))
            isSameYear(now, ts) -> SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(ts))
            else                -> yearFmt.format(Date(ts))
        }
    }

    fun formatFull(ts: Long): String = fullFmt.format(Date(ts))

    fun formatDateSeparator(ts: Long): String {
        val now = System.currentTimeMillis()
        return when {
            isSameDay(now, ts)                -> "Today"
            isSameDay(now - 86_400_000L, ts)  -> "Yesterday"
            else                               -> separatorFmt.format(Date(ts))
        }
    }

    fun formatDuration(seconds: Long): String {
        val m = seconds / 60
        val s = seconds % 60
        return "%02d:%02d".format(m, s)
    }

    fun isSameDay(ts1: Long, ts2: Long): Boolean {
        val c1 = Calendar.getInstance().also { it.timeInMillis = ts1 }
        val c2 = Calendar.getInstance().also { it.timeInMillis = ts2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
               c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    private fun isSameWeek(ts1: Long, ts2: Long): Boolean {
        val c1 = Calendar.getInstance().also { it.timeInMillis = ts1 }
        val c2 = Calendar.getInstance().also { it.timeInMillis = ts2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
               c1.get(Calendar.WEEK_OF_YEAR) == c2.get(Calendar.WEEK_OF_YEAR)
    }

    private fun isSameYear(ts1: Long, ts2: Long): Boolean {
        val c1 = Calendar.getInstance().also { it.timeInMillis = ts1 }
        val c2 = Calendar.getInstance().also { it.timeInMillis = ts2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR)
    }
}
