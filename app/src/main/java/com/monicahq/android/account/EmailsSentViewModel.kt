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
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The Emails sent screen (specs/019-account-logs), reached by "Browse all emails": every email sent on
 * behalf of the account, loaded page by page while scrolling, each opened in place, as on Logs.
 */
class EmailsSentViewModel(
    private val logs: AccountLogsRepository,
) : ViewModel() {
    private val state = MutableStateFlow(EmailsSentUiState())
    val uiState: StateFlow<EmailsSentUiState> = state.asStateFlow()

    private var loadJob: Job? = null
    private var moreJob: Job? = null

    init {
        load(pulled = false)
    }

    fun tryAgain() {
        state.update { it.copy(list = ListState.Loading) }
        load(pulled = false)
    }

    fun refresh() {
        state.update { it.copy(refreshing = true, refreshError = null) }
        load(pulled = true)
    }

    fun refreshErrorShown() {
        state.update { it.copy(refreshError = null) }
    }

    /** Row [index] is on screen: the next page loads when it is one of the last ones. */
    fun visibleUntil(index: Int) {
        val current = state.value
        val shown = current.list as? ListState.Loaded ?: return
        if (shown.staleSince != null || current.loadMoreError != null) return
        if (shouldLoadMore(index, shown.page.items.size, shown.page.nextPage != null, current.loadingMore)) loadMore()
    }

    fun tryAgainLoadMore() {
        state.update { it.copy(loadMoreError = null) }
        loadMore()
    }

    fun toggleEmail(id: String) {
        val open = state.value.openEmails.toggled(id)
        state.update { it.copy(openEmails = open) }
        if (open[id] == EmailCopyState.Loading) loadEmail(id)
    }

    fun retryEmail(id: String) {
        state.update { it.copy(openEmails = it.openEmails + (id to EmailCopyState.Loading)) }
        loadEmail(id)
    }

    private fun load(pulled: Boolean) {
        loadJob?.cancel()
        moreJob?.cancel()
        state.update { it.copy(loadingMore = false, loadMoreError = null) }
        loadJob =
            viewModelScope.launch {
                if (!pulled) logs.cachedEmails()?.let { kept -> state.update { it.copy(list = ListState.Loaded(kept.value)) } }
                val result = logs.emails()
                val copy = if (result is ApiResult.Failed) logs.cachedEmails() else null
                val (next, error) = listAfter(result, state.value.list, copy)
                state.update { it.copy(list = next) }
                if (pulled) state.update { it.copy(refreshing = false, refreshError = error) }
            }
    }

    private fun loadMore() {
        val shown = state.value.list as? ListState.Loaded ?: return
        if (shown.page.nextPage == null) return
        state.update { it.copy(loadingMore = true) }
        moreJob =
            viewModelScope.launch {
                when (val result = logs.moreEmails(shown.page)) {
                    is ApiResult.Success -> {
                        state.update { it.copy(list = shown.copy(page = result.value), loadingMore = false) }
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
                    EmailsSentViewModel(app.accountLogsRepository)
                }
            }
    }
}
