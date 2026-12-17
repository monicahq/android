/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.FakeMonica
import com.monicahq.android.MainDispatcherRule
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.auth.SessionState
import com.monicahq.android.vault.AttentionCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import mockwebserver3.MockResponse
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ContactViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica()
    private val graph = TestGraph()

    /** Holds the view models, cleared after each test so none keeps working once its test ended. */
    private val store = ViewModelStore()

    @get:Rule
    val temporary = TemporaryFolder()

    private val pictures = AvatarRepository(graph.sessionManager, clock = { graph.now }, maxEntries = 30)

    @After
    fun tearDown() {
        store.clear()
        monica.close()
    }

    private var created = 0

    private fun viewModel(
        contactId: String = "c1",
        saved: SavedStateHandle = SavedStateHandle(),
        files: ContactFiles? = null,
    ): ContactViewModel {
        val factory =
            viewModelFactory {
                initializer {
                    ContactViewModel(
                        "vault-1",
                        contactId,
                        graph.contactRepository,
                        graph.avatarRepository,
                        saved,
                        pictureRepository = pictures,
                        files = files,
                    )
                }
            }
        return ViewModelProvider.create(store, factory)["${created++}", ContactViewModel::class]
    }

    private suspend fun ContactViewModel.awaitState(predicate: (ContactUiState) -> Boolean): ContactUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    /** The header and every part answered. */
    private suspend fun ContactViewModel.awaitSettled(): ContactUiState =
        awaitState { state -> state.header != HeaderState.Loading && state.parts.values.none { it == PartState.Loading } }

    private val chandler = "c1" to "Chandler Bing"

    private fun fixture() =
        FakeMonica.ContactFixture(
            contact = ContactJson.contact("c1", "Chandler Bing", hasAvatar = true, isFavourite = true, age = 58),
            pages =
                ContactJson.pages(
                    ContactJson.page(
                        "p1",
                        "Ways to connect",
                        ContactJson.section(
                            "s1",
                            "Contact",
                            ContactJson.field(
                                "f1",
                                "Phone",
                                type = "phone",
                                value = "+1 570 555 0162",
                                input = JsonPrimitive("+1 570 555 0162"),
                            ),
                            ContactJson.field("f2", "Email", type = "email", value = "chandler@example.com"),
                        ),
                    ),
                ),
            occurrences =
                listOf(
                    ContactJson.occurrence("o1", "r1", "Call about the flat", "2026-12-01", "overdue"),
                    ContactJson.occurrence("o2", "r1", "Call about the flat", "2026-12-08", "upcoming"),
                ),
            reminders = listOf(ContactJson.reminder("r1", "weekly")),
            relationships =
                listOf(
                    ContactJson.relationship("l1", "t-spouse", "Spouse", chandler, "m1" to "Monica Geller", "spouse", "spouse"),
                ),
            groups = listOf(ContactJson.membership("m1", "Central Perk regulars", joinedOn = "1994-09-22")),
            lifeEvents =
                listOf(
                    ContactJson.lifeEvent("e1", "Moved in with Monica", "2000-05-15", listOf(chandler, "m1" to "Monica Geller")),
                ),
        )

    private suspend fun signedIn(fixture: FakeMonica.ContactFixture = fixture()) {
        graph.signIn(monica)
        monica.addVaults("Personal")
        monica.contactPages["vault-1/c1"] = fixture
        monica.relationshipTypes += ContactJson.relationshipType("t-spouse", "romantic")
        monica.avatars["c1"] = byteArrayOf(7)
    }

    private val partPaths =
        listOf(
            "/api/v1/vaults/vault-1/contacts/c1",
            "/api/v1/vaults/vault-1/contacts/c1/pages",
            "/api/v1/vaults/vault-1/contacts/c1/reminder-occurrences",
            "/api/v1/vaults/vault-1/contacts/c1/reminders",
            "/api/v1/vaults/vault-1/contacts/c1/relationships",
            "/api/v1/relationship-types",
            "/api/v1/vaults/vault-1/contacts/c1/groups",
            "/api/v1/vaults/vault-1/life-events",
        )

    private fun unreachable(vararg paths: String = partPaths.toTypedArray()) {
        paths.forEach { monica.overrides[it] = { FakeMonica.json("{}", code = 503) } }
    }

    private fun reachable() = partPaths.forEach { monica.overrides.remove(it) }

    private fun ContactUiState.loaded(part: ContactPart): ContactPartContent = (part(part) as PartState.Loaded).content

    // US1: open a contact

    @Test
    fun `the header and every part load, each on its own`() =
        runTest {
            signedIn()

            val state = viewModel().awaitSettled()

            val header = (state.header as HeaderState.Loaded).header
            assertEquals("Chandler Bing", header.name)
            assertEquals(58, header.age)
            assertTrue(header.isFavourite)
            assertNull(state.staleSince)
            assertEquals(1, (state.loaded(ContactPart.Timeline) as ContactTimeline).total)
            assertEquals(1, (state.loaded(ContactPart.Groups) as ContactGroups).memberships.size)
        }

    @Test
    fun `the photo is fetched once the header says there is one`() =
        runTest {
            signedIn()

            val state = viewModel().awaitState { it.avatar != null }

            assertEquals(Avatar(byteArrayOf(7)), state.avatar)
        }

    @Test
    fun `the photos of the related people are fetched once each, and one that fails leaves the others`() =
        runTest {
            val chandler = "c1" to "Chandler Bing"
            signedIn(
                fixture().copy(
                    relationships =
                        listOf(
                            ContactJson.relationship(
                                "l1",
                                "t-spouse",
                                "Spouse",
                                chandler,
                                "m1" to "Monica Geller",
                                "spouse",
                                "spouse",
                                bPhoto = true,
                            ),
                            ContactJson.relationship(
                                "l2",
                                "t-spouse",
                                "Friend",
                                chandler,
                                "m1" to "Monica Geller",
                                "friend",
                                "friend",
                                bPhoto = true,
                            ),
                            ContactJson.relationship(
                                "l3",
                                "t-spouse",
                                "Friend",
                                chandler,
                                "j1" to "Joey",
                                "friend",
                                "friend",
                                bPhoto = true,
                            ),
                            ContactJson.relationship(
                                "l4",
                                "t-spouse",
                                "Friend",
                                chandler,
                                "r1" to "Ross",
                                "friend",
                                "friend",
                                bPhoto = false,
                            ),
                        ),
                ),
            )
            monica.avatars["m1"] = byteArrayOf(5)
            monica.avatars["r1"] = byteArrayOf(6)

            val monicaUrl = "${monica.url}/api/v1/vaults/vault-1/contacts/m1/avatar"
            val state = viewModel().awaitState { monicaUrl in it.pictures }

            // Joey's photo is gone from the instance (404): no photo, nothing else breaks.
            assertEquals(mapOf(monicaUrl to Avatar(byteArrayOf(5))), state.pictures)
            assertEquals(1, monica.requestsTo("/api/v1/vaults/vault-1/contacts/m1/avatar").size)
            assertTrue(monica.requestsTo("/api/v1/vaults/vault-1/contacts/r1/avatar").isEmpty())
            val names = (state.loaded(ContactPart.Relationships) as ContactRelationships).links.map { it.other.name }
            assertEquals(listOf("Monica Geller", "Monica Geller", "Joey", "Ross"), names)
        }

    @Test
    fun `a contact that is gone says so`() =
        runTest {
            signedIn()
            monica.contactPages.remove("vault-1/c1")

            val state = viewModel().awaitState { it.header != HeaderState.Loading }

            assertEquals(HeaderState.NotFound, state.header)
        }

    @Test
    fun `without a copy, a failed header fails the screen and try again loads it`() =
        runTest {
            signedIn()
            unreachable()
            val viewModel = viewModel()

            val failed = viewModel.awaitState { it.header is HeaderState.Failed }
            assertEquals(HeaderState.Failed(AuthError.Unavailable), failed.header)

            reachable()
            viewModel.tryAgain()

            assertEquals("Chandler Bing", ((viewModel.awaitSettled().header as HeaderState.Loaded).header.name))
        }

    @Test
    fun `an answer that cannot be used is a server error`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/contacts/c1"] = { FakeMonica.json("""{"message":"No","errors":{}}""", code = 422) }
            monica.overrides["/api/v1/vaults/vault-1/contacts/c1/groups"] =
                { FakeMonica.json("""{"message":"No","errors":{}}""", code = 422) }

            val state = viewModel().awaitSettled()

            assertEquals(HeaderState.Failed(AuthError.ServerError), state.header)
            assertEquals(PartState.Failed(AuthError.ServerError), state.part(ContactPart.Groups))
        }

    @Test
    fun `a session that ends while the page loads shows no error`() =
        runTest {
            signedIn()
            monica.validAccessToken = "rotated-elsewhere"
            monica.validRefreshToken = null

            val viewModel = viewModel()
            graph.sessionManager.state.first { it is SessionState.SignedOut }

            val state = viewModel.uiState.value
            assertTrue(state.header !is HeaderState.Failed)
            assertTrue(state.parts.values.none { it is PartState.Failed })
        }

    @Test
    fun `a contact deleted meanwhile says so once, its parts show no error of their own`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitSettled()
            monica.contactPages.remove("vault-1/c1")

            viewModel.tryAgain()

            val state = viewModel.awaitState { it.header == HeaderState.NotFound }
            assertTrue(state.parts.values.none { it is PartState.Failed })
        }

    // US2: the Overview

    @Test
    fun `one block failing leaves the others, and retrying it asks for it alone`() =
        runTest {
            signedIn()
            unreachable("/api/v1/vaults/vault-1/life-events")
            val viewModel = viewModel()

            val failed = viewModel.awaitSettled()
            assertEquals(PartState.Failed(AuthError.Unavailable), failed.part(ContactPart.Timeline))
            assertTrue(failed.part(ContactPart.Groups) is PartState.Loaded)

            reachable()
            monica.requests.clear()
            viewModel.retry(ContactPart.Timeline)

            val state = viewModel.awaitState { it.part(ContactPart.Timeline) is PartState.Loaded }
            assertEquals(listOf("/api/v1/vaults/vault-1/life-events"), monica.requests.map { it.url.encodedPath })
            assertEquals(1, (state.loaded(ContactPart.Timeline) as ContactTimeline).events.size)
        }

    @Test
    fun `retrying the header starts the whole screen again`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitSettled()
            monica.requests.clear()

            viewModel.retry(ContactPart.Contact)

            viewModel.awaitSettled()
            assertTrue(monica.requests.any { it.url.encodedPath == "/api/v1/vaults/vault-1/contacts/c1" })
        }

    @Test
    fun `groups switched off on the instance leave the block out`() =
        runTest {
            signedIn(fixture().copy(groups = null))

            val state = viewModel().awaitSettled()

            assertEquals(PartState.Unavailable, state.part(ContactPart.Groups))
        }

    @Test
    fun `the reminder filter is chosen, kept across a new screen, and the dates follow it`() =
        runTest {
            signedIn()
            val saved = SavedStateHandle()
            val viewModel = viewModel(saved = saved)
            viewModel.awaitSettled()

            viewModel.selectReminderFilter(ReminderFilter.Upcoming)

            val state = viewModel.awaitState { it.reminderFilter == ReminderFilter.Upcoming }
            val dates = state.reminders?.dates.orEmpty()
            assertEquals(listOf("o2"), remindersShown(dates, state.reminderFilter).map { it.id })
            assertEquals(Cadence(CadenceKind.Weekly), dates.first().cadence)
            assertEquals(AttentionCategory.Overdue, dates.first().category)
            assertEquals(ReminderFilter.Upcoming, viewModel(saved = saved).uiState.value.reminderFilter)
        }

    // US3: the template's pages

    @Test
    fun `the tabs follow the template and the chosen tab is kept`() =
        runTest {
            signedIn()
            val saved = SavedStateHandle()
            val viewModel = viewModel(saved = saved)

            val loaded = viewModel.awaitSettled()
            assertEquals(listOf(ContactTab.OVERVIEW, "p1", ContactTab.RELATIONSHIPS), loaded.tabs.map { it.key })
            assertEquals(listOf(null, 2, 1), loaded.tabs.map { it.count })
            assertEquals(ContactTab.Overview, loaded.selectedTab)

            viewModel.selectTab("p1")

            assertEquals("p1", viewModel.awaitState { it.savedTab == "p1" }.selectedTab.key)
            assertEquals("p1", viewModel(saved = saved).awaitSettled().selectedTab.key)
        }

    @Test
    fun `a tab the template no longer has shows Overview`() =
        runTest {
            signedIn()

            val state = viewModel(saved = SavedStateHandle(mapOf("tab" to "gone"))).awaitSettled()

            assertEquals(ContactTab.Overview, state.selectedTab)
        }

    // US4: quick actions

    @Test
    fun `quick actions follow the phone and email the pages hold`() =
        runTest {
            signedIn()
            val viewModel = viewModel()

            val state = viewModel.awaitSettled()

            assertEquals(Reach("+1 570 555 0162", "chandler@example.com"), state.reach)
            assertEquals(listOf(QuickAction.Call, QuickAction.Message, QuickAction.Email), state.quickActions)
        }

    @Test
    fun `no app for an action is said once`() =
        runTest {
            signedIn()
            val viewModel = viewModel()

            viewModel.noAppFor(QuickAction.Email)
            assertEquals(ContactMessage.NoAppFor(QuickAction.Email), viewModel.uiState.value.message)

            viewModel.messageShown()
            assertNull(viewModel.uiState.value.message)
        }

    // US5: offline

    @Test
    fun `offline, the copy shows with the time it was received`() =
        runTest {
            signedIn()
            graph.now = 1_800_000_000_000
            viewModel().awaitSettled()
            unreachable()
            graph.now = 1_800_000_600_000

            val state =
                viewModel().awaitState {
                    (it.header as? HeaderState.Loaded)?.staleSince != null &&
                        it.parts.values.all { part -> (part as? PartState.Loaded)?.staleSince != null }
                }

            assertEquals(1_800_000_000_000, state.staleSince)
            val header = (state.header as HeaderState.Loaded).header
            assertEquals("Chandler Bing", header.name)
            // The photo address is kept, so the photo kept with it shows offline.
            assertNotNull(header.avatarUrl)
            assertEquals(listOf(QuickAction.Call, QuickAction.Message, QuickAction.Email), state.quickActions)
        }

    @Test
    fun `offline, a part never received fails while the others show their copy`() =
        runTest {
            signedIn(fixture().copy(groups = null))
            viewModel().awaitSettled()
            unreachable()

            val state = viewModel().awaitSettled()

            assertTrue(state.header is HeaderState.Loaded)
            assertEquals(PartState.Failed(AuthError.Unavailable), state.part(ContactPart.Groups))
            assertTrue(state.staleSince != null)
        }

    // specs/010-add-contact-reminder: after a reminder is added

    @Test
    fun `a reminder added reads the reminders again, keeping the list on screen meanwhile`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            val before = viewModel.awaitSettled()
            monica.contactPages["vault-1/c1"] =
                fixture().let {
                    it.copy(
                        occurrences = it.occurrences + ContactJson.occurrence("o9", "r9", "Ask about the job", "2027-01-10", "upcoming"),
                    )
                }

            viewModel.reminderAdded()

            // Never back to Loading: the earlier list stays until the answer replaces it.
            assertEquals(before.part(ContactPart.Reminders), viewModel.uiState.value.part(ContactPart.Reminders))
            assertEquals(ContactMessage.ReminderAdded, viewModel.uiState.value.message)
            val after = viewModel.awaitState { state -> state.reminders?.dates?.any { it.name == "Ask about the job" } == true }
            assertEquals(3, after.reminders?.dates?.size)
            viewModel.messageShown()
            assertNull(viewModel.uiState.value.message)
        }

    @Test
    fun `a reminder added while the instance cannot be reached keeps the copy, marked not up to date`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitSettled()
            unreachable("/api/v1/vaults/vault-1/contacts/c1/reminder-occurrences")

            viewModel.reminderAdded()

            val state = viewModel.awaitState { (it.part(ContactPart.Reminders) as? PartState.Loaded)?.staleSince != null }
            assertEquals(2, state.reminders?.dates?.size)
        }

    // specs/012-contact-favourite: the star

    private val favouritePath = "/api/v1/vaults/vault-1/contacts/c1/favourite"

    private fun notFavourite() = fixture().copy(contact = ContactJson.contact("c1", "Chandler Bing", hasAvatar = true, age = 58))

    private val ContactUiState.headerShown: ContactHeader? get() = (header as? HeaderState.Loaded)?.header

    private fun favouriteSent(): List<String?> = monica.requestsTo(favouritePath).map { it.body?.utf8() }

    @Test
    fun `the star marks a contact as a favourite once the instance accepts`() =
        runTest {
            signedIn(notFavourite())
            val viewModel = viewModel()
            viewModel.awaitSettled()
            var whileSaving: ContactUiState? = null
            monica.overrides[favouritePath] = {
                whileSaving = viewModel.uiState.value
                FakeMonica.json(
                    """{"data":${ContactJson.contact("c1", "Chandler Bing", hasAvatar = true, isFavourite = true, age = 58)}}""",
                )
            }

            viewModel.toggleFavourite()

            val state = viewModel.awaitState { it.message != null }
            // The star waits, and says so, while the instance answers.
            assertEquals(true, whileSaving?.savingFavourite)
            assertEquals(false, whileSaving?.headerShown?.isFavourite)
            assertEquals(listOf("""{"favourite":true}"""), favouriteSent())
            assertEquals(true, state.headerShown?.isFavourite)
            assertEquals(false, state.savingFavourite)
            assertEquals(ContactMessage.FavouriteAdded, state.message)
        }

    @Test
    fun `a second tap while the star is saving sends nothing more`() =
        runTest {
            signedIn(notFavourite())
            val viewModel = viewModel()
            viewModel.awaitSettled()
            monica.overrides[favouritePath] = {
                FakeMonica.delayed(
                    FakeMonica.json("""{"data":${ContactJson.contact("c1", "Chandler Bing", isFavourite = true)}}"""),
                    300,
                )
            }

            viewModel.toggleFavourite()
            viewModel.toggleFavourite()

            viewModel.awaitState { it.message != null }
            assertEquals(1, favouriteSent().size)
        }

    @Test
    fun `the star does nothing before the header is shown`() =
        runTest {
            signedIn()
            unreachable()
            val viewModel = viewModel()
            viewModel.awaitState { it.header is HeaderState.Failed }

            viewModel.toggleFavourite()

            assertTrue(favouriteSent().isEmpty())
            assertEquals(false, viewModel.uiState.value.savingFavourite)
        }

    @Test
    fun `the star takes the favourite mark off`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitSettled()

            viewModel.toggleFavourite()

            val state = viewModel.awaitState { it.message != null }
            assertEquals(listOf("""{"favourite":false}"""), favouriteSent())
            assertEquals(false, state.headerShown?.isFavourite)
            assertEquals(ContactMessage.FavouriteRemoved, state.message)
        }

    @Test
    fun `the star follows what the instance answers, not what was asked`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitSettled()
            // Changed elsewhere meanwhile: the instance still says favourite.
            monica.overrides[favouritePath] = {
                FakeMonica.json("""{"data":${ContactJson.contact("c1", "Chandler Bing", isFavourite = true)}}""")
            }

            viewModel.toggleFavourite()

            val state = viewModel.awaitState { it.message != null }
            assertEquals(true, state.headerShown?.isFavourite)
            assertEquals(ContactMessage.FavouriteAdded, state.message)
        }

    @Test
    fun `an unreachable instance or a server error keeps the star and says why`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            val before = viewModel.awaitSettled().header

            listOf(503 to AuthError.Unavailable, 500 to AuthError.ServerError).forEach { (code, error) ->
                monica.overrides[favouritePath] = { FakeMonica.json("{}", code) }
                viewModel.toggleFavourite()

                val state = viewModel.awaitState { it.message != null }
                assertEquals(ContactMessage.FavouriteFailed(error), state.message)
                assertEquals(before, state.header)
                assertEquals(false, state.savingFavourite)
                viewModel.messageShown()
            }
        }

    @Test
    fun `a refusal keeps the star and gives the instance's words`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            val before = viewModel.awaitSettled().header
            monica.overrides[favouritePath] = { FakeMonica.json("""{"message":"This contact is archived."}""", 422) }

            viewModel.toggleFavourite()

            val state = viewModel.awaitState { it.message != null }
            assertEquals(ContactMessage.FavouriteRefused("This contact is archived."), state.message)
            assertEquals(before, state.header)
        }

    @Test
    fun `a contact gone meanwhile is said to be gone`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitSettled()
            monica.overrides[favouritePath] = { FakeMonica.json("""{"message":"Not found."}""", 404) }

            viewModel.toggleFavourite()

            val state = viewModel.awaitState { it.header == HeaderState.NotFound }
            assertEquals(false, state.savingFavourite)
            assertNull(state.message)
        }

    @Test
    fun `a session that ends while the star saves only stops the saving`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            val before = viewModel.awaitSettled().header
            monica.validAccessToken = "rotated-elsewhere"
            monica.validRefreshToken = null

            viewModel.toggleFavourite()

            viewModel.awaitState { !it.savingFavourite && graph.sessionManager.state.value is SessionState.SignedOut }
            assertEquals(before, viewModel.uiState.value.header)
            assertNull(viewModel.uiState.value.message)
        }

    @Test
    fun `offline, the star still tries, and a later success shows a fresh header`() =
        runTest {
            signedIn()
            viewModel().awaitSettled()
            unreachable()
            val viewModel = viewModel()
            viewModel.awaitState { (it.header as? HeaderState.Loaded)?.staleSince != null }
            monica.overrides[favouritePath] = { FakeMonica.json("{}", 503) }

            viewModel.toggleFavourite()

            val failed = viewModel.awaitState { it.message != null }
            assertEquals(ContactMessage.FavouriteFailed(AuthError.Unavailable), failed.message)
            assertTrue((failed.header as HeaderState.Loaded).staleSince != null)
            viewModel.messageShown()

            monica.overrides.remove(favouritePath)
            viewModel.toggleFavourite()

            val saved = viewModel.awaitState { it.message != null }
            assertEquals(ContactMessage.FavouriteRemoved, saved.message)
            assertNull((saved.header as HeaderState.Loaded).staleSince)
        }

    // specs/011-contact-template-pages: pictures and files of the fields

    private val photoPath = "/api/v1/vaults/vault-1/contacts/c1/files/d2/content"
    private val leasePath = "/api/v1/vaults/vault-1/contacts/c1/files/d1/content"

    private fun content(
        id: String,
        name: String,
        type: String,
    ) = buildJsonObject {
        put(
            "file",
            buildJsonObject {
                put("id", id)
                put("name", name)
                put("mime_type", type)
                put("size", 3)
                put("content", "${monica.url}/api/v1/vaults/vault-1/contacts/c1/files/$id/content")
            },
        )
    }

    private suspend fun signedInWithFiles() {
        signedIn(
            fixture().copy(
                pages =
                    ContactJson.pages(
                        ContactJson.page(
                            "p1",
                            "Documents",
                            ContactJson.section(
                                "s1",
                                "Documents",
                                ContactJson.field("f1", "Lease", type = "file", extra = content("d1", "lease.pdf", "application/pdf")),
                                ContactJson.field("f2", "Photo", type = "image", extra = content("d2", "montauk.jpg", "image/jpeg")),
                            ),
                        ),
                    ),
            ),
        )
        monica.overrides[photoPath] =
            {
                MockResponse
                    .Builder()
                    .addHeader("Content-Type", "image/jpeg")
                    .body(Buffer().write(byteArrayOf(9)))
                    .build()
            }
        monica.overrides[leasePath] =
            {
                MockResponse
                    .Builder()
                    .addHeader("Content-Type", "application/pdf")
                    .body(Buffer().write(byteArrayOf(1, 2, 3)))
                    .build()
            }
    }

    private val lease get() = FieldFile("d1", "lease.pdf", "application/pdf", 3, "${monica.url}$leasePath")

    @Test
    fun `the pictures of a page are fetched once it is on screen, not before`() =
        runTest {
            signedInWithFiles()
            val viewModel = viewModel()
            viewModel.awaitSettled()
            assertTrue(monica.requestsTo(photoPath).isEmpty())

            viewModel.selectTab("p1")

            val state = viewModel.awaitState { it.pictures.isNotEmpty() }
            assertEquals(mapOf("${monica.url}$photoPath" to Avatar(byteArrayOf(9))), state.pictures)
            assertTrue(monica.requestsTo(leasePath).isEmpty())
        }

    @Test
    fun `a page restored on screen fetches its pictures when its fields arrive`() =
        runTest {
            signedInWithFiles()

            val state = viewModel(saved = SavedStateHandle(mapOf("tab" to "p1"))).awaitState { it.pictures.isNotEmpty() }

            assertEquals(1, state.pictures.size)
        }

    @Test
    fun `a picture opens full screen, closes, and stays open across a restart`() =
        runTest {
            signedInWithFiles()
            val saved = SavedStateHandle()
            val viewModel = viewModel(saved = saved)
            viewModel.awaitSettled()
            val url = "${monica.url}$photoPath"

            viewModel.openPicture(url)

            assertEquals(
                "montauk.jpg",
                viewModel.uiState.value.openedPictureFile
                    ?.name,
            )
            assertEquals("montauk.jpg", viewModel(saved = saved).awaitSettled().openedPictureFile?.name)

            viewModel.closePicture()

            assertNull(viewModel.uiState.value.openedPictureFile)
            assertNull(viewModel(saved = saved).awaitSettled().openedPicture)
        }

    @Test
    fun `a picture the pages no longer hold is not shown`() =
        runTest {
            signedInWithFiles()

            val state = viewModel(saved = SavedStateHandle(mapOf("picture" to "https://gone.test/x"))).awaitSettled()

            assertNull(state.openedPictureFile)
        }

    private fun files() =
        ContactFiles(graph.sessionManager, File(temporary.root, ContactFiles.FOLDER), Dispatchers.Unconfined, clock = {
            graph.now
        })

    @Test
    fun `a tapped file is downloaded, then handed over once`() =
        runTest {
            signedInWithFiles()
            val viewModel = viewModel(files = files())
            viewModel.awaitSettled()

            viewModel.openFile(lease)

            val state = viewModel.awaitState { it.fileToOpen != null }
            assertNull(state.openingFile)
            assertEquals("lease.pdf", state.fileToOpen?.path?.name)
            assertEquals("application/pdf", state.fileToOpen?.mimeType)

            viewModel.fileHandled()
            assertNull(viewModel.uiState.value.fileToOpen)
        }

    @Test
    fun `a second file waits for the first`() =
        runTest {
            signedInWithFiles()
            monica.overrides[leasePath] = { FakeMonica.delayed(FakeMonica.json("{}"), 300) }
            val viewModel = viewModel(files = files())
            viewModel.awaitSettled()

            viewModel.openFile(lease)
            viewModel.openFile(lease.copy(id = "other"))

            assertEquals("d1", viewModel.uiState.value.openingFile)
            viewModel.awaitState { it.openingFile == null }
            assertEquals(1, monica.requestsTo(leasePath).size)
        }

    @Test
    fun `offline, a file says it is not available`() =
        runTest {
            signedInWithFiles()
            val viewModel = viewModel(files = files())
            viewModel.awaitSettled()
            monica.close()

            viewModel.openFile(lease)

            val state = viewModel.awaitState { it.message != null }
            assertEquals(ContactMessage.NotAvailableOffline, state.message)
            assertNull(state.openingFile)
            assertNull(state.fileToOpen)
        }

    @Test
    fun `a file the instance refuses cannot be opened`() =
        runTest {
            signedInWithFiles()
            monica.overrides[leasePath] = { FakeMonica.json("{}", code = 404) }
            val viewModel = viewModel(files = files())
            viewModel.awaitSettled()

            viewModel.openFile(lease)

            assertEquals(ContactMessage.FileUnavailable, viewModel.awaitState { it.message != null }.message)
        }

    @Test
    fun `no app for a field is said once`() =
        runTest {
            signedIn()
            val viewModel = viewModel()

            viewModel.noAppForField()
            assertEquals(ContactMessage.NoAppForField, viewModel.uiState.value.message)

            viewModel.messageShown()
            assertNull(viewModel.uiState.value.message)
        }

    // Back from the edit screen (specs/014-contact-edit)

    @Test
    fun `after an edit the header and the pages are read again and show the change`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitSettled()
            monica.contactPages["vault-1/c1"] = fixture().copy(contact = ContactJson.contact("c1", "Chandler Bingg", hasAvatar = true))
            monica.requests.clear()

            viewModel.edited()

            val state = viewModel.awaitState { it.headerShown?.name == "Chandler Bingg" }
            assertEquals("Chandler Bingg", state.headerShown?.name)
            viewModel.awaitState { monica.requestsTo("/api/v1/vaults/vault-1/contacts/c1/pages").isNotEmpty() }
        }

    // Editing a section (specs/016-contact-section-edit)

    @Test
    fun `sections can be edited only once the pages are read from the instance this visit`() {
        val pages = ContactPages(emptyList())

        assertFalse(ContactUiState().canEditSections)
        assertTrue(ContactUiState(parts = mapOf(ContactPart.Pages to PartState.Loaded(pages))).canEditSections)
        assertFalse(ContactUiState(parts = mapOf(ContactPart.Pages to PartState.Loaded(pages, staleSince = 1L))).canEditSections)
    }
}
