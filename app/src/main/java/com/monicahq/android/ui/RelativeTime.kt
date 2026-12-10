/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.ui

import android.icu.text.RelativeDateTimeFormatter
import android.icu.text.RelativeDateTimeFormatter.AbsoluteUnit
import android.icu.text.RelativeDateTimeFormatter.Direction
import android.icu.text.RelativeDateTimeFormatter.RelativeUnit
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.monicahq.android.R
import com.monicahq.android.vault.Ago
import com.monicahq.android.vault.timelineAgo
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

/** ICU's relative formatter in the screen's language. */
@Composable
internal fun relativeFormatter(): RelativeDateTimeFormatter = RelativeDateTimeFormatter.getInstance(LocalConfiguration.current.locales[0])

/** "3 weeks ago", "Today", "this month": how long ago a day was, as [timelineAgo] measured it. */
@Composable
internal fun agoText(ago: Ago): String {
    val formatter = relativeFormatter()
    return when (ago) {
        Ago.Today -> stringResource(R.string.dashboard_today)
        Ago.ThisMonth -> formatter.format(Direction.THIS, AbsoluteUnit.MONTH)
        Ago.ThisYear -> formatter.format(Direction.THIS, AbsoluteUnit.YEAR)
        is Ago.Days -> formatter.format(ago.count.toDouble(), Direction.LAST, RelativeUnit.DAYS)
        is Ago.Weeks -> formatter.format(ago.count.toDouble(), Direction.LAST, RelativeUnit.WEEKS)
        is Ago.Months -> formatter.format(ago.count.toDouble(), Direction.LAST, RelativeUnit.MONTHS)
        is Ago.Years -> formatter.format(ago.count.toDouble(), Direction.LAST, RelativeUnit.YEARS)
    }
}
