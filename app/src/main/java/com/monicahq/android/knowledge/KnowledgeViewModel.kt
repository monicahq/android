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
import com.monicahq.android.vault.Vault
import com.monicahq.android.vault.VaultRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the Knowledge screen shows (specs/020-knowledge-folders-notes/data-model.md, "UI state"). */
data class KnowledgeUiState(
    /** The vault, for the top bar and the switcher; from the copy, else the instance. */
    val vault: Vault? = null,
    val vaults: List<Vault> = emptyList(),
    val switcherOpen: Boolean = false,
    val contents: ContentsState = ContentsState.Loading,
    val refreshing: Boolean = false,
    /** A pull to refresh failed: said once, then cleared. */
    val refreshError: AuthError? = null,
)

sealed interface ContentsState {
    data object Loading : ContentsState

    data class Loaded(
        val contents: KnowledgeContents,
        /** Set when shown from the copy because the instance could not answer: since when it is not up to date. */
        val staleSince: Long? = null,
    ) : ContentsState

    /** No copy and no answer. */
    data class Failed(
        val error: AuthError,
    ) : ContentsState

    /** The vault was deleted on the web, or belongs to somebody else. */
    data object VaultNotFound : ContentsState
}

/** Drives the Knowledge screen: the copy at once, then the instance's answer (research R8). */
class KnowledgeViewModel(
    private val vaultId: String,
    private val vaults: VaultRepository,
    private val knowledge: KnowledgeRepository,
) : ViewModel() {
    private val state = MutableStateFlow(KnowledgeUiState())
    val uiState: StateFlow<KnowledgeUiState> = state.asStateFlow()

    private var loadJob: Job? = null

    init {
        viewModelScope.launch { loadVault() }
        load(pulled = false)
    }

    /** Nothing could be shown: start again. */
    fun tryAgain() {
        state.update { it.copy(contents = ContentsState.Loading) }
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

    /**
     * The screen is shown again (back from a note): what the copy now holds replaces what is shown, so
     * a note found deleted meanwhile is gone from the list. Nothing is asked from the instance.
     */
    fun shown() {
        val shown = state.value.contents as? ContentsState.Loaded ?: return
        viewModelScope.launch {
            val kept = knowledge.cachedContents(vaultId) ?: return@launch
            if (kept.value != shown.contents) {
                state.update { current ->
                    val loaded = current.contents as? ContentsState.Loaded ?: return@update current
                    current.copy(contents = loaded.copy(contents = kept.value))
                }
            }
        }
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

    private fun load(pulled: Boolean) {
        loadJob?.cancel()
        loadJob =
            viewModelScope.launch {
                val cached = knowledge.cachedContents(vaultId)
                if (cached != null && state.value.contents !is ContentsState.Loaded) {
                    state.update { it.copy(contents = ContentsState.Loaded(cached.value)) }
                }
                val error =
                    when (val result = knowledge.contents(vaultId)) {
                        is ApiResult.Success -> {
                            state.update { it.copy(contents = ContentsState.Loaded(result.value)) }
                            null
                        }

                        ApiResult.NotFound -> {
                            state.update { it.copy(contents = ContentsState.VaultNotFound) }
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
        val next =
            knowledge.cachedContents(vaultId)?.let { ContentsState.Loaded(it.value, staleSince = it.syncedAt) }
                ?: ContentsState.Failed(error)
        state.update { it.copy(contents = next) }
        return error
    }

    companion object {
        fun factory(vaultId: String) =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MonicaApplication
                    KnowledgeViewModel(vaultId, app.vaultRepository, app.knowledgeRepository)
                }
            }
    }
}
