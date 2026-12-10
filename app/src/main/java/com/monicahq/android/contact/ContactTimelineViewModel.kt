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
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One contact's whole timeline (specs/015-contact-timeline). The unfiltered list is shown from the copy
 * at once, then replaced by the instance's first page; further pages load while scrolling. A filter
 * reloads from the first page; offline, it is refused and the list shown stays (FR-014).
 */
class ContactTimelineViewModel(
    private val vaultId: String,
    private val contactId: String,
    contactName: String,
    private val timeline: ContactTimelineRepository,
    private val saved: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val state =
        MutableStateFlow(
            ContactTimelineUiState(contactName = contactName, filter = TimelineFilter(saved.get<String>(SLICE), saved.get<String>(TYPE))),
        )
    val uiState: StateFlow<ContactTimelineUiState> = state.asStateFlow()

    private var listJob: Job? = null
    private var moreJob: Job? = null

    /** The last list the instance (or the copy) gave, and its filter: what a refused filter goes back to. */
    private var settled: Pair<TimelineFilter, TimelineListState.Loaded>? = null

    init {
        reload(pulled = false, changedFilter = false)
        loadTypes()
    }

    fun openSheet(sheet: FilterSheet) {
        state.update { it.copy(openSheet = sheet) }
    }

    fun closeSheet() {
        state.update { it.copy(openSheet = null) }
    }

    fun choosePeriod(slice: String?) = choose(state.value.filter.copy(slice = slice))

    fun chooseType(typeId: String?) = choose(state.value.filter.copy(typeId = typeId))

    fun clearFilters() = choose(TimelineFilter())

    /** The whole list failed: start again. */
    fun tryAgain() {
        state.update { it.copy(list = TimelineListState.Loading) }
        reload(pulled = false, changedFilter = false)
        if (state.value.types !is TypesState.Loaded) loadTypes()
    }

    /** The person pulled the list down, or used the "Refresh" action. */
    fun refresh() {
        // Cleared, so that the same failure again is said again.
        state.update { it.copy(refreshing = true, refreshError = null) }
        reload(pulled = true, changedFilter = false)
        if (state.value.types !is TypesState.Loaded) loadTypes()
    }

    fun refreshErrorShown() {
        state.update { it.copy(refreshError = null) }
    }

    fun filterMessageShown() {
        state.update { it.copy(filterNeedsConnection = false) }
    }

    /** Row [index] is on screen: the next page loads when it is one of the last ones. */
    fun visibleUntil(index: Int) {
        val current = state.value
        val shown = current.list as? TimelineListState.Loaded ?: return
        // From the copy, the rest needs the instance: nothing is asked (FR-014).
        if (shown.staleSince != null || current.loadMoreError != null) return
        if (shouldLoadMore(index, shown.timeline.events.size, shown.timeline.nextPage != null, current.loadingMore)) loadMore()
    }

    fun tryAgainLoadMore() {
        state.update { it.copy(loadMoreError = null) }
        loadMore()
    }

    private fun choose(filter: TimelineFilter) {
        state.update { it.copy(openSheet = null) }
        if (filter == state.value.filter) return
        setFilter(filter)
        state.update { it.copy(list = TimelineListState.Loading) }
        reload(pulled = false, changedFilter = true)
    }

    private fun setFilter(filter: TimelineFilter) {
        saved[SLICE] = filter.slice
        saved[TYPE] = filter.typeId
        state.update { it.copy(filter = filter) }
    }

    /** Loads the first page of the current filter, cancelling whatever list was loading. */
    private fun reload(
        pulled: Boolean,
        changedFilter: Boolean,
    ) {
        listJob?.cancel()
        moreJob?.cancel()
        state.update { it.copy(loadingMore = false, loadMoreError = null) }
        listJob =
            viewModelScope.launch {
                val filter = state.value.filter
                if (!filter.isSet && !pulled) showCopy()
                val error = loadFirstPage(filter, changedFilter)
                if (pulled) state.update { it.copy(refreshing = false, refreshError = error) }
            }
    }

    /** The unfiltered copy shows at once, while the instance is asked. */
    private suspend fun showCopy() {
        val cached = timeline.cached(vaultId, contactId) ?: return
        val shown = TimelineListState.Loaded(cached.value)
        settled = TimelineFilter() to shown
        state.update { it.copy(list = shown) }
    }

    /** The first page; the error when the instance could not answer, else null. */
    private suspend fun loadFirstPage(
        filter: TimelineFilter,
        changedFilter: Boolean,
    ): AuthError? {
        val error =
            when (val result = timeline.firstPage(vaultId, contactId, filter)) {
                is ApiResult.Success -> {
                    val shown = TimelineListState.Loaded(result.value)
                    settled = filter to shown
                    state.update { it.copy(list = shown) }
                    return null
                }

                ApiResult.NotFound -> {
                    state.update { it.copy(list = TimelineListState.ContactNotFound) }
                    return null
                }

                // The app is leaving the signed-in screens.
                ApiResult.SessionEnded, ApiResult.Discarded -> {
                    return null
                }

                // A year no longer listed: back to every period.
                is ApiResult.Invalid -> {
                    if (filter.slice != null) {
                        setFilter(filter.copy(slice = null))
                        return loadFirstPage(state.value.filter, changedFilter)
                    }
                    AuthError.ServerError
                }

                is ApiResult.Failed -> {
                    result.error
                }
            }
        if (changedFilter) refuseFilter(error) else showFailure(filter, error)
        return error
    }

    /** A filter the instance could not answer: the list before it stays, and why is said once. */
    private fun refuseFilter(error: AuthError) {
        val before = settled
        if (before == null) {
            state.update { it.copy(list = TimelineListState.Failed(error)) }
            return
        }
        setFilter(before.first)
        val offline = searchFailure(error) == SearchFailure.NeedsConnection
        state.update {
            it.copy(
                list = before.second,
                filterNeedsConnection = offline,
                refreshError = if (offline) null else error,
            )
        }
    }

    /** The copy stays on screen, marked as not up to date; without one, what is shown stays, else the error. */
    private suspend fun showFailure(
        filter: TimelineFilter,
        error: AuthError,
    ) {
        val copy = if (filter.isSet) null else timeline.cached(vaultId, contactId)
        state.update {
            val next =
                copy?.let { kept -> TimelineListState.Loaded(kept.value, staleSince = kept.syncedAt) }
                    ?: (it.list as? TimelineListState.Loaded)
                    ?: TimelineListState.Failed(error)
            it.copy(list = next)
        }
    }

    private fun loadMore() {
        val current = state.value
        val shown = current.list as? TimelineListState.Loaded ?: return
        if (shown.timeline.nextPage == null) return
        state.update { it.copy(loadingMore = true) }
        moreJob =
            viewModelScope.launch {
                when (val result = timeline.nextPage(vaultId, contactId, current.filter, shown.timeline)) {
                    is ApiResult.Success -> {
                        val next = shown.copy(timeline = result.value)
                        settled = current.filter to next
                        state.update { it.copy(list = next, loadingMore = false) }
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

    /** The Event type choices, read once online; offline or failing, the chip stays inactive. */
    private fun loadTypes() {
        state.update { it.copy(types = TypesState.Loading) }
        viewModelScope.launch {
            val types =
                when (val result = timeline.eventTypes()) {
                    is ApiResult.Success -> TypesState.Loaded(result.value)
                    else -> TypesState.Unavailable
                }
            state.update { it.copy(types = types) }
        }
    }

    companion object {
        private const val SLICE = "slice"
        private const val TYPE = "type"

        fun factory(
            vaultId: String,
            contactId: String,
            contactName: String,
        ) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MonicaApplication
                ContactTimelineViewModel(vaultId, contactId, contactName, app.contactTimelineRepository, createSavedStateHandle())
            }
        }
    }
}
