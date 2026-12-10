/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.vault

import androidx.annotation.StringRes
import com.monicahq.android.R
import com.monicahq.android.contact.Avatar
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * What the vault dashboard shows, decided here as pure functions tested on the JVM, so the screen
 * only draws it (constitution, principle IV; specs/006-vault-detail/research.md, R6).
 */
data class SectionCard(
    val kind: SectionKind,
    @param:StringRes val title: Int,
    /** The instance's count, shown beside the title. */
    val total: Int,
    /** At most three. */
    val rows: List<Any>,
    /** Said when there is no row. */
    @param:StringRes val empty: Int,
    /** The button under the rows, when the section holds more than it shows; null leaves it out. */
    @param:StringRes val seeAll: Int?,
)

fun sectionCard(content: SectionContent): SectionCard {
    val rows = content.rows.take(SectionContent.ROWS_SHOWN)
    val (title, empty, seeAll) =
        when (content.kind) {
            SectionKind.Timeline -> {
                Triple(
                    R.string.dashboard_timeline,
                    R.string.dashboard_timeline_empty,
                    R.string.dashboard_timeline_see_all,
                )
            }

            SectionKind.Attention -> {
                Triple(
                    R.string.dashboard_attention,
                    R.string.dashboard_attention_empty,
                    R.string.dashboard_attention_see_all,
                )
            }

            SectionKind.Favourites -> {
                Triple(
                    R.string.dashboard_favourites,
                    R.string.dashboard_favourites_empty,
                    R.string.dashboard_favourites_see_all,
                )
            }

            SectionKind.Recent -> {
                Triple(R.string.dashboard_recent, R.string.dashboard_recent_empty, R.string.dashboard_recent_see_all)
            }
        }
    return SectionCard(
        kind = content.kind,
        title = title,
        total = content.total,
        rows = rows,
        empty = empty,
        seeAll = seeAll.takeIf { content.total > rows.size },
    )
}

/** The title of a section, for the cards still loading or failed. */
@StringRes
fun sectionTitle(kind: SectionKind): Int =
    when (kind) {
        SectionKind.Timeline -> R.string.dashboard_timeline
        SectionKind.Attention -> R.string.dashboard_attention
        SectionKind.Favourites -> R.string.dashboard_favourites
        SectionKind.Recent -> R.string.dashboard_recent
    }

/** How long ago a life event happened, in a unit its precision allows. Written by the screen with ICU. */
sealed interface Ago {
    data object Today : Ago

    data object ThisMonth : Ago

    data object ThisYear : Ago

    data class Days(
        val count: Int,
    ) : Ago

    data class Weeks(
        val count: Int,
    ) : Ago

    data class Months(
        val count: Int,
    ) : Ago

    data class Years(
        val count: Int,
    ) : Ago
}

/**
 * "4 days ago", "2 weeks ago", "1 month ago", "3 years ago". A day known only to the month never
 * counts in days or weeks; one known only to the year or the decade counts in years. An unknown
 * date says nothing. A date after [today] (a phone clock behind the instance's) is today.
 */
fun timelineAgo(
    happenedOn: LocalDate,
    precision: DatePrecision,
    today: LocalDate,
): Ago? {
    if (precision == DatePrecision.Unknown) return null
    if (!happenedOn.isBefore(today)) return Ago.Today
    val months = Period.between(happenedOn, today).toTotalMonths().toInt()
    return when (precision) {
        DatePrecision.Day -> {
            val days = ChronoUnit.DAYS.between(happenedOn, today).toInt()
            when {
                days < DAYS_IN_WEEK -> Ago.Days(days)
                months == 0 -> Ago.Weeks(days / DAYS_IN_WEEK)
                months < MONTHS_IN_YEAR -> Ago.Months(months)
                else -> Ago.Years(months / MONTHS_IN_YEAR)
            }
        }

        DatePrecision.Month -> {
            val calendarMonths = (today.year - happenedOn.year) * MONTHS_IN_YEAR + today.monthValue - happenedOn.monthValue
            when {
                calendarMonths == 0 -> Ago.ThisMonth
                calendarMonths < MONTHS_IN_YEAR -> Ago.Months(calendarMonths)
                else -> Ago.Years(calendarMonths / MONTHS_IN_YEAR)
            }
        }

        DatePrecision.Year, DatePrecision.Decade -> {
            val years = today.year - happenedOn.year
            if (years == 0) Ago.ThisYear else Ago.Years(years)
        }

        DatePrecision.Unknown -> {
            null
        }
    }
}

/** When a reminder date falls, as the instance categorised it. */
sealed interface AttentionWhen {
    /** "Overdue", in words. */
    data object Overdue : AttentionWhen

    data object Today : AttentionWhen

    /** "in 5 days". */
    data class InDays(
        val count: Int,
    ) : AttentionWhen
}

fun attentionWhen(
    date: LocalDate,
    category: AttentionCategory,
    today: LocalDate,
): AttentionWhen =
    when (category) {
        AttentionCategory.Overdue -> {
            AttentionWhen.Overdue
        }

        AttentionCategory.Today -> {
            AttentionWhen.Today
        }

        AttentionCategory.Upcoming -> {
            // The instance's day and the phone's can differ by a time zone: never "in 0 days".
            val days = ChronoUnit.DAYS.between(today, date).toInt()
            if (days <= 0) AttentionWhen.Today else AttentionWhen.InDays(days)
        }
    }

/** When a contact's page was last viewed, as the web says it. */
sealed interface Viewed {
    data object Today : Viewed

    data object Yesterday : Viewed

    /** The date, without the year in the current year, as the web writes it. */
    data class On(
        val date: LocalDate,
        val withYear: Boolean,
    ) : Viewed
}

fun viewedWhen(
    viewedAt: Long,
    now: Long,
    zone: ZoneId,
): Viewed {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val day = Instant.ofEpochMilli(viewedAt).atZone(zone).toLocalDate()
    return when {
        !day.isBefore(today) -> Viewed.Today
        day == today.minusDays(1) -> Viewed.Yesterday
        else -> Viewed.On(day, withYear = day.year != today.year)
    }
}

/** The face of a contact row: the photo fetched so far, else the initials, else a person shape. */
fun personFace(
    row: PersonRow,
    avatars: Map<String, Avatar>,
): FaceShown = faceShown(row.name, row.avatarUrl?.let { avatars[it] })

private const val DAYS_IN_WEEK = 7
private const val MONTHS_IN_YEAR = 12
