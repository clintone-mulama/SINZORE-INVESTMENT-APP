package com.example.common

import com.example.models.AppNotification
import com.example.models.Contribution
import com.example.models.LedgerEntry
import com.example.models.Loan
import com.example.models.Repayment
import com.example.models.UserActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object PeriodFilter {
    const val ALL_TIME = "All Time"
    const val TODAY = "Today"
    const val YESTERDAY = "Yesterday"
    const val LAST_1_WEEK = "Last 1 Week"
    const val LAST_1_MONTH = "Last 1 Month"
    const val CUSTOM_RANGE = "Custom Range"

    val presets = listOf(
        ALL_TIME,
        TODAY,
        YESTERDAY,
        LAST_1_WEEK,
        LAST_1_MONTH,
        CUSTOM_RANGE
    )
}

/**
 * Resolves inclusive [startMillis, endMillis] in local device time for the selected period preset.
 */
fun getPeriodTimestamps(
    filter: String,
    customStart: Long? = null,
    customEnd: Long? = null
): Pair<Long, Long> {
    if (filter == PeriodFilter.ALL_TIME) {
        return 0L to Long.MAX_VALUE
    }

    val endOfTodayCal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }

    return when (filter) {
        PeriodFilter.TODAY -> {
            val startCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            startCal.timeInMillis to endOfTodayCal.timeInMillis
        }

        PeriodFilter.YESTERDAY -> {
            val startCal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = (startCal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            startCal.timeInMillis to endCal.timeInMillis
        }

        PeriodFilter.LAST_1_WEEK -> {
            // Last 7 days including today: start of day 6 days ago through end of today
            val startCal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -6)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            startCal.timeInMillis to endOfTodayCal.timeInMillis
        }

        PeriodFilter.LAST_1_MONTH -> {
            // 1 calendar month back from today through end of today
            val startCal = Calendar.getInstance().apply {
                add(Calendar.MONTH, -1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            startCal.timeInMillis to endOfTodayCal.timeInMillis
        }

        PeriodFilter.CUSTOM_RANGE -> {
            val start = customStart?.let { localStartOfDayMillis(it) } ?: 0L
            val end = (customEnd ?: customStart)?.let { localEndOfDayMillis(it) } ?: endOfTodayCal.timeInMillis
            if (end < start) start to localEndOfDayMillis(start) else start to end
        }

        else -> 0L to Long.MAX_VALUE
    }
}

/**
 * Converts Material 3 DateRangePicker UTC day-midnight millis into local device day boundaries
 * [00:00:00.000 start .. 23:59:59.999 end] without timezone day-shift bugs.
 */
fun utcPickerMillisToLocalDayBounds(startUtcMillis: Long, endUtcMillis: Long?): Pair<Long, Long> {
    val utcTz = TimeZone.getTimeZone("UTC")
    val utcStartCal = Calendar.getInstance(utcTz).apply { timeInMillis = startUtcMillis }
    val localStartCal = Calendar.getInstance().apply {
        set(
            utcStartCal.get(Calendar.YEAR),
            utcStartCal.get(Calendar.MONTH),
            utcStartCal.get(Calendar.DAY_OF_MONTH),
            0,
            0,
            0
        )
        set(Calendar.MILLISECOND, 0)
    }

    val effectiveEndUtc = endUtcMillis ?: startUtcMillis
    val utcEndCal = Calendar.getInstance(utcTz).apply { timeInMillis = effectiveEndUtc }
    val localEndCal = Calendar.getInstance().apply {
        set(
            utcEndCal.get(Calendar.YEAR),
            utcEndCal.get(Calendar.MONTH),
            utcEndCal.get(Calendar.DAY_OF_MONTH),
            23,
            59,
            59
        )
        set(Calendar.MILLISECOND, 999)
    }

    val startMs = localStartCal.timeInMillis
    val endMs = localEndCal.timeInMillis
    return if (endMs < startMs) startMs to localEndOfDayMillis(startMs) else startMs to endMs
}

private fun localStartOfDayMillis(epochMs: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = epochMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun localEndOfDayMillis(epochMs: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = epochMs
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis
}

fun formatActivePeriodLabel(
    filter: String,
    customStart: Long?,
    customEnd: Long?
): String {
    if (filter != PeriodFilter.CUSTOM_RANGE) return filter
    val start = customStart ?: return PeriodFilter.CUSTOM_RANGE
    val end = customEnd ?: start
    val dayFmt = SimpleDateFormat("MMM dd", Locale.getDefault())
    val dayYearFmt = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())

    val startCal = Calendar.getInstance().apply { timeInMillis = start }
    val endCal = Calendar.getInstance().apply { timeInMillis = end }
    val sameDay = startCal.get(Calendar.YEAR) == endCal.get(Calendar.YEAR) &&
        startCal.get(Calendar.DAY_OF_YEAR) == endCal.get(Calendar.DAY_OF_YEAR)
    val sameYear = startCal.get(Calendar.YEAR) == endCal.get(Calendar.YEAR)

    return when {
        sameDay -> dayFmt.format(Date(start))
        sameYear -> "${dayFmt.format(Date(start))} - ${dayFmt.format(Date(end))}"
        else -> "${dayYearFmt.format(Date(start))} - ${dayYearFmt.format(Date(end))}"
    }
}

fun matchesPeriod(
    timestampMs: Long,
    filter: String,
    periodBounds: Pair<Long, Long>
): Boolean {
    if (filter == PeriodFilter.ALL_TIME) return true
    return timestampMs > 0L && timestampMs in periodBounds.first..periodBounds.second
}

fun resolveAnyTimestampMs(value: Any?): Long {
    return when (value) {
        is Long -> value
        is Number -> value.toLong()
        is com.google.firebase.Timestamp -> value.seconds * 1000L + (value.nanoseconds / 1_000_000L)
        is Date -> value.time
        is String -> value.trim().toLongOrNull() ?: parseFlexibleDateMillis(value)
        else -> 0L
    }
}

private val combinedDateTimePatterns = listOf(
    "MMM dd, yyyy h:mm a",
    "MMM dd, yyyy hh:mm a",
    "MMM dd, yyyy HH:mm:ss",
    "MMM dd, yyyy HH:mm",
    "MMMM dd, yyyy h:mm a",
    "MMMM dd, yyyy hh:mm a",
    "MMMM dd, yyyy HH:mm:ss",
    "MMMM dd, yyyy HH:mm",
    "dd/MM/yyyy HH:mm:ss",
    "dd/MM/yyyy HH:mm",
    "dd/MM/yyyy h:mm a",
    "yyyy-MM-dd HH:mm:ss",
    "yyyy-MM-dd HH:mm",
    "dd MMM yyyy h:mm a",
    "dd MMM yyyy HH:mm"
)

private val dateOnlyPatterns = listOf(
    "MMM dd, yyyy",
    "MMMM dd, yyyy",
    "dd/MM/yyyy",
    "yyyy-MM-dd",
    "dd MMM yyyy",
    "dd MMMM yyyy",
    "yyyy-MM-dd'T'HH:mm:ss'Z'",
    "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
    "yyyy-MM-dd'T'HH:mm:ss"
)

fun parseFlexibleDateMillis(dateStr: String, timeStr: String = ""): Long {
    val cleanDate = dateStr.trim()
    if (cleanDate.isEmpty()) return 0L
    cleanDate.toLongOrNull()?.let { if (it > 0L) return it }

    val cleanTime = timeStr.trim()
    val locales = listOf(Locale.getDefault(), Locale.US).distinct()

    if (cleanTime.isNotEmpty()) {
        val combined = "$cleanDate $cleanTime"
        for (locale in locales) {
            for (pattern in combinedDateTimePatterns) {
                try {
                    val sdf = SimpleDateFormat(pattern, locale).apply { isLenient = false }
                    val parsed = sdf.parse(combined)
                    if (parsed != null && parsed.time > 0L) return parsed.time
                } catch (_: Exception) {
                }
            }
        }
    }

    for (locale in locales) {
        for (pattern in dateOnlyPatterns) {
            try {
                val sdf = SimpleDateFormat(pattern, locale).apply { isLenient = false }
                val parsed = sdf.parse(cleanDate)
                if (parsed != null && parsed.time > 0L) return parsed.time
            } catch (_: Exception) {
            }
        }
    }
    return 0L
}

fun Contribution.resolvedTimestampMs(): Long {
    return date.takeIf { it > 0L }
        ?: dateContributed?.time?.takeIf { it > 0L }
        ?: 0L
}

fun Loan.resolvedTimestampMs(): Long {
    return createdAtLong.takeIf { it > 0L }
        ?: dateSubmitted?.time?.takeIf { it > 0L }
        ?: firestoreServerTimestamp?.time?.takeIf { it > 0L }
        ?: approvedAt?.time?.takeIf { it > 0L }
        ?: parseFlexibleDateMillis(exactDate, exactTime).takeIf { it > 0L }
        ?: parseFlexibleDateMillis(approvedExactDate, approvedExactTime)
}

fun Loan.resolvedDisbursementTimestampMs(): Long {
    return approvedAt?.time?.takeIf { it > 0L }
        ?: parseFlexibleDateMillis(approvedExactDate, approvedExactTime).takeIf { it > 0L }
        ?: resolvedTimestampMs()
}

fun Repayment.resolvedTimestampMs(): Long {
    return resolveAnyTimestampMs(date).takeIf { it > 0L }
        ?: firestoreServerTimestamp?.time?.takeIf { it > 0L }
        ?: parseFlexibleDateMillis(exactDate, exactTime)
}

fun LedgerEntry.resolvedTimestampMs(): Long {
    return firestoreServerTimestamp?.time?.takeIf { it > 0L }
        ?: parseFlexibleDateMillis(exactDate, exactTime).takeIf { it > 0L }
        ?: parseFlexibleDateMillis(date)
}

fun UserActivity.resolvedTimestampMs(): Long {
    return timestamp.takeIf { it > 0L }
        ?: serverTimestamp?.time?.takeIf { it > 0L }
        ?: parseFlexibleDateMillis(dateStr)
}

fun AppNotification.resolvedTimestampMs(): Long {
    return timestamp.takeIf { it > 0L }
        ?: serverTimestamp?.time?.takeIf { it > 0L }
        ?: 0L
}
