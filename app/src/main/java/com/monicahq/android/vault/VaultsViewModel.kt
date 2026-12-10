/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.MonicaApplication
import com.monicahq.android.auth.AuthError
import com.monicahq.android.contact.Avatar
import com.monicahq.android.contact.AvatarRepository
import com.monicahq.android.network.ApiResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the vault list shows. */
data class VaultsUiState(
    val content: VaultsContent = VaultsContent.Loading,
    /** A pull to refresh is in progress. */
    val refreshing: Boolean = false,
    /** A pull to refresh failed while a list was shown: said once, then cleared. */
    val refreshError: AuthError? = null,
    /**
     * The list shown is the copy kept on the phone and the instance could not be reached: when
     * that copy was last received (milliseconds). Null when the list is the latest answer, or the
     * first answer is still awaited.
     */
    val staleSince: Long? = null,
    /** The photos of the faces fetched so far, by address. A face missing here shows its initials. */
    val avatars: Map<String, Avatar> = emptyMap(),
)

sealed interface VaultsContent {
    data object Loading : VaultsContent

    /** An empty list is the empty state. */
    data class Loaded(
        val vaults: List<Vault>,
    ) : VaultsContent

    data class Failed(
        val error: AuthError,
    ) : VaultsContent
}

/**
 * The vault list. It shows the copy kept on the phone at once, then the instance's answer. It is
 * loaded each time the screen is shown again (after creating a vault, coming back from one, or
 * returning to the app), quietly: the list stays while it reloads, and a reload that fails marks
 * it as not up to date. A pull to refresh also says that it failed.
 */
class VaultsViewModel(
    private val repository: VaultRepository,
    private val avatars: AvatarRepository,
) : ViewModel() {
    private val state = MutableStateFlow(VaultsUiState())
    val uiState: StateFlow<VaultsUiState> = state.asStateFlow()

    private var loading: Job? = null

    /** Photo addresses being fetched, so a reload while they arrive does not ask twice. */
    private val fetching = mutableSetOf<String>()

    /** The screen is shown, for the first time or again. */
    fun onShown() {
        if (loading?.isActive == true) return
        load(pulled = false)
    }

    /** The person pulled the list down, or used the "Refresh" action. */
    fun refresh() {
        loading?.cancel()
        // Cleared, so that the same failure again is said again.
        state.update { it.copy(refreshing = true, refreshError = null) }
        load(pulled = true)
    }

    fun tryAgain() {
        loading?.cancel()
        state.update { it.copy(content = VaultsContent.Loading) }
        load(pulled = false)
    }

    fun refreshErrorShown() {
        state.update { it.copy(refreshError = null) }
    }

    private fun load(pulled: Boolean) {
        loading =
            viewModelScope.launch {
                // The copy kept on the phone shows at once; the instance's answer replaces it.
                if (state.value.content == VaultsContent.Loading) {
                    repository.cachedVaults()?.let { cached ->
                        state.update {
                            if (it.content ==
                                VaultsContent.Loading
                            ) {
                                it.copy(content = VaultsContent.Loaded(cached.value))
                            } else {
                                it
                            }
                        }
                    }
                }
                val result = repository.vaults()
                val staleSince = if (result is ApiResult.Success) null else repository.cachedVaults()?.syncedAt
                state.update { current -> current.after(result, pulled, staleSince) }
                fetchPhotos()
            }
    }

    /**
     * Fetches the photos of the faces shown that are not on screen yet. Faces from the copy have no
     * address, so offline nothing is asked. Runs in this screen's scope: leaving it cancels them.
     */
    private fun fetchPhotos() {
        val shown = (state.value.content as? VaultsContent.Loaded)?.vaults ?: return
        val urls =
            shown
                .flatMap { it.faces.orEmpty() }
                .mapNotNull { it.avatarUrl }
                .distinct()
                .filter { it !in state.value.avatars && it !in fetching }
        fetching += urls
        urls.forEach { url ->
            viewModelScope.launch {
                try {
                    avatars.avatar(url)?.let { avatar -> state.update { it.copy(avatars = it.avatars + (url to avatar)) } }
                } finally {
                    fetching -= url
                }
            }
        }
    }

    private fun VaultsUiState.after(
        result: ApiResult<List<Vault>>,
        pulled: Boolean,
        staleSince: Long?,
    ): VaultsUiState {
        val error =
            when (result) {
                is ApiResult.Success -> return copy(content = VaultsContent.Loaded(result.value), refreshing = false, staleSince = null)

                // The app is leaving the signed-in screens: nothing to show.
                ApiResult.SessionEnded, ApiResult.Discarded -> return copy(refreshing = false)

                is ApiResult.Failed -> result.error

                ApiResult.NotFound, is ApiResult.Invalid -> AuthError.ServerError
            }
        // A list on screen stays, marked as not up to date; without one, the error shows.
        return when {
            content !is VaultsContent.Loaded -> copy(content = VaultsContent.Failed(error), refreshing = false)
            pulled -> copy(refreshing = false, refreshError = error, staleSince = staleSince ?: this.staleSince)
            else -> copy(staleSince = staleSince ?: this.staleSince)
        }
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MonicaApplication
                    VaultsViewModel(app.vaultRepository, app.avatarRepository)
                }
            }
    }
}
