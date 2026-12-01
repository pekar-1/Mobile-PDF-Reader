package com.example.pdf_reader.ui.library.card

import android.content.res.Resources
import androidx.core.os.ConfigurationCompat
import com.example.pdf_reader.R
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val JUST_NOW_MINUTES = 1L
private const val MINUTES_PER_HOUR = 60L
private const val HOURS_PER_DAY = 24L
private const val YESTERDAY_DAYS = 1L
private const val DAYS_PER_WEEK = 7L

fun relativeOpenedAt(res: Resources, epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val delta = (nowMs - epochMs).coerceAtLeast(0)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(delta)
    val hours = TimeUnit.MILLISECONDS.toHours(delta)
    val days = TimeUnit.MILLISECONDS.toDays(delta)
    return when {
        minutes < JUST_NOW_MINUTES -> res.getString(R.string.time_just_now)
        minutes < MINUTES_PER_HOUR -> res.getQuantityString(R.plurals.time_minutes_ago, minutes.toInt(), minutes.toInt())
        hours < HOURS_PER_DAY -> res.getQuantityString(R.plurals.time_hours_ago, hours.toInt(), hours.toInt())
        days == YESTERDAY_DAYS -> res.getString(R.string.time_yesterday)
        days < DAYS_PER_WEEK -> res.getQuantityString(R.plurals.time_days_ago, days.toInt(), days.toInt())
        else -> {
            val locale = ConfigurationCompat.getLocales(res.configuration)[0] ?: Locale.getDefault()
            DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(epochMs))
        }
    }
}

fun pageCountLabel(res: Resources, count: Int): String {
    if (count <= 0) return "—"
    return res.getQuantityString(R.plurals.page_count, count, count)
}
