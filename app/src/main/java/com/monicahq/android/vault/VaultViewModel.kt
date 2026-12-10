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
import com.monicahq.android.contact.ContactChanges
import com.monicahq.android.contact.PhotoFetcher
import com.monicahq.android.network.ApiResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the vault dashboard shows (specs/006-vault-detail/data-model.md, "UI state"). */
data class VaultUiState(
    val vault: VaultState = VaultState.Loading,
    val sections: Map<SectionKind, SectionState> = SectionKind.entries.associateWith { SectionState.Loading },
    /** The cards folded by the person; all start unfolded. */
    val folded: Set<SectionKind> = emptySet(),
    /** The vault switcher's menu is open. */
    val switcherOpen: Boolean = false,
    /** The vaults the switcher lists; filled when it opens. */
    val vaults: List<Vault> = emptyList(),
    /** A pull to refresh is in progress. */
    val refreshing: Boolean = false,
    /** A pull to refresh failed: said once, then cleared. */
    val refreshError: AuthError? = null,
    /** The photos of the person rows fetched so far, by address. A row missing here shows its initials. */
    val avatars: Map<String, Avatar> = emptyMap(),
) {
    /**
     * Something on screen is the copy kept on the phone and the instance could not be reached: when
     * the oldest of those copies was received. Null when everything shown is the latest answer.
     */
    val staleSince: Long?
        get() =
            (
                listOfNotNull((vault as? VaultState.Loaded)?.staleSince) +
                    sections.values.mapNotNull { (it as? SectionState.Loaded)?.staleSince }
            ).minOrNull()
}

sealed interface VaultState {
    data object Loading : VaultState

    data class Loaded(
        val vault: Vault,
        /** Shown from the copy because the instance could not be reached: since when. */
        val staleSince: Long? = null,
    ) : VaultState

    /** Deleted on the web, or never there. */
    data object NotFound : VaultState

    data class Failed(
        val error: AuthError,
    ) : VaultState
}

sealed interface SectionState {
    data object Loading : SectionState

    data class Loaded(
        val content: SectionContent,
        /** Shown from the copy because the instance could not be reached: since when. */
        val staleSince: Long? = null,
    ) : SectionState

    /** No copy to show: the card says the error, with Try again. */
    data class Failed(
        val error: AuthError,
    ) : SectionState

    /** Recently viewed on an instance that cannot order contacts by last view: the card is left out. */
    data object Unavailable : SectionState
}

/**
 * One vault's dashboard: the vault and its four sections, each loaded on its own so one failing
 * leaves the others (FR-023). The copy kept on the phone shows at once, then the instance's answer.
 */
