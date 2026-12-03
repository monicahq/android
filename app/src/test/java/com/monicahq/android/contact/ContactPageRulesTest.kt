package com.monicahq.android.contact

import com.monicahq.android.vault.AttentionCategory
import com.monicahq.android.vault.DatePrecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactPageRulesTest {
    private fun field(
        id: String,
        type: String = "text",
        value: String? = null,
        reach: String? = null,
        hidden: Boolean = false,
        file: String? = null,
        rows: List<FieldRow>? = null,
    ) = FieldShown(id, "Label $id", type, value, reach, hidden, file, rows)

    private fun page(
        id: String,
        vararg fields: FieldShown,
    ) = TemplatePage(id, id, "Page $id", listOf(PageSection("s-$id", "Section", fields.toList())))

    // Tabs (US3)

    @Test
    fun tabsAreOverviewThenTheTemplatesPagesThenRelationships() {
        val general = page("general", field("a", value = "x"), field("b"), field("c", file = "cv.pdf"))
        val work = page("work", field("d"))

        val tabs = tabs(ContactPages(listOf(general, work)), relationshipsTotal = 14)

        assertEquals(
            listOf(ContactTab.Overview, ContactTab.Page(general, 2), ContactTab.Page(work, null), ContactTab.Relationships(14)),
            tabs,
        )
    }

    @Test
    fun withoutPagesYetOnlyOverviewAndRelationshipsShowAndAZeroCountShowsNone() {
        assertEquals(listOf(ContactTab.Overview, ContactTab.Relationships(null)), tabs(null, 0))
        assertEquals(listOf(ContactTab.Overview, ContactTab.Relationships(null)), tabs(null, null))
    }

    @Test
    fun aRepeatingFieldCountsOnceAndAnEmptyOneNotAtAll() {
        val rows = listOf(FieldRow("r1", listOf(field("n1", value = "1"))), FieldRow("r2", listOf(field("n2", value = "2"))))

        assertEquals(1, filledCount(page("p", field("phones", type = "repeater", rows = rows))))
        assertEquals(0, filledCount(page("p", field("phones", type = "repeater", rows = emptyList()))))
    }

    @Test
    fun theSavedTabIsShownWhileItExistsElseOverview() {
        val tabs = tabs(ContactPages(listOf(page("general"))), 3)

        assertEquals(ContactTab.Relationships(3), selectedTab(ContactTab.RELATIONSHIPS, tabs))
        assertEquals("general", selectedTab("general", tabs).key)
        assertEquals(ContactTab.Overview, selectedTab("a-page-gone-since", tabs))
        assertEquals(ContactTab.Overview, selectedTab(null, tabs))
    }

    // Fields (US3)

    @Test
    fun aFieldShowsTheInstancesTextWhateverItsType() {
        assertEquals(
            FieldDisplay.Text("12 Bedford Street\nNew York"),
            fieldDisplay(field("a", type = "address", value = "12 Bedford Street\nNew York")),
        )
        assertEquals(FieldDisplay.Text("Something new"), fieldDisplay(field("b", type = "hologram", value = "Something new")))
    }

    @Test
    fun aFieldShowsItsFileItsRowsHiddenOrNotRecorded() {
        val rows = listOf(FieldRow("r1", listOf(field("n", value = "+1 555"))))

        assertEquals(FieldDisplay.File("cv.pdf"), fieldDisplay(field("a", type = "file", file = "cv.pdf")))
        assertEquals(FieldDisplay.Rows(rows), fieldDisplay(field("b", type = "repeater", rows = rows)))
        assertEquals(FieldDisplay.Hidden, fieldDisplay(field("c", hidden = true)))
        assertEquals(FieldDisplay.NotRecorded, fieldDisplay(field("d")))
        assertEquals(FieldDisplay.NotRecorded, fieldDisplay(field("e", type = "repeater", rows = emptyList())))
    }

    @Test
    fun relationshipsAreGroupedByTypeInTheOrderTheyFirstAppear() {
        val rels = relationships(link("1", "Friend"), link("2", "Colleague"), link("3", "Friend"))

        val groups = relationshipGroups(rels)

        assertEquals(listOf("Friend", "Colleague"), groups.map { it.first })
        assertEquals(listOf("1", "3"), groups[0].second.map { it.id })
    }

    // Quick actions (US4)

    @Test
    fun theFirstVisiblePhoneAndEmailAreFoundDepthFirstRowsIncluded() {
        val hiddenPhone = field("p0", type = "phone", reach = "+1 000", hidden = true)
        val phones =
            field(
                "phones",
                type = "repeater",
                rows =
                    listOf(
                        FieldRow("r1", listOf(field("p1", type = "phone", value = "+1 570 555 0162 (Work)", reach = "+1 570 555 0162"))),
                    ),
            )
        val email = field("e1", type = "email", value = "chandler@example.com", reach = "chandler@example.com")
        val pages =
            ContactPages(
                listOf(page("general", hiddenPhone, phones), page("connect", email, field("p2", type = "phone", reach = "+1 999"))),
            )

        assertEquals(Reach(phone = "+1 570 555 0162", email = "chandler@example.com"), reachableBy(pages))
        assertEquals(Reach(), reachableBy(null))
    }

    @Test
    fun quickActionsFollowWhatTheContactHolds() {
        assertEquals(listOf(QuickAction.Call, QuickAction.Message, QuickAction.Email), quickActions(Reach("+1", "a@b.c")))
        assertEquals(listOf(QuickAction.Call, QuickAction.Message), quickActions(Reach(phone = "+1")))
        assertEquals(listOf(QuickAction.Email), quickActions(Reach(email = "a@b.c")))
        assertTrue(quickActions(Reach()).isEmpty())
    }

    @Test
    fun theAddressesHandedToThePhoneAreEncoded() {
        val reach = Reach(phone = "+1 570 555-0162", email = "chandler.bing@example.com")

        assertEquals("tel:%2B1%20570%20555-0162", actionUri(QuickAction.Call, reach))
        assertEquals("smsto:%2B1%20570%20555-0162", actionUri(QuickAction.Message, reach))
        assertEquals("mailto:chandler.bing@example.com", actionUri(QuickAction.Email, reach))
        assertNull(actionUri(QuickAction.Email, Reach(phone = "+1")))
    }

    // Reminders (US2)

    private fun date(
        id: String,
        category: AttentionCategory,
        date: String,
    ) = ReminderDate(id, "Reminder $id", date, category)

    private val dates =
        listOf(
            date("u2", AttentionCategory.Upcoming, "2027-01-10"),
            date("o1", AttentionCategory.Overdue, "2026-12-01"),
            date("u1", AttentionCategory.Upcoming, "2026-12-08"),
            date("t1", AttentionCategory.Today, "2026-12-03"),
        )

    @Test
    fun allShowsOverdueThenTodayThenUpcomingEachEarliestFirst() {
        assertEquals(listOf("o1", "t1", "u1", "u2"), remindersShown(dates, ReminderFilter.All).map { it.id })
        assertEquals(listOf("o1"), remindersShown(dates, ReminderFilter.Overdue).map { it.id })
        assertEquals(listOf("t1"), remindersShown(dates, ReminderFilter.Today).map { it.id })
        assertEquals(listOf("u1", "u2"), remindersShown(dates, ReminderFilter.Upcoming).map { it.id })
    }

    @Test
    fun eachChipCountsItsDatesAndTheFactCountsOverdueAndToday() {
        assertEquals(
            mapOf(ReminderFilter.All to 4, ReminderFilter.Overdue to 1, ReminderFilter.Today to 1, ReminderFilter.Upcoming to 2),
            reminderCounts(dates),
        )
        assertEquals(2, awaitingAnswer(dates))
        assertEquals(0, awaitingAnswer(emptyList()))
    }

    @Test
    fun aSavedFilterReadsBackAndAnUnknownOneIsAll() {
        assertEquals(ReminderFilter.Today, ReminderFilter.fromStored("today"))
        assertEquals(ReminderFilter.All, ReminderFilter.fromStored("history"))
        assertEquals(ReminderFilter.All, ReminderFilter.fromStored(null))
    }

    // Immediate family (US2)

    private fun link(
        id: String,
        type: String,
        behaviour: Behaviour = Behaviour.Other,
        contactIsA: Boolean = true,
        current: Boolean = true,
        partial: Boolean = false,
    ) = Link(id, type, behaviour, current, contactIsA, LinkedPerson("p$id", "Person $id", isPartial = partial))

    private fun relationships(vararg links: Link) = ContactRelationships("c1", links.toList(), links.size)

    @Test
    fun parentsChildrenAndCurrentPartnersAreFoundAsTheWebFindsThem() {
        val family =
            immediateFamily(
                relationships(
                    link("1", "Parent", Behaviour.Parentage, contactIsA = false),
                    link("2", "Parent", Behaviour.Parentage, contactIsA = true),
                    link("3", "Spouse", Behaviour.Romantic),
                    link("4", "Ex-spouse", Behaviour.Romantic, current = false),
                    link("5", "Friend"),
                    link("6", "Parent", Behaviour.Parentage, contactIsA = true, partial = true),
                ),
            )

        assertEquals(listOf("p1"), family.parents.map { it.id })
        assertEquals(listOf("p2", "p6"), family.children.map { it.id })
        assertTrue(family.children[1].isPartial)
        assertEquals(listOf("p3"), family.partners.map { it.id })
    }

    @Test
    fun nobodyInTheFamilyIsEmpty() {
        assertTrue(immediateFamily(relationships(link("5", "Friend"))).isEmpty)
    }

    // Timeline and groups (US2)

    @Test
    fun lifeEventsAreGroupedByYearNewestYearFirst() {
        val events =
            listOf(
                LifeEventShown("a", "A walk", "2010-05-15", DatePrecision.Day),
                LifeEventShown("b", "Kindergarten", "2009-09-08", DatePrecision.Day),
                LifeEventShown("c", "Broken arm", "2009-06-11", DatePrecision.Day),
            )

        val years = timelineYears(events)

        assertEquals(listOf(2010, 2009), years.map { it.year })
        assertEquals(listOf("b", "c"), years[1].events.map { it.id })
    }

    @Test
    fun aMembershipSaysSinceBetweenUntilOrNothing() {
        fun span(
            joined: String?,
            left: String?,
        ) = membershipSpan(Membership("m", "Apartment 20", joinedOn = joined, leftOn = left))

        assertEquals(MembershipSpan.Since("1994-09-22"), span("1994-09-22", null))
        assertEquals(MembershipSpan.Between("1999-11-04", "2004-05-06"), span("1999-11-04", "2004-05-06"))
        assertEquals(MembershipSpan.Until("1999-11-04"), span(null, "1999-11-04"))
        assertEquals(MembershipSpan.None, span(null, null))
    }

    @Test
    fun `without a phone, Call and Message hand nothing to the phone`() {
        assertNull(actionUri(QuickAction.Call, Reach(email = "a@b.c")))
        assertNull(actionUri(QuickAction.Message, Reach(email = "a@b.c")))
    }

    @Test
    fun `an event whose year cannot be read is grouped apart, last`() {
        val years =
            timelineYears(
                listOf(
                    LifeEventShown("a", "Odd", "spring", DatePrecision.Unknown),
                    LifeEventShown("b", "Walk", "2010-05-15", DatePrecision.Day),
                ),
            )

        assertEquals(listOf(2010, 0), years.map { it.year })
    }
}
