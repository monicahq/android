/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.knowledge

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

class KnowledgeViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val vault = "vault-1"

    /** Holds the view models, cleared after each test so none keeps working once its test ended. */
    private val store = ViewModelStore()

    @After
    fun tearDown() {
        store.clear()
        monica.close()
    }

    private var created = 0

    private fun viewModel(id: String = vault): KnowledgeViewModel {
        val factory = viewModelFactory { initializer { KnowledgeViewModel(id, graph.vaultRepository, graph.knowledgeRepository) } }
        return ViewModelProvider.create(store, factory)["${created++}", KnowledgeViewModel::class]
    }

    private suspend fun KnowledgeViewModel.awaitState(predicate: (KnowledgeUiState) -> Boolean): KnowledgeUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    /** The contents answered by the instance, and the vault for the top bar. */
    private suspend fun KnowledgeViewModel.awaitLoaded(): KnowledgeUiState =
        awaitState { (it.contents as? ContentsState.Loaded)?.staleSince == null && it.contents is ContentsState.Loaded && it.vault != null }

    private fun KnowledgeUiState.loaded(): ContentsState.Loaded = contents as ContentsState.Loaded

    private suspend fun signedIn(folders: List<String> = home()) {
        graph.signIn(monica)
        monica.addVaults("Personal", "Family")
        monica.knowledgeFolders[vault] = folders
        monica.knowledgeNotes[vault] = listOf(KnowledgeJson.note("n1", "Kitchen", createdAt = 100, updatedAt = 200))
    }

    private fun home(vararg notes: Pair<String, String> = arrayOf("n1" to "Kitchen")) =
        listOf(
            KnowledgeJson.folder("f1", "Home", notes = notes.toList(), lists = listOf("l1" to "Books")),
            KnowledgeJson.folder("f2", "Travel"),
        )

    // US1: browse

    @Test
    fun `the vault's contents load, with the vault for the top bar`() =
        runTest {
            signedIn()

            val state = viewModel().awaitLoaded()

            assertEquals("Personal", state.vault?.name)
            val contents = state.loaded().contents
            assertEquals(listOf("Home", "Travel"), contents.folders.map { it.name })
            assertEquals(listOf(Document.ListDoc("l1", "Books"), Document.Note("n1", "Kitchen", 200_000)), contents.folders[0].documents)
            assertEquals(1, contents.noteCount)
            assertEquals(1, contents.listCount)
        }

    @Test
    fun `a vault with no folder loads empty, and empty folders are shown`() =
        runTest {
            signedIn(folders = emptyList())
            assertTrue(
                viewModel()
                    .awaitLoaded()
                    .loaded()
                    .contents.folders
                    .isEmpty(),
            )

            monica.knowledgeFolders[vault] = listOf(KnowledgeJson.folder("f2", "Travel"))
            // The empty copy shows first: wait for the answer.
            val folders =
                viewModel()
                    .awaitState {
                        (it.contents as? ContentsState.Loaded)?.contents?.folders?.isNotEmpty() == true
                    }.loaded()
                    .contents.folders
            assertEquals(listOf(FolderContents("f2", "Travel", emptyList())), folders)
        }

    @Test
    fun `a vault deleted on the web is not found`() =
        runTest {
            signedIn()

            assertEquals(ContentsState.VaultNotFound, viewModel("gone").awaitState { it.contents != ContentsState.Loading }.contents)
        }

    @Test
    fun `without a copy, contents that cannot be loaded show their error and can be tried again`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/$vault/knowledge/folders"] = { FakeMonica.json("{}", code = 500) }
            val viewModel = viewModel()

            assertEquals(ContentsState.Failed(AuthError.ServerError), viewModel.awaitState { it.contents is ContentsState.Failed }.contents)

            monica.overrides.clear()
            viewModel.tryAgain()

            assertEquals(
                2,
                viewModel
                    .awaitLoaded()
                    .loaded()
                    .contents.folders.size,
            )
        }

    @Test
    fun `contents the instance refuses show as a server error`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/$vault/knowledge/folders"] =
                { FakeMonica.json("""{"message":"No.","errors":{}}""", code = 422) }

            assertEquals(
                ContentsState.Failed(AuthError.ServerError),
                viewModel().awaitState { it.contents is ContentsState.Failed }.contents,
            )
        }

    @Test
    fun `without a session, nothing is loaded and a pull ends quietly`() =
        runTest {
            val viewModel = viewModel()

            viewModel.refresh()
            val state = viewModel.awaitState { !it.refreshing }

            assertEquals(ContentsState.Loading, state.contents)
            assertNull(state.refreshError)
        }

    @Test
    fun `a pull reads the contents again, without going back to loading`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.knowledgeFolders[vault] = listOf(KnowledgeJson.folder("f3", "Health"))

            viewModel.refresh()
            // Still the contents while it reloads.
            assertTrue(viewModel.uiState.value.contents is ContentsState.Loaded)
            val state =
                viewModel.awaitState {
                    !it.refreshing && it
                        .loaded()
                        .contents.folders
                        .singleOrNull()
                        ?.name == "Health"
                }

            assertNull(state.refreshError)
        }

    @Test
    fun `a pull the instance refuses keeps the contents and says why, once`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.overrides["/api/v1/vaults/$vault/knowledge/notes"] = { FakeMonica.json("{}", code = 500) }

            viewModel.refresh()
            val state = viewModel.awaitState { !it.refreshing && it.refreshError != null }

            assertEquals(AuthError.ServerError, state.refreshError)
            assertEquals(
                2,
                state
                    .loaded()
                    .contents.folders.size,
            )

            viewModel.refreshErrorShown()
            assertNull(viewModel.uiState.value.refreshError)
        }

    @Test
    fun `the switcher opens with the account's vaults and closes`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.openSwitcher()
            val open = viewModel.awaitState { it.switcherOpen && it.vaults.size == 2 }
            assertEquals(listOf("Personal", "Family"), open.vaults.map { it.name })

            viewModel.closeSwitcher()
            assertFalse(viewModel.uiState.value.switcherOpen)
        }

    @Test
    fun `shown again after a note was found deleted, the list no longer has it`() =
        runTest {
            signedIn(folders = home("n1" to "Kitchen", "n2" to "Garden"))
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            // The note screen met a 404: the repository took the note out of the copy.
            graph.knowledgeRepository.note(vault, "n2")

            viewModel.shown()

            val state = viewModel.awaitState { it.loaded().contents.noteIds == setOf("n1") }
            assertEquals(
                listOf("Books", "Kitchen"),
                state
                    .loaded()
                    .contents.folders[0]
                    .documents
                    .map { it.title },
            )
        }

    // US3: offline

    @Test
    fun `the copy shows at once, then the instance's answer`() =
        runTest {
            signedIn()
            viewModel().awaitLoaded()
            monica.overrides["/api/v1/vaults/$vault/knowledge/folders"] = {
                FakeMonica.delayed(FakeMonica.json(KnowledgeJson.list(listOf(KnowledgeJson.folder("f3", "Health")))), 300)
            }

            val viewModel = viewModel()
            val first = viewModel.awaitState { it.contents is ContentsState.Loaded }
            assertEquals(
                listOf("Home", "Travel"),
                first
                    .loaded()
                    .contents.folders
                    .map { it.name },
            )

            val answered =
                viewModel.awaitState {
                    (it.contents as? ContentsState.Loaded)
                        ?.contents
                        ?.folders
                        ?.singleOrNull()
                        ?.name ==
                        "Health"
                }
            assertNull(answered.loaded().staleSince)
        }

    @Test
    fun `offline, the copy shows as not up to date since it was received`() =
        runTest {
            signedIn()
            viewModel().awaitLoaded()
            val keptAt = graph.now
            graph.now += 60_000
            monica.close()

            val state = viewModel().awaitState { (it.contents as? ContentsState.Loaded)?.staleSince != null }

            assertEquals(keptAt, state.loaded().staleSince)
            assertEquals(
                2,
                state
                    .loaded()
                    .contents.folders.size,
            )
        }

    @Test
    fun `offline without a copy, the connection error shows`() =
        runTest {
            signedIn()
            monica.close()

            assertEquals(
                ContentsState.Failed(AuthError.Unreachable),
                viewModel().awaitState { it.contents is ContentsState.Failed }.contents,
            )
        }

    @Test
    fun `another vault's copy is never shown`() =
        runTest {
            signedIn()
            viewModel().awaitLoaded()
            monica.close()

            assertEquals(
                ContentsState.Failed(AuthError.Unreachable),
                viewModel("vault-2").awaitState { it.contents is ContentsState.Failed }.contents,
            )
        }
}
