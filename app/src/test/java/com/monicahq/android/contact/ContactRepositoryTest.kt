/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.network.ApiResult
import com.monicahq.android.network.SentFile
import com.monicahq.android.vault.AttentionCategory
import com.monicahq.android.vault.DatePrecision
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
                    nameParts = ContactName(),
                    structureVersionId = "1",
                ),
                header,
            )
        }

    // Name parts, for the edit screen (specs/014-contact-edit)

    @Test
    fun `the contact is read with the parts of the name, the template version and the other ways it is written`() =
        runTest {
            signedIn(
                chandler(
                    ContactJson.contact(
                        "c1",
                        "Chandler Bing",
                        firstName = "Chandler",
                        lastName = "Bing",
                        nickname = "Chan",
                        structureVersionId = 42,
                        nameWays = 2,
                    ),
                ),
            )

            val header = load(ContactPart.Contact) as ContactHeader

            assertEquals(ContactName(firstName = "Chandler", lastName = "Bing", nickname = "Chan"), header.nameParts)
            assertEquals("42", header.structureVersionId)
            assertTrue(header.otherNameWays)
        }

    @Test
    fun `a copy kept before name parts were read still decodes, without them`() {
        val old = """{"type":"contact","id":"c1","name":"Chandler Bing","isFavourite":true}"""

        val header = Json.decodeFromString(ContactPartContent.serializer(), old) as ContactHeader

        assertNull(header.nameParts)
        assertNull(header.structureVersionId)
        assertFalse(header.otherNameWays)
    }

    @Test
    fun `a name change sends only the parts given, nulls kept, and keeps the answer`() =
        runTest {
            signedIn(chandler(ContactJson.contact("c1", "Chandler Bing", firstName = "Chandler", lastName = "Bing", nickname = "Chan")))
            val changed = mutableListOf<String>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { graph.contactChanges.changes.collect { changed += it } }

            val result = repository.updateName("vault-1", "c1", mapOf("last_name" to "Bingg", "nickname" to null))

            val sent = monica.requestsTo("/api/v1/vaults/vault-1/contacts/c1/name").single()
            assertEquals("PUT", sent.method)
            assertEquals("""{"last_name":"Bingg","nickname":null}""", sent.body?.utf8())
            val header = (result as ApiResult.Success).value
            assertEquals(ContactName(firstName = "Chandler", lastName = "Bingg"), header.nameParts)
            assertEquals("Chandler Bingg", header.name)
            assertEquals(header.copy(avatarUrl = null), repository.cachedPart("vault-1", "c1", ContactPart.Contact)?.value)
            assertEquals(listOf("vault-1"), changed)
        }

    @Test
    fun `a refused name gives each field's message, and a missing contact leaves the phone`() =
        runTest {
            signedIn()
            load(ContactPart.Contact)
            val path = "/api/v1/vaults/vault-1/contacts/c1/name"
            monica.overrides[path] = { FakeMonica.json("""{"message":"Invalid.","errors":{"first_name":["Too long."]}}""", 422) }

            assertEquals(
                ApiResult.Invalid("Invalid.", mapOf("first_name" to "Too long.")),
                repository.updateName(
                    "vault-1",
                    "c1",
                    mapOf("first_name" to "x"),
                ),
            )

            monica.overrides[path] = { FakeMonica.json("{}", 404) }
            assertEquals(ApiResult.NotFound, repository.updateName("vault-1", "c1", mapOf("first_name" to "x")))
            assertNull(repository.cachedPart("vault-1", "c1", ContactPart.Contact))
        }

    @Test
    fun `an unreachable instance changes nothing`() =
        runTest {
            signedIn()
            load(ContactPart.Contact)
            val kept = repository.cachedPart("vault-1", "c1", ContactPart.Contact)
            monica.close()

            assertTrue(repository.updateName("vault-1", "c1", mapOf("first_name" to "x")) is ApiResult.Failed)
            assertTrue(repository.delete("vault-1", "c1") is ApiResult.Failed)
            assertEquals(kept, repository.cachedPart("vault-1", "c1", ContactPart.Contact))
        }

    @Test
    fun `deleting removes every part kept and says the vault changed, even when already gone`() =
        runTest {
            signedIn()
            load(ContactPart.Contact)
            load(ContactPart.Timeline)
            val changed = mutableListOf<String>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { graph.contactChanges.changes.collect { changed += it } }

            assertEquals(ApiResult.Success(Unit), repository.delete("vault-1", "c1"))

            assertEquals("DELETE", monica.requestsTo("/api/v1/vaults/vault-1/contacts/c1").single { it.method != "GET" }.method)
            assertNull(repository.cachedPart("vault-1", "c1", ContactPart.Contact))
            assertNull(repository.cachedPart("vault-1", "c1", ContactPart.Timeline))
            // Gone already: done all the same.
            assertEquals(ApiResult.Success(Unit), repository.delete("vault-1", "c1"))
            assertEquals(listOf("vault-1", "vault-1"), changed)
        }

    @Test
    fun `the Me contact is refused deletion with the instance's words and stays on the phone`() =
        runTest {
            signedIn(chandler(ContactJson.contact("c1", "Chandler Bing", isMe = true)))
            load(ContactPart.Contact)

            val result = repository.delete("vault-1", "c1")

            assertEquals("The contact that represents you stays.", (result as ApiResult.Invalid).message)
            assertTrue(repository.cachedPart("vault-1", "c1", ContactPart.Contact) != null)
        }

    @Test
    fun `a photo is sent as a form, kept, and the face in memory is forgotten`() =
        runTest {
            signedIn()
            monica.avatars["c1"] = byteArrayOf(1)
            val url = monica.avatarUrl("vault-1", "c1")
            graph.avatarRepository.avatar(url)

            val answer = repository.putPhoto("vault-1", "c1", byteArrayOf(9, 9), "image/png")

            val header = ((answer as PhotoAnswer.Done).result as ApiResult.Success).value
            assertEquals(url, header.avatarUrl)
            val sent = monica.requests.last { it.method == "POST" }
            assertTrue(sent.headers["Content-Type"].orEmpty().startsWith("multipart/form-data"))
            assertTrue(
                sent.body
                    ?.utf8()
                    .orEmpty()
                    .contains("""name="avatar"; filename="photo.png""""),
            )
            // The next ask fetches the new photo.
            monica.requests.clear()
            graph.avatarRepository.avatar(url)
            assertEquals(1, monica.requests.count { it.method == "GET" && it.url.encodedPath.endsWith("/avatar") })
        }

    @Test
    fun `uploads off answer as such while the contact still reads, else not found`() =
        runTest {
            signedIn()
            monica.uploadsOff = true

            assertEquals(PhotoAnswer.UploadsOff, repository.putPhoto("vault-1", "c1", byteArrayOf(1), "image/jpeg"))

            monica.overrides["/api/v1/vaults/vault-1/contacts/c1/avatar"] = { FakeMonica.json("{}", 404) }
            monica.contactPages.remove("vault-1/c1")
            assertEquals(PhotoAnswer.Done(ApiResult.NotFound), repository.putPhoto("vault-1", "c1", byteArrayOf(1), "image/jpeg"))
        }

    @Test
    fun `a refused photo comes back in the instance's words`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/contacts/c1/avatar"] =
                { FakeMonica.json("""{"message":"The storage is full."}""", 422) }

            val answer = repository.putPhoto("vault-1", "c1", byteArrayOf(1), "image/jpeg")

            assertEquals(PhotoAnswer.Done(ApiResult.Invalid("The storage is full.")), answer)
        }

    @Test
    fun `removing the photo keeps the contact without one`() =
        runTest {
            signedIn(chandler(ContactJson.contact("c1", "Chandler Bing", hasAvatar = true)))

            val result = repository.removePhoto("vault-1", "c1")

            assertNull((result as ApiResult.Success).value.avatarUrl)
            assertEquals("DELETE", monica.requests.last().method)
        }

    @Test
    fun `making a contact partial sends true and keeps the answer, a refusal gives its words`() =
        runTest {
            signedIn()

            val result = repository.setPartial("vault-1", "c1")

            assertEquals(
                """{"partial":true}""",
                monica
                    .requestsTo("/api/v1/vaults/vault-1/contacts/c1/partial")
                    .single()
                    .body
                    ?.utf8(),
            )
            assertTrue((result as ApiResult.Success).value.isPartial)

            monica.contactPages["vault-1/c1"] = chandler(ContactJson.contact("c1", "Chandler Bing", isArchived = true))
            assertEquals(ApiResult.Invalid("No.", mapOf("partial" to "This contact stays full.")), repository.setPartial("vault-1", "c1"))
        }

    @Test
    fun `a template change is previewed with or without a version, and applied`() =
        runTest {
            signedIn()
            monica.templates += TemplateJson.template("t2", "Work")
            monica.templateVersions["t2"] = listOf(TemplateJson.version("7", 1))
            monica.templatePreview =
                """{"is_change":true,"set_aside":[{"field_id":1,"label":"Birthday","section":"Dates","count":2}],"brought_back":[],""" +
                """"reminders_stopped":[{"id":"r1","label":"Birthday"}],"reminders_restarted":[],"hidden_count":3}"""

            val preview = repository.previewTemplate("vault-1", "c1", "t2", "7")
            repository.previewTemplate("vault-1", "c1", "t2", null)

            assertEquals(
                TemplatePreview(
                    isChange = true,
                    setAside = listOf(PreviewField("Birthday", "Dates", 2)),
                    remindersStopped = listOf("Birthday"),
                    hiddenCount = 3,
                ),
                (preview as ApiResult.Success).value,
            )
            val asked = monica.requestsTo("/api/v1/vaults/vault-1/contacts/c1/template-preview").map { it.url.query }
            assertEquals(listOf("template=t2&structure_version_id=7", "template=t2"), asked)

            val changed = repository.changeTemplate("vault-1", "c1", "t2", "7")

            assertEquals(
                """{"template":"t2","structure_version_id":7}""",
                monica
                    .requestsTo("/api/v1/vaults/vault-1/contacts/c1/template")
                    .single()
                    .body
                    ?.utf8(),
            )
            val header = (changed as ApiResult.Success).value
            assertEquals("Work", header.templateName)
            assertEquals("7", header.structureVersionId)
        }

    @Test
    fun `a refused template comes back with the instance's message`() =
        runTest {
            signedIn()
            val refusal = """{"message":"No.","errors":{"template":["This template is not active."]}}"""
            monica.overrides["/api/v1/vaults/vault-1/contacts/c1/template-preview"] = { FakeMonica.json(refusal, 422) }
            monica.overrides["/api/v1/vaults/vault-1/contacts/c1/template"] = { FakeMonica.json(refusal, 422) }

            val expected = ApiResult.Invalid("No.", mapOf("template" to "This template is not active."))
            assertEquals(expected, repository.previewTemplate("vault-1", "c1", "t2", null))
            assertEquals(expected, repository.changeTemplate("vault-1", "c1", "t2", null))
        }

    @Test
    fun `the copy keeps the header with its photo address`() =
        runTest {
            signedIn(chandler(ContactJson.contact("c1", "Chandler Bing", hasAvatar = true)))

            load(ContactPart.Contact)

            val kept = repository.cachedPart("vault-1", "c1", ContactPart.Contact)
            assertNotNull((kept?.value as ContactHeader).avatarUrl)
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
    fun `a related person with a photo gets its address and colour, the others keep their initials`() =
        runTest {
            val chandler = "c1" to "Chandler Bing"
            signedIn(
                chandler().copy(
                    relationships =
                        listOf(
                            ContactJson.relationship(
                                "l1",
                                "t1",
                                "Spouse",
                                chandler,
                                "m1" to "Monica Geller",
                                "spouse",
                                "spouse",
                                bPhoto = true,
                            ),
                            ContactJson.relationship("l2", "t1", "Friend", "j1" to "Joey", chandler, "friend", "friend", aPhoto = false),
                            ContactJson.relationship("l3", "t1", "Friend", chandler, "r1" to "Ross", "friend", "friend"),
                            ContactJson.relationship(
                                "l4",
                                "t1",
                                "Friend",
                                chandler,
                                "x1" to "Someone",
                                "friend",
                                "friend",
                                bPartial = true,
                                bPhoto = true,
                            ),
                        ),
                ),
            )

            val rels = load(ContactPart.Relationships) as ContactRelationships

            val others = rels.links.map { it.other }
            assertEquals("${monica.url}/api/v1/vaults/vault-1/contacts/m1/avatar", others[0].avatarUrl)
            assertEquals("#22c55e", others[0].avatarColour)
            assertNull(others[1].avatarUrl)
            assertEquals("#22c55e", others[1].avatarColour)
            // An instance from before the photos were sent: initials, no error.
            assertNull(others[2].avatarUrl)
            assertNull(others[2].avatarColour)
            // Somebody known only through the relationship has no page and no photo to fetch.
            assertNull(others[3].avatarUrl)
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
            assertEquals(
                FieldShown(
                    "f1",
                    "Email",
                    "email",
                    "chandler@example.com",
                    raw = "chandler@example.com",
                    input = FieldInput(JsonPrimitive("chandler@example.com")),
                ),
                fields[0],
            )
            assertEquals(
                listOf(
                    FieldRow("100", listOf(FieldShown("f3", "Number", "phone", "+1 570 555 0162 (Work)", raw = "+1 570 555 0162"))),
                    FieldRow("101", listOf(FieldShown("f3", "Number", "phone", "+1 570 555 0199", raw = "+1 570 555 0199"))),
                ),
                fields[1].rows?.map { row -> row.copy(fields = row.fields.map { it.copy(input = null) }) },
            )
            assertEquals("12 Bedford Street\nNew York", fields[2].value)
            assertEquals(FieldShown("f5", "Secret", "text", isHidden = true), fields[3])
            assertEquals("cv.pdf", fields[4].file?.name)
            // A type this app does not know keeps its word and its text, and is never reached.
            assertEquals(FieldShown("f7", "Mood", "hologram", "Sarcastic", input = FieldInput(JsonPrimitive(3))), fields[5])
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
    fun `an updated instance's keys draw each type`() =
        runTest {
            val file =
                buildJsonObject {
                    put("id", "d1")
                    put("name", "lease.pdf")
                    put("url", "https://monica.test/web/files/d1")
                    put("mime_type", "application/pdf")
                    put("size", 245_760)
                    put("content", "https://monica.test/api/v1/vaults/vault-1/contacts/c1/files/d1/content")
                }
            signedIn(
                chandler().copy(
                    pages =
                        ContactJson.pages(
                            ContactJson.page(
                                "p1",
                                "General",
                                ContactJson.section(
                                    "s1",
                                    "All",
                                    ContactJson.field("f1", "Identity", type = "heading", extra = layout()),
                                    ContactJson.field(
                                        "f2",
                                        "Help",
                                        type = "help",
                                        extra = layout(helpText = "Tap a number to call"),
                                    ),
                                    ContactJson.field(
                                        "f3",
                                        "Phone",
                                        type = "phone",
                                        value = "+1 212 555 0198 (Mobile)",
                                        input = JsonPrimitive("+12125550198"),
                                        labelWording = "Mobile",
                                    ),
                                    ContactJson.field("f4", "Pets", type = "boolean", value = "Yes", input = JsonPrimitive(true)),
                                    ContactJson.field(
                                        "f5",
                                        "Interests",
                                        type = "multiselect",
                                        value = "Jokes, Foosball",
                                        input = buildJsonArray { add(1) },
                                        extra =
                                            buildJsonObject {
                                                put(
                                                    "choices",
                                                    buildJsonArray {
                                                        add("Jokes")
                                                        add("Foosball")
                                                    },
                                                )
                                            },
                                    ),
                                    ContactJson.field(
                                        "f6",
                                        "Address",
                                        type = "address",
                                        value = "15 Yemen Road, New York",
                                        input = buildJsonObject { put("street", "15 Yemen Road") },
                                        labelWording = "Home",
                                        extra =
                                            buildJsonObject {
                                                put(
                                                    "address_lines",
                                                    buildJsonArray {
                                                        add("15 Yemen Road")
                                                        add("New York")
                                                    },
                                                )
                                            },
                                    ),
                                    ContactJson.field(
                                        "f7",
                                        "Birthday",
                                        type = "recurring_date",
                                        value = "April 8",
                                        extra = buildJsonObject { put("reminder", "Every year, on the day.") },
                                    ),
                                    ContactJson.field(
                                        "f8",
                                        "Partner",
                                        type = "relation",
                                        value = "Monica Geller",
                                        input = JsonPrimitive("c2"),
                                        extra =
                                            buildJsonObject {
                                                put(
                                                    "record",
                                                    record("contact", "c2", "Monica Geller", isPartial = true),
                                                )
                                            },
                                    ),
                                    ContactJson.field(
                                        "f9",
                                        "Employer",
                                        type = "relation",
                                        value = "Ad agency",
                                        input = JsonPrimitive("e1"),
                                        extra =
                                            buildJsonObject {
                                                put(
                                                    "record",
                                                    record("entity", "e1", "Ad agency", entityType = "Organization"),
                                                )
                                            },
                                    ),
                                    ContactJson.field("f10", "Lease", type = "file", extra = buildJsonObject { put("file", file) }),
                                    ContactJson.field(
                                        "f11",
                                        "Url",
                                        type = "url",
                                        value = "example.com",
                                        input = JsonPrimitive("example.com"),
                                    ),
                                    ContactJson.field(
                                        "f12",
                                        "Note",
                                        type = "text",
                                        value = "Hi",
                                        input =
                                            JsonPrimitive(
                                                "Hi",
                                            ),
                                        extra =
                                            buildJsonObject {
                                                put("help_text", "")
                                            },
                                    ),
                                    ContactJson.field(
                                        "f13",
                                        "Secret",
                                        isHidden = true,
                                        extra =
                                            buildJsonObject {
                                                put("reminder", "Leaks")
                                                put("choices", buildJsonArray { add("x") })
                                            },
                                    ),
                                ),
                            ),
                        ),
                ),
            )

            val fields = (load(ContactPart.Pages) as ContactPages).pages[0].sections[0].fields

            assertEquals(FieldShown("f1", "Identity", "heading", holdsValue = false), fields[0])
            assertEquals(FieldShown("f2", "Help", "help", holdsValue = false, helpText = "Tap a number to call"), fields[1])
            assertEquals("Mobile" to "+12125550198", fields[2].tag to fields[2].raw)
            assertEquals(true, fields[3].isTrue)
            assertNull(fields[3].raw)
            assertEquals(listOf("Jokes", "Foosball"), fields[4].choices)
            assertEquals(listOf("15 Yemen Road", "New York") to "Home", fields[5].addressLines to fields[5].tag)
            assertNull("An address has no raw value", fields[5].raw)
            assertEquals("Every year, on the day.", fields[6].reminder)
            assertEquals(LinkedRecord(RecordKind.Contact, "c2", "Monica Geller", "MG", "#c0392b", isPartial = true), fields[7].record)
            assertEquals(LinkedRecord(RecordKind.Entity, "e1", "Ad agency", entityType = "Organization"), fields[8].record)
            assertEquals(
                FieldFile(
                    "d1",
                    "lease.pdf",
                    "application/pdf",
                    245_760,
                    "https://monica.test/api/v1/vaults/vault-1/contacts/c1/files/d1/content",
                ),
                fields[9].file,
            )
            assertEquals("example.com", fields[10].raw)
            assertNull("Only phone, email and url keep a raw value", fields[11].raw)
            assertEquals(FieldShown("f13", "Secret", "text", isHidden = true), fields[12])
        }

    @Test
    fun `a record or file missing its name is left out, an unknown record kept as unknown`() =
        runTest {
            signedIn(
                chandler().copy(
                    pages =
                        ContactJson.pages(
                            ContactJson.page(
                                "p1",
                                "General",
                                ContactJson.section(
                                    "s1",
                                    "All",
                                    ContactJson.field(
                                        "f1",
                                        "A",
                                        type = "relation",
                                        extra = buildJsonObject { put("record", buildJsonObject { put("id", "x") }) },
                                    ),
                                    ContactJson.field(
                                        "f2",
                                        "B",
                                        type = "relation",
                                        extra = buildJsonObject { put("record", record("robot", "r1", "R2")) },
                                    ),
                                    ContactJson.field(
                                        "f3",
                                        "C",
                                        type = "file",
                                        extra = buildJsonObject { put("file", buildJsonObject { put("id", "d") }) },
                                    ),
                                ),
                            ),
                        ),
                ),
            )

            val fields = (load(ContactPart.Pages) as ContactPages).pages[0].sections[0].fields

            assertNull(fields[0].record)
            assertEquals(RecordKind.Unknown, fields[1].record?.kind)
            assertNull(fields[2].file)
        }

    private fun layout(helpText: String? = null) =
        buildJsonObject {
            put("stores_value", false)
            put("help_text", helpText)
        }

    private fun record(
        type: String,
        id: String,
        name: String,
        isPartial: Boolean = false,
        entityType: String? = null,
    ) = buildJsonObject {
        put("type", type)
        put("id", id)
        put("name", name)
        put("initials", if (type == "contact") "MG" else null)
        put("avatar_colour", if (type == "contact") "#c0392b" else null)
        put("is_partial", if (type == "contact") isPartial else null)
        put("entity_type", entityType)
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

    // specs/010-add-contact-reminder: adding a reminder

    private val reminderPath = "/api/v1/vaults/vault-1/contacts/c1/reminders"

    private fun sentBody(): Map<String, String> =
        Json
            .parseToJsonElement(
                monica
                    .requestsTo(reminderPath)
                    .last { it.method == "POST" }
                    .body
                    ?.utf8()
                    .orEmpty(),
            ).jsonObject
            .mapValues { it.value.jsonPrimitive.content }

    private fun newReminder(
        repeat: Repeat = Repeat.Monthly,
        timezone: String? = "Europe/Paris",
    ) = NewReminder(
        name = "  Ask how the new job is going ",
        startsOn = LocalDate.of(2027, 1, 10),
        repeat = repeat,
        time = LocalTime.of(9, 5),
        timezone = timezone,
    )

    @Test
    fun `a reminder is sent with its name trimmed, its date, cadence, interval, time and zone`() =
        runTest {
            signedIn()

            assertEquals(ApiResult.Success(Unit), repository.addReminder("vault-1", "c1", newReminder()))

            assertEquals(
                mapOf(
                    "name" to "Ask how the new job is going",
                    "starts_on" to "2027-01-10",
                    "cadence" to "monthly",
                    "interval" to "1",
                    "time" to "09:05",
                    "timezone" to "Europe/Paris",
                ),
                sentBody(),
            )
        }

    @Test
    fun `each repeat is sent as its cadence, and an unknown zone is left out`() =
        runTest {
            signedIn()

            Repeat.entries.forEach { repeat ->
                repository.addReminder("vault-1", "c1", newReminder(repeat, timezone = null))
                assertEquals(repeat.cadence, sentBody()["cadence"])
                assertFalse("timezone" in sentBody())
            }
            assertEquals(listOf("once", "weekly", "monthly", "yearly"), Repeat.entries.map { it.cadence })
        }

    @Test
    fun `a refusal, a missing contact and an unreachable instance come back as such, and nothing is kept`() =
        runTest {
            signedIn()
            monica.overrides[reminderPath] = {
                FakeMonica.json(
                    """{"message":"A reminder cannot start in the past.","errors":{"starts_on":["A reminder cannot start in the past."]}}""",
                    422,
                )
            }
            assertEquals(
                ApiResult.Invalid("A reminder cannot start in the past.", mapOf("starts_on" to "A reminder cannot start in the past.")),
                repository.addReminder("vault-1", "c1", newReminder()),
            )

            monica.overrides[reminderPath] = { FakeMonica.json("""{"message":"Not found."}""", 404) }
            assertEquals(ApiResult.NotFound, repository.addReminder("vault-1", "c1", newReminder()))

            monica.overrides[reminderPath] = { FakeMonica.json("{}", 503) }
            assertEquals(ApiResult.Failed(AuthError.Unavailable), repository.addReminder("vault-1", "c1", newReminder()))

            assertEquals(0, graph.offlineCopy.contactPartCount)
        }

    @Test
    fun `no reminder is sent once the session ended`() =
        runTest {
            signedIn()
            graph.sessionManager.logOut()

            assertEquals(ApiResult.Discarded, repository.addReminder("vault-1", "c1", newReminder()))
            assertTrue(monica.requestsTo(reminderPath).isEmpty())
        }

    // The favourite mark (specs/012-contact-favourite)

    private val favouritePath = "/api/v1/vaults/vault-1/contacts/c1/favourite"

    private fun favouriteSent(): String? =
        monica
            .requestsTo(favouritePath)
            .lastOrNull()
            ?.body
            ?.utf8()

    @Test
    fun `marking a favourite sends it, answers the header, keeps it on the phone and says the vault changed`() =
        runTest {
            signedIn()
            val said = mutableListOf<String>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { graph.contactChanges.changes.collect { said += it } }

            val result = repository.setFavourite("vault-1", "c1", favourite = true)

            assertEquals("""{"favourite":true}""", favouriteSent())
            assertEquals("PUT", monica.requestsTo(favouritePath).single().method)
            val header = (result as ApiResult.Success).value
            assertTrue(header.isFavourite)
            assertEquals("Chandler Bing", header.name)
            assertEquals(header, repository.cachedPart("vault-1", "c1", ContactPart.Contact)?.value)
            assertEquals(listOf("vault-1"), said)
        }

    @Test
    fun `unmarking a favourite sends false and keeps the answer`() =
        runTest {
            signedIn(chandler(ContactJson.contact("c1", "Chandler Bing", isFavourite = true)))

            val header = (repository.setFavourite("vault-1", "c1", favourite = false) as ApiResult.Success).value

            assertEquals("""{"favourite":false}""", favouriteSent())
            assertFalse(header.isFavourite)
            assertFalse((repository.cachedPart("vault-1", "c1", ContactPart.Contact)?.value as ContactHeader).isFavourite)
        }

    @Test
    fun `a missing contact is removed from the phone`() =
        runTest {
            signedIn()
            load(ContactPart.Contact)
            monica.overrides[favouritePath] = { FakeMonica.json("""{"message":"Not found."}""", 404) }

            assertEquals(ApiResult.NotFound, repository.setFavourite("vault-1", "c1", favourite = true))
            assertNull(repository.cachedPart("vault-1", "c1", ContactPart.Contact))
        }

    @Test
    fun `a refusal or an unreachable instance leaves the copy as it was and says nothing changed`() =
        runTest {
            signedIn()
            val kept = load(ContactPart.Contact)
            val said = mutableListOf<String>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { graph.contactChanges.changes.collect { said += it } }

            monica.overrides[favouritePath] = { FakeMonica.json("""{"message":"This contact is archived."}""", 422) }
            assertEquals(ApiResult.Invalid("This contact is archived."), repository.setFavourite("vault-1", "c1", favourite = true))

            monica.overrides[favouritePath] = { FakeMonica.json("{}", 503) }
            assertEquals(ApiResult.Failed(AuthError.Unavailable), repository.setFavourite("vault-1", "c1", favourite = true))

            assertEquals(kept, repository.cachedPart("vault-1", "c1", ContactPart.Contact)?.value)
            assertTrue(said.isEmpty())
        }

    @Test
    fun `no favourite is sent once the session ended`() =
        runTest {
            signedIn()
            graph.sessionManager.logOut()

            assertEquals(ApiResult.Discarded, repository.setFavourite("vault-1", "c1", favourite = true))
            assertTrue(monica.requestsTo(favouritePath).isEmpty())
        }

    // Editing a section (specs/016-contact-section-edit)

    @Test
    fun `what each field offers is read with the stored input and the reminder`() =
        runTest {
            val offer =
                Json.parseToJsonElement(
                    """{"items":[{"id":31,"label":"Mobile","is_active":true,"takes_wording":false},{"id":32,"label":"Old","is_active":false,"takes_wording":true}],
                    "takes_new_choices":true,"min":1,"max":9.5,"accepted_mime_types":["image/*"],"max_file_size":2048,"uploads_available":null,
                    "relation":{"target":"entity","entity_type":{"id":"et-1","name":"Organization"}},"rows_min":1,"rows_max":3,
                    "takes_reminder":true,"year_may_be_unknown":true,"fields":[{"id":"9","label":"Child","type":"text"}]}""",
                )
            val input = Json.parseToJsonElement("""{"value":"1968-04-08","label_id":31,"label_wording":"Cell","year_is_unknown":true}""")
            val extra =
                buildJsonObject {
                    put("is_required", true)
                    put("offer", offer)
                    put("input", input)
                    put(
                        "reminder_input",
                        Json.parseToJsonElement(
                            """{"cadence":"yearly","interval":2,"time":"08:30","timezone":"America/New_York","name":"Cake"}""",
                        ),
                    )
                }
            val plain = buildJsonObject { put("offer", Json.parseToJsonElement("""{"relation":{"target":"contact"}}""")) }
            val anyEntity =
                buildJsonObject { put("offer", Json.parseToJsonElement("""{"relation":{"target":"entity","entity_type":null}}""")) }
            signedIn(
                chandler().copy(
                    pages =
                        ContactJson.pages(
                            ContactJson.page(
                                "p1",
                                "Life",
                                ContactJson.section(
                                    "s1",
                                    "Birth",
                                    ContactJson.field("1", "Born", "recurring_date", extra = extra),
                                    ContactJson.field("2", "Friend", "relation", extra = plain),
                                    ContactJson.field("3", "Employer", "relation", extra = anyEntity),
                                ),
                            ),
                        ),
                ),
            )

            val fields = (load(ContactPart.Pages) as ContactPages).pages[0].sections[0].fields

            val born = fields[0]
            assertTrue(born.isRequired)
            assertEquals(FieldInput(JsonPrimitive("1968-04-08"), 31, "Cell", yearIsUnknown = true), born.input)
            assertEquals(ReminderInput("yearly", 2, "08:30", "America/New_York", "Cake"), born.reminderInput)
            val read = born.offer ?: error("no offer")
            assertEquals(listOf(OfferedItem(31, "Mobile"), OfferedItem(32, "Old", isActive = false, takesWording = true)), read.items)
            assertTrue(read.takesNewChoices)
            assertEquals(1.0, read.min)
            assertEquals(9.5, read.max)
            assertEquals(listOf("image/*"), read.acceptedTypes)
            assertEquals(2048L, read.maxFileSize)
            assertTrue(read.uploadsAvailable)
            assertEquals(RelationTarget(RecordKind.Entity, "et-1", "Organization"), read.relation)
            assertEquals(1, read.minRows)
            assertEquals(3, read.maxRows)
            assertTrue(read.takesReminder)
            assertTrue(read.yearMayBeUnknown)
            assertEquals(listOf("9"), read.fields.map { it.id })
            assertEquals(RelationTarget(RecordKind.Contact), fields[1].offer?.relation)
            assertEquals(RelationTarget(RecordKind.Entity), fields[2].offer?.relation)
        }

    @Test
    fun `an instance that does not say what fields offer gives none, and a copy kept before still decodes`() =
        runTest {
            val work = ContactJson.section("s1", "Work", ContactJson.field("1", "Job", value = "Chef"))
            signedIn(chandler().copy(pages = ContactJson.pages(ContactJson.page("p1", "Life", work))))

            val pages = load(ContactPart.Pages) as ContactPages
            val job = pages.pages[0].sections[0].fields[0]
            assertNull(job.offer)
            assertNull(job.reminderInput)
            assertFalse(job.isRequired)

            val old =
                """{"type":"pages","pages":[{"id":"p1","key":"life","label":"Life","sections":[{"id":"s1","title":"Work",""" +
                    """"fields":[{"id":"1","label":"Job","type":"text","value":"Chef"}]}]}]}"""
            val decoded = Json.decodeFromString(ContactPartContent.serializer(), old) as ContactPages
            assertNull(
                decoded.pages[0]
                    .sections[0]
                    .fields[0]
                    .offer,
            )
        }

    @Test
    fun `a section is saved as JSON, and the answer kept`() =
        runTest {
            signedIn()
            val path = "/api/v1/vaults/vault-1/contacts/c1/sections/s1"
            monica.overrides[path] = { FakeMonica.json("""{"data":${ContactJson.contact("c1", "Chandler Bing")}}""") }
            val body = buildJsonObject { put("fields", buildJsonObject { put("1", "Chef") }) }

            val result = repository.saveSection("vault-1", "c1", "s1", SectionChanges(body))

            val sent = monica.requestsTo(path).single()
            assertEquals("PUT", sent.method)
            assertEquals("""{"fields":{"1":"Chef"}}""", sent.body?.utf8())
            assertEquals("Chandler Bing", (result as ApiResult.Success).value.name)
            assertEquals(result.value.copy(avatarUrl = null), repository.cachedPart("vault-1", "c1", ContactPart.Contact)?.value)
        }

    @Test
    fun `a section with a file is sent as a form posted with PUT as its method`() =
        runTest {
            signedIn()
            val path = "/api/v1/vaults/vault-1/contacts/c1/sections/s1"
            monica.overrides[path] = { FakeMonica.json("""{"data":${ContactJson.contact("c1", "Chandler Bing")}}""") }
            val picked = PickedFile("content://cv", "cv.pdf", "application/pdf", 3)
            val changes =
                SectionChanges(
                    buildJsonObject { put("year_is_unknown", buildJsonObject { put("4", true) }) },
                    files = mapOf("fields[2]" to picked),
                    removedFiles = listOf("fields[3]"),
                )

            val bytes = mapOf("fields[2]" to SentFile(byteArrayOf(1, 2, 3), "application/pdf", "cv.pdf"))
            repository.saveSection("vault-1", "c1", "s1", changes, bytes)

            val sent = monica.requestsTo(path).single()
            assertEquals("POST", sent.method)
            assertTrue(sent.headers["Content-Type"].orEmpty().startsWith("multipart/form-data"))
            val form = sent.body?.utf8().orEmpty()
            assertTrue(form.contains("name=\"_method\""))
            assertTrue(form.contains("PUT"))
            assertTrue(form.contains("name=\"year_is_unknown[4]\""))
            assertTrue(form.contains("name=\"fields[3]\""))
            assertTrue(form.contains("name=\"fields[2]\"; filename=\"cv.pdf\""))
        }

    @Test
    fun `a refused section gives each field's message, and a missing contact leaves the phone`() =
        runTest {
            signedIn()
            load(ContactPart.Contact)
            val path = "/api/v1/vaults/vault-1/contacts/c1/sections/s1"
            monica.overrides[path] = { FakeMonica.json("""{"message":"Invalid.","errors":{"fields.1":["Too long."]}}""", code = 422) }
            val body = buildJsonObject { put("fields", buildJsonObject { put("1", "x") }) }

            val refused = repository.saveSection("vault-1", "c1", "s1", SectionChanges(body))

            assertEquals(mapOf("fields.1" to "Too long."), (refused as ApiResult.Invalid).fields)
            monica.overrides[path] = { FakeMonica.json("""{"message":"Not found."}""", code = 404) }
            assertEquals(ApiResult.NotFound, repository.saveSection("vault-1", "c1", "s1", SectionChanges(body)))
            assertNull(repository.cachedPart("vault-1", "c1", ContactPart.Contact))
        }

    @Test
    fun `countries are read once each, without the incomplete ones`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/countries"] = {
                FakeMonica.json(
                    """{"data":[{"code":"FR","name":"France","favourite_id":null},{"code":"FR","name":"France again"},
                    {"code":null,"name":"Nowhere"},{"code":"CA","name":"Canada"}]}""",
                )
            }

            val countries = (repository.countries() as ApiResult.Success).value

            assertEquals(listOf(Country("FR", "France"), Country("CA", "Canada")), countries)
        }

    companion object {
        fun chandler(contact: String = ContactJson.contact("c1", "Chandler Bing")) = FakeMonica.ContactFixture(contact = contact)
    }
}
