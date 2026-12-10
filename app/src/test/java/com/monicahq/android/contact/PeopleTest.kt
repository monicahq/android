/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.auth.AuthError
import com.monicahq.android.vault.Ago
import com.monicahq.android.vault.VaultColour
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class PeopleTest {
    private fun person(
        id: String,
        isFavourite: Boolean = false,
        isMe: Boolean = false,
        lastSpokeAt: Long? = null,
    ) = PersonListed(id, "Name $id", colour = VaultColour.Blue, isFavourite = isFavourite, isMe = isMe, lastSpokeAt = lastSpokeAt)

    private val pam = person("pam", isFavourite = true)
    private val jim = person("jim", isFavourite = true)
    private val dwight = person("dwight")
    private val angela = person("angela")

    // Groups

    @Test
    fun `everybody with favourites is in two runs, each with the instance's count`() {
        assertEquals(
            listOf(
                PeopleGroup(GroupHeader.Favourites(2), listOf(pam, jim)),
                PeopleGroup(GroupHeader.Others(128), listOf(dwight, angela)),
            ),
            peopleGroups(listOf(pam, jim, dwight, angela), PeopleFilter.Everybody, favouritesTotal = 2, total = 130),
        )
    }

    @Test
    fun `a first page holding only favourites shows only their run`() {
        assertEquals(
            listOf(PeopleGroup(GroupHeader.Favourites(80), listOf(pam, jim))),
            peopleGroups(listOf(pam, jim), PeopleFilter.Everybody, favouritesTotal = 80, total = 130),
        )
    }

    @Test
    fun `without favourites, or not under everybody, there is no header`() {
        val rows = listOf(dwight, angela)
        val expected = listOf(PeopleGroup(null, rows))

        assertEquals(expected, peopleGroups(rows, PeopleFilter.Everybody, favouritesTotal = 0, total = 2))
        assertEquals(expected, peopleGroups(rows, PeopleFilter.Everybody, favouritesTotal = null, total = 2))
        assertEquals(listOf(PeopleGroup(null, listOf(pam))), peopleGroups(listOf(pam), PeopleFilter.Favourites, 1, 1))
        assertEquals(expected, peopleGroups(rows, PeopleFilter.Partial, favouritesTotal = 3, total = 2))
    }

    @Test
    fun `nobody makes no group`() {
        assertEquals(emptyList<PeopleGroup>(), peopleGroups(emptyList(), PeopleFilter.Everybody, 2, 0))
    }

    @Test
    fun `a count never goes below zero`() {
        assertEquals(
            GroupHeader.Others(0),
            peopleGroups(listOf(pam, dwight), PeopleFilter.Everybody, favouritesTotal = 3, total = 2).last().header,
        )
    }

    // Face colours

    @Test
    fun `each of the instance's colours has a measured pair`() {
        val expected =
            mapOf(
                "#0ea5e9" to VaultColour.Teal,
                "#6366f1" to VaultColour.Blue,
                "#a855f7" to VaultColour.Violet,
                "#ec4899" to VaultColour.Plum,
                "#f97316" to VaultColour.Rust,
                "#eab308" to VaultColour.Amber,
                "#22c55e" to VaultColour.Green,
                "#14b8a6" to VaultColour.Teal,
            )

        expected.forEach { (hex, colour) ->
            assertEquals(hex, colour, faceColour(hex))
            assertEquals(hex, colour, faceColour(hex.uppercase()))
        }
    }

    @Test
    fun `an unknown colour is neutral`() {
        assertEquals(VaultColour.Slate, faceColour("#123456"))
        assertEquals(VaultColour.Slate, faceColour(null))
    }

    // Last spoke

    private val zone: ZoneId = ZoneId.of("Europe/Paris")

    private fun at(text: String): Long =
        LocalDateTime
            .parse(text)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private val now = at("2026-12-02T09:00")

    private fun spoke(text: String) = lastSpoke(person("p", lastSpokeAt = at(text)), now, zone)

    @Test
    fun `the person's own contact says nothing, somebody never spoken with says not yet`() {
        assertEquals(LastSpoke.Nobody, lastSpoke(person("me", isMe = true, lastSpokeAt = at("2026-12-01T10:00")), now, zone))
        assertEquals(LastSpoke.NotYet, lastSpoke(person("p"), now, zone))
    }

    @Test
    fun `when they last spoke is counted in days of the phone's zone`() {
        assertEquals(LastSpoke.When(Ago.Today), spoke("2026-12-02T00:30"))
        assertEquals(LastSpoke.When(Ago.Days(1)), spoke("2026-12-01T23:30"))
        assertEquals(LastSpoke.When(Ago.Weeks(2)), spoke("2026-11-17T12:00"))
        assertEquals(LastSpoke.When(Ago.Months(2)), spoke("2026-09-20T12:00"))
        assertEquals(LastSpoke.When(Ago.Years(1)), spoke("2025-10-01T12:00"))
    }

    @Test
    fun `a date after now, a phone clock behind, is today`() {
        assertEquals(LastSpoke.When(Ago.Today), spoke("2026-12-03T10:00"))
    }

    @Test
    fun `the day follows the zone, not the instance's`() {
        val lateEvening = LocalDateTime.parse("2026-12-01T23:30").toInstant(ZoneOffset.UTC).toEpochMilli()

        // 23:30 UTC on 1 December is already 2 December in Paris.
        assertEquals(LastSpoke.When(Ago.Today), lastSpoke(person("p", lastSpokeAt = lateEvening), now, zone))
    }

    // Loading more

    @Test
    fun `the next page loads when one of the last ten rows shows`() {
        assertFalse(shouldLoadMore(lastVisibleIndex = 39, loaded = 50, hasNext = true, loading = false))
        assertTrue(shouldLoadMore(lastVisibleIndex = 40, loaded = 50, hasNext = true, loading = false))
        assertTrue(shouldLoadMore(lastVisibleIndex = 49, loaded = 50, hasNext = true, loading = false))
    }

    @Test
    fun `nothing more loads once everybody is there or while a page loads`() {
        assertFalse(shouldLoadMore(lastVisibleIndex = 49, loaded = 50, hasNext = false, loading = false))
        assertFalse(shouldLoadMore(lastVisibleIndex = 49, loaded = 50, hasNext = true, loading = true))
    }

    // Search failures

    @Test
    fun `a search offline says it needs a connection`() {
        assertEquals(SearchFailure.NeedsConnection, searchFailure(AuthError.Unreachable))
        assertEquals(SearchFailure.NeedsConnection, searchFailure(AuthError.Timeout))
        assertEquals(SearchFailure.Other(AuthError.ServerError), searchFailure(AuthError.ServerError))
    }
}
