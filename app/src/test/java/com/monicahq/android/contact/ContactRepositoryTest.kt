package com.monicahq.android.contact

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.network.ApiResult
import com.monicahq.android.vault.AttentionCategory
import com.monicahq.android.vault.DatePrecision
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ContactRepositoryTest {
    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val repository = graph.contactRepository

    @After
    fun tearDown() = monica.close()

    private suspend fun signedIn(fixture: FakeMonica.ContactFixture = chandler()) {
        graph.signIn(monica)
        monica.addVaults("Personal")
        monica.contactPages["vault-1/c1"] = fixture
        monica.requests.clear()
    }

    private suspend fun load(part: ContactPart): ContactPartContent = (repository.part("vault-1", "c1", part) as ApiResult.Success).value

    private fun queryOf(index: Int = monica.requests.size - 1): Map<String, String?> {
        val url = monica.requests[index].url
        return url.queryParameterNames.associateWith { url.queryParameter(it) }
    }

    // The header (US1)

    @Test
    fun `the contact is read with what the header and the facts need`() =
        runTest {
            signedIn(
                chandler(
                    ContactJson.contact(
                        "c1",
                        "Chandler Bing",
                        hasAvatar = true,
                        isFavourite = true,
                        isMe = false,
                        age = 58,
                        lastInteractionAt = 1_700_000_000,
                    ),
                ),
            )

            val header = load(ContactPart.Contact) as ContactHeader

            assertEquals(
                "/api/v1/vaults/vault-1/contacts/c1",
                monica.requests
                    .last()
                    .url.encodedPath,
            )
            assertEquals(
                ContactHeader(
                    id = "c1",
                    name = "Chandler Bing",
                    initials = "CB",
                    avatarColour = "#a855f7",
                    avatarUrl = monica.avatarUrl("vault-1", "c1"),
                    isFavourite = true,
                    age = 58,
                    templateName = "Basic contact",
                    lastInTouchAt = 1_700_000_000_000,
                ),
                header,
            )
        }

    @Test
    fun `the copy keeps the header without its photo address`() =
        runTest {
            signedIn(chandler(ContactJson.contact("c1", "Chandler Bing", hasAvatar = true)))

            load(ContactPart.Contact)

            val kept = repository.cachedPart("vault-1", "c1", ContactPart.Contact)
            assertNull((kept?.value as ContactHeader).avatarUrl)
            assertEquals(graph.now, kept.syncedAt)
        }

    @Test
    fun `a contact the instance does not know is not found and its kept parts go`() =
        runTest {
            signedIn()
            load(ContactPart.Contact)
            load(ContactPart.Timeline)
            monica.contactPages.remove("vault-1/c1")

            assertEquals(ApiResult.NotFound, repository.part("vault-1", "c1", ContactPart.Contact))

            assertNull(repository.cachedPart("vault-1", "c1", ContactPart.Contact))
            assertNull(repository.cachedPart("vault-1", "c1", ContactPart.Timeline))
        }

    @Test
    fun `an answer that cannot be read fails and keeps nothing`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/contacts/c1"] = { FakeMonica.json("""{"data":"nonsense"}""") }

            assertTrue(repository.part("vault-1", "c1", ContactPart.Contact) is ApiResult.Failed)
            assertNull(repository.cachedPart("vault-1", "c1", ContactPart.Contact))
        }

    // The Overview parts (US2)

    @Test
    fun `only the dates still waiting are kept, each with how often it comes back`() =
        runTest {
            signedIn(
                chandler().copy(
                    occurrences =
                        listOf(
                            ContactJson.occurrence("o1", "r1", "Call about the flat", "2026-12-01", "overdue"),
                            ContactJson.occurrence("o2", "r2", "Send the photos", "2026-12-08", "upcoming"),
                            ContactJson.occurrence("o3", "r1", "Call about the flat", "2026-11-01", null, answer = "remembered"),
                            ContactJson.occurrence("o4", "r3", "Gone", "2026-12-10", "upcoming", cancelledReason = "rule_deleted"),
                            ContactJson.occurrence("o5", "r9", "Unknown rule", "2026-12-03", "today"),
                        ),
                    reminders = listOf(ContactJson.reminder("r1", "monthly"), ContactJson.reminder("r2", "weekly", interval = 3)),
                ),
            )

            val reminders = load(ContactPart.Reminders) as ContactReminders

            assertEquals(mapOf("per_page" to "100"), queryOf(0))
            assertEquals("/api/v1/vaults/vault-1/contacts/c1/reminders", monica.requests[1].url.encodedPath)
            assertEquals(
                listOf(
                    ReminderDate("o1", "Call about the flat", "2026-12-01", AttentionCategory.Overdue, Cadence(CadenceKind.Monthly), true),
                    ReminderDate("o2", "Send the photos", "2026-12-08", AttentionCategory.Upcoming, Cadence(CadenceKind.Weekly, 3), true),
                    ReminderDate("o5", "Unknown rule", "2026-12-03", AttentionCategory.Today, null, canAnswer = true),
                ),
                reminders.dates,
            )
        }

    @Test
    fun `the reminders fail when either list fails`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/contacts/c1/reminders"] = { FakeMonica.json("{}", code = 503) }

            assertEquals(ApiResult.Failed(AuthError.Unavailable), repository.part("vault-1", "c1", ContactPart.Reminders))
            assertNull(repository.cachedPart("vault-1", "c1", ContactPart.Reminders))
        }

    @Test
    fun `every relationship is read with what its type behaves as, from either side`() =
        runTest {
            val chandler = "c1" to "Chandler Bing"
            signedIn(
                chandler().copy(
                    relationships =
                        listOf(
                            ContactJson.relationship("l1", "t-parent", "Parent", "h1" to "Helena Bing", chandler, "parent", "child"),
                            ContactJson.relationship("l2", "t-parent", "Parent", chandler, "e1" to "Erica Bing", "parent", "child"),
                            ContactJson.relationship("l3", "t-spouse", "Spouse", chandler, "m1" to "Monica Geller", "spouse", "spouse"),
                            ContactJson.relationship("l4", "t-friend", "Friend", "j1" to "Joey", chandler, "friend", "friend", "ended"),
                        ),
                ),
            )
            monica.relationshipTypes += ContactJson.relationshipType("t-parent", "genealogy_parentage")
            monica.relationshipTypes += ContactJson.relationshipType("t-spouse", "romantic")

            val rels = load(ContactPart.Relationships) as ContactRelationships

            assertEquals(mapOf("per_page" to "100", "page" to "1"), queryOf(0))
            assertEquals("/api/v1/relationship-types", monica.requests[1].url.encodedPath)
            assertEquals(4, rels.total)
            assertEquals(
                listOf(
                    Link("l1", "Parent", Behaviour.Parentage, true, contactIsA = false, LinkedPerson("h1", "Helena Bing", "parent")),
                    Link("l2", "Parent", Behaviour.Parentage, true, contactIsA = true, LinkedPerson("e1", "Erica Bing", "child")),
                    Link("l3", "Spouse", Behaviour.Romantic, true, contactIsA = true, LinkedPerson("m1", "Monica Geller", "spouse")),
                    Link("l4", "Friend", Behaviour.Other, false, contactIsA = false, LinkedPerson("j1", "Joey", "friend")),
                ),
                rels.links,
            )
        }

    @Test
    fun `relationships and their types are read page after page`() =
        runTest {
            val chandler = "c1" to "Chandler Bing"
            signedIn(
                chandler().copy(
                    relationships = (1..150).map { ContactJson.relationship("l$it", "t1", "Friend", chandler, "p$it" to "Person $it") },
                ),
            )
            monica.relationshipTypes += (1..120).map { ContactJson.relationshipType("t$it", null) }

            val rels = load(ContactPart.Relationships) as ContactRelationships

            assertEquals(150, rels.links.size)
            assertEquals(4, monica.requests.size)
            assertEquals("2", queryOf(1)["page"])
        }

    @Test
    fun `groups are read, and an instance without them answers not found`() =
        runTest {
            signedIn(
                chandler().copy(
                    groups =
                        listOf(
                            ContactJson.membership("m1", "Central Perk regulars", joinedOn = "1994-09-22"),
                            ContactJson.membership("m2", "Apartment 20", joinedOn = "1999-11-04", leftOn = "2004-05-06"),
                        ),
                ),
            )

            val groups = load(ContactPart.Groups) as ContactGroups

            assertEquals(
                listOf(
                    Membership("m1", "Central Perk regulars", joinedOn = "1994-09-22", isCurrent = true),
                    Membership("m2", "Apartment 20", joinedOn = "1999-11-04", leftOn = "2004-05-06", isCurrent = false),
                ),
                groups.memberships,
            )

            monica.contactPages["vault-1/c1"] = chandler().copy(groups = null)
            assertEquals(ApiResult.NotFound, repository.part("vault-1", "c1", ContactPart.Groups))
        }

    @Test
    fun `the timeline asks for the contact's five latest past life events, without the contact among those there`() =
        runTest {
            val chandler = "c1" to "Chandler Bing"
            signedIn(
                chandler().copy(
                    lifeEvents =
                        (1..7).map {
                            ContactJson.lifeEvent(
                                "e$it",
                                "Event $it",
                                "%04d-05-15".format(2010 - it),
                                listOf(chandler, "m1" to "Monica"),
                                location = "Montauk",
                                narrative = if (it == 1) "Six miles." else " ",
                            )
                        },
                ),
            )

            val timeline = load(ContactPart.Timeline) as ContactTimeline

            assertEquals(
                "/api/v1/vaults/vault-1/life-events",
                monica.requests
                    .last()
                    .url.encodedPath,
            )
            assertEquals(mapOf("contact" to "c1", "slice" to "past", "per_page" to "5"), queryOf())
            assertEquals(7, timeline.total)
            assertEquals(5, timeline.events.size)
            assertEquals(
                LifeEventShown("e1", "Event 1", "2009-05-15", DatePrecision.Day, "Montauk", "Six miles.", listOf("Monica")),
                timeline.events.first(),
            )
            assertNull(timeline.events[1].narrative)
        }

    @Test
    fun `a row missing what the screen needs is left out of every Overview part`() =
        runTest {
            val chandler = "c1" to "Chandler Bing"
            signedIn(
                chandler().copy(
                    occurrences =
                        listOf(
                            """{"id":"o1","attributes":{"date":"2026-12-01","category":"overdue"}}""",
                            ContactJson.occurrence("o2", "r1", "Bad date", "soon", "upcoming"),
                            ContactJson.occurrence("o3", "r1", "No category", "2026-12-08", "later"),
                            ContactJson.occurrence("o4", "r1", "Yearly", "2026-12-09", "upcoming"),
                            ContactJson.occurrence("o5", "r2", "Odd cadence", "2026-12-10", "upcoming"),
                            ContactJson.occurrence("o6", "r3", "Once", "2026-12-11", "upcoming"),
                        ),
                    reminders =
                        listOf(
                            ContactJson.reminder("r1", "yearly", interval = 0),
                            ContactJson.reminder("r2", "fortnightly"),
                            ContactJson.reminder("r3", "once"),
                        ),
                    relationships =
                        listOf(
                            ContactJson.relationship("l1", "t1", "Friend", chandler, "p1" to "Joey"),
                            """{"id":"l2","attributes":{"relationship_type":{"id":"t1","name":"Friend"},""" +
                                """"contact_a":{"id":"c1","name":"Chandler Bing"},"contact_b":{"name":"Nobody"}}}""",
                            ContactJson.relationship("l3", "t1", "Friend", "x1" to "Someone", "x2" to "Someone else"),
                        ),
                    groups =
                        listOf(
                            """{"id":"m1","attributes":{"joined_on":"1994-09-22"}}""",
                            """{"attributes":{"group":{"name":"No id"}}}""",
                            ContactJson.membership("m3", "Bad dates", joinedOn = "once", leftOn = "later"),
                        ),
                    lifeEvents =
                        listOf(
                            """{"id":"e1","attributes":{"happened_on":"2001-05-17"}}""",
                            ContactJson.lifeEvent("e2", "Bad date", "spring", emptyList()),
                            ContactJson.lifeEvent("e3", "Month", "2001-05-01", emptyList(), location = " ", precision = "month"),
                            ContactJson.lifeEvent("e4", "Year", "2001-01-01", emptyList(), precision = "year"),
                            ContactJson.lifeEvent("e5", "Decade", "2000-01-01", emptyList(), precision = "decade"),
                        ),
                ),
            )

            val reminders = load(ContactPart.Reminders) as ContactReminders
            assertEquals(listOf("o4", "o5", "o6"), reminders.dates.map { it.id })
            assertEquals(listOf(Cadence(CadenceKind.Yearly), null, Cadence(CadenceKind.Once)), reminders.dates.map { it.cadence })

            val rels = load(ContactPart.Relationships) as ContactRelationships
            assertEquals(listOf("l1"), rels.links.map { it.id })

            val groups = load(ContactPart.Groups) as ContactGroups
            assertEquals(listOf(Membership("m3", "Bad dates", isCurrent = false)), groups.memberships)

            monica.requests.clear()
            val timeline = load(ContactPart.Timeline) as ContactTimeline
            assertEquals(listOf("e3", "e4", "e5"), timeline.events.map { it.id })
            assertEquals(listOf(DatePrecision.Month, DatePrecision.Year, DatePrecision.Decade), timeline.events.map { it.precision })
            assertNull(timeline.events.first().location)
        }

    // The template's pages (US3)

    @Test
    fun `pages keep the instance's order, types and text`() =
        runTest {
            val phones =
                ContactJson.field(
                    "f2",
                    "Phone numbers",
                    type = "repeater",
                    rows =
                        listOf(
                            listOf(phone("+1 570 555 0162 (Work)", "+1 570 555 0162")),
                            listOf(phone("+1 570 555 0199", "+1 570 555 0199")),
                        ),
                )
            signedIn(
                chandler().copy(
                    pages =
                        ContactJson.pages(
                            ContactJson.page(
                                "p1",
                                "General",
                                ContactJson.section(
                                    "s1",
                                    "Contact",
                                    ContactJson.field("f1", "Email", type = "email", value = "chandler@example.com"),
                                    phones,
                                    ContactJson.field("f4", "Address", type = "address", value = "12 Bedford Street\nNew York"),
                                    ContactJson.field("f5", "Secret", isHidden = true),
                                    ContactJson.field("f6", "CV", type = "file", fileName = "cv.pdf"),
                                    ContactJson.field("f7", "Mood", type = "hologram", value = "Sarcastic", input = JsonPrimitive(3)),
                                ),
                            ),
                            ContactJson.page("p2", "Work"),
                        ),
                ),
            )

            val pages = load(ContactPart.Pages) as ContactPages

            assertEquals(
                "/api/v1/vaults/vault-1/contacts/c1/pages",
                monica.requests
                    .last()
                    .url.encodedPath,
            )
            assertEquals(listOf("General", "Work"), pages.pages.map { it.label })
            val fields =
                pages.pages[0]
                    .sections
                    .single()
                    .fields
            assertEquals(FieldShown("f1", "Email", "email", "chandler@example.com", reach = "chandler@example.com"), fields[0])
            assertEquals(
                listOf(
                    FieldRow("100", listOf(FieldShown("f3", "Number", "phone", "+1 570 555 0162 (Work)", reach = "+1 570 555 0162"))),
                    FieldRow("101", listOf(FieldShown("f3", "Number", "phone", "+1 570 555 0199", reach = "+1 570 555 0199"))),
                ),
                fields[1].rows,
            )
            assertEquals("12 Bedford Street\nNew York", fields[2].value)
            assertEquals(FieldShown("f5", "Secret", "text", isHidden = true), fields[3])
            assertEquals("cv.pdf", fields[4].fileName)
            // A type this app does not know keeps its word and its text, and is never reached.
            assertEquals(FieldShown("f7", "Mood", "hologram", "Sarcastic"), fields[5])
            assertTrue(pages.pages[1].sections.isEmpty())
            assertEquals(pages, repository.cachedPart("vault-1", "c1", ContactPart.Pages)?.value)
        }

    @Test
    fun `a page, section or field missing what the screen needs is left out`() =
        runTest {
            signedIn(
                chandler().copy(
                    pages =
                        """[{"id":"p1","label":"General","sections":[{"title":"No id","fields":[]},""" +
                            """{"id":"s2","title":"Ok","fields":[{"id":"f1","type":"text"},""" +
                            """{"id":"f2","label":"Kept","type":"text"}]}]},""" +
                            """{"id":"p2","sections":[]}]""",
                ),
            )

            val pages = load(ContactPart.Pages) as ContactPages

            assertEquals(1, pages.pages.size)
            assertEquals(listOf("s2"), pages.pages[0].sections.map { it.id })
            assertEquals(
                listOf("f2"),
                pages.pages[0]
                    .sections[0]
                    .fields
                    .map { it.id },
            )
        }

    @Test
    fun `nothing is kept for a session that ended`() =
        runTest {
            signedIn()
            graph.sessionManager.logOut()

            assertEquals(ApiResult.Discarded, repository.part("vault-1", "c1", ContactPart.Contact))
            assertEquals(0, graph.offlineCopy.contactPartCount)
        }

    private fun phone(
        value: String,
        number: String,
    ) = ContactJson.field("f3", "Number", type = "phone", value = value, input = JsonPrimitive(number))

    @Test
    fun `the relationships fail when their types cannot be read`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/relationship-types"] = { FakeMonica.json("{}", code = 503) }

            assertEquals(ApiResult.Failed(AuthError.Unavailable), repository.part("vault-1", "c1", ContactPart.Relationships))
        }

    // Adding a reminder (specs/010-contact-reminder-add)

    private val reminder =
        NewReminder(
            name = "  Ask how the new job is going ",
            startsOn = LocalDate.of(2026, 12, 8),
            cadence = ReminderCadence.Monthly,
            interval = 3,
            time = LocalTime.of(18, 30),
            timeZone = "Europe/Paris",
        )

    private val remindersPath = "/api/v1/vaults/vault-1/contacts/c1/reminders"

    @Test
    fun `a reminder is posted to the contact with the form's fields`() =
        runTest {
            signedIn()

            val result = repository.addReminder("vault-1", "c1", reminder)

            assertEquals(ApiResult.Success(Unit), result)
            val request = monica.requestsTo(remindersPath).single()
            assertEquals("POST", request.method)
            assertEquals(
                Json.parseToJsonElement(
                    """{"name":"Ask how the new job is going","starts_on":"2026-12-08","cadence":"monthly","interval":3,""" +
                        """"time":"18:30","timezone":"Europe/Paris"}""",
                ),
                Json.parseToJsonElement(request.body?.utf8().orEmpty()),
            )
        }

    @Test
    fun `a reminder added shows in the contact's reminders at once, and nothing is kept before`() =
        runTest {
            signedIn()

            repository.addReminder("vault-1", "c1", reminder)

            assertEquals(0, graph.offlineCopy.contactPartCount)
            val reminders = load(ContactPart.Reminders) as ContactReminders
            assertEquals(listOf("Ask how the new job is going"), reminders.dates.map { it.name })
        }

    @Test
    fun `a refusal comes back with the message of each field`() =
        runTest {
            signedIn()
            monica.overrides[remindersPath] = {
                FakeMonica.json(
                    """{"message":"The time for this reminder has already passed today.",""" +
                        """"errors":{"time":["The time for this reminder has already passed today."]}}""",
                    code = 422,
                )
            }

            val result = repository.addReminder("vault-1", "c1", reminder)

            assertEquals(
                ApiResult.Invalid(
                    "The time for this reminder has already passed today.",
                    mapOf("time" to "The time for this reminder has already passed today."),
                ),
                result,
            )
        }

    @Test
    fun `a reminder about a contact that is gone answers not found`() =
        runTest {
            signedIn()
            monica.contactPages.remove("vault-1/c1")

            assertEquals(ApiResult.NotFound, repository.addReminder("vault-1", "c1", reminder))
        }

    @Test
    fun `a reminder cannot be added when the instance cannot be reached`() =
        runTest {
            signedIn()
            monica.overrides[remindersPath] = { FakeMonica.json("{}", code = 503) }

            assertEquals(ApiResult.Failed(AuthError.Unavailable), repository.addReminder("vault-1", "c1", reminder))
            assertEquals(0, graph.offlineCopy.contactPartCount)
        }

    @Test
    fun `the person's own time zone is read from the instance`() =
        runTest {
            signedIn()
            monica.timezone = "Asia/Tokyo"

            assertEquals(ApiResult.Success("Asia/Tokyo"), repository.ownTimeZone())
        }

    @Test
    fun `an instance that gives no time zone is a failure`() =
        runTest {
            signedIn()
            monica.timezone = null

            assertEquals(ApiResult.Failed(AuthError.ServerError), repository.ownTimeZone())
        }

    @Test
    fun `nothing is sent once the person logged out`() =
        runTest {
            signedIn()
            graph.sessionManager.logOut()

            assertEquals(ApiResult.Discarded, repository.addReminder("vault-1", "c1", reminder))
            assertEquals(ApiResult.Discarded, repository.ownTimeZone())
            assertTrue(monica.requestsTo(remindersPath).isEmpty())
        }

    companion object {
        fun chandler(contact: String = ContactJson.contact("c1", "Chandler Bing")) = FakeMonica.ContactFixture(contact = contact)
    }
}
