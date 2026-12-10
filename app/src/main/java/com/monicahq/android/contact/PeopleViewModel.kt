/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.MonicaApplication
import com.monicahq.android.auth.AuthError
import com.monicahq.android.network.ApiResult
import com.monicahq.android.vault.Vault
import com.monicahq.android.vault.VaultRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the People screen shows (specs/007-people-list/data-model.md, "UI state"). */
data class PeopleUiState(
    /** The vault, for the top bar and the switcher; from the copy, else the instance. */
    val vault: Vault? = null,
    val filter: PeopleFilter = PeopleFilter.Everybody,
    /** The search as typed; the instance gets it trimmed, once typing pauses. */
    val query: String = "",
    val counts: PeopleCounts = PeopleCounts(),
    /** While searching Everybody: how many favourites match, for the header. */
    val searchFavouritesTotal: Int? = null,
    val list: ListState = ListState.Loading,
    val loadingMore: Boolean = false,
    /** The next page failed: a "Try again" row ends the list. */
    val loadMoreError: AuthError? = null,
    val refreshing: Boolean = false,
    /** A pull to refresh failed: said once, then cleared. */
    val refreshError: AuthError? = null,
    val switcherOpen: Boolean = false,
    val vaults: List<Vault> = emptyList(),
    /** The photos fetched so far, by address. A row missing here shows its initials. */
    val avatars: Map<String, Avatar> = emptyMap(),
    /** The contact just deleted from their edit screen: said once (specs/014-contact-edit). */
    val deletedName: String? = null,
) {
    /** The rows in the web's runs (research R4). */
    val groups: List<PeopleGroup>
        get() {
            val list = (list as? ListState.Loaded)?.list ?: return emptyList()
            val favourites = if (query.isBlank()) counts.favourites else searchFavouritesTotal
            return peopleGroups(list.rows, filter, favourites, list.total)
        }

    /** The list is loaded and nobody is in it: which empty state to show. */
    val empty: EmptyState?
        get() {
            val list = (list as? ListState.Loaded)?.list ?: return null
            return when {
                list.rows.isNotEmpty() -> null
                query.isBlank() && filter == PeopleFilter.Everybody -> EmptyState.NobodyYet
                else -> EmptyState.NothingMatches
            }
        }
}

sealed interface ListState {
    data object Loading : ListState

    data class Loaded(
        val list: PeopleList,
        /** Shown from the copy because the instance could not be reached: since when. */
        val staleSince: Long? = null,
    ) : ListState

    /** Deleted on the web, or never there. */
    data object VaultNotFound : ListState

    /** A search offline: only the instance searches (FR-015). */
    data object SearchNeedsConnection : ListState

    /** No copy to show: the error, with Try again. */
    data class Failed(
        val error: AuthError,
    ) : ListState
}

enum class EmptyState { NobodyYet, NothingMatches }

/**
 * One vault's People screen. The list of the chosen filter is shown from the copy at once, then
 * replaced by the instance's first page; further pages load while scrolling. A search waits for a
 * pause in typing and only its latest answer is shown (research R2, R3, R8).
 */
