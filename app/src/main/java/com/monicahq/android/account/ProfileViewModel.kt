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
import com.monicahq.android.contact.AvatarRepository
import com.monicahq.android.contact.PhotoCheck
import com.monicahq.android.contact.PhotoSource
import com.monicahq.android.contact.checkPhoto
import com.monicahq.android.network.ApiResult
import com.monicahq.android.vault.personInitials
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Profile: the person's photo, names, email address and the deletion of their account, as on the
 * web's profile page (specs/017-settings-menu-profile). Every change needs the instance. The password
 * the email change and the deletion ask for lives only in [uiState] while its dialog is open (FR-013).
 */
class ProfileViewModel(
    private val profiles: ProfileRepository,
    private val avatars: AvatarRepository,
    private val photos: PhotoSource,
) : ViewModel() {
    private val state = MutableStateFlow<ProfileUiState>(ProfileUiState.Loading)
    val uiState: StateFlow<ProfileUiState> = state.asStateFlow()

    /** The last person the repository gave, so a refresh failure can show it. */
    private var latest: Profile? = null

    init {
        viewModelScope.launch { profiles.profile.filterNotNull().collect(::show) }
        viewModelScope.launch {
            profiles.profile
                .map { profile -> profile?.photoUrl?.let { it to profile.photoVersion } }
                .distinctUntilChanged()
                .collect { wanted ->
                    val avatar = wanted?.let { avatars.avatar(it.first) }
                    state.update { if (it is ProfileUiState.Ready) it.copy(photo = avatar) else it }
                }
        }
        refresh()
    }

    /** The screen could not be read: ask again. */
    fun tryAgain() {
        state.value = ProfileUiState.Loading
        refresh()
    }

    private fun refresh() {
        viewModelScope.launch {
            val result = profiles.refresh()
            val profile = latest
            if (result is ApiResult.Failed && state.value is ProfileUiState.Loading) {
                // Without the date of a copy, there is nothing honest to show: say the instance failed.
                state.value =
                    if (profile?.user?.syncedAt != null) ready(profile.copy(isCopy = true)) else ProfileUiState.Failed(result.error)
            }
        }
    }

    /** The repository's person changed: shown once known, drafts kept where the person typed. */
    private fun show(profile: Profile) {
        latest = profile
        state.update { current ->
            when (current) {
                is ProfileUiState.Ready -> {
                    current.copy(
                        initials = personInitials(profile.user.name),
                        hasPhoto = profile.photoUrl != null,
                        saved = profile.user,
                        firstName = if (current.firstName == current.saved.firstName) profile.user.firstName else current.firstName,
                        lastName = if (current.lastName == current.saved.lastName) profile.user.lastName else current.lastName,
                        email = if (current.email == current.saved.email) profile.user.email else current.email,
                        features = profile.features,
                        staleSince = staleSince(profile),
                    )
                }

                // Shown at once when the instance already answered in this session, else after the refresh.
                else -> {
                    if (profiles.answered() || (profile.isCopy && profile.user.syncedAt != null)) ready(profile) else current
                }
            }
        }
    }

    private fun ready(profile: Profile) =
        ProfileUiState.Ready(
            initials = personInitials(profile.user.name),
            hasPhoto = profile.photoUrl != null,
            saved = profile.user,
            firstName = profile.user.firstName,
            lastName = profile.user.lastName,
            email = profile.user.email,
            features = profile.features,
            staleSince = staleSince(profile),
        )

    private fun staleSince(profile: Profile): Long? = if (profile.isCopy) profile.user.syncedAt else null

    private fun ready(change: (ProfileUiState.Ready) -> ProfileUiState.Ready) {
        state.update { if (it is ProfileUiState.Ready) change(it) else it }
    }

    // The names (US2)

    fun nameChanged(
        key: NameKey,
        value: String,
    ) = ready {
        when (key) {
            NameKey.First -> it.copy(firstName = value, nameErrors = it.nameErrors - key)
            NameKey.Last -> it.copy(lastName = value, nameErrors = it.nameErrors - key)
        }
    }

    fun saveName() {
        val current = state.value as? ProfileUiState.Ready ?: return
        if (!current.canSaveName) return
        ready { it.copy(nameWork = Work.Sending, nameErrors = emptyMap(), nameError = null, nameFailure = null) }
        viewModelScope.launch {
            val result = profiles.saveName(current.firstName.trim(), current.lastName.trim())
            ready {
                val idle = it.copy(nameWork = Work.Idle)
                when (result) {
                    is ApiResult.Success -> {
                        val user = result.value.user
                        idle.copy(saved = user, firstName = user.firstName, lastName = user.lastName, message = ProfileMessage.NameSaved)
                    }

                    is ApiResult.Invalid -> {
                        val fields = NameKey.entries.mapNotNull { key -> result.fields[key.key]?.let { key to it } }.toMap()
                        idle.copy(nameErrors = fields, nameError = result.message.takeIf { fields.isEmpty() })
                    }

                    is ApiResult.Failed -> {
                        idle.copy(nameFailure = result.error)
                    }

                    else -> {
                        idle
                    }
                }
            }
        }
    }

    // The photo (US3)

    /** The person picked a photo, or came back without one ([uri] null). */
    fun photoPicked(uri: String?) {
        uri ?: return
        val current = state.value as? ProfileUiState.Ready ?: return
        if (!current.canChoosePhoto) return
        ready { it.copy(photoWork = PhotoWork.Uploading, photoMessage = null) }
        viewModelScope.launch {
            val picked = photos.read(uri)
            val check = picked?.let { checkPhoto(it) }
            if (check !is PhotoCheck.Ok) {
                val message =
                    when (check) {
                        null -> PhotoMessage.Unreadable
                        PhotoCheck.TooBig -> PhotoMessage.TooBig
                        else -> PhotoMessage.WrongType
                    }
                return@launch ready { it.copy(photoWork = PhotoWork.None, photoMessage = message) }
            }
            photoAnswered(profiles.putPhoto(check.bytes, check.mediaType), ProfileMessage.PhotoSaved)
        }
    }

    fun askRemovePhoto() = ready { if (it.canRemovePhoto) it.copy(dialog = ProfileDialog.RemovePhoto) else it }

    fun confirmRemovePhoto() {
        val current = state.value as? ProfileUiState.Ready ?: return
        if (!current.canRemovePhoto) return
        ready { it.copy(dialog = ProfileDialog.None, photoWork = PhotoWork.Removing, photoMessage = null) }
        viewModelScope.launch { photoAnswered(profiles.removePhoto(), ProfileMessage.PhotoRemoved) }
    }

    private fun photoAnswered(
        result: ApiResult<UserAnswer>,
        done: ProfileMessage,
    ) = ready {
        val idle = it.copy(photoWork = PhotoWork.None)
        when (result) {
            // The answer is shown at once; the photo itself follows when it is fetched.
            is ApiResult.Success -> {
                val photoUrl = result.value.photoUrl
                idle.copy(
                    saved = result.value.user,
                    hasPhoto = photoUrl != null,
                    photo = idle.photo.takeIf { photoUrl != null },
                    message = done,
                )
            }

            is ApiResult.Invalid -> {
                idle.copy(photoMessage = PhotoMessage.Refused(result.fields["photo"] ?: result.message))
            }

            is ApiResult.Failed -> {
                idle.copy(photoMessage = PhotoMessage.Failed(result.error))
            }

            // Monica answers 404 to an upload when the account takes no files right now.
            ApiResult.NotFound -> {
                idle.copy(photoMessage = PhotoMessage.UploadsOff)
            }

            ApiResult.SessionEnded, ApiResult.Discarded -> {
                idle
            }
        }
    }

    // The email address (US4)

    fun emailChanged(value: String) = ready { it.copy(email = value, emailError = null, emailFailure = null) }

    /** Save this address: the password is asked first (research R6). */
    fun saveEmail() =
        ready {
            if (it.canSaveEmail) it.copy(dialog = ProfileDialog.EmailPassword, emailError = null, emailFailure = null) else it
        }

    fun passwordChanged(value: String) = ready { it.copy(password = value, passwordError = null, passwordFailure = null) }

    fun togglePasswordVisible() = ready { it.copy(passwordVisible = !it.passwordVisible) }

    fun confirmEmail() {
        val current = state.value as? ProfileUiState.Ready ?: return
        if (current.dialog != ProfileDialog.EmailPassword || !current.canConfirmPassword) return
        ready { it.copy(emailWork = Work.Sending, passwordError = null, passwordFailure = null) }
        viewModelScope.launch {
            val result = profiles.changeEmail(current.email.trim(), current.password)
            ready {
                val idle = it.copy(emailWork = Work.Idle)
                when (result) {
                    is ApiResult.Success -> {
                        idle.closed().copy(saved = result.value.user, email = result.value.user.email, message = ProfileMessage.EmailSaved)
                    }

                    is ApiResult.Invalid -> {
                        val emailRefusal = result.fields["email"]
                        if (emailRefusal != null && result.fields["password"] == null) {
                            idle.closed().copy(emailError = emailRefusal)
                        } else {
                            idle.copy(password = "", passwordError = result.fields["password"] ?: result.message)
                        }
                    }

                    is ApiResult.Failed -> {
                        idle.copy(passwordFailure = result.error)
                    }

                    else -> {
                        idle.closed()
                    }
                }
            }
        }
    }

    // The account (US5)

    fun askDeleteAccount() = ready { if (it.canDeleteAccount) it.copy(dialog = ProfileDialog.DeleteAccount) else it }

    /** On success the instance has deleted everything: the session ends and the welcome screen shows. */
    fun confirmDeleteAccount() {
        val current = state.value as? ProfileUiState.Ready ?: return
        if (current.dialog != ProfileDialog.DeleteAccount || !current.canConfirmPassword) return
        ready { it.copy(deleting = true, passwordError = null, passwordFailure = null) }
        viewModelScope.launch {
            val result = profiles.deleteAccount(current.password)
            ready {
                val idle = it.copy(deleting = false)
                when (result) {
                    is ApiResult.Success -> {
                        idle.closed()
                    }

                    is ApiResult.Invalid -> {
                        idle.copy(
                            password = "",
                            passwordError =
                                result.fields["password"] ?: result.fields["account"] ?: result.message,
                        )
                    }

                    is ApiResult.Failed -> {
                        idle.copy(passwordFailure = result.error)
                    }

                    else -> {
                        idle.closed()
                    }
                }
            }
        }
    }

    // Dialogs and messages

    /** Closes any dialog; the password typed is forgotten (FR-013). */
    fun dismissDialog() = ready { if (it.emailWork == Work.Sending || it.deleting) it else it.closed() }

    fun messageShown() = ready { it.copy(message = null) }

    private fun ProfileUiState.Ready.closed() =
        copy(dialog = ProfileDialog.None, password = "", passwordVisible = false, passwordError = null, passwordFailure = null)

    companion object {
        val Factory =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MonicaApplication
                    ProfileViewModel(app.profileRepository, app.avatarRepository, app.photoSource)
                }
            }
    }
}
