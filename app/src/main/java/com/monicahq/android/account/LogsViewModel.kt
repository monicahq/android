/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.MonicaApplication
import com.monicahq.android.auth.AuthError
import com.monicahq.android.contact.shouldLoadMore
import com.monicahq.android.network.ApiResult
import com.monicahq.android.offline.Cached
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The Logs screen (specs/019-account-logs): the account's activity, loaded page by page while
 * scrolling, and the latest emails sent, each opened in place. Both lists show their copy at once,
 * then the instance's answer; offline, the copy stays marked as not up to date.
 */
class LogsViewModel(
    private val logs: AccountLogsRepository,
) : ViewModel() {
    private val state = MutableStateFlow(LogsUiState())
    val uiState: StateFlow<LogsUiState> = state.asStateFlow()

    private var loadJob: Job? = null
    private var moreJob: Job? = null

    init {
        load(pulled = false)
    }

    /** A list failed with nothing to show: start again. */
    fun tryAgain() {
        state.update {
            it.copy(
                activity = if (it.activity is ListState.Failed) ListState.Loading else it.activity,
                emails = if (it.emails is ListState.Failed) ListState.Loading else it.emails,
            )
        }
        load(pulled = false)
    }

    /** The person pulled the list down, or used the "Refresh" action. */
    fun refresh() {
        // Cleared, so that the same failure again is said again.
        state.update { it.copy(refreshing = true, refreshError = null) }
        load(pulled = true)
    }

    fun refreshErrorShown() {
        state.update { it.copy(refreshError = null) }
    }

    /** Activity row [index] is on screen: the next page loads when it is one of the last ones. */
    fun visibleUntil(index: Int) {
        val current = state.value
        val shown = current.activity as? ListState.Loaded ?: return
        // From the copy, the rest needs the instance: nothing is asked.
        if (shown.staleSince != null || current.loadMoreError != null) return
        if (shouldLoadMore(index, shown.page.items.size, shown.page.nextPage != null, current.loadingMore)) loadMore()
    }

    fun tryAgainLoadMore() {
        state.update { it.copy(loadMoreError = null) }
        loadMore()
    }

    /** A tap on an email: it opens with its copy, or closes. */
    fun toggleEmail(id: String) {
        val open = state.value.openEmails.toggled(id)
        state.update { it.copy(openEmails = open) }
        if (open[id] == EmailCopyState.Loading) loadEmail(id)
    }

    fun retryEmail(id: String) {
        state.update { it.copy(openEmails = it.openEmails + (id to EmailCopyState.Loading)) }
        loadEmail(id)
    }

    /** Loads both lists, cancelling whatever was loading. */
    private fun load(pulled: Boolean) {
        loadJob?.cancel()
        moreJob?.cancel()
        state.update { it.copy(loadingMore = false, loadMoreError = null) }
        loadJob =
            viewModelScope.launch {
                if (!pulled) showCopies()
                val errors =
                    coroutineScope {
                        val activity = async { loadActivity() }
                        val emails = async { loadEmails() }
                        listOf(activity.await(), emails.await())
                    }
                if (pulled) state.update { it.copy(refreshing = false, refreshError = errors.firstNotNullOfOrNull { it }) }
            }
    }

    /** The copies show at once, while the instance is asked. */
    private suspend fun showCopies() {
        logs.cachedActivity()?.let { kept -> state.update { it.copy(activity = ListState.Loaded(kept.value)) } }
        logs.cachedLatestEmails()?.let { kept -> state.update { it.copy(emails = ListState.Loaded(kept.value)) } }
    }

    private suspend fun loadActivity(): AuthError? {
        val result = logs.activity()
        val copy = if (result is ApiResult.Failed) logs.cachedActivity() else null
        val (next, error) = listAfter(result, state.value.activity, copy)
        state.update { it.copy(activity = next) }
        return error
    }

    private suspend fun loadEmails(): AuthError? {
        val result = logs.latestEmails()
        val copy: Cached<Page<EmailSent>>? = if (result is ApiResult.Failed) logs.cachedLatestEmails() else null
        val (next, error) = listAfter(result, state.value.emails, copy)
        state.update { it.copy(emails = next) }
        return error
    }

    private fun loadMore() {
        val shown = state.value.activity as? ListState.Loaded ?: return
        if (shown.page.nextPage == null) return
        state.update { it.copy(loadingMore = true) }
        moreJob =
            viewModelScope.launch {
                when (val result = logs.moreActivity(shown.page)) {
                    is ApiResult.Success -> {
                        state.update { it.copy(activity = shown.copy(page = result.value), loadingMore = false) }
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

    private fun loadEmail(id: String) {
        viewModelScope.launch {
            val shown = emailAfter(logs.email(id)) ?: return@launch
            state.update { it.copy(openEmails = it.openEmails.answered(id, shown)) }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MonicaApplication
                    LogsViewModel(app.accountLogsRepository)
                }
            }
    }
}
