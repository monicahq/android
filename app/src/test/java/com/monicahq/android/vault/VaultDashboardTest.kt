/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.vault

import com.monicahq.android.R
import com.monicahq.android.contact.Avatar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class VaultDashboardTest {
    private val today = LocalDate.of(2026, 12, 2)

    private fun ago(
        date: String,
        precision: DatePrecision = DatePrecision.Day,
    ) = timelineAgo(LocalDate.parse(date), precision, today)

    private fun entry(id: String) = TimelineEntry(id, "Event $id", emptyList(), "2026-11-01", DatePrecision.Day)

    // sectionCard

    @Test
    fun `a card shows its title, the instance's count and at most three rows`() {
        val card = sectionCard(TimelineSection(716, listOf(entry("1"), entry("2"), entry("3"), entry("4"))))

        assertEquals(R.string.dashboard_timeline, card.title)
        assertEquals(716, card.total)
        assertEquals(listOf(entry("1"), entry("2"), entry("3")), card.rows)
        assertEquals(R.string.dashboard_timeline_see_all, card.seeAll)
    }

    @Test
    fun `a card that shows everything it holds has no see all`() {
        val card = sectionCard(FavouritesSection(2, listOf(PersonRow("c1", "Phoebe"), PersonRow("c2", "Rachel"))))

        assertNull(card.seeAll)
    }

    @Test
    fun `each section has the web's title, empty text and see all`() {
        val cards =
            listOf(
                sectionCard(TimelineSection(1, emptyList())),
                sectionCard(AttentionSection(1, emptyList())),
                sectionCard(FavouritesSection(1, emptyList())),
                sectionCard(RecentSection(1, emptyList())),
            )

        assertEquals(
            listOf(R.string.dashboard_timeline, R.string.dashboard_attention, R.string.dashboard_favourites, R.string.dashboard_recent),
            cards.map { it.title },
        )
        assertEquals(
            listOf(
                R.string.dashboard_timeline_empty,
                R.string.dashboard_attention_empty,
                R.string.dashboard_favourites_empty,
                R.string.dashboard_recent_empty,
            ),
            cards.map { it.empty },
        )
        assertEquals(
            listOf(
                R.string.dashboard_timeline_see_all,
                R.string.dashboard_attention_see_all,
                R.string.dashboard_favourites_see_all,
                R.string.dashboard_recent_see_all,
            ),
            cards.map { it.seeAll },
        )
        assertEquals(cards.map { it.title }, SectionKind.entries.map { sectionTitle(it) })
    }

    @Test
    fun `an empty section says zero and has no see all`() {
        val card = sectionCard(AttentionSection(0, emptyList()))

        assertEquals(0, card.total)
        assertEquals(emptyList<Any>(), card.rows)
        assertNull(card.seeAll)
    }

    // timelineAgo

    @Test
    fun `a day known to the day counts in days, then weeks, months and years`() {
        assertEquals(Ago.Today, ago("2026-12-02"))
        assertEquals(Ago.Days(1), ago("2026-12-01"))
        assertEquals(Ago.Days(6), ago("2026-11-26"))
        assertEquals(Ago.Weeks(1), ago("2026-11-25"))
        assertEquals(Ago.Weeks(4), ago("2026-11-03"))
        assertEquals(Ago.Months(1), ago("2026-11-02"))
        assertEquals(Ago.Months(11), ago("2026-01-02"))
        assertEquals(Ago.Years(1), ago("2025-12-02"))
        assertEquals(Ago.Years(10), ago("2016-06-01"))
    }

    @Test
    fun `a day known only to the month never counts in days or weeks`() {
        assertEquals(Ago.ThisMonth, ago("2026-12-01", DatePrecision.Month))
        assertEquals(Ago.Months(1), ago("2026-11-01", DatePrecision.Month))
        assertEquals(Ago.Months(11), ago("2026-01-01", DatePrecision.Month))
        assertEquals(Ago.Years(1), ago("2025-12-01", DatePrecision.Month))
    }

    @Test
    fun `a day known only to the year or the decade counts in years`() {
        assertEquals(Ago.ThisYear, ago("2026-01-01", DatePrecision.Year))
        assertEquals(Ago.Years(1), ago("2025-01-01", DatePrecision.Year))
        assertEquals(Ago.Years(36), ago("1990-01-01", DatePrecision.Decade))
    }

    @Test
    fun `an unknown date says nothing and a future one is today`() {
        assertNull(ago("2026-11-01", DatePrecision.Unknown))
        assertEquals(Ago.Today, ago("2026-12-09"))
    }

    // attentionWhen

    @Test
    fun `a reminder date says overdue, today or in how many days, as the instance categorised it`() {
        assertEquals(AttentionWhen.Overdue, attentionWhen(LocalDate.parse("2026-11-28"), AttentionCategory.Overdue, today))
        assertEquals(AttentionWhen.Today, attentionWhen(today, AttentionCategory.Today, today))
        assertEquals(AttentionWhen.InDays(5), attentionWhen(LocalDate.parse("2026-12-07"), AttentionCategory.Upcoming, today))
        // The phone's day can be ahead of the instance's: never "in 0 days".
        assertEquals(AttentionWhen.Today, attentionWhen(today, AttentionCategory.Upcoming, today))
    }

    // viewedWhen

    private val paris = ZoneId.of("Europe/Paris")

    private fun at(
        date: String,
        hour: Int,
        zone: ZoneId = paris,
    ): Long =
        ZonedDateTime
            .of(LocalDate.parse(date).atTime(hour, 0), zone)
            .toInstant()
            .toEpochMilli()

    @Test
    fun `a page viewed today, yesterday or before`() {
        val now = at("2026-12-02", 9)

        assertEquals(Viewed.Today, viewedWhen(at("2026-12-02", 0), now, paris))
        assertEquals(Viewed.Yesterday, viewedWhen(at("2026-12-01", 23), now, paris))
        assertEquals(Viewed.On(LocalDate.parse("2026-11-30"), withYear = false), viewedWhen(at("2026-11-30", 12), now, paris))
        assertEquals(Viewed.On(LocalDate.parse("2025-12-30"), withYear = true), viewedWhen(at("2025-12-30", 12), now, paris))
    }

    @Test
    fun `the day is the phone's, in its time zone`() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        // 23:30 in Paris on the 1st is already the 2nd in Tokyo.
        val viewed = ZonedDateTime.of(LocalDate.parse("2026-12-01").atTime(23, 30), paris).toInstant().toEpochMilli()

        assertEquals(Viewed.Yesterday, viewedWhen(viewed, at("2026-12-02", 9), paris))
        assertEquals(Viewed.Today, viewedWhen(viewed, at("2026-12-02", 9, tokyo), tokyo))
    }

    @Test
    fun `a view in the future is today`() {
        assertEquals(Viewed.Today, viewedWhen(at("2026-12-03", 9), at("2026-12-02", 9), paris))
    }

    // personFace

    @Test
    fun `a person shows the photo fetched, else initials, else a person shape`() {
        val photo = Avatar(byteArrayOf(1))
        val withPhoto = PersonRow("c1", "Rachel Green", avatarUrl = "https://x/a")

        assertEquals(FaceShown.Photo(photo, "RG"), personFace(withPhoto, mapOf("https://x/a" to photo)))
        assertEquals(FaceShown.Initials("RG"), personFace(withPhoto, emptyMap()))
        assertEquals(FaceShown.Person, personFace(PersonRow("c2", "42"), emptyMap()))
    }
}
