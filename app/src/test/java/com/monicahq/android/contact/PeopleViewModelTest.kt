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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PeopleViewModelTest {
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
        id: String = "vault-1",
        deletedName: String? = null,
        saved: SavedStateHandle = SavedStateHandle(),
    ): PeopleViewModel {
        val factory =
            viewModelFactory {
                initializer {
                    PeopleViewModel(
                        id,
                        graph.vaultRepository,
                        graph.peopleRepository,
                        graph.avatarRepository,
                        changes = graph.contactChanges,
                        deletedName = deletedName,
                        saved = saved,
                    )
                }
            }
        return ViewModelProvider.create(store, factory)["${created++}", PeopleViewModel::class]
    }

    private suspend fun PeopleViewModel.awaitState(predicate: (PeopleUiState) -> Boolean): PeopleUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    /** The list answered by the instance and every chip counted. */
    private suspend fun PeopleViewModel.awaitLoaded(): PeopleUiState =
        awaitState {
            val list = it.list as? ListState.Loaded
            list != null &&
                list.staleSince == null &&
                it.counts.everybody != null &&
                it.counts.favourites != null &&
                it.counts.partial != null
        }

    private fun PeopleUiState.rows(): List<PersonListed> = (list as ListState.Loaded).list.rows

    private fun PeopleUiState.names(): List<String> = rows().map { it.name }

    /** Moves the search's wait on, which runs on the test dispatcher's clock. */
    private fun typingPauses() {
        mainDispatcherRule.dispatcher.scheduler.advanceTimeBy(PeopleViewModel.SEARCH_DELAY_MILLIS + 1)
    }

    private fun contactRequests() = monica.requests.filter { it.url.encodedPath.endsWith("/contacts") }

    private fun pageRequests() = contactRequests().filter { it.url.queryParameter("per_page") == "50" }

    private suspend fun signedIn(vararg contacts: FakeMonica.Contact) {
        graph.signIn(monica)
        monica.addVaults("Personal", "Family")
        monica.contacts["vault-1"] = contacts.toList()
    }

    private fun people(count: Int): List<FakeMonica.Contact> =
        (1..count).map { FakeMonica.Contact("c${"%03d".format(it)}", "Person ${"%03d".format(it)}") }

    private val office =
        arrayOf(
            FakeMonica.Contact("pam", "Pam Beesly", isFavourite = true, hasAvatar = true),
            FakeMonica.Contact("jim", "Jim Halpert", isFavourite = true),
            FakeMonica.Contact("dwight", "Dwight Schrute"),
            FakeMonica.Contact("angela", "Angela Martin"),
            FakeMonica.Contact("me", "Michael Scott", isMe = true),
            FakeMonica.Contact("toby", "Toby Flenderson", isPartial = true),
        )

    // US1: the people of a vault

    @Test
    fun `the vault's people load with the instance's order, its count and its vault`() =
        runTest {
            signedIn(*office)

            val state = viewModel().awaitLoaded()

            assertEquals(listOf("Jim Halpert", "Pam Beesly", "Angela Martin", "Dwight Schrute", "Michael Scott"), state.names())
            assertEquals(PeopleCounts(everybody = 5, favourites = 2, partial = 1), state.counts)
            assertEquals("Personal", state.vault?.name)
            assertEquals(
                listOf(GroupHeader.Favourites(2), GroupHeader.Others(3)),
                state.groups.map { it.header },
            )
            assertNull(state.empty)
        }

    @Test
    fun `a contact changed from the app reloads the list and its counts, without the pull indicator`() =
        runTest {
            signedIn(*office)
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.contacts["vault-1"] = office.map { if (it.id == "dwight") it.copy(isFavourite = true) else it }

            // Another vault's change is not this list's business; this vault's is.
            graph.contactChanges.changed("vault-2")
            graph.contactChanges.changed("vault-1")

            val state =
                viewModel.awaitState {
                    it.counts.favourites == 3 &&
                        it.rows().any { row -> row.name == "Dwight Schrute" && row.isFavourite }
                }
            assertEquals(false, state.refreshing)
            assertEquals(2, pageRequests().size)
        }

    @Test
    fun `an empty vault says nobody is here yet`() =
        runTest {
            signedIn()

            val state = viewModel().awaitLoaded()

            assertEquals(EmptyState.NobodyYet, state.empty)
            assertEquals(emptyList<PeopleGroup>(), state.groups)
        }

    @Test
    fun `a vault deleted on the web is not found`() =
        runTest {
            signedIn()

            assertEquals(ListState.VaultNotFound, viewModel("gone").awaitState { it.list != ListState.Loading }.list)
        }

    @Test
    fun `without a copy, a list that cannot be loaded shows its error and can be tried again`() =
        runTest {
            signedIn(*office)
            monica.overrides["/api/v1/vaults/vault-1/contacts"] = { FakeMonica.json("{}", code = 500) }
            val viewModel = viewModel()

            assertEquals(ListState.Failed(AuthError.ServerError), viewModel.awaitState { it.list is ListState.Failed }.list)

            monica.overrides.clear()
            viewModel.tryAgain()

            assertEquals(5, viewModel.awaitLoaded().rows().size)
        }

    @Test
    fun `scrolling near the end loads the next page once, without duplicates`() =
        runTest {
            signedIn(*people(120).toTypedArray())
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.visibleUntil(30)
            assertEquals(1, pageRequests().size)

            viewModel.visibleUntil(45)
            viewModel.visibleUntil(46)
            val second = viewModel.awaitState { (it.list as? ListState.Loaded)?.list?.rows?.size == 100 }
            assertEquals(2, pageRequests().size)
            assertFalse(second.loadingMore)

            viewModel.visibleUntil(95)
            val third = viewModel.awaitState { (it.list as? ListState.Loaded)?.list?.rows?.size == 120 }
            assertNull((third.list as ListState.Loaded).list.nextPage)
            assertEquals(
                120,
                third
                    .rows()
                    .map { it.id }
                    .distinct()
                    .size,
            )

            viewModel.visibleUntil(119)
            assertEquals(3, pageRequests().size)
        }

    @Test
    fun `a page that fails keeps the people shown and can be tried again`() =
        runTest {
            signedIn(*people(60).toTypedArray())
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.overrides["/api/v1/vaults/vault-1/contacts"] = { FakeMonica.json("{}", code = 500) }

            viewModel.visibleUntil(49)
            val failed = viewModel.awaitState { it.loadMoreError != null }

            assertEquals(AuthError.ServerError, failed.loadMoreError)
            assertEquals(50, failed.rows().size)
            // No new try while the error is shown.
            viewModel.visibleUntil(49)
            assertEquals(2, pageRequests().size)

            monica.overrides.clear()
            viewModel.tryAgainLoadMore()
            val loaded = viewModel.awaitState { (it.list as? ListState.Loaded)?.list?.rows?.size == 60 }
            assertNull(loaded.loadMoreError)
        }

    @Test
    fun `the photos of the rows are fetched`() =
        runTest {
            signedIn(*office)
            monica.avatars["pam"] = byteArrayOf(7)

            val state = viewModel().awaitState { it.avatars.isNotEmpty() }

            assertEquals(mapOf(monica.avatarUrl("vault-1", "pam") to Avatar(byteArrayOf(7))), state.avatars)
        }

    // US2: search

    @Test
    fun `a search is sent once typing pauses, trimmed`() =
        runTest {
            signedIn(*office)
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.requests.clear()

            viewModel.search("p")
            viewModel.search("pa")
            viewModel.search(" pam ")
            assertEquals(" pam ", viewModel.uiState.value.query)
            assertTrue(pageRequests().isEmpty())

            typingPauses()
            val found = viewModel.awaitState { (it.list as? ListState.Loaded)?.list?.rows?.size == 1 }

            assertEquals(listOf("Pam Beesly"), found.names())
            assertEquals(listOf("pam"), pageRequests().map { it.url.queryParameter("query") })
            // The headers count the favourites matching the search.
            assertEquals(
                listOf(GroupHeader.Favourites(1)),
                viewModel.awaitState { it.searchFavouritesTotal != null }.groups.map { it.header },
            )
            // The chips keep counting the whole vault.
            assertEquals(5, found.counts.everybody)
        }

    @Test
    fun `only the latest search is shown`() =
        runTest {
            signedIn(*office)
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.overrides["/api/v1/vaults/vault-1/contacts"] = { request ->
                // The first search answers slowly, after the second.
                val response = FakeMonica.json("""{"data":[],"meta":{"total":0}}""")
                if (request.url.queryParameter("query") == "jim") FakeMonica.delayed(response, 500) else response
            }

            viewModel.search("jim")
            typingPauses()
            monica.overrides.clear()
            viewModel.search("dwight")
            typingPauses()

            val state = viewModel.awaitState { (it.list as? ListState.Loaded)?.list?.rows?.size == 1 }
            assertEquals(listOf("Dwight Schrute"), state.names())
            Thread.sleep(700)
            assertEquals(listOf("Dwight Schrute"), viewModel.uiState.value.names())
        }

    @Test
    fun `nobody found says nothing matches, and clearing brings the list back at once`() =
        runTest {
            signedIn(*office)
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.search("zzz")
            typingPauses()
            assertEquals(EmptyState.NothingMatches, viewModel.awaitState { it.empty != null }.empty)

            viewModel.search("")
            mainDispatcherRule.dispatcher.scheduler.runCurrent()
            assertEquals(5, viewModel.awaitState { (it.list as? ListState.Loaded)?.list?.rows?.size == 5 }.rows().size)
        }

    @Test
    fun `a search is never kept on the phone`() =
        runTest {
            signedIn(*office)
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.search("pam")
            typingPauses()
            viewModel.awaitState { (it.list as? ListState.Loaded)?.list?.rows?.size == 1 }

            assertEquals(
                5,
                graph.peopleRepository
                    .cached("vault-1", PeopleFilter.Everybody)
                    ?.value
                    ?.rows
                    ?.size,
            )
        }

    // US3: filters

    @Test
    fun `each filter shows its own people and the search stays`() =
        runTest {
            signedIn(*office)
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.selectFilter(PeopleFilter.Favourites)
            val favourites =
                viewModel.awaitState {
                    it.filter == PeopleFilter.Favourites && (it.list as? ListState.Loaded)?.list?.total == 2
                }
            assertEquals(listOf("Jim Halpert", "Pam Beesly"), favourites.names())
            // Only Everybody is split in runs.
            assertEquals(listOf(null), favourites.groups.map { it.header })

            viewModel.selectFilter(PeopleFilter.Partial)
            val partial = viewModel.awaitState { (it.list as? ListState.Loaded)?.list?.filter == PeopleFilter.Partial }
            assertEquals(listOf("Toby Flenderson"), partial.names())
            assertTrue(partial.rows().single().isPartial)

            viewModel.search("toby")
            typingPauses()
            viewModel.selectFilter(PeopleFilter.Everybody)
            val everybody = viewModel.awaitState { it.list is ListState.Loaded && it.filter == PeopleFilter.Everybody && it.empty != null }
            assertEquals("toby", everybody.query)
            assertEquals(EmptyState.NothingMatches, everybody.empty)
            assertEquals("toby", pageRequests().last().url.queryParameter("query"))
        }

    @Test
    fun `a filter seen before shows its copy at once`() =
        runTest {
            signedIn(*office)
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            viewModel.selectFilter(PeopleFilter.Favourites)
            viewModel.awaitState { (it.list as? ListState.Loaded)?.list?.filter == PeopleFilter.Favourites }
            monica.overrides["/api/v1/vaults/vault-1/contacts"] = {
                FakeMonica.delayed(FakeMonica.json("""{"data":[],"meta":{"total":0}}"""), 300)
            }

            viewModel.selectFilter(PeopleFilter.Everybody)

            val fromCopy = viewModel.uiState.value.list as ListState.Loaded
            assertEquals(PeopleFilter.Everybody, fromCopy.list.filter)
            assertEquals(5, fromCopy.list.rows.size)
        }

    @Test
    fun `an empty filter counts zero`() =
        runTest {
            signedIn(FakeMonica.Contact("dwight", "Dwight Schrute"))

            assertEquals(PeopleCounts(everybody = 1, favourites = 0, partial = 0), viewModel().awaitLoaded().counts)
        }

    // US4: offline

    @Test
    fun `offline, the copy shows with the time it was received and its counts`() =
        runTest {
            signedIn(*office)
            graph.now = 1_800_000_000_000
            viewModel().awaitLoaded()
            monica.overrides["/api/v1/vaults/vault-1/contacts"] = { FakeMonica.json("{}", code = 500) }
            graph.now = 1_800_000_600_000

            val state = viewModel().awaitState { (it.list as? ListState.Loaded)?.staleSince != null }

            assertEquals(1_800_000_000_000, (state.list as ListState.Loaded).staleSince)
            assertEquals(5, state.rows().size)
            assertEquals(5, state.counts.everybody)
            // The photo addresses are kept, so the photos kept with them show offline.
            assertTrue(state.rows().any { it.avatarUrl != null })
        }

    @Test
    fun `the copy shows at once and the answer replaces it`() =
        runTest {
            signedIn(*office)
            viewModel().awaitLoaded()
            monica.overrides["/api/v1/vaults/vault-1/contacts"] = {
                FakeMonica.delayed(
                    FakeMonica.json("""{"data":[{"id":"kevin","attributes":{"name":"Kevin Malone"}}],"meta":{"total":1}}"""),
                    300,
                )
            }
            val viewModel = viewModel()

            assertEquals(5, (viewModel.uiState.value.list as ListState.Loaded).list.rows.size)
            assertEquals(listOf("Kevin Malone"), viewModel.awaitState { it.counts.everybody == 1 }.names())
        }

    @Test
    fun `a search offline says it needs a connection, and clearing it shows the copy`() =
        runTest {
            signedIn(*office)
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.close()

            viewModel.search("pam")
            typingPauses()
            assertEquals(ListState.SearchNeedsConnection, viewModel.awaitState { it.list == ListState.SearchNeedsConnection }.list)

            viewModel.search("")
            mainDispatcherRule.dispatcher.scheduler.runCurrent()
            val copy = viewModel.awaitState { (it.list as? ListState.Loaded)?.staleSince != null }
            assertEquals(5, copy.rows().size)
        }

    @Test
    fun `a search refused for another reason shows the error`() =
        runTest {
            signedIn(*office)
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.overrides["/api/v1/vaults/vault-1/contacts"] = { FakeMonica.json("{}", code = 500) }

            viewModel.search("pam")
            typingPauses()

            assertEquals(ListState.Failed(AuthError.ServerError), viewModel.awaitState { it.list is ListState.Failed }.list)
        }

    @Test
    fun `a refresh reloads from the first page and says once when it fails`() =
        runTest {
            signedIn(*people(60).toTypedArray())
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            viewModel.visibleUntil(49)
            viewModel.awaitState { (it.list as? ListState.Loaded)?.list?.rows?.size == 60 }
            monica.overrides["/api/v1/vaults/vault-1/contacts"] = { FakeMonica.json("{}", code = 500) }

            viewModel.refresh()
            assertTrue(viewModel.uiState.value.refreshing)
            val failed = viewModel.awaitState { !it.refreshing }
            assertEquals(AuthError.ServerError, failed.refreshError)
            assertTrue((failed.list as ListState.Loaded).staleSince != null)
            viewModel.refreshErrorShown()
            assertNull(viewModel.uiState.value.refreshError)

            monica.overrides.clear()
            monica.contacts["vault-1"] = people(3)
            viewModel.refresh()
            val refreshed = viewModel.awaitState { !it.refreshing && (it.list as? ListState.Loaded)?.staleSince == null }
            assertNull(refreshed.refreshError)
            assertEquals(3, refreshed.rows().size)
            assertEquals(3, refreshed.counts.everybody)
        }

    // US5: the switcher

    @Test
    fun `the switcher lists the account's vaults`() =
        runTest {
            signedIn(*office)
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.openSwitcher()
            val open = viewModel.awaitState { it.vaults.isNotEmpty() }
            assertTrue(open.switcherOpen)
            assertEquals(listOf("Personal", "Family"), open.vaults.map { it.name })

            viewModel.closeSwitcher()
            assertFalse(viewModel.uiState.value.switcherOpen)
        }

    // A contact deleted on the way here (specs/014-contact-edit)

    @Test
    fun `the contact just deleted is said once, not again when the screen is created anew`() =
        runTest {
            signedIn()
            val saved = SavedStateHandle()
            val viewModel = viewModel(deletedName = "Chandler Bing", saved = saved)

            assertEquals("Chandler Bing", viewModel.uiState.value.deletedName)
            viewModel.deletedShown()
            assertNull(viewModel.uiState.value.deletedName)

            assertNull(viewModel(deletedName = "Chandler Bing", saved = saved).uiState.value.deletedName)
            assertNull(viewModel().uiState.value.deletedName)
        }
}
