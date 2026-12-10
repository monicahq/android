/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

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

class LogsViewModelTest {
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

    private fun viewModel(): LogsViewModel {
        val factory = viewModelFactory { initializer { LogsViewModel(graph.accountLogsRepository) } }
        return ViewModelProvider.create(store, factory)["${created++}", LogsViewModel::class]
    }

    private suspend fun LogsViewModel.awaitState(predicate: (LogsUiState) -> Boolean): LogsUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    /** Both lists answered by the instance. */
    private suspend fun LogsViewModel.awaitLoaded(): LogsUiState =
        awaitState { state ->
            listOf(state.activity, state.emails).all { it is ListState.Loaded && it.staleSince == null }
        }

    private fun LogsUiState.entries(): List<String> = (activity as ListState.Loaded).page.items.map { it.id }

    private fun LogsUiState.emailIds(): List<String> = (emails as ListState.Loaded).page.items.map { it.id }

    private suspend fun signedIn(
        logs: Int = 3,
        emails: Int = 3,
    ) {
        graph.signIn(monica)
        monica.logs += (logs downTo 1).map { LogsJson.log("$it") }
        monica.emailsSent += (emails downTo 1).map { LogsJson.email("$it") }
        (1..emails).forEach { monica.emailCopies["$it"] = LogsJson.emailWithBody("$it", "<p>Email $it</p>") }
    }

    private fun failing(path: String) {
        monica.overrides[path] = { FakeMonica.json("{}", code = 500) }
    }

    private fun logRequests() = monica.requestsTo("/api/v1/logs")

    // US1: the activity

    @Test
    fun `it starts loading, then shows the activity newest first`() =
        runTest {
            signedIn()
            val viewModel = viewModel()

            assertEquals(ListState.Loading, viewModel.uiState.value.activity)
            val state = viewModel.awaitLoaded()

            assertEquals(listOf("3", "2", "1"), state.entries())
            assertNull(state.staleSince)
        }

    @Test
    fun `an account where nothing happened shows an empty activity`() =
        runTest {
            signedIn(logs = 0)

            val state = viewModel().awaitLoaded()

            assertEquals(emptyList<String>(), state.entries())
        }

    @Test
    fun `without a copy, a failure shows the error, and Try again loads`() =
        runTest {
            signedIn()
            failing("/api/v1/logs")
            val viewModel = viewModel()

            assertEquals(ListState.Failed(AuthError.ServerError), viewModel.awaitState { it.activity is ListState.Failed }.activity)

            monica.overrides.clear()
            viewModel.tryAgain()

            assertEquals(listOf("3", "2", "1"), viewModel.awaitLoaded().entries())
        }

    @Test
    fun `older entries load near the end of the list, until the first one`() =
        runTest {
            signedIn(logs = 30)
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.visibleUntil(5)
            assertEquals(1, logRequests().size)

            viewModel.visibleUntil(24)
            val all = viewModel.awaitState { (it.activity as? ListState.Loaded)?.page?.items?.size == 30 }

            assertFalse(all.loadingMore)
            assertNull((all.activity as ListState.Loaded).page.nextPage)
            viewModel.visibleUntil(29)
            assertEquals(2, logRequests().size)
        }

    @Test
    fun `a failed next page keeps the list and says so, and Try again loads it`() =
        runTest {
            signedIn(logs = 30)
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.overrides["/api/v1/logs"] = { FakeMonica.json("{}", code = 500) }

            viewModel.visibleUntil(24)
            val failed = viewModel.awaitState { it.loadMoreError != null }

            assertEquals(AuthError.ServerError, failed.loadMoreError)
            assertEquals(25, failed.entries().size)
            // Failing, scrolling asks nothing more: only Try again does.
            viewModel.visibleUntil(24)
            assertEquals(2, logRequests().size)

            monica.overrides.clear()
            viewModel.tryAgainLoadMore()
            assertEquals(30, viewModel.awaitState { (it.activity as? ListState.Loaded)?.page?.items?.size == 30 }.entries().size)
        }

    @Test
    fun `a refresh loads the newest entries again, and a failed one is said once`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.logs.add(0, LogsJson.log("4"))

            viewModel.refresh()
            val refreshed = viewModel.awaitState { !it.refreshing && it.entries().size == 4 }
            assertEquals("4", refreshed.entries().first())

