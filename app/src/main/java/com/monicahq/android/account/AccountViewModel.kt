/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.MonicaApplication
import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SessionState
import com.monicahq.android.contact.Avatar
import com.monicahq.android.contact.AvatarRepository
import com.monicahq.android.vault.personInitials
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Who is signed in, and where: the account button, the settings menu and signing out (specs/017). */
data class AccountUiState(
    val name: String = "",
    /** For the account button; null when the name has no letters (a person icon is shown). */
    val initials: String? = null,
    val email: String = "",
    /** The person's photo, held in memory only; null without one or until it is fetched. */
    val photo: Avatar? = null,
    val instanceUrl: String = "",
    /** When the person shown was last described by the instance, while the menu shows that copy offline. */
    val staleSince: Long? = null,
    val menuOpen: Boolean = false,
    /** The entry of the screen on top, highlighted in the menu. */
    val current: SettingsEntry? = null,
    val confirmSignOut: Boolean = false,
)

private data class AccountLocal(
    val menuOpen: Boolean = false,
    val current: SettingsEntry? = null,
    val confirmSignOut: Boolean = false,
)

/** The photo fetched for one address and version of it. */
private data class KeptPhoto(
    val url: String,
    val version: Int,
    val avatar: Avatar,
)

/**
 * The signed-in person. It asks the instance once per session who the person is now (their name may
 * have changed on the web, their photo is never kept on the phone); the screens' own calls find out
 * whether the session still holds.
 *
 * It lives as long as the activity, across sessions, so it forgets an open menu or dialog when the
 * session ends: the next sign-in must not open them by itself.
 */
class AccountViewModel(
    private val sessionManager: SessionManager,
    private val profiles: ProfileRepository,
    private val avatars: AvatarRepository,
) : ViewModel() {
    private val local = MutableStateFlow(AccountLocal())
    private val photo = MutableStateFlow<KeptPhoto?>(null)

    val uiState: StateFlow<AccountUiState> =
        combine(sessionManager.state, profiles.profile, local, photo, ::toUiState)
            // Starts from the session at hand, so the button never shows empty initials.
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                toUiState(sessionManager.state.value, null, AccountLocal(), null),
            )

    init {
        viewModelScope.launch {
            sessionManager.state.collect { session ->
                if (session !is SessionState.SignedIn) {
                    local.value = AccountLocal()
                    photo.value = null
                }
            }
        }
        // Once per session: a new session has a new client.
        viewModelScope.launch {
            sessionManager.state
                .map { if (it is SessionState.SignedIn) sessionManager.apiClient() else null }
                .distinctUntilChanged()
                .collect { client -> if (client != null) profiles.refresh() }
        }
        viewModelScope.launch {
            profiles.profile
                .map { profile -> profile?.photoUrl?.let { it to profile.photoVersion } }
                .distinctUntilChanged()
                .collect { wanted ->
                    if (wanted == null) {
                        photo.value = null
                    } else {
                        val (url, version) = wanted
                        val avatar = avatars.avatar(url)
                        photo.value = avatar?.let { KeptPhoto(url, version, it) }
                    }
                }
        }
    }

    private fun toUiState(
        session: SessionState,
        profile: Profile?,
        local: AccountLocal,
        photo: KeptPhoto?,
    ): AccountUiState {
        val signedIn = session as? SessionState.SignedIn
        val user = profile?.user ?: signedIn?.user
        val name = user?.name.orEmpty()
        return AccountUiState(
            name = name,
            initials = personInitials(name),
            email = user?.email.orEmpty(),
            photo = photo?.takeIf { it.url == profile?.photoUrl }?.avatar,
            instanceUrl = signedIn?.instanceUrl.orEmpty(),
            staleSince = if (profile?.isCopy == true) user?.syncedAt else null,
            menuOpen = local.menuOpen,
            current = local.current,
            confirmSignOut = local.confirmSignOut,
        )
    }

    fun openMenu() {
        local.update { it.copy(menuOpen = true) }
    }

    fun closeMenu() {
        local.update { it.copy(menuOpen = false) }
    }

    /** The screen on top is [entry]'s (null for any other screen): the menu highlights it. */
    fun setCurrent(entry: SettingsEntry?) {
        local.update { it.copy(current = entry) }
    }

    /** Closes the menu: the instance sheet opens in its place. */
    fun openInstanceSettings() = closeMenu()

    /** Closes the menu and asks for confirmation. */
    fun askSignOut() {
        local.update { it.copy(menuOpen = false, confirmSignOut = true) }
    }

    fun dismissSignOut() {
        local.update { it.copy(confirmSignOut = false) }
    }

    fun confirmSignOut() {
        local.update { it.copy(confirmSignOut = false) }
        viewModelScope.launch { sessionManager.logOut() }
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MonicaApplication
                    AccountViewModel(app.sessionManager, app.profileRepository, app.avatarRepository)
                }
            }
    }
}
