/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import androidx.lifecycle.viewModelScope
import com.monicahq.android.FakeMonica
import com.monicahq.android.MainDispatcherRule
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.SessionState
import com.monicahq.android.auth.SignOutReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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

class AccountViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica()
    private val graph = TestGraph()

    /** Every view model made, stopped after the test: a refresh still running must not outlive it. */
    private val made = mutableListOf<AccountViewModel>()

    @After
    fun tearDown() {
        made.forEach { it.viewModelScope.cancel() }
        monica.close()
    }

    private fun accountViewModel() =
        AccountViewModel(graph.sessionManager, graph.profileRepository, graph.avatarRepository).also {
            made +=
                it
        }

    private suspend fun TestScope.viewModel(): AccountViewModel {
        graph.signIn(monica)
        return accountViewModel().also { viewModel ->
            backgroundScope.launch(mainDispatcherRule.dispatcher) { viewModel.uiState.collect {} }
        }
    }

    @Test
    fun `shows the person and the instance`() =
        runTest {
            val viewModel = viewModel()

            assertEquals("Jane Doe", viewModel.uiState.value.name)
            assertEquals("JD", viewModel.uiState.value.initials)
            assertEquals(monica.url, viewModel.uiState.value.instanceUrl)
        }

    @Test
    fun `the first state already shows the person`() =
        runTest {
            graph.signIn(monica)

            val viewModel = accountViewModel()

            assertEquals("Jane Doe", viewModel.uiState.value.name)
        }

    @Test
    fun `a name without letters has no initials`() =
        runTest {
            monica.overrides["/api/v1/me"] = { FakeMonica.json("""{"data":{"id":"7","attributes":{"first_name":"123","email":"123"}}}""") }
            val viewModel = viewModel()

            assertNull(viewModel.uiState.value.initials)
        }

    @Test
    fun `the menu opens and closes`() =
        runTest {
            val viewModel = viewModel()

            viewModel.openMenu()
            assertTrue(viewModel.uiState.value.menuOpen)

            viewModel.closeMenu()
            assertFalse(viewModel.uiState.value.menuOpen)
        }

    @Test
    fun `the instance settings take the menu's place`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openMenu()

            viewModel.openInstanceSettings()

            assertFalse(viewModel.uiState.value.menuOpen)
        }

    @Test
    fun `the screen on top is highlighted in the menu`() =
        runTest {
            val viewModel = viewModel()

            viewModel.setCurrent(SettingsEntry.Profile)
            assertEquals(SettingsEntry.Profile, viewModel.uiState.value.current)

            viewModel.setCurrent(null)
            assertNull(viewModel.uiState.value.current)
        }

    @Test
    fun `signing out closes the menu and asks first`() =
        runTest {
            val viewModel = viewModel()

            viewModel.openMenu()
            viewModel.askSignOut()
            assertTrue(viewModel.uiState.value.confirmSignOut)
            assertFalse(viewModel.uiState.value.menuOpen)

            viewModel.dismissSignOut()
            assertFalse(viewModel.uiState.value.confirmSignOut)
            assertTrue(graph.sessionManager.state.value is SessionState.SignedIn)
        }

    @Test
    fun `the instance is asked once who the person is now, and the menu follows`() =
        runTest {
            monica.person = monica.person.copy(firstName = "Janet", email = "janet@example.com")
            val viewModel = viewModel()

            val state =
                withContext(Dispatchers.Default) {
                    withTimeout(5_000) { viewModel.uiState.first { it.name == "Janet Doe" } }
                }
            assertEquals("janet@example.com", state.email)
            assertEquals("JD", state.initials)
            assertEquals(1, monica.requestsTo("/api/v1/me").count { it.method == "GET" } - 1)
        }

    @Test
    fun `the person's photo is fetched when they have one`() =
        runTest {
            monica.profileEndpoints = true
            monica.person = monica.person.copy(photo = byteArrayOf(4, 2))
            val viewModel = viewModel()

            val state =
                withContext(Dispatchers.Default) {
                    withTimeout(5_000) { viewModel.uiState.first { it.photo != null } }
                }
            assertTrue(state.photo?.bytes.contentEquals(byteArrayOf(4, 2)))

            graph.profileRepository.removePhoto()
            withContext(Dispatchers.Default) {
                withTimeout(5_000) { viewModel.uiState.first { it.photo == null } }
            }
        }

    @Test
    fun `offline, the menu says the person shown is not up to date`() =
        runTest {
            val viewModel = viewModel()
            withContext(Dispatchers.Default) {
                withTimeout(5_000) { graph.profileRepository.profile.first { it != null } }
            }
            monica.close()

            graph.profileRepository.refresh()

            val state =
                withContext(Dispatchers.Default) {
                    withTimeout(5_000) { viewModel.uiState.first { it.staleSince != null } }
                }
            assertEquals(graph.now, state.staleSince)
        }

    @Test
    fun `confirming signs out`() =
        runTest {
            val viewModel = viewModel()
            viewModel.askSignOut()

            viewModel.confirmSignOut()

            withContext(Dispatchers.Default) {
                withTimeout(5_000) { graph.sessionManager.state.first { it is SessionState.SignedOut } }
            }
            assertEquals(SessionState.SignedOut(SignOutReason.LoggedOut), graph.sessionManager.state.value)
            assertFalse(viewModel.uiState.value.confirmSignOut)
        }

    @Test
    fun `an ended session forgets the open menu and dialog`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openMenu()
            viewModel.askSignOut()
            viewModel.openMenu()

            graph.sessionManager.logOut()
            withContext(Dispatchers.Default) {
                withTimeout(5_000) { graph.sessionManager.state.first { it is SessionState.SignedOut } }
            }
            graph.signIn(monica)

            val state =
                withContext(Dispatchers.Default) {
                    withTimeout(5_000) {
                        viewModel.uiState.first {
                            it.name == "Jane Doe" &&
                                !it.menuOpen
                        }
                    }
                }
            assertFalse(state.confirmSignOut)
        }
}
