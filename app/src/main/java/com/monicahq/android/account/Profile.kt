/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import com.monicahq.android.auth.AuthError
import com.monicahq.android.auth.SignedInUser
import com.monicahq.android.contact.Avatar
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the instance lets the person change about themselves from the app (specs/017-settings-menu-profile,
 * research R5). An instance without the profile endpoints of Monica's Story 0 only takes the name.
 */
data class ProfileFeatures(
    /** The photo, the email address and the account can be changed from the app. */
    val available: Boolean,
    /** The account may upload files right now (the photo). */
    val uploads: Boolean,
    /** The password check can be met: false for an account made through SSO or a passkey. */
    val hasPassword: Boolean,
    /** Deleting the account stops a paid subscription. */
    val hasSubscription: Boolean,
) {
    companion object {
        /** An older instance: the name only. */
        val none = ProfileFeatures(available = false, uploads = false, hasPassword = false, hasSubscription = false)
    }
}

/** A user answer of the instance (`GET`/`PUT /me` and the profile endpoints). */
data class UserAnswer(
    val user: SignedInUser,
    /** The address of the person's photo (96 px), or null without one. Kept in memory only. */
    val photoUrl: String?,
    val features: ProfileFeatures,
)

/** The signed-in person as the app shows them: the menu's header, the account button and Profile. */
data class Profile(
    val user: SignedInUser,
    val photoUrl: String?,
    val features: ProfileFeatures,
    /** True when the instance could not be asked: [user] is the copy kept with the session. */
    val isCopy: Boolean,
    /** Counts the photo's changes: its address stays the same, so this says when to fetch it again. */
    val photoVersion: Int = 0,
)

/** Reads a user answer; [syncedAt] is when it arrived (phone clock, ms). */
fun parseUserAnswer(
    body: String,
    syncedAt: Long? = null,
): UserAnswer {
    val user = json.decodeFromString(UserJson.serializer(), body).data
    val attributes = user.attributes
    val first = attributes.firstName.orEmpty()
    val last = attributes.lastName.orEmpty()
    val name = listOf(first, last).filter { it.isNotBlank() }.joinToString(" ").trim()
    val features =
        if (attributes.hasPhoto == null) {
            ProfileFeatures.none
        } else {
            ProfileFeatures(
                available = true,
                uploads = attributes.uploadsAvailable ?: false,
                hasPassword = attributes.hasPassword ?: true,
                hasSubscription = attributes.hasSubscription ?: false,
            )
        }
    return UserAnswer(
        user =
            SignedInUser(
                id = user.id,
                name = name.ifEmpty { attributes.email },
                email = attributes.email,
                timezone = attributes.timezone,
                firstName = first,
                lastName = last,
                emailVerified = attributes.emailVerified ?: true,
                syncedAt = syncedAt,
                preferences =
                    AccountPreferences(
                        locale = attributes.locale,
                        timeFormat = TimeFormat.of(attributes.timeFormat),
                        dateFormat = DateFormat.of(attributes.dateFormat),
                        numberFormat = NumberFormat.of(attributes.numberFormat),
                        usesReadableAddresses = attributes.usesReadableAddresses,
                        showsVaultList = attributes.showsVaultList ?: true,
                    ),
            ),
        photoUrl = user.links?.photo?.takeIf { attributes.hasPhoto == true },
        features = features,
    )
}

private val json = Json { ignoreUnknownKeys = true }

@Serializable
private data class UserJson(
    val data: UserData,
)

@Serializable
private data class UserData(
    val id: String,
    val attributes: UserAttributes,
    val links: UserLinks? = null,
)

@Serializable
private data class UserAttributes(
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    val email: String,
    val timezone: String? = null,
    @SerialName("email_verified") val emailVerified: Boolean? = null,
    /** Absent on an instance without Monica's profile endpoints (research R5). */
    @SerialName("has_photo") val hasPhoto: Boolean? = null,
    @SerialName("has_password") val hasPassword: Boolean? = null,
    @SerialName("uploads_available") val uploadsAvailable: Boolean? = null,
    @SerialName("has_subscription") val hasSubscription: Boolean? = null,
    val locale: String? = null,
    @SerialName("time_format") val timeFormat: String? = null,
    @SerialName("date_format") val dateFormat: String? = null,
    @SerialName("number_format") val numberFormat: String? = null,
    /** Absent on an instance without Monica's preferences endpoints (specs/018, research R6). */
    @SerialName("uses_readable_addresses") val usesReadableAddresses: Boolean? = null,
    @SerialName("shows_vault_list") val showsVaultList: Boolean? = null,
)

@Serializable
private data class UserLinks(
    val photo: String? = null,
)

/**
 * [next]'s preferences with the descriptions of its language and zone: from the instance's lists
 * when known, else kept from [previous] while the language and the zone did not change (research R4).
 */
