/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.FakeMonica
import com.monicahq.android.MainDispatcherRule
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.contact.PeopleFilter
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

class SearchViewModelTest {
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

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()): SearchViewModel {
        val factory = viewModelFactory { initializer { SearchViewModel("vault-1", graph.searchRepository, handle) } }
        return ViewModelProvider.create(store, factory)["${created++}", SearchViewModel::class]
    }

    private suspend fun SearchViewModel.awaitState(predicate: (SearchUiState) -> Boolean): SearchUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    private suspend fun SearchViewModel.awaitFound(): SearchResults =
        (awaitState { it.results is ResultsState.Found }.results as ResultsState.Found).results

    private fun SearchUiState.names(): List<String> = (results as ResultsState.Found).results.people.map { it.name }

    /** Moves the search's wait on, which runs on the test dispatcher's clock. */
    private fun typingPauses() {
        mainDispatcherRule.dispatcher.scheduler.advanceTimeBy(SearchViewModel.SEARCH_DELAY_MILLIS + 1)
    }

    private fun runCurrent() = mainDispatcherRule.dispatcher.scheduler.runCurrent()

    private fun searchRequests() = monica.requests.filter { it.url.encodedPath.endsWith("/search") }

    private val dwight = FakeMonica.Searchable("dwight", "Dwight Schrute", values = listOf("Employer" to "Schrute Farms"))
    private val pam = FakeMonica.Searchable("pam", "Pam Beesly")

    private suspend fun signedIn(vararg work: FakeMonica.Searchable) {
        graph.signIn(monica)
        monica.addVaults("Work", "Family")
        monica.searchable["vault-1"] = work.toList()
        monica.requests.clear()
    }

    private fun people(count: Int): Array<FakeMonica.Searchable> =
        (1..count).map { FakeMonica.Searchable("c${"%03d".format(it)}", "Person ${"%03d".format(it)}") }.toTypedArray()

    // US1

    @Test
    fun `it opens with nothing searched, in this vault`() =
        runTest {
            signedIn(dwight)
            val viewModel = viewModel()
            runCurrent()

            assertEquals(SearchUiState(), viewModel.uiState.value)
            assertTrue(searchRequests().isEmpty())
        }

    @Test
    fun `a search waits for typing to pause, and asks once`() =
        runTest {
            signedIn(dwight)
            val viewModel = viewModel()

            viewModel.type("fa")
            viewModel.type("farm")
            viewModel.type("farms")
            runCurrent()
            assertTrue(searchRequests().isEmpty())
            typingPauses()

            val state = viewModel.awaitState { it.results is ResultsState.Found }
            assertEquals(listOf("Dwight Schrute"), state.names())
            assertEquals(listOf("farms"), state.words)
            assertEquals("farms", state.searched)
            assertEquals(1, searchRequests().size)
            assertEquals("farms", searchRequests().single().url.queryParameter("query"))
        }

    @Test
    fun `a text too short is not sent`() =
        runTest {
            signedIn(dwight)
            val viewModel = viewModel()

            viewModel.type("d!")
            runCurrent()

            assertEquals(ResultsState.TooShort, viewModel.awaitState { it.results == ResultsState.TooShort }.results)
            typingPauses()
            assertTrue(searchRequests().isEmpty())
        }

    @Test
    fun `an older answer never replaces a newer one`() =
        runTest {
            signedIn(dwight, pam)
            val viewModel = viewModel()
            monica.overrides["/api/v1/vaults/vault-1/search"] = { request ->
                val query = request.url.queryParameter("query")
                val answer =
                    """{"data":[{"group":"people","total":1,"next_page":null,"results":[
                    {"type":"contact","id":"$query","name":"$query","vault":{"id":"vault-1","name":"Work"}}]}]}"""
                FakeMonica.delayed(FakeMonica.json(answer), if (query == "slow") 1_000 else 0)
            }

            viewModel.type("slow")
            typingPauses()
            withContext(Dispatchers.Default) { withTimeout(5_000) { while (searchRequests().isEmpty()) kotlinx.coroutines.delay(10) } }
            viewModel.type("fast")
            typingPauses()

            assertEquals(listOf("fast"), viewModel.awaitState { it.results is ResultsState.Found }.names())
            Thread.sleep(1_200)
            runCurrent()
            assertEquals(listOf("fast"), viewModel.uiState.value.names())
        }

    @Test
    fun `the search key asks at once`() =
        runTest {
            signedIn(dwight)
            val viewModel = viewModel()

            viewModel.type("dwight")
            viewModel.submit()
            runCurrent()

            assertEquals(listOf("Dwight Schrute"), viewModel.awaitState { it.results is ResultsState.Found }.names())
        }

    @Test
    fun `clearing the field brings back nothing searched at once`() =
        runTest {
            signedIn(dwight)
            val viewModel = viewModel()
            viewModel.type("dwight")
            typingPauses()
            viewModel.awaitFound()

            viewModel.type("")
            runCurrent()

            val state = viewModel.awaitState { it.results == ResultsState.Idle }
            assertEquals(emptyList<String>(), state.words)
        }

    @Test
    fun `nobody found is an empty list`() =
        runTest {
            signedIn(dwight)
            val viewModel = viewModel()

            viewModel.type("zzzz")
            typingPauses()

            assertEquals(SearchResults(emptyList(), 0, null), viewModel.awaitFound())
        }

    @Test
    fun `the next page loads near the end, once, and a failed page can be asked again`() =
        runTest {
            signedIn(*people(30))
            val viewModel = viewModel()
            viewModel.type("person")
            typingPauses()
            viewModel.awaitFound()

            monica.overrides["/api/v1/vaults/vault-1/search"] = { FakeMonica.json("{}", code = 500) }
            viewModel.visibleUntil(5)
            assertFalse(viewModel.uiState.value.loadingMore)
            viewModel.visibleUntil(20)
            viewModel.visibleUntil(21)
            assertTrue(viewModel.uiState.value.loadingMore)

            assertEquals(AuthError.ServerError, viewModel.awaitState { it.loadMoreError != null }.loadMoreError)
            assertEquals(2, searchRequests().size)
            // While the failure shows, scrolling does not ask again.
            viewModel.visibleUntil(24)
            assertEquals(2, searchRequests().size)

            monica.overrides.clear()
            viewModel.tryAgainLoadMore()

            val state = viewModel.awaitState { (it.results as? ResultsState.Found)?.results?.people?.size == 30 }
            assertNull(state.loadMoreError)
            assertFalse(state.loadingMore)
        }

    @Test
    fun `the text and scope are kept, and searched again when the screen comes back`() =
        runTest {
            signedIn(dwight)
            val handle = SavedStateHandle()
            viewModel(handle).apply {
                type("farms")
                chooseScope(SearchScope.Account)
            }
            assertEquals("farms", handle.get<String>("query"))

            val restored = viewModel(SavedStateHandle(mapOf("query" to "farms", "scope" to SearchScope.Account.name)))
            runCurrent()

            val state = restored.awaitState { it.results is ResultsState.Found }
            assertEquals("farms", state.query)
            assertEquals(SearchScope.Account, state.scope)
            assertEquals(listOf("Dwight Schrute"), state.names())
        }

    // US2

    private suspend fun keptThenOffline() {
        monica.contacts["vault-1"] = listOf(FakeMonica.Contact("pam", "Pam Beesly"), FakeMonica.Contact("dwight", "Dwight Schrute"))
        graph.vaultRepository.vaults()
        graph.now = 1_800_000_000_000
        graph.peopleRepository.page("vault-1", PeopleFilter.Everybody, "", 1, null)
        monica.close()
    }

    @Test
    fun `offline, the kept people are found and say since when`() =
        runTest {
            signedIn()
            keptThenOffline()
            val viewModel = viewModel()

            viewModel.type("pam")
            typingPauses()

            val results = viewModel.awaitFound()
            assertEquals(listOf("Pam Beesly"), results.people.map { it.name })
            assertEquals(1_800_000_000_000, results.offlineSince)
        }

    @Test
    fun `offline with nothing kept, searching needs a connection and the text stays`() =
        runTest {
            signedIn()
            monica.close()
            val viewModel = viewModel()

            viewModel.type("pam")
            typingPauses()

            val state = viewModel.awaitState { it.results == ResultsState.NeedsConnection }
            assertEquals("pam", state.query)
        }

    @Test
    fun `a search engine down, or another error, says so`() =
        runTest {
            signedIn(pam)
            monica.searchUnavailable = true
            val viewModel = viewModel()

            viewModel.type("pam")
            typingPauses()
            viewModel.awaitState { it.results == ResultsState.Unavailable }

            monica.searchUnavailable = false
            monica.overrides["/api/v1/vaults/vault-1/search"] = { FakeMonica.json("{}", code = 500) }
            viewModel.tryAgain()
            runCurrent()
            viewModel.awaitState { it.results == ResultsState.Failed(AuthError.ServerError) }

            monica.overrides.clear()
            viewModel.tryAgain()
            runCurrent()
            assertEquals(listOf("Pam Beesly"), viewModel.awaitState { it.results is ResultsState.Found }.names())
        }

    @Test
    fun `offline results do not load more`() =
        runTest {
            signedIn()
            keptThenOffline()
            val viewModel = viewModel()
            viewModel.type("pam")
            typingPauses()
            viewModel.awaitFound()

            viewModel.visibleUntil(0)

            assertFalse(viewModel.uiState.value.loadingMore)
        }

    // US3

    @Test
    fun `choosing every vault searches the same text again at once`() =
        runTest {
            signedIn(dwight)
            monica.searchable["vault-2"] = listOf(FakeMonica.Searchable("zoe", "Zoé Martin"))
            val viewModel = viewModel()
            // The fake does not ignore accents as the instance does.
            viewModel.type("zo")
            typingPauses()
            assertEquals(emptyList<PersonFound>(), viewModel.awaitFound().people)

            viewModel.chooseScope(SearchScope.Account)
            runCurrent()

            val state = viewModel.awaitState { (it.results as? ResultsState.Found)?.results?.people?.isNotEmpty() == true }
            assertEquals(SearchScope.Account, state.scope)
            assertEquals(listOf("Zoé Martin"), state.names())
            assertEquals("account", searchRequests().last().url.queryParameter("scope"))
        }

    @Test
    fun `choosing a scope with nothing typed sends nothing`() =
        runTest {
            signedIn(dwight)
            val viewModel = viewModel()

            viewModel.chooseScope(SearchScope.Account)
            viewModel.type("d")
            viewModel.chooseScope(SearchScope.Vault)
            runCurrent()
            typingPauses()

            assertTrue(searchRequests().isEmpty())
            assertEquals(ResultsState.TooShort, viewModel.uiState.value.results)
        }
}
