/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.vault.DatePrecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactTimelineTest {
    private fun event(
        id: String,
        date: String,
    ) = LifeEventShown(id, "Event $id", date, DatePrecision.Day)

    private val slices =
        listOf(
            TimelineSlice("upcoming", 2),
            TimelineSlice("past", 12),
            TimelineSlice("2026", 4),
            TimelineSlice("2024", 8),
        )

    // Sections (US1)

    @Test
    fun `a life event dated today or later is upcoming, the others go under their year`() {
        val sections =
            timelineSections(
                listOf(event("a", "2027-03-01"), event("b", "2026-12-07"), event("c", "2026-12-06"), event("d", "2024-05-01")),
                slices,
                today = "2026-12-07",
            )

        assertEquals(listOf(SectionHeading.Upcoming, SectionHeading.Year(2026), SectionHeading.Year(2024)), sections.map { it.heading })
        assertEquals(listOf("a", "b"), sections[0].events.map { it.id })
        assertEquals(listOf("c"), sections[1].events.map { it.id })
    }

    @Test
    fun `a section counts its whole period, not the rows loaded so far`() {
        val sections = timelineSections(listOf(event("a", "2027-03-01"), event("c", "2026-11-01")), slices, today = "2026-12-07")

        assertEquals(listOf(2, 4), sections.map { it.count })
    }

    @Test
    fun `a year split across pages keeps one heading`() {
        val firstPage = listOf(event("a", "2024-12-01"), event("b", "2024-10-01"))
        val secondPage = listOf(event("c", "2024-06-01"), event("d", "2024-01-01"))

        val sections = timelineSections(firstPage + secondPage, slices, today = "2026-12-07")

        assertEquals(1, sections.size)
        assertEquals(4, sections[0].events.size)
    }

    @Test
    fun `without its slice, a section counts the rows it holds`() {
        val sections = timelineSections(listOf(event("a", "2019-01-01"), event("b", "2019-02-01")), slices, today = "2026-12-07")

        assertEquals(2, sections.single().count)
    }

    @Test
    fun `without the instance's today, nothing is called upcoming`() {
        val sections = timelineSections(listOf(event("a", "2030-01-01")), emptyList(), today = "")

        assertEquals(SectionHeading.Year(2030), sections.single().heading)
    }

    // Periods (US1, US2)

    @Test
    fun `the periods are All, then upcoming and past, then the years`() {
        val choices = periodChoices(slices)

        assertEquals(listOf(PeriodChoice(null, 14), PeriodChoice("upcoming", 2), PeriodChoice("past", 12)), choices.main)
        assertEquals(listOf(PeriodChoice("2026", 4), PeriodChoice("2024", 8)), choices.years)
    }

    @Test
    fun `a contact with no life event offers All alone`() {
        val choices = periodChoices(emptyList())

        assertEquals(listOf(PeriodChoice(null, 0)), choices.main)
        assertTrue(choices.years.isEmpty())
    }

    // Event types (US2)

    @Test
    fun `types are grouped by category, each in the account's order`() {
        val groups =
            eventTypeGroups(
                listOf(EventCategory("work", "Work", 2), EventCategory("social", "Social", 1), EventCategory("empty", "Empty", 3)),
                listOf(
                    EventType("call", "social", "Call", 2),
                    EventType("meal", "social", "Meal", 1),
                    EventType("meeting", "work", "Meeting", 1),
                ),
            )

        assertEquals(
            listOf(
                EventTypeGroup("Social", listOf(EventTypeChoice("meal", "Meal"), EventTypeChoice("call", "Call"))),
                EventTypeGroup("Work", listOf(EventTypeChoice("meeting", "Meeting"))),
            ),
            groups,
        )
    }

    @Test
    fun `a type of an unknown category comes last, under no heading`() {
        val groups =
            eventTypeGroups(
                listOf(EventCategory("social", "Social", 1)),
                listOf(EventType("meal", "social", "Meal", 1), EventType("lost", "gone", "Lost", 1), EventType("bare", null, "Bare", 2)),
            )

        assertEquals(EventTypeGroup(null, listOf(EventTypeChoice("lost", "Lost"), EventTypeChoice("bare", "Bare"))), groups.last())
    }

    @Test
    fun `a chosen type is named from the groups`() {
        val groups = listOf(EventTypeGroup("Social", listOf(EventTypeChoice("meal", "Meal"))))

        assertEquals("Meal", typeName(groups, "meal"))
        assertNull(typeName(groups, "gone"))
    }

    // State (US1, US2, US3)

    private val loaded = WholeTimeline(listOf(event("a", "2024-01-01")), nextPage = 2, total = 30, slices = slices, today = "2026-12-07")

    @Test
    fun `an empty timeline says nothing is there yet, or that nothing matches the filters`() {
        val empty = loaded.copy(events = emptyList(), nextPage = null, total = 0)

        assertEquals(TimelineEmpty.NothingYet, ContactTimelineUiState("Chandler", list = TimelineListState.Loaded(empty)).empty)
        assertEquals(
            TimelineEmpty.NothingMatches,
            ContactTimelineUiState("Chandler", filter = TimelineFilter(slice = "2024"), list = TimelineListState.Loaded(empty)).empty,
        )
        assertNull(ContactTimelineUiState("Chandler", list = TimelineListState.Loaded(loaded)).empty)
    }

    @Test
    fun `the rest of a kept timeline needs a connection`() {
        assertTrue(ContactTimelineUiState("Chandler", list = TimelineListState.Loaded(loaded, staleSince = 1)).moreNeedsConnection)
        assertFalse(ContactTimelineUiState("Chandler", list = TimelineListState.Loaded(loaded)).moreNeedsConnection)
        assertFalse(
            ContactTimelineUiState(
                "Chandler",
                list = TimelineListState.Loaded(loaded.copy(nextPage = null), staleSince = 1),
            ).moreNeedsConnection,
        )
    }

    @Test
    fun `a filter is set when a period or a type is chosen`() {
        assertFalse(TimelineFilter().isSet)
        assertTrue(TimelineFilter(slice = "past").isSet)
        assertTrue(TimelineFilter(typeId = "meal").isSet)
    }
}
