/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.MonicaApplication
import com.monicahq.android.auth.AuthError
import com.monicahq.android.contact.LOAD_MORE_THRESHOLD
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the search screen shows (specs/008-contact-search/data-model.md, "UI state"). */
data class SearchUiState(
    /** The text as typed; the instance gets it trimmed, once typing pauses. */
    val query: String = "",
    val scope: SearchScope = SearchScope.Vault,
    val results: ResultsState = ResultsState.Idle,
    val loadingMore: Boolean = false,
    /** The next page failed: a "Try again" row ends the list. */
    val loadMoreError: AuthError? = null,
    /** The words the shown results answer, to highlight. */
    val words: List<String> = emptyList(),
    /** The text the shown results answer, for the count line and empty message. */
    val searched: String = "",
)

sealed interface ResultsState {
    /** "Nothing searched yet". */
    data object Idle : ResultsState

    /** Fewer than two letters or digits: nothing is asked (FR-004). */
    data object TooShort : ResultsState

    data object Searching : ResultsState

    /** The people found; none is "Nothing matches". Offline when `offlineSince` is set. */
    data class Found(
        val results: SearchResults,
    ) : ResultsState

    /** Offline with nothing kept to search (FR-015b). */
    data object NeedsConnection : ResultsState

    /** The instance's search engine is down (FR-016). */
    data object Unavailable : ResultsState

    data class Failed(
        val error: AuthError,
    ) : ResultsState
}

/**
 * The search of one vault. The text and scope are kept in [handle], so they survive the system
 * stopping the app (research R7). A search waits for a pause in typing, unless asked at once (the
 * keyboard's search key, a scope, Try again), and only the latest answer is shown (research R2).
 */
@OptIn(FlowPreview::class)
class SearchViewModel(
    private val vaultId: String,
    private val repository: SearchRepository,
    private val handle: SavedStateHandle,
    private val searchDelayMillis: Long = SEARCH_DELAY_MILLIS,
) : ViewModel() {
    private val state =
        MutableStateFlow(
            SearchUiState(
                query = handle[QUERY] ?: "",
                scope =
                    handle.get<String>(SCOPE)?.let { saved -> SearchScope.entries.firstOrNull { it.name == saved } } ?: SearchScope.Vault,
            ),
        )
    val uiState: StateFlow<SearchUiState> = state.asStateFlow()

    /** One search to run: a new [attempt] asks again for the same text and scope. */
    private data class Ask(
        val text: String,
        val scope: SearchScope,
        val atOnce: Boolean,
        val attempt: Int = 0,
    )

    // A text kept from before the app was stopped is searched again at once.
    private val asks = MutableStateFlow(Ask(state.value.query.trim(), state.value.scope, atOnce = true))
    private var moreJob: Job? = null

    init {
        viewModelScope.launch {
            asks
                .debounce { if (it.atOnce || !isLongEnough(it.text)) 0 else searchDelayMillis }
                .distinctUntilChanged()
                .collectLatest { run(it) }
        }
    }

    fun type(text: String) {
        val capped = text.take(SEARCH_MAX_LENGTH)
        handle[QUERY] = capped
        state.update { it.copy(query = capped) }
        asks.update { Ask(capped.trim(), it.scope, atOnce = false, attempt = it.attempt) }
    }

    /** The keyboard's search key: no need to wait for the pause. */
    fun submit() = askAtOnce()

    fun chooseScope(scope: SearchScope) {
        if (scope == state.value.scope) return
        handle[SCOPE] = scope.name
        state.update { it.copy(scope = scope) }
        askAtOnce()
    }

    fun tryAgain() = askAtOnce()

    /** Row [index] is on screen: the next page loads when it is one of the last ones. */
    fun visibleUntil(index: Int) {
        val current = state.value
        val results = (current.results as? ResultsState.Found)?.results ?: return
        if (current.loadingMore || current.loadMoreError != null || results.nextPage == null) return
        if (index >= results.people.size - LOAD_MORE_THRESHOLD) loadMore()
    }

    fun tryAgainLoadMore() {
        state.update { it.copy(loadMoreError = null) }
        loadMore()
    }

    private fun askAtOnce() {
        val current = state.value
        asks.update { Ask(current.query.trim(), current.scope, atOnce = true, attempt = it.attempt + 1) }
    }

    private suspend fun run(ask: Ask) {
        moreJob?.cancel()
        state.update { it.copy(loadingMore = false, loadMoreError = null) }
        when {
            ask.text.isEmpty() -> state.update { it.copy(results = ResultsState.Idle, words = emptyList(), searched = "") }
            !isLongEnough(ask.text) -> state.update { it.copy(results = ResultsState.TooShort, words = emptyList(), searched = "") }
            else -> search(ask)
        }
    }

    private suspend fun search(ask: Ask) {
        state.update { it.copy(results = ResultsState.Searching) }
        val shown =
            when (val outcome = repository.search(vaultId, ask.text, ask.scope, page = 1, loaded = null)) {
                is SearchOutcome.Found -> ResultsState.Found(outcome.results)

                SearchOutcome.NeedsConnection -> ResultsState.NeedsConnection

                SearchOutcome.Unavailable -> ResultsState.Unavailable

                SearchOutcome.TooShort -> ResultsState.TooShort

                is SearchOutcome.Failed -> ResultsState.Failed(outcome.error)

                // The session ended: the app leaves for the welcome screen.
                SearchOutcome.Discarded -> return
            }
        state.update { it.copy(results = shown, words = words(ask.text), searched = ask.text) }
    }

    private fun loadMore() {
        val current = state.value
        val results = (current.results as? ResultsState.Found)?.results ?: return
        val page = results.nextPage ?: return
        state.update { it.copy(loadingMore = true) }
        moreJob =
            viewModelScope.launch {
                val outcome = repository.search(vaultId, current.searched, current.scope, page, results)
                state.update {
                    when (outcome) {
                        is SearchOutcome.Found -> it.copy(results = ResultsState.Found(outcome.results), loadingMore = false)
                        is SearchOutcome.Failed -> it.copy(loadingMore = false, loadMoreError = outcome.error)
                        SearchOutcome.Unavailable -> it.copy(loadingMore = false, loadMoreError = AuthError.Unavailable)
                        SearchOutcome.NeedsConnection -> it.copy(loadingMore = false, loadMoreError = AuthError.Unreachable)
                        SearchOutcome.TooShort -> it.copy(loadingMore = false, loadMoreError = AuthError.ServerError)
                        SearchOutcome.Discarded -> it.copy(loadingMore = false)
                    }
                }
            }
    }

    companion object {
        const val SEARCH_DELAY_MILLIS = 300L
        private const val QUERY = "query"
        private const val SCOPE = "scope"

        fun factory(vaultId: String) =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MonicaApplication
                    SearchViewModel(vaultId, app.searchRepository, createSavedStateHandle())
                }
            }
    }
}