class VaultViewModel(
    private val vaultId: String,
    private val vaults: VaultRepository,
    private val dashboard: VaultDashboardRepository,
    private val avatars: AvatarRepository,
    private val changes: ContactChanges = ContactChanges(),
) : ViewModel() {
    private val state = MutableStateFlow(VaultUiState())
    val uiState: StateFlow<VaultUiState> = state.asStateFlow()

    private var loading: Job? = null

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
        load(pulled = false)
        // A contact of this vault changed from the app (a favourite marked): read the dashboard again.
        viewModelScope.launch {
            changes.changes.filter { it == vaultId }.collect {
                loading?.cancel()
                load(pulled = false)
            }
        }
    }

    /** The whole screen failed: start again. */
    fun tryAgain() {
        loading?.cancel()
        state.update { VaultUiState(folded = it.folded, avatars = it.avatars) }
        load(pulled = false)
    }

    /** One card failed: ask for it again, the others stay. */
    fun tryAgainSection(kind: SectionKind) {
        setSection(kind, SectionState.Loading)
        viewModelScope.launch {
            loadSection(kind)
            fetchPhotos()
        }
    }

    /** The person pulled the dashboard down, or used the "Refresh" action. */
    fun refresh() {
        loading?.cancel()
        // Cleared, so that the same failure again is said again.
        state.update { it.copy(refreshing = true, refreshError = null) }
        load(pulled = true)
    }

    fun refreshErrorShown() {
        state.update { it.copy(refreshError = null) }
    }

    /** Folds an unfolded card, unfolds a folded one. */
    fun toggle(kind: SectionKind) {
        state.update { it.copy(folded = if (kind in it.folded) it.folded - kind else it.folded + kind) }
    }

    /** Opens the vault switcher, with the vaults kept on the phone, or asked for when there are none. */
    fun openSwitcher() {
        state.update { it.copy(switcherOpen = true) }
        viewModelScope.launch {
            val listed = vaults.switcherVaults((state.value.vault as? VaultState.Loaded)?.vault)
            state.update { it.copy(vaults = listed) }
        }
    }

    fun closeSwitcher() {
        state.update { it.copy(switcherOpen = false) }
    }

    private fun load(pulled: Boolean) {
        loading =
            viewModelScope.launch {
                val vault = async { loadVault() }
                val sections = SectionKind.entries.map { kind -> async { loadSection(kind) } }
                val failures = (listOf(vault) + sections).awaitAll().filterNotNull()
                if (pulled) state.update { it.copy(refreshing = false, refreshError = failures.firstOrNull()) }
                fetchPhotos()
            }
    }

    /** Loads the vault itself; the error when the instance could not answer, else null. */
    private suspend fun loadVault(): AuthError? {
        if (state.value.vault == VaultState.Loading) {
            vaults.cachedVault(vaultId)?.let { cached ->
                state.update { if (it.vault == VaultState.Loading) it.copy(vault = VaultState.Loaded(cached.value)) else it }
            }
        }
        val error =
            when (val result = vaults.vault(vaultId)) {
                is ApiResult.Success -> {
                    state.update { it.copy(vault = VaultState.Loaded(result.value)) }
                    return null
                }

                ApiResult.NotFound -> {
                    state.update { it.copy(vault = VaultState.NotFound) }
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
        val shown = state.value.vault
        val since = vaults.cachedVault(vaultId)?.syncedAt
        // A vault on screen stays, marked as not up to date; without one, the error shows.
        val next = if (shown is VaultState.Loaded && since != null) shown.copy(staleSince = since) else VaultState.Failed(error)
        state.update { it.copy(vault = next) }
        return error
    }

    /** Loads one section; the error when the instance could not answer, else null. */
    private suspend fun loadSection(kind: SectionKind): AuthError? {
        if (state.value.sections[kind] == SectionState.Loading) {
            dashboard.cachedSection(vaultId, kind)?.let { cached ->
                updateSection(kind) { if (it == SectionState.Loading) SectionState.Loaded(cached.value) else it }
            }
        }
        val error =
            when (val result = dashboard.section(vaultId, kind)) {
                is ApiResult.Success -> {
                    setSection(kind, SectionState.Loaded(result.value))
                    return null
                }

                is ApiResult.Invalid if kind == SectionKind.Recent -> {
                    setSection(kind, SectionState.Unavailable)
                    return null
                }

                // The vault says it is gone; the app is leaving the signed-in screens.
                ApiResult.NotFound, ApiResult.SessionEnded, ApiResult.Discarded -> {
                    return null
                }

                is ApiResult.Failed -> {
                    result.error
                }

                is ApiResult.Invalid -> {
                    AuthError.ServerError
                }
            }
        val cached = dashboard.cachedSection(vaultId, kind)
        val next =
            when {
                cached != null -> SectionState.Loaded(cached.value, staleSince = cached.syncedAt)
                else -> SectionState.Failed(error)
            }
        setSection(kind, next)
        return error
    }

    private fun setSection(
        kind: SectionKind,
        section: SectionState,
    ) = updateSection(kind) { section }

    private fun updateSection(
        kind: SectionKind,
        change: (SectionState) -> SectionState,
    ) {
        state.update { it.copy(sections = it.sections + (kind to change(it.sections.getValue(kind)))) }
    }

    /**
     * Fetches the photos of the person rows shown that are not on screen yet. Rows from the copy
     * have no address, so offline nothing is asked. Leaving the screen cancels them.
     */
    private fun fetchPhotos() {
        val urls =
            state.value.sections.values
                .mapNotNull { (it as? SectionState.Loaded)?.content }
                .flatMap { it.rows }
                .mapNotNull { (it as? PersonRow)?.avatarUrl }
        photos.fetch(urls, state.value.avatars.keys)
    }

    companion object {
        fun factory(vaultId: String) =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MonicaApplication
                    VaultViewModel(
                        vaultId,
                        app.vaultRepository,
                        app.dashboardRepository,
                        app.avatarRepository,
                        changes = app.contactChanges,
                    )
                }
            }
    }
}
