/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.knowledge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.MonicaApplication
import com.monicahq.android.auth.AuthError
import com.monicahq.android.network.ApiResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the note screen shows (specs/020-knowledge-folders-notes/data-model.md, "UI state"). */
data class NoteUiState(
    /** The title the note was listed under, shown at once; then the note's own. */
    val title: String,
    val note: NoteState = NoteState.Loading,
    val refreshing: Boolean = false,
    /** A pull to refresh failed: said once, then cleared. */
    val refreshError: AuthError? = null,
)

sealed interface NoteState {
    data object Loading : NoteState

    data class Loaded(
        val note: KnowledgeNote,
        /** The note's text as blocks; empty for an empty note. */
        val blocks: List<NoteBlock>,
        /** Set when shown from the copy because the instance could not answer. */
        val staleSince: Long? = null,
    ) : NoteState

    /** No copy and no answer: offline, a note never read here needs a connection. */
    data class Failed(
        val error: AuthError,
    ) : NoteState

    /** Deleted on the web meanwhile. */
    data object NotFound : NoteState
}

/**
 * Drives the note screen: the copy at once when the note was read before, then the instance's
 * answer. The Markdown is turned into blocks on [parsing], never on the main thread (research R3).
 */
class NoteViewModel(
    private val vaultId: String,
    private val noteId: String,
    title: String,
    private val knowledge: KnowledgeRepository,
    private val parsing: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val state = MutableStateFlow(NoteUiState(title))
    val uiState: StateFlow<NoteUiState> = state.asStateFlow()

    private var loadJob: Job? = null

    init {
        load(pulled = false)
    }

    fun tryAgain() {
        state.update { it.copy(note = NoteState.Loading) }
        load(pulled = false)
    }

    fun refresh() {
        state.update { it.copy(refreshing = true, refreshError = null) }
        load(pulled = true)
    }

    fun refreshErrorShown() {
        state.update { it.copy(refreshError = null) }
    }

    private fun load(pulled: Boolean) {
        loadJob?.cancel()
        loadJob =
            viewModelScope.launch {
                val cached = knowledge.cachedNote(vaultId, noteId)
                if (cached != null && state.value.note !is NoteState.Loaded) show(cached.value, staleSince = null)
                val error =
                    when (val result = knowledge.note(vaultId, noteId)) {
                        is ApiResult.Success -> {
                            show(result.value, staleSince = null)
                            null
                        }

                        ApiResult.NotFound -> {
                            state.update { it.copy(note = NoteState.NotFound) }
                            null
                        }

                        // The app is leaving the signed-in screens.
                        ApiResult.SessionEnded, ApiResult.Discarded -> {
                            null
                        }

                        is ApiResult.Failed -> {
                            failed(result.error)
                        }

                        is ApiResult.Invalid -> {
                            failed(AuthError.ServerError)
                        }
                    }
                if (pulled) state.update { it.copy(refreshing = false, refreshError = error) }
            }
    }

    /** The copy stays on screen, marked as not up to date; without one, the error shows. */
    private suspend fun failed(error: AuthError): AuthError {
        val cached = knowledge.cachedNote(vaultId, noteId)
        if (cached != null) {
            show(cached.value, staleSince = cached.syncedAt)
        } else {
            state.update { it.copy(note = NoteState.Failed(error)) }
        }
        return error
    }

    private suspend fun show(
        note: KnowledgeNote,
        staleSince: Long?,
    ) {
        val shown = state.value.note as? NoteState.Loaded
        // The same text is not parsed twice.
        val blocks = if (shown != null && shown.note.body == note.body) shown.blocks else withContext(parsing) { noteBlocks(note.body) }
        state.update { it.copy(title = note.title, note = NoteState.Loaded(note, blocks, staleSince)) }
    }

    companion object {
        fun factory(
            vaultId: String,
            noteId: String,
            title: String,
        ) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MonicaApplication
                NoteViewModel(vaultId, noteId, title, app.knowledgeRepository)
            }
        }
    }
}
