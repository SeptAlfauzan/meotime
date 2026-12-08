package com.septaalfauzan.meotime.presentation.format

import com.septaalfauzan.meotime.presentation.dashboard.ResolvedPeriod
import com.septaalfauzan.meotime.presentation.dashboard.StatsFilter
import com.septaalfauzan.meotime.presentation.i18n.AppStrings
import com.septaalfauzan.meotime.presentation.i18n.englishStrings
import kotlin.math.roundToInt
import kotlinx.datetime.LocalDate

fun formatStatDuration(seconds: Long, strings: AppStrings = englishStrings): String {
    val total = seconds.coerceAtLeast(0L)
    if (total < 60L) return "$total ${strings.secondsUnit}"
    val minutes = total / 60L
    val hours = minutes / 60L
    val restMinutes = minutes % 60L
    return when {
        hours == 0L -> "$minutes${strings.minutesShortSuffix}"
        restMinutes == 0L -> "$hours${strings.hoursShortSuffix}"
        else -> "$hours${strings.hoursShortSuffix} $restMinutes${strings.minutesShortSuffix}"
    }
}

fun formatComparisonPercent(percent: Double?): String {
    if (percent == null) return "—"
    val rounded = (percent * 10.0).roundToInt() / 10.0
    val body = if (rounded == rounded.toLong().toDouble()) {
        rounded.toLong().toString()
    } else {
        rounded.toString()
    }
    return if (rounded > 0.0) "+$body%" else "$body%"
}

fun formatPeriodButton(
    filter: StatsFilter,
    today: LocalDate,
    strings: AppStrings = englishStrings,
): String = when (filter) {
    StatsFilter.Today -> strings.today
    is StatsFilter.SingleDay -> formatMonthDay(filter.date, strings)
    is StatsFilter.DateRange -> formatRangeButton(filter.start, filter.end, strings)
}

fun formatPeriodSubtitle(
    filter: StatsFilter,
    today: LocalDate,
    strings: AppStrings = englishStrings,
): String = when (filter) {
    StatsFilter.Today -> strings.today
    is StatsFilter.SingleDay -> formatMonthDayYear(filter.date, strings)
    is StatsFilter.DateRange -> formatRangeWithYear(filter.start, filter.end, strings)
}

fun formatPeriodSummary(
    filter: StatsFilter,
    today: LocalDate,
    strings: AppStrings = englishStrings,
): String = when (filter) {
    StatsFilter.Today -> formatWeekdayMonthDay(today, strings)
    is StatsFilter.SingleDay -> formatWeekdayMonthDay(filter.date, strings)
    is StatsFilter.DateRange -> {
        val start = minOf(filter.start, filter.end)
        val end = maxOf(filter.start, filter.end)
        val period = ResolvedPeriod(start, end)
        "${formatRangeLong(start, end, strings)} · ${strings.daysCount(period.days)}"
    }
}

fun formatCardPeriodLabel(
    filter: StatsFilter,
    period: ResolvedPeriod,
    strings: AppStrings = englishStrings,
): String = when (filter) {
    StatsFilter.Today -> formatWeekdayMonthDay(period.start, strings)
    is StatsFilter.SingleDay -> formatWeekdayMonthDay(period.start, strings)
    is StatsFilter.DateRange -> strings.daysCount(period.days)
}

fun formatWeekdayInitial(date: LocalDate, strings: AppStrings = englishStrings): String =
    strings.shortWeekdays[date.dayOfWeek.ordinal].take(1)

private fun formatMonthDay(date: LocalDate, strings: AppStrings): String =
    "${strings.shortMonths[date.month.ordinal]} ${date.dayOfMonth}"

private fun formatMonthDayYear(date: LocalDate, strings: AppStrings): String =
    "${formatMonthDay(date, strings)}, ${date.year}"

private fun formatWeekdayMonthDay(date: LocalDate, strings: AppStrings): String =
    "${strings.shortWeekdays[date.dayOfWeek.ordinal]}, ${formatMonthDay(date, strings)}"

private fun formatRangeButton(start: LocalDate, end: LocalDate, strings: AppStrings): String =
    when {
        start.year != end.year ->
            "${formatMonthDayYear(start, strings)} – ${formatMonthDayYear(end, strings)}"
        start.month == end.month ->
            "${formatMonthDay(start, strings)} – ${end.dayOfMonth}"
        else -> "${formatMonthDay(start, strings)} – ${formatMonthDay(end, strings)}"
    }

private fun formatRangeWithYear(start: LocalDate, end: LocalDate, strings: AppStrings): String =
    if (start.year == end.year) {
        "${formatMonthDay(start, strings)} – ${formatMonthDay(end, strings)}, ${start.year}"
    } else {
        "${formatMonthDayYear(start, strings)} – ${formatMonthDayYear(end, strings)}"
    }

private fun formatRangeLong(start: LocalDate, end: LocalDate, strings: AppStrings): String =
    if (start.year == end.year) {
        "${formatMonthDay(start, strings)} – ${formatMonthDay(end, strings)}"
    } else {
        "${formatMonthDayYear(start, strings)} – ${formatMonthDayYear(end, strings)}"
    }