@OptIn(FlowPreview::class)
class PeopleViewModel(
    private val vaultId: String,
    private val vaults: VaultRepository,
    private val people: PeopleRepository,
    avatars: AvatarRepository,
    private val searchDelayMillis: Long = SEARCH_DELAY_MILLIS,
    private val changes: ContactChanges = ContactChanges(),
    /** The contact deleted on the way here, if any. */
    deletedName: String? = null,
    private val saved: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    // Said once: not again when the screen is created anew.
    private val state = MutableStateFlow(PeopleUiState(deletedName = deletedName.takeIf { saved.get<Boolean>(DELETED_SHOWN) != true }))
    val uiState: StateFlow<PeopleUiState> = state.asStateFlow()

    private val queries = MutableStateFlow("")
    private var listJob: Job? = null
    private var moreJob: Job? = null

    private val photos =
        PhotoFetcher(avatars, viewModelScope) { url, avatar ->
            state.update {
                it.copy(
                    avatars =
                        it.avatars + (url to avatar),
                )
            }
        }

    init {
        viewModelScope.launch { loadVault() }
        viewModelScope.launch {
            queries
                .drop(1)
                // A cleared field brings the list back at once; a search waits for typing to pause.
                .debounce { if (it.isBlank()) 0 else searchDelayMillis }
                .map { it.trim() }
                .distinctUntilChanged()
                .collect { reload(pulled = false, withCounts = false) }
        }
        // A contact of this vault changed from the app (a favourite marked): read the list again.
        viewModelScope.launch { changes.changes.filter { it == vaultId }.collect { reload(pulled = false, withCounts = true) } }
        reload(pulled = false, withCounts = true)
    }

    fun search(text: String) {
        state.update { it.copy(query = text) }
        queries.value = text
    }

    fun selectFilter(filter: PeopleFilter) {
        if (filter == state.value.filter) return
        state.update { it.copy(filter = filter) }
        reload(pulled = false, withCounts = false)
    }

    /** The whole list failed: start again. */
    fun tryAgain() {
        state.update { it.copy(list = ListState.Loading) }
        reload(pulled = false, withCounts = true)
    }

    /** The person pulled the list down, or used the "Refresh" action. */
    fun refresh() {
        // Cleared, so that the same failure again is said again.
        state.update { it.copy(refreshing = true, refreshError = null) }
        reload(pulled = true, withCounts = true)
    }

    fun refreshErrorShown() {
        state.update { it.copy(refreshError = null) }
    }

    /** Row [index] is on screen: the next page loads when it is one of the last ones. */
    fun visibleUntil(index: Int) {
        val current = state.value
        val list = (current.list as? ListState.Loaded)?.list ?: return
        if (current.loadMoreError == null && shouldLoadMore(index, list.rows.size, list.nextPage != null, current.loadingMore)) loadMore()
    }

    fun tryAgainLoadMore() {
        state.update { it.copy(loadMoreError = null) }
        loadMore()
    }

    /** Opens the vault switcher, with the vaults kept on the phone, or asked for when there are none. */
    fun openSwitcher() {
        state.update { it.copy(switcherOpen = true) }
        viewModelScope.launch {
            val listed = vaults.switcherVaults(state.value.vault)
            state.update { it.copy(vaults = listed) }
        }
    }

    fun closeSwitcher() {
        state.update { it.copy(switcherOpen = false) }
    }

    private suspend fun loadVault() {
        val vault = vaults.cachedVault(vaultId)?.value ?: (vaults.vault(vaultId) as? ApiResult.Success)?.value
        if (vault != null) state.update { it.copy(vault = vault) }
    }

    /** Loads the first page of the current filter and search, cancelling whatever list was loading. */
    private fun reload(
        pulled: Boolean,
        withCounts: Boolean,
    ) {
        listJob?.cancel()
        moreJob?.cancel()
        state.update { it.copy(loadingMore = false, loadMoreError = null) }
        listJob =
            viewModelScope.launch {
                val filter = state.value.filter
                val query = state.value.query.trim()
                showCopyOrLoading(filter, query)
                val counts = if (withCounts) async { loadCounts(except = filter) } else null
                val favourites =
                    if (query.isNotEmpty() &&
                        filter == PeopleFilter.Everybody
                    ) {
                        async { people.total(vaultId, PeopleFilter.Favourites, query) }
                    } else {
                        null
                    }
                val error = loadFirstPage(filter, query)
                counts?.await()
                val matching = (favourites?.await() as? ApiResult.Success)?.value
                state.update { it.copy(searchFavouritesTotal = matching) }
                if (pulled) state.update { it.copy(refreshing = false, refreshError = error) }
                fetchPhotos()
            }
    }

    /** Without a search, the filter's copy shows at once; a search shows that it is loading. */
    private suspend fun showCopyOrLoading(
        filter: PeopleFilter,
        query: String,
    ) {
        val cached = if (query.isEmpty()) people.cached(vaultId, filter) else null
        state.update {
            when {
                cached != null -> it.copy(list = ListState.Loaded(cached.value), counts = it.counts.with(filter, cached.value.total))

                // A pull keeps the list on screen while it reloads.
                it.refreshing && it.list is ListState.Loaded -> it

                else -> it.copy(list = ListState.Loading)
            }
        }
    }

    /** The first page; the error when the instance could not answer, else null. */
    private suspend fun loadFirstPage(
        filter: PeopleFilter,
        query: String,
    ): AuthError? {
        val error =
            when (val result = people.page(vaultId, filter, query, page = 1, loaded = null)) {
                is ApiResult.Success -> {
                    state.update {
                        val counts = if (query.isEmpty()) it.counts.with(filter, result.value.total) else it.counts
                        it.copy(list = ListState.Loaded(result.value), counts = counts)
                    }
                    return null
                }

                ApiResult.NotFound -> {
                    state.update { it.copy(list = ListState.VaultNotFound) }
                    return null
                }

                // The app is leaving the signed-in screens.
                ApiResult.SessionEnded, ApiResult.Discarded -> {
                    return null
                }

                is ApiResult.Failed -> {
                    result.error
                }

                is ApiResult.Invalid -> {
                    AuthError.ServerError
                }
            }
        val next =
            if (query.isNotEmpty()) {
                when (val failure = searchFailure(error)) {
                    SearchFailure.NeedsConnection -> ListState.SearchNeedsConnection
                    is SearchFailure.Other -> ListState.Failed(failure.error)
                }
            } else {
                // The copy stays on screen, marked as not up to date; without one, the error shows.
                people.cached(vaultId, filter)?.let { ListState.Loaded(it.value, staleSince = it.syncedAt) } ?: ListState.Failed(error)
            }
        state.update { it.copy(list = next) }
        return error
    }

    /** The chips' counts of the filters other than [except], from the instance, else from the copy. */
    private suspend fun loadCounts(except: PeopleFilter) {
        PeopleFilter.entries.filter { it != except }.forEach { filter ->
            val count = (people.total(vaultId, filter) as? ApiResult.Success)?.value ?: people.cached(vaultId, filter)?.value?.total
            if (count != null) state.update { it.copy(counts = it.counts.with(filter, count)) }
        }
    }

    private fun loadMore() {
        val current = state.value
        val shown = current.list as? ListState.Loaded ?: return
        val page = shown.list.nextPage ?: return
        state.update { it.copy(loadingMore = true) }
        moreJob =
            viewModelScope.launch {
                when (val result = people.page(vaultId, current.filter, current.query.trim(), page, shown.list)) {
                    is ApiResult.Success -> {
                        state.update { it.copy(list = shown.copy(list = result.value), loadingMore = false) }
                        fetchPhotos()
                    }

                    is ApiResult.Failed -> {
                        state.update { it.copy(loadingMore = false, loadMoreError = result.error) }
                    }

                    is ApiResult.Invalid, ApiResult.NotFound -> {
                        state.update { it.copy(loadingMore = false, loadMoreError = AuthError.ServerError) }
                    }

                    ApiResult.SessionEnded, ApiResult.Discarded -> {
                        state.update { it.copy(loadingMore = false) }
                    }
                }
            }
    }

    /** Rows from the copy have no address, so offline nothing is asked. */
    private fun fetchPhotos() {
        val rows = (state.value.list as? ListState.Loaded)?.list?.rows.orEmpty()
        photos.fetch(rows.mapNotNull { it.avatarUrl }, state.value.avatars.keys)
    }

    /** The deletion was said. */
    fun deletedShown() {
        saved[DELETED_SHOWN] = true
        state.update { it.copy(deletedName = null) }
    }

    companion object {
        const val SEARCH_DELAY_MILLIS = 300L
        private const val DELETED_SHOWN = "deletedShown"

        fun factory(
            vaultId: String,
            deletedName: String? = null,
        ) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MonicaApplication
                PeopleViewModel(
                    vaultId,
                    app.vaultRepository,
                    app.peopleRepository,
                    app.avatarRepository,
                    changes = app.contactChanges,
                    deletedName = deletedName,
                    saved = createSavedStateHandle(),
                )
            }
        }
    }
}