            failing("/api/v1/logs")
            viewModel.refresh()
            val failed = viewModel.awaitState { !it.refreshing && it.refreshError != null }
            assertEquals(4, failed.entries().size)
            viewModel.refreshErrorShown()
            assertNull(viewModel.uiState.value.refreshError)
        }

    // US2: the emails sent

    @Test
    fun `the latest five emails load with the activity, with Browse all when there are more`() =
        runTest {
            signedIn(emails = 7)

            val state = viewModel().awaitLoaded()

            assertEquals(listOf("7", "6", "5", "4", "3"), state.emailIds())
            assertTrue(state.showBrowseAll)
        }

    @Test
    fun `the emails fail on their own, the activity stays`() =
        runTest {
            signedIn()
            failing("/api/v1/emails-sent")

            val state = viewModel().awaitState { it.emails is ListState.Failed && it.activity is ListState.Loaded }

            assertEquals(listOf("3", "2", "1"), state.entries())
            assertFalse(state.showBrowseAll)
        }

    @Test
    fun `an email opens with its copy and closes on a second tap`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.toggleEmail("2")
            assertEquals(EmailCopyState.Loading, viewModel.uiState.value.openEmails["2"])
            val open = viewModel.awaitState { it.openEmails["2"] is EmailCopyState.Shown }
            assertEquals(EmailCopyState.Shown("<p>Email 2</p>"), open.openEmails["2"])

            viewModel.toggleEmail("2")
            assertTrue(
                viewModel.uiState.value.openEmails
                    .isEmpty(),
            )
        }

    @Test
    fun `an email that fails says why, and Try again asks again`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            failing("/api/v1/emails-sent/2")

            viewModel.toggleEmail("2")
            assertEquals(
                EmailCopyState.Failed(AuthError.ServerError),
                viewModel.awaitState { it.openEmails["2"] is EmailCopyState.Failed }.openEmails["2"],
            )

            monica.overrides.clear()
            viewModel.retryEmail("2")
            assertEquals(
                EmailCopyState.Shown("<p>Email 2</p>"),
                viewModel.awaitState { it.openEmails["2"] is EmailCopyState.Shown }.openEmails["2"],
            )
        }

    @Test
    fun `an email closed while loading stays closed`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.overrides["/api/v1/emails-sent/2"] = { FakeMonica.delayed(FakeMonica.json(LogsJson.emailWithBody("2", "Late")), 300) }

            viewModel.toggleEmail("2")
            viewModel.toggleEmail("2")
            withContext(Dispatchers.Default) { kotlinx.coroutines.delay(600) }

            assertTrue(
                viewModel.uiState.value.openEmails
                    .isEmpty(),
            )
        }

    @Test
    fun `an open email stays open after a refresh`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            viewModel.toggleEmail("1")
            viewModel.awaitState { it.openEmails["1"] is EmailCopyState.Shown }

            viewModel.refresh()

            assertTrue(viewModel.awaitState { !it.refreshing }.openEmails["1"] is EmailCopyState.Shown)
        }

    // US3: offline

    @Test
    fun `the copy shows at once and the instance's answer replaces it`() =
        runTest {
            signedIn()
            viewModel().awaitLoaded()
            monica.logs.add(0, LogsJson.log("4"))
            monica.overrides["/api/v1/logs"] = {
                FakeMonica.delayed(FakeMonica.json("""{"data":[${monica.logs.joinToString(",")}],"meta":{"total":4}}"""), 300)
            }
            val viewModel = viewModel()

            assertEquals(3, viewModel.awaitState { it.activity is ListState.Loaded }.entries().size)
            assertEquals(4, viewModel.awaitState { (it.activity as? ListState.Loaded)?.page?.items?.size == 4 }.entries().size)
        }

    @Test
    fun `offline, both copies show with their date and nothing more is asked`() =
        runTest {
            signedIn(logs = 30)
            graph.now = 1_800_000_500_000
            viewModel().awaitLoaded()
            monica.close()
            monica.requests.clear()

            val viewModel = viewModel()
            val state = viewModel.awaitState { it.activity.isStale() && it.emails.isStale() }
            viewModel.visibleUntil(24)

            assertEquals(1_800_000_500_000, state.staleSince)
            assertTrue(state.moreNeedsConnection)
            assertEquals(25, state.entries().size)
            assertFalse(viewModel.uiState.value.loadingMore)
        }

    @Test
    fun `offline, an email read before opens from the copy, another needs a connection`() =
        runTest {
            signedIn()
            val online = viewModel()
            online.awaitLoaded()
            online.toggleEmail("1")
            online.awaitState { it.openEmails["1"] is EmailCopyState.Shown }
            monica.close()

            val viewModel = viewModel()
            viewModel.awaitState { it.activity.isStale() }
            viewModel.toggleEmail("1")
            viewModel.toggleEmail("2")
            val state = viewModel.awaitState { it.openEmails.values.none { open -> open == EmailCopyState.Loading } }

            assertEquals(EmailCopyState.Shown("<p>Email 1</p>"), state.openEmails["1"])
            assertEquals(EmailCopyState.NeedsConnection, state.openEmails["2"])
        }

    @Test
    fun `never loaded online, offline shows the connection error`() =
        runTest {
            signedIn()
            monica.close()

            val state = viewModel().awaitState { it.activity is ListState.Failed && it.emails is ListState.Failed }

            assertEquals(ListState.Failed(AuthError.Unreachable), state.activity)
            assertNull(state.staleSince)
        }

    private fun ListState<*>.isStale() = (this as? ListState.Loaded)?.staleSince != null
}
