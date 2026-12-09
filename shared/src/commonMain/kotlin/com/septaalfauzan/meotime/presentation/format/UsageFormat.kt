package com.septaalfauzan.meotime.presentation.format

import com.septaalfauzan.meotime.presentation.i18n.AppStrings
import com.septaalfauzan.meotime.presentation.i18n.englishStrings

/**
 * A recorded duration in the words a person would use.
 *
 * Lives in its own file rather than beside the settings view model because it is a property of
 * *usage*, not of one screen: the dashboard row and the settings page both print it, and the
 * overlay — which runs over another app with no view model in sight — is what finally
 * needs a number, once that screen is converted.
 *
 * Deliberately *not* `com.septaalfauzan.meotime.presentation.limit.formatLimitMinutes`, which
 * clamps into `1..1440` because it formats a limit and 0 minutes is not a limit a user can
 * store. A usage reading has the opposite shape: 0 is the common case, and a day can overrun its
 * limit by more than 24 hours. So no clamp, and a negative reading is floored at zero rather
 * than rendered as one.
 *
 * [includeDays] is the opt-in day-aware rendering: a reading of a day or more is written as
 * whole days plus the remainder in the existing hours/minutes style, so a 1680-minute weekly
 * total reads `1 day 4 hours`. It defaults to `false`, which keeps the hours-only rendering
 * every pre-existing call site gets.
 *
 * Seconds appear only below a minute. Above that it would be noise on a dashboard row, and
 * minute granularity is what the rest of the screen already speaks in.
 */
fun formatUsage(
    seconds: Long,
    includeDays: Boolean = false,
    strings: AppStrings = englishStrings,
): String {
    val total = seconds.coerceAtLeast(0L)
    if (total < 60L) return "$total ${strings.secondsUnit}"
    val minutes = total / 60
    val days = if (includeDays) minutes / 1440 else 0
    val hours = if (includeDays) (minutes % 1440) / 60 else minutes / 60
    val restMinutes = minutes % 60
    val dayLabel = if (days == 1L) strings.dayLabelSingular else strings.dayLabelPlural
    val hourLabel = if (hours == 1L) strings.hourSingular else strings.hourPlural
    return when {
        days > 0 -> when {
            hours == 0L -> when {
                restMinutes == 0L -> "$days $dayLabel"
                else -> "$days $dayLabel $restMinutes ${strings.minSuffix}"
            }
            restMinutes == 0L -> "$days $dayLabel $hours $hourLabel"
            else -> "$days $dayLabel $hours $hourLabel $restMinutes ${strings.minSuffix}"
        }
        hours == 0L -> "$minutes ${strings.minSuffix}"
        restMinutes == 0L -> "$hours $hourLabel"
        else -> "$hours $hourLabel $restMinutes ${strings.minSuffix}"
    }
}

/**
 * The overlay headline's rendering of a duration, matching the reference boards' vocabulary:
 * whole hours are `hr`/`hrs` rather than [formatUsage]'s `hour`/`hours`.
 *
 * Everything else is the same reading as [formatUsage]: seconds appear only below a minute,
 * negative readings floor at zero, and a day that overran its limit is never clamped back to 24
 * hours. Only the hour words differ, because the overlay is the one surface copying the boards.
 */
fun formatOverlayDuration(seconds: Long, strings: AppStrings = englishStrings): String {
    val total = seconds.coerceAtLeast(0L)
    if (total < 60L) return "$total ${strings.secondsUnit}"
    val minutes = total / 60
    val hours = minutes / 60
    val restMinutes = minutes % 60
    val hourLabel = if (hours == 1L) strings.overlayHourSingular else strings.overlayHourPlural
    return when {
        hours == 0L -> "$minutes ${strings.minSuffix}"
        restMinutes == 0L -> "$hours $hourLabel"
        else -> "$hours $hourLabel $restMinutes ${strings.minSuffix}"
    }
}

/**
 * A duration small enough to sit in a persistent notification, where a full sentence-width label
 * would be truncated by the shade.
 *
 * Deliberately not [formatUsage]: that renders "5 min" and "1 hour 5 min" for a dashboard row, and
 * neither shape fits next to a limit. This one drops every word except the unit that is doing the
 * work. Seconds still appear below a minute, because "0m" next to a limit reads as a bug rather
 * than as a fresh session.
 */
fun formatShortDuration(seconds: Long, strings: AppStrings = englishStrings): String {
    val total = seconds.coerceAtLeast(0L)
    if (total < 60L) return "$total${strings.secondsShortSuffix}"
    val minutes = total / 60
    val hours = minutes / 60
    val restMinutes = minutes % 60
    return when {
        hours == 0L -> "$minutes ${strings.minutesShortSuffix}"
        restMinutes == 0L -> "$hours ${strings.hoursShortSuffix}"
        else -> "$hours ${strings.hoursShortSuffix} $restMinutes ${strings.minutesShortSuffix}"
    }
}
