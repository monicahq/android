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
import kotlinx.coroutines.delay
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

class EmailsSentViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val store = ViewModelStore()

    @After
    fun tearDown() {
        store.clear()
        monica.close()
    }

    private var created = 0

    private fun viewModel(): EmailsSentViewModel {
        val factory = viewModelFactory { initializer { EmailsSentViewModel(graph.accountLogsRepository) } }
        return ViewModelProvider.create(store, factory)["${created++}", EmailsSentViewModel::class]
    }

    private suspend fun EmailsSentViewModel.awaitState(predicate: (EmailsSentUiState) -> Boolean): EmailsSentUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    private suspend fun EmailsSentViewModel.awaitLoaded(): EmailsSentUiState =
        awaitState { (it.list as? ListState.Loaded)?.staleSince == null && it.list is ListState.Loaded }

    private fun EmailsSentUiState.ids(): List<String> = (list as ListState.Loaded).page.items.map { it.id }

    private fun EmailsSentUiState.count(): Int? = (list as? ListState.Loaded)?.page?.items?.size

    private suspend fun signedIn(emails: Int = 3) {
        graph.signIn(monica)
        monica.emailsSent += (emails downTo 1).map { LogsJson.email("$it") }
        (1..emails).forEach { monica.emailCopies["$it"] = LogsJson.emailWithBody("$it", "<p>Email $it</p>") }
    }

    private fun emailRequests() = monica.requestsTo("/api/v1/emails-sent")

    @Test
    fun `it starts loading, then shows every email, most recent first`() =
        runTest {
            signedIn()
            val viewModel = viewModel()

            assertEquals(ListState.Loading, viewModel.uiState.value.list)
            assertEquals(listOf("3", "2", "1"), viewModel.awaitLoaded().ids())
        }

    @Test
    fun `an account that never had an email shows an empty list`() =
        runTest {
            signedIn(emails = 0)

            assertEquals(emptyList<String>(), viewModel().awaitLoaded().ids())
        }

    @Test
    fun `a failure without a copy shows the error, and Try again loads`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/emails-sent"] = { FakeMonica.json("{}", code = 500) }
            val viewModel = viewModel()

            assertEquals(ListState.Failed(AuthError.ServerError), viewModel.awaitState { it.list is ListState.Failed }.list)

            monica.overrides.clear()
            viewModel.tryAgain()
            assertEquals(3, viewModel.awaitLoaded().ids().size)
        }

    @Test
    fun `older emails load near the end, and a failed page keeps the list`() =
        runTest {
            signedIn(emails = 60)
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.visibleUntil(24)
            assertEquals(50, viewModel.awaitState { it.count() == 50 }.count())

            monica.overrides["/api/v1/emails-sent"] = { FakeMonica.json("{}", code = 500) }
            viewModel.visibleUntil(49)
            val failed = viewModel.awaitState { it.loadMoreError != null }
            assertEquals(50, failed.count())
            assertFalse(failed.loadingMore)

            monica.overrides.clear()
            viewModel.tryAgainLoadMore()
            val all = viewModel.awaitState { it.count() == 60 }
            assertNull((all.list as ListState.Loaded).page.nextPage)
            viewModel.visibleUntil(59)
            assertEquals(4, emailRequests().size)
        }

    @Test
    fun `a refresh loads the newest emails again`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.emailsSent.add(0, LogsJson.email("4"))

            viewModel.refresh()

            assertEquals("4", viewModel.awaitState { !it.refreshing && it.count() == 4 }.ids().first())
        }

    @Test
    fun `an email opens, closes, and one closed while loading stays closed`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.toggleEmail("3")
            assertEquals(
                EmailCopyState.Shown("<p>Email 3</p>"),
                viewModel.awaitState { it.openEmails["3"] is EmailCopyState.Shown }.openEmails["3"],
            )
            viewModel.toggleEmail("3")
            assertTrue(
                viewModel.uiState.value.openEmails
                    .isEmpty(),
            )

            monica.overrides["/api/v1/emails-sent/2"] = { FakeMonica.delayed(FakeMonica.json(LogsJson.emailWithBody("2", "Late")), 300) }
            viewModel.toggleEmail("2")
            viewModel.toggleEmail("2")
            withContext(Dispatchers.Default) { delay(600) }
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
            monica.overrides["/api/v1/emails-sent/1"] = { FakeMonica.json("{}", code = 500) }

            viewModel.toggleEmail("1")
            viewModel.awaitState { it.openEmails["1"] is EmailCopyState.Failed }
            monica.overrides.clear()
            viewModel.retryEmail("1")

            assertEquals(
                EmailCopyState.Shown("<p>Email 1</p>"),
                viewModel.awaitState { it.openEmails["1"] is EmailCopyState.Shown }.openEmails["1"],
            )
        }

    // US3: offline

    @Test
    fun `offline, the copy shows with its date, more needs a connection, and read emails still open`() =
        runTest {
            signedIn(emails = 30)
            graph.now = 1_800_000_000_000
            val online = viewModel()
            online.awaitLoaded()
            online.toggleEmail("30")
            online.awaitState { it.openEmails["30"] is EmailCopyState.Shown }
            monica.close()
            monica.requests.clear()

            val viewModel = viewModel()
            val stale = viewModel.awaitState { it.staleSince != null }
            viewModel.visibleUntil(24)
            viewModel.toggleEmail("30")
            viewModel.toggleEmail("29")
            val opened = viewModel.awaitState { it.openEmails.values.none { open -> open == EmailCopyState.Loading } }

            assertEquals(1_800_000_000_000, stale.staleSince)
            assertTrue(stale.moreNeedsConnection)
            assertEquals(25, stale.count())
            assertFalse(viewModel.uiState.value.loadingMore)
            assertEquals(EmailCopyState.Shown("<p>Email 30</p>"), opened.openEmails["30"])
            assertEquals(EmailCopyState.NeedsConnection, opened.openEmails["29"])
        }

    @Test
    fun `never loaded online, offline shows the connection error`() =
        runTest {
            signedIn()
            monica.close()

            assertEquals(ListState.Failed(AuthError.Unreachable), viewModel().awaitState { it.list is ListState.Failed }.list)
        }
}
