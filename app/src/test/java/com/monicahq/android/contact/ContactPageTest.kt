/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.vault.AttentionCategory
import com.monicahq.android.vault.DatePrecision
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The copy kept on the phone stores each part as JSON (RoomOfflineCopy, same settings): every part
 * reads back exactly as written, with every value set and with none, so offline shows what was seen.
 */
class ContactPageTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun roundTrip(content: ContactPartContent): ContactPartContent =
        json.decodeFromString(ContactPartContent.serializer(), json.encodeToString(ContactPartContent.serializer(), content))

    private val everything: List<ContactPartContent> =
        listOf(
            ContactHeader(
                id = "c1",
                name = "Chandler Bing",
                initials = "CB",
                avatarColour = "#a855f7",
                avatarUrl = "https://monica.test/avatar",
                isFavourite = true,
                isArchived = true,
                isPartial = true,
                isMe = true,
                age = 58,
                templateName = "Family",
                lastInTouchAt = 1_700_000_000_000,
            ),
            ContactPages(
                listOf(
                    TemplatePage(
                        "p1",
                        "general",
                        "General",
                        listOf(
                            PageSection(
                                "s1",
                                "Contact",
                                listOf(
                                    FieldShown(
                                        "f1",
                                        "Phones",
                                        "repeater",
                                        value = "x",
                                        isHidden = true,
                                        rows = listOf(FieldRow("r1", listOf(FieldShown("f2", "Number", "phone", "+1")))),
                                        holdsValue = true,
                                        helpText = "Call after 6",
                                        tag = "Mobile",
                                        raw = "+1",
                                        isTrue = false,
                                        choices = listOf("Jokes", "Sarcasm, mostly"),
                                        addressLines = listOf("15 Yemen Road", "Yemen"),
                                        reminder = "Every year",
                                        record = LinkedRecord(RecordKind.Entity, "e1", "Ad agency", entityType = "Organization"),
                                        file = FieldFile("d1", "cv.pdf", "application/pdf", 2_048, "https://monica.test/c"),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            ContactReminders(
                listOf(
                    ReminderDate("o1", "Call", "2026-12-01", AttentionCategory.Overdue, Cadence(CadenceKind.Weekly, 3), canAnswer = true),
                ),
            ),
            ContactRelationships(
                "c1",
                listOf(Link("l1", "Parent", Behaviour.Parentage, false, true, LinkedPerson("p1", "Erica", "child", isPartial = true))),
                total = 1,
            ),
            ContactGroups(listOf(Membership("m1", "Apartment 20", "Tenant", "1999-11-04", "2004-05-06", isCurrent = false))),
            ContactTimeline(
                listOf(LifeEventShown("e1", "Wedding", "2001-05-17", DatePrecision.Month, "New York", "Small.", listOf("Monica"))),
                total = 9,
            ),
            WholeTimeline(
                listOf(LifeEventShown("e1", "Wedding", "2001-05-17", DatePrecision.Month, "New York", "Small.", listOf("Monica"))),
                nextPage = 2,
                total = 40,
                slices = listOf(TimelineSlice("upcoming", 1), TimelineSlice("past", 39), TimelineSlice("2001", 3)),
                today = "2026-12-07",
            ),
        )

    private val note = FieldShown("f1", "Note", "text")

    private val nothing: List<ContactPartContent> =
        listOf(
            ContactHeader("c1", "Chandler Bing"),
            ContactPages(listOf(TemplatePage("p1", "general", "General", listOf(PageSection("s1", "Contact", listOf(note)))))),
            ContactReminders(listOf(ReminderDate("o1", "Call", "2026-12-01", AttentionCategory.Upcoming))),
            ContactRelationships("c1", listOf(Link("l1", "Friend", Behaviour.Other, true, false, LinkedPerson("p1", "Joey"))), total = 1),
            ContactGroups(listOf(Membership("m1", "Central Perk regulars"))),
            ContactTimeline(listOf(LifeEventShown("e1", "Walk", "2010-05-15", DatePrecision.Day)), total = 1),
            WholeTimeline(emptyList(), nextPage = null, total = 0, slices = emptyList(), today = "2026-12-07"),
        )

    @Test
    fun `the relationships of the offline copy keep no photo address but keep the colour`() {
        val links =
            listOf(
                Link(
                    "l1",
                    "Spouse",
                    Behaviour.Romantic,
                    true,
                    true,
                    LinkedPerson("p1", "Lorraine", "spouse", avatarColour = "#22c55e", avatarUrl = "https://x/avatar"),
                ),
                Link("l2", "Friend", Behaviour.Other, true, true, LinkedPerson("p2", "Joey", "friend")),
            )

        val copy = ContactRelationships("c1", links, total = 2).withoutPhotos() as ContactRelationships

        assertEquals(listOf(null, null), copy.links.map { it.other.avatarUrl })
        assertEquals(listOf("#22c55e", null), copy.links.map { it.other.avatarColour })
        assertEquals(listOf("Lorraine", "Joey"), copy.links.map { it.other.name })
    }

    @Test
    fun `every part reads back as written, every value set`() {
        everything.forEach { assertEquals(it, roundTrip(it)) }
    }

    @Test
    fun `every part reads back as written, no value set`() {
        nothing.forEach { assertEquals(it, roundTrip(it)) }
    }

    @Test
    fun `each part says which part it is`() {
        assertEquals(ContactPart.entries, everything.map { it.part })
    }

    @Test
    fun `only the header drops its photo address, the other parts hold none`() {
        assertNull((everything[0].withoutPhotos() as ContactHeader).avatarUrl)
        everything.drop(1).forEach { assertEquals(it, it.withoutPhotos()) }
    }
}
