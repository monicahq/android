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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ContactViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica()
    private val graph = TestGraph()

    /** Holds the view models, cleared after each test so none keeps working once its test ended. */
    private val store = ViewModelStore()

    @After
    fun tearDown() {
        store.clear()
        monica.close()
    }

    private var created = 0

    private fun viewModel(
        contactId: String = "c1",
        saved: SavedStateHandle = SavedStateHandle(),
    ): ContactViewModel {
        val factory =
            viewModelFactory {
                initializer { ContactViewModel("vault-1", contactId, graph.contactRepository, graph.avatarRepository, saved) }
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
            // Photos are never kept.
            assertNull(header.avatarUrl)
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

    // Adding a reminder (specs/010-contact-reminder-add)

    @Test
    fun `a contact that is not archived can be given a reminder, an archived one cannot`() =
        runTest {
            signedIn()
            assertTrue(viewModel().awaitSettled().canAddReminder)

            monica.contactPages["vault-1/c1"] = fixture().copy(contact = ContactJson.contact("c1", "Chandler Bing", isArchived = true))
            // The copy kept on the phone shows first; the instance's answer says archived.
            val archived = viewModel().awaitState { (it.header as? HeaderState.Loaded)?.header?.isArchived == true }
            assertFalse(archived.canAddReminder)
        }

    @Test
    fun `nothing can be added before the contact is shown`() {
        assertFalse(ContactUiState().canAddReminder)
        assertFalse(ContactUiState(header = HeaderState.NotFound).canAddReminder)
    }

    @Test
    fun `a reminder added reloads the reminders from the instance and is said once`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitSettled()
            val reminder =
                NewReminder(
                    name = "Ask how the new job is going",
                    startsOn = java.time.LocalDate.of(2026, 12, 9),
                    cadence = ReminderCadence.Once,
                    interval = 1,
                    time = java.time.LocalTime.of(9, 0),
                    timeZone = "Europe/Paris",
                )
            graph.contactRepository.addReminder("vault-1", "c1", reminder)

            viewModel.reminderAdded()

            val state =
                viewModel.awaitState { state ->
                    state.reminders?.dates?.any { it.name == "Ask how the new job is going" } == true
                }
            assertEquals(ContactMessage.ReminderAdded, state.message)
            viewModel.messageShown()
            assertNull(viewModel.uiState.value.message)
        }

    @Test
    fun `a contact found gone while adding a reminder shows as not found`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitSettled()

            viewModel.contactGone()

            assertEquals(HeaderState.NotFound, viewModel.uiState.value.header)
        }
}
