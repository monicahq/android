/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.vault

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.FakeMonica
import com.monicahq.android.MainDispatcherRule
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.contact.Avatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VaultViewModelTest {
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

    private suspend fun signedIn() {
        graph.signIn(monica)
    }

    private var created = 0

    private fun viewModel(id: String = "vault-1"): VaultViewModel {
        val factory =
            viewModelFactory {
                initializer {
                    VaultViewModel(
                        id,
                        graph.vaultRepository,
                        graph.dashboardRepository,
                        graph.avatarRepository,
                        changes = graph.contactChanges,
                    )
                }
            }
        return ViewModelProvider.create(store, factory)["${created++}", VaultViewModel::class]
    }

    private suspend fun VaultViewModel.awaitState(predicate: (VaultUiState) -> Boolean): VaultUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    /** Everything answered: the vault and its four sections are no longer loading. */
    private suspend fun VaultViewModel.awaitSettled(): VaultUiState =
        awaitState { state -> state.vault != VaultState.Loading && state.sections.values.none { it == SectionState.Loading } }

    private fun VaultUiState.section(kind: SectionKind): SectionState = sections.getValue(kind)

    private fun VaultUiState.content(kind: SectionKind): SectionContent = (section(kind) as SectionState.Loaded).content

    private fun fillVault() {
        monica.addVaults("Personal", "Family")
        monica.lifeEvents["vault-1"] = listOf(FakeMonica.LifeEvent("e1", "Trip to London", listOf("Phoebe Buffay")))
        monica.occurrences["vault-1"] = listOf(FakeMonica.Occurrence("o1", "Call Joey", "2026-11-28", "overdue"))
        monica.contacts["vault-1"] =
            listOf(
                FakeMonica.Contact("c1", "Rachel Green", isFavourite = true, hasAvatar = true, lastConsultedAt = 1_800_000_000),
                FakeMonica.Contact("c2", "Nora Bing", lastConsultedAt = 1_799_000_000),
            )
        monica.avatars["c1"] = byteArrayOf(7)
    }

    private fun failSection(path: String) {
        monica.overrides["/api/v1/vaults/vault-1/$path"] = { FakeMonica.json("{}", code = 500) }
    }

    // US1: the sections

    @Test
    fun `the vault and its four sections load`() =
        runTest {
            fillVault()
            signedIn()

            val state = viewModel().awaitSettled()

            assertEquals("Personal", (state.vault as VaultState.Loaded).vault.name)
            assertEquals(1, state.content(SectionKind.Timeline).total)
            assertEquals("Call Joey", (state.content(SectionKind.Attention).rows.single() as AttentionDate).name)
            assertEquals(listOf("Rachel Green"), state.content(SectionKind.Favourites).rows.map { (it as PersonRow).name })
            assertEquals(listOf("Rachel Green", "Nora Bing"), state.content(SectionKind.Recent).rows.map { (it as PersonRow).name })
            assertNull(state.staleSince)
        }

    @Test
    fun `a contact changed from the app reloads the dashboard quietly`() =
        runTest {
            fillVault()
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitSettled()
            monica.contacts["vault-1"] = monica.contacts.getValue("vault-1").map { it.copy(isFavourite = true) }
            val favouriteRequests = { monica.requests.count { it.url.queryParameter("filter") == "favourites" } }

            // Another vault's change is not this dashboard's business; this vault's is.
            graph.contactChanges.changed("vault-2")
            graph.contactChanges.changed("vault-1")

            val state = viewModel.awaitState { (it.section(SectionKind.Favourites) as? SectionState.Loaded)?.content?.total == 2 }
            assertEquals(false, state.refreshing)
            assertEquals(2, favouriteRequests())
        }

    @Test
    fun `an empty vault loads four empty sections`() =
        runTest {
            monica.addVaults("Personal")
            signedIn()

            val state = viewModel().awaitSettled()

            assertEquals(listOf(0, 0, 0, 0), SectionKind.entries.map { state.content(it).total })
        }

    @Test
    fun `one section failing leaves the others, and can be tried again alone`() =
        runTest {
            fillVault()
            signedIn()
            failSection("reminder-occurrences")
            val viewModel = viewModel()

            val failed = viewModel.awaitSettled()
            assertEquals(SectionState.Failed(AuthError.ServerError), failed.section(SectionKind.Attention))
            assertEquals(1, failed.content(SectionKind.Timeline).total)
            // The first load's photo, asked for once the sections answered.
            viewModel.awaitState { it.avatars.isNotEmpty() }

            monica.overrides.clear()
            monica.requests.clear()
            viewModel.tryAgainSection(SectionKind.Attention)

            val state = viewModel.awaitState { it.section(SectionKind.Attention) is SectionState.Loaded }
            assertEquals(1, state.content(SectionKind.Attention).total)
            assertEquals(listOf("/api/v1/vaults/vault-1/reminder-occurrences"), monica.requests.map { it.url.encodedPath })
        }

    @Test
    fun `recently viewed is left out on an instance that cannot order by last view`() =
        runTest {
            fillVault()
            monica.supportsLastViewed = false
            signedIn()

            val state = viewModel().awaitSettled()

            assertEquals(SectionState.Unavailable, state.section(SectionKind.Recent))
            assertNull(state.staleSince)
        }

    @Test
    fun `a vault deleted on the web is not found`() =
        runTest {
            signedIn()

            assertEquals(VaultState.NotFound, viewModel("gone").awaitState { it.vault != VaultState.Loading }.vault)
        }

    @Test
    fun `a vault that cannot be loaded shows the error, and the whole screen can be tried again`() =
        runTest {
            fillVault()
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1"] = { FakeMonica.json("{}", code = 500) }
            val viewModel = viewModel()
            assertEquals(VaultState.Failed(AuthError.ServerError), viewModel.awaitSettled().vault)

            monica.overrides.clear()
            viewModel.tryAgain()

            assertEquals("Personal", ((viewModel.awaitSettled().vault) as VaultState.Loaded).vault.name)
        }

    @Test
    fun `an unexpected refusal of a section is a server error`() =
        runTest {
            fillVault()
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/life-events"] = { FakeMonica.json("""{"message":"No."}""", code = 422) }

            assertEquals(SectionState.Failed(AuthError.ServerError), viewModel().awaitSettled().section(SectionKind.Timeline))
        }

    @Test
    fun `the photos of the person rows are fetched once`() =
        runTest {
            fillVault()
            signedIn()
            val viewModel = viewModel()

            val state = viewModel.awaitState { it.avatars.isNotEmpty() }

            assertEquals(Avatar(byteArrayOf(7)), state.avatars[monica.avatarUrl("vault-1", "c1")])
            // Rachel is in two sections: one photo request.
            assertEquals(1, monica.requests.count { it.url.encodedPath.endsWith("/avatar") })
        }

    // US2: folding

    @Test
    fun `cards start unfolded and fold one at a time`() =
        runTest {
            fillVault()
            signedIn()
            val viewModel = viewModel()
            assertEquals(emptySet<SectionKind>(), viewModel.uiState.value.folded)

            viewModel.toggle(SectionKind.Timeline)
            viewModel.toggle(SectionKind.Favourites)
            assertEquals(setOf(SectionKind.Timeline, SectionKind.Favourites), viewModel.uiState.value.folded)

            viewModel.toggle(SectionKind.Timeline)
            assertEquals(setOf(SectionKind.Favourites), viewModel.uiState.value.folded)
        }

    @Test
    fun `folded cards stay folded through a refresh and a new try`() =
        runTest {
            fillVault()
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitSettled()
            viewModel.toggle(SectionKind.Recent)

            viewModel.refresh()
            viewModel.awaitState { !it.refreshing }
            viewModel.tryAgain()

            assertEquals(setOf(SectionKind.Recent), viewModel.awaitSettled().folded)
        }

    // US3: the switcher

    @Test
    fun `the switcher lists the vaults kept on the phone without asking the instance`() =
        runTest {
            fillVault()
            signedIn()
            graph.vaultRepository.vaults()
            val viewModel = viewModel()
            viewModel.awaitSettled()
            monica.requests.clear()

            viewModel.openSwitcher()

            val state = viewModel.awaitState { it.vaults.isNotEmpty() }
            assertTrue(state.switcherOpen)
            assertEquals(listOf("Personal", "Family"), state.vaults.map { it.name })
            assertTrue(monica.requestsTo("/api/v1/vaults").isEmpty())

            viewModel.closeSwitcher()
            assertFalse(viewModel.uiState.value.switcherOpen)
        }

    @Test
    fun `without a copy, the switcher asks the instance for the vaults`() =
        runTest {
            fillVault()
            signedIn()
            val viewModel = viewModel()

            viewModel.openSwitcher()

            assertEquals(listOf("Personal", "Family"), viewModel.awaitState { it.vaults.size == 2 }.vaults.map { it.name })
        }

    // US4: offline

    @Test
    fun `offline, the copy shows with the time it was received`() =
        runTest {
            fillVault()
            signedIn()
            graph.now = 1_800_000_000_000
            viewModel().awaitSettled()
            listOf("vaults/vault-1", "vaults/vault-1/life-events", "vaults/vault-1/reminder-occurrences", "vaults/vault-1/contacts")
                .forEach { monica.overrides["/api/v1/$it"] = { FakeMonica.json("{}", code = 500) } }
            graph.now = 1_800_000_600_000

            val state =
                viewModel().awaitState {
                    it.staleSince != null &&
                        it.sections.values.all { s -> (s as? SectionState.Loaded)?.staleSince != null }
                }

            assertEquals(1_800_000_000_000, state.staleSince)
            assertEquals("Personal", (state.vault as VaultState.Loaded).vault.name)
            assertEquals(1, state.content(SectionKind.Timeline).total)
            // The photo address is kept, so the photo kept with it shows offline.
            assertNotNull((state.content(SectionKind.Favourites).rows.single() as PersonRow).avatarUrl)
        }

    @Test
    fun `the copy shows at once and the answer replaces it`() =
        runTest {
            fillVault()
            signedIn()
            viewModel().awaitSettled()
            monica.lifeEvents["vault-1"] = listOf(FakeMonica.LifeEvent("e1", "Trip"), FakeMonica.LifeEvent("e2", "Party"))
            monica.overrides["/api/v1/vaults/vault-1/life-events"] = {
                FakeMonica.delayed(FakeMonica.json("""{"data":[],"meta":{"total":2}}"""), 300)
            }
            val viewModel = viewModel()

            val fromCopy = viewModel.awaitState { it.section(SectionKind.Timeline) is SectionState.Loaded }
            assertEquals(1, fromCopy.content(SectionKind.Timeline).total)

            assertEquals(
                2,
                viewModel
                    .awaitState {
                        (it.section(SectionKind.Timeline) as? SectionState.Loaded)?.content?.total == 2
                    }.content(SectionKind.Timeline)
                    .total,
            )
        }

    @Test
    fun `without a copy, a section that cannot be reached shows its error`() =
        runTest {
            fillVault()
            signedIn()
            failSection("contacts")

            val state = viewModel().awaitSettled()

            assertEquals(SectionState.Failed(AuthError.ServerError), state.section(SectionKind.Favourites))
            assertNull(state.staleSince)
        }

    @Test
    fun `a refresh reloads every section and says once when it fails`() =
        runTest {
            fillVault()
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitSettled()
            failSection("life-events")

            viewModel.refresh()
            assertTrue(viewModel.uiState.value.refreshing)
            val failed = viewModel.awaitState { !it.refreshing }

            assertEquals(AuthError.ServerError, failed.refreshError)
            // The content stays, marked as not up to date.
            assertEquals(1, failed.content(SectionKind.Timeline).total)
            assertTrue(failed.staleSince != null)
            viewModel.refreshErrorShown()
            assertNull(viewModel.uiState.value.refreshError)

            monica.overrides.clear()
            monica.lifeEvents["vault-1"] = emptyList()
            viewModel.refresh()
            val refreshed = viewModel.awaitState { !it.refreshing && it.staleSince == null }
            assertNull(refreshed.refreshError)
            assertEquals(0, refreshed.content(SectionKind.Timeline).total)
        }

    @Test
    fun `the sections leave the phone when the session ends`() =
        runTest {
            fillVault()
            signedIn()
            viewModel().awaitSettled()
            assertEquals(4, graph.offlineCopy.sectionCount)

            graph.sessionManager.logOut()

            assertEquals(0, graph.offlineCopy.sectionCount)
            assertNull(graph.dashboardRepository.cachedSection("vault-1", SectionKind.Timeline))
        }
}