fun describe(
    next: SignedInUser,
    previous: SignedInUser?,
    languages: List<Language>?,
    zones: List<TimeZoneEntry>?,
): SignedInUser {
    val preferences = next.preferences ?: return next
    val kept = previous?.preferences
    val language =
        languages?.let { currentLanguage(preferences.copy(language = null), it).takeIf { found -> found in it } }
            ?: kept?.language?.takeIf { kept.locale == preferences.locale }
    val place =
        zones?.firstOrNull { it.timezone == next.timezone }?.name
            ?: kept?.place?.takeIf { previous.timezone == next.timezone }
    return next.copy(preferences = preferences.copy(language = language, place = place))
}

/** Something the screen is sending to the instance. */
enum class Work { Idle, Sending }

/** The photo being sent or removed. */
enum class PhotoWork { None, Uploading, Removing }

/** The dialog open on Profile. */
enum class ProfileDialog { None, RemovePhoto, EmailPassword, DeleteAccount }

/** A line under the photo, said to TalkBack at once. */
sealed interface PhotoMessage {
    data object TooBig : PhotoMessage

    data object WrongType : PhotoMessage

    data object Unreadable : PhotoMessage

    data object UploadsOff : PhotoMessage

    /** The instance's own words. */
    data class Refused(
        val message: String,
    ) : PhotoMessage

    data class Failed(
        val error: AuthError,
    ) : PhotoMessage
}

/** A confirmation shown once, in a snackbar. */
enum class ProfileMessage { NameSaved, PhotoSaved, PhotoRemoved, EmailSaved }

/** The two name fields, by the key the instance names them with. */
enum class NameKey(
    val key: String,
) {
    First("first_name"),
    Last("last_name"),
}

/** What Profile shows (specs/017-settings-menu-profile, data-model.md `ProfileUiState`). */
sealed interface ProfileUiState {
    data object Loading : ProfileUiState

    /** Nothing kept and the instance could not be asked. */
    data class Failed(
        val error: AuthError,
    ) : ProfileUiState

    data class Ready(
        val initials: String?,
        val photo: Avatar? = null,
        val hasPhoto: Boolean = false,
        /** The names and the address as the instance holds them. */
        val saved: SignedInUser,
        val firstName: String,
        val lastName: String,
        val email: String,
        val features: ProfileFeatures,
        /** Non-null when the person shown is the copy kept offline: every change is off. */
        val staleSince: Long? = null,
        val nameWork: Work = Work.Idle,
        val nameErrors: Map<NameKey, String> = emptyMap(),
        /** A refusal or failure of the names that is not about one field. */
        val nameError: String? = null,
        val nameFailure: AuthError? = null,
        val photoWork: PhotoWork = PhotoWork.None,
        val photoMessage: PhotoMessage? = null,
        val emailWork: Work = Work.Idle,
        val emailError: String? = null,
        val emailFailure: AuthError? = null,
        val dialog: ProfileDialog = ProfileDialog.None,
        /** Typed in a password dialog; never kept anywhere else, cleared when it closes (FR-013). */
        val password: String = "",
        val passwordVisible: Boolean = false,
        val passwordError: String? = null,
        val passwordFailure: AuthError? = null,
        val deleting: Boolean = false,
        val message: ProfileMessage? = null,
    ) : ProfileUiState {
        /** Online and answered: changes can be sent. */
        val online: Boolean get() = staleSince == null

        /** Save changes: a name changed, the first one not blank, nothing being sent, online. */
        val canSaveName: Boolean
            get() =
                online &&
                    nameWork == Work.Idle &&
                    firstName.isNotBlank() &&
                    (firstName != saved.firstName || lastName != saved.lastName)

        /** The photo can be chosen: the instance has the endpoint and takes files, nothing being sent, online. */
        val canChoosePhoto: Boolean get() = online && features.available && features.uploads && photoWork == PhotoWork.None

        val canRemovePhoto: Boolean get() = online && features.available && hasPhoto && photoWork == PhotoWork.None

        /** Save this address: it changed and is not blank, the instance has the endpoint, online. */
        val canSaveEmail: Boolean
            get() =
                online &&
                    features.available &&
                    features.hasPassword &&
                    emailWork == Work.Idle &&
                    email.isNotBlank() &&
                    email.trim() != saved.email

        /** The password the email change and the deletion ask for cannot be given: say to use the web. */
        val needsWeb: Boolean get() = features.available && !features.hasPassword

        val canDeleteAccount: Boolean get() = online && features.available && features.hasPassword

        /** The confirm button of a password dialog. */
        val canConfirmPassword: Boolean get() = password.isNotEmpty() && emailWork == Work.Idle && !deleting
    }
}
