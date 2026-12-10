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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

class NoteViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val vault = "vault-1"

    private val store = ViewModelStore()

    @After
    fun tearDown() {
        store.clear()
        monica.close()
    }

    private var created = 0

    private fun viewModel(
        noteId: String = "n1",
        title: String = "Listed title",
        parsing: CoroutineDispatcher = Dispatchers.Default,
    ): NoteViewModel {
        val factory = viewModelFactory { initializer { NoteViewModel(vault, noteId, title, graph.knowledgeRepository, parsing) } }
        return ViewModelProvider.create(store, factory)["${created++}", NoteViewModel::class]
    }

    private suspend fun NoteViewModel.awaitState(predicate: (NoteUiState) -> Boolean): NoteUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    private suspend fun NoteViewModel.awaitAnswered(): NoteUiState =
        awaitState {
            (it.note as? NoteState.Loaded)?.let { loaded ->
                loaded.staleSince ==
                    null
            } ==
                true
        }

    private fun NoteUiState.loaded(): NoteState.Loaded = note as NoteState.Loaded

    private suspend fun signedIn(body: String? = "# Paint\n\n- [x] Book the painter") {
        graph.signIn(monica)
        monica.addVaults("Personal")
        monica.knowledgeNoteAnswers["$vault/n1"] = KnowledgeJson.noteWithBody("n1", "Kitchen", body, createdAt = 100, updatedAt = 200)
    }

    // US2: read a note

    @Test
    fun `the listed title shows at once, then the note with its blocks`() =
        runTest {
            signedIn()
            val viewModel = viewModel()

            assertEquals("Listed title", viewModel.uiState.value.title)

            val state = viewModel.awaitAnswered()
            assertEquals("Kitchen", state.title)
            assertEquals(KnowledgeNote("n1", "Kitchen", "Home", 200_000, "# Paint\n\n- [x] Book the painter"), state.loaded().note)
            assertEquals(
                listOf(
                    NoteBlock.Heading(1, NoteText("Paint")),
                    NoteBlock.ListItem(0, Marker.Task(done = true), NoteText("Book the painter")),
                ),
                state.loaded().blocks,
            )
        }

    @Test
    fun `an empty note has no block`() =
        runTest {
            signedIn(body = null)

            assertEquals(emptyList<NoteBlock>(), viewModel().awaitAnswered().loaded().blocks)
        }

    @Test
    fun `a note deleted on the web is not found`() =
        runTest {
            signedIn()

            assertEquals(NoteState.NotFound, viewModel(noteId = "gone").awaitState { it.note == NoteState.NotFound }.note)
        }

    @Test
    fun `without a copy, a note that cannot be loaded shows its error and can be tried again`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/$vault/knowledge/notes/n1"] = { FakeMonica.json("{}", code = 500) }
            val viewModel = viewModel()

            assertEquals(NoteState.Failed(AuthError.ServerError), viewModel.awaitState { it.note is NoteState.Failed }.note)

            monica.overrides.clear()
            viewModel.tryAgain()

            assertEquals("Kitchen", viewModel.awaitAnswered().title)
        }

    @Test
    fun `a note the instance refuses shows as a server error`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/$vault/knowledge/notes/n1"] =
                { FakeMonica.json("""{"message":"No.","errors":{}}""", code = 422) }

            assertEquals(NoteState.Failed(AuthError.ServerError), viewModel().awaitState { it.note is NoteState.Failed }.note)
        }

    @Test
    fun `without a session, nothing is loaded and a pull ends quietly`() =
        runTest {
            val viewModel = viewModel()

            viewModel.refresh()
            val state = viewModel.awaitState { !it.refreshing }

            assertEquals(NoteState.Loading, state.note)
            assertNull(state.refreshError)
        }

    @Test
    fun `a pull reads the note again, and a refusal keeps it and says why`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitAnswered()
            monica.knowledgeNoteAnswers["$vault/n1"] = KnowledgeJson.noteWithBody("n1", "Kitchen", "Sage green")

            viewModel.refresh()
            val refreshed = viewModel.awaitState { !it.refreshing && it.loaded().note.body == "Sage green" }
            assertEquals(listOf<NoteBlock>(NoteBlock.Paragraph(NoteText("Sage green"))), refreshed.loaded().blocks)

            monica.overrides["/api/v1/vaults/$vault/knowledge/notes/n1"] = { FakeMonica.json("{}", code = 500) }
            viewModel.refresh()
            val refused = viewModel.awaitState { !it.refreshing && it.refreshError != null }
            assertEquals(AuthError.ServerError, refused.refreshError)
            assertEquals("Sage green", refused.loaded().note.body)

            viewModel.refreshErrorShown()
            assertNull(viewModel.uiState.value.refreshError)
        }

    @Test
    fun `the text is turned into blocks on the parsing dispatcher`() =
        runTest {
            signedIn()
            val used = AtomicInteger()
            val parsing =
                object : CoroutineDispatcher() {
                    override fun dispatch(
                        context: CoroutineContext,
                        block: Runnable,
                    ) {
                        used.incrementAndGet()
                        Dispatchers.Default.dispatch(context, block)
                    }
                }

            viewModel(parsing = parsing).awaitAnswered()

            assertTrue(used.get() > 0)
        }

    // US3: offline

    @Test
    fun `offline, a note read before shows from the copy as not up to date`() =
        runTest {
            signedIn()
            viewModel().awaitAnswered()
            val readAt = graph.now
            graph.now += 60_000
            monica.close()

            val state = viewModel().awaitState { (it.note as? NoteState.Loaded)?.staleSince != null }

            assertEquals(readAt, state.loaded().staleSince)
            assertEquals("Kitchen", state.loaded().note.title)
        }

    @Test
    fun `offline, a note never read says a connection is needed`() =
        runTest {
            signedIn()
            monica.close()

            assertEquals(NoteState.Failed(AuthError.Unreachable), viewModel().awaitState { it.note is NoteState.Failed }.note)
        }

    @Test
    fun `online, a note changed on the web replaces the copy`() =
        runTest {
            signedIn()
            viewModel().awaitAnswered()
            monica.knowledgeNoteAnswers["$vault/n1"] = KnowledgeJson.noteWithBody("n1", "Kitchen", "Changed")

            val state = viewModel().awaitState { (it.note as? NoteState.Loaded)?.note?.body == "Changed" }

            assertNull(state.loaded().staleSince)
            assertEquals(
                "Changed",
                graph.knowledgeRepository
                    .cachedNote(vault, "n1")
                    ?.value
                    ?.body,
            )
        }
}
