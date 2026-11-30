package com.monicahq.android.ui

import android.icu.text.RelativeDateTimeFormatter
import android.icu.text.RelativeDateTimeFormatter.AbsoluteUnit
import android.icu.text.RelativeDateTimeFormatter.Direction
import android.icu.text.RelativeDateTimeFormatter.RelativeUnit
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import java.util.concurrent.TimeUnit

/**
 * "3 hours ago" in the language the screen is shown in, so a sentence built around it never mixes
 * two languages. A moment in the future (a phone clock behind the instance's) reads as "now".
 */
@Composable
internal fun relativeTime(
    since: Long,
    now: Long,
): String {
    val formatter = RelativeDateTimeFormatter.getInstance(LocalConfiguration.current.locales[0])
    val minutes = TimeUnit.MILLISECONDS.toMinutes((now - since).coerceAtLeast(0))
    val hours = minutes / 60
    val days = hours / 24
    return when {
        minutes < 1 -> formatter.format(Direction.PLAIN, AbsoluteUnit.NOW)
        hours < 1 -> formatter.format(minutes.toDouble(), Direction.LAST, RelativeUnit.MINUTES)
        days < 1 -> formatter.format(hours.toDouble(), Direction.LAST, RelativeUnit.HOURS)
        else -> formatter.format(days.toDouble(), Direction.LAST, RelativeUnit.DAYS)
    }
}
