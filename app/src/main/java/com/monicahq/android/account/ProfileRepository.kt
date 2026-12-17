/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SessionState
import com.monicahq.android.auth.SignedInUser
import com.monicahq.android.contact.AvatarRepository
import com.monicahq.android.network.ApiClient
import com.monicahq.android.network.ApiResult
import com.monicahq.android.network.SentFile
import com.monicahq.android.offline.AccountCopy
import com.monicahq.android.offline.Owner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The signed-in person: who they are, their photo and what the instance lets them change
 * (specs/017-settings-menu-profile). The person is kept with the session ([SessionManager.updateUser]),
 * which is the copy read offline (research R4). What the instance offers is kept in memory only, for
 * the session that asked; the photo's address is kept in the offline copy, so the photo shows offline
 * (specs/030-offline-photos).
 */
class ProfileRepository(
    private val sessions: SessionManager,
    private val avatars: AvatarRepository,
    /** Where the photo's address is kept for offline reading; null to keep none. */
    private val copy: AccountCopy? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** What the last answer of the instance said besides the person, for the session that asked. */
    private class Extras(
        val client: ApiClient,
        val photoUrl: String?,
        val features: ProfileFeatures?,
        val isCopy: Boolean,
        val photoVersion: Int,
    )

    private val extras = MutableStateFlow<Extras?>(null)

    /** The instance's languages and zones, for the session that asked (specs/018, research R2). */
    private class Lists(
        val client: ApiClient,
        val languages: List<Language>? = null,
        val zones: List<TimeZoneEntry>? = null,
    )

    @Volatile
    private var lists: Lists? = null

    private fun listsOf(client: ApiClient): Lists = lists?.takeIf { it.client === client } ?: Lists(client)

    /**
     * The person, or null while nobody is signed in. Until the instance answered in this session,
     * [Profile.features] is [ProfileFeatures.none] and [Profile.isCopy] is true only after a failed ask.
     */
    val profile: Flow<Profile?> =
        combine(sessions.state, extras) { state, extras ->
            val signedIn = state as? SessionState.SignedIn ?: return@combine null
            val current = extras?.takeIf { it.client === sessions.apiClient() }
            Profile(
                user = signedIn.user,
                photoUrl = current?.photoUrl,
                features = current?.features ?: ProfileFeatures.none,
                isCopy = current?.isCopy ?: false,
                photoVersion = current?.photoVersion ?: 0,
            )
        }

    /** Whether the instance has described the person in this session (what it offers is known). */
    fun answered(): Boolean {
        val current = extras.value ?: return false
        return current.client === sessions.apiClient() && current.features != null
    }

    /** Asks the instance who the person is now. Offline, the copy kept with the session stays shown. */
    suspend fun refresh(): ApiResult<UserAnswer> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val result = client.get("/api/v1/me") { parseUserAnswer(it, clock()) }
        if (result is ApiResult.Failed) {
            val kept = extras.value?.takeIf { it.client === client }
            // Not yet answered in this session (the app was just opened offline): the address kept on the phone.
            val photoUrl = if (kept != null) kept.photoUrl else copy?.one(AccountPart.Photo)?.value?.takeIf { it.isNotEmpty() }
            extras.value = Extras(client, photoUrl, kept?.features, isCopy = true, photoVersion = kept?.photoVersion ?: 0)
        }
        return keep(client, result)
    }

    /** `PUT /me`: both names at once. */
    suspend fun saveName(
        firstName: String,
        lastName: String,
    ): ApiResult<UserAnswer> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val body =
            buildJsonObject {
                put("first_name", firstName)
                put("last_name", lastName)
            }
        return keep(client, client.put("/api/v1/me", body.toString()) { parseUserAnswer(it, clock()) })
    }

    /**
     * `POST /me/photo`. The photo's address does not change, so the one kept in memory is forgotten. A
     * 404 means the instance takes no files from this account right now (Monica answers so when uploads
     * are off).
     */
    suspend fun putPhoto(
        bytes: ByteArray,
        mediaType: String,
    ): ApiResult<UserAnswer> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val file = SentFile(bytes, mediaType, "photo.${mediaType.substringAfter('/')}")
        val answer = client.postFile("/api/v1/me/photo", "photo", file) { parseUserAnswer(it, clock()) }
        if (answer is ApiResult.Success) answer.value.photoUrl?.let { avatars.forget(it) }
        return keep(client, answer, photoChanged = true)
    }

    /** `DELETE /me/photo`: the person is drawn as their initials again. */
    suspend fun removePhoto(): ApiResult<UserAnswer> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val before = extras.value?.photoUrl
        val answer = client.deleteFor("/api/v1/me/photo") { parseUserAnswer(it, clock()) }
        if (answer is ApiResult.Success && before != null) avatars.forget(before)
        return keep(client, answer, photoChanged = true)
    }

    /** `PUT /me/email`, with the password that proves it is the person (research R6). */
    suspend fun changeEmail(
        email: String,
        password: String,
    ): ApiResult<UserAnswer> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val body =
            buildJsonObject {
                put("email", email)
                put("password", password)
            }
        return keep(client, client.put("/api/v1/me/email", body.toString()) { parseUserAnswer(it, clock()) })
    }

    /**
     * `DELETE /me`, with the password. On success the instance has deleted the account and every token:
     * the session ends here, its copy erased, and the welcome screen says why (research R8).
     */
    suspend fun deleteAccount(password: String): ApiResult<Unit> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val body = buildJsonObject { put("password", password) }
        val result = client.deleteWith("/api/v1/me", body.toString()) { }
        if (result is ApiResult.Success) client.accountDeleted()
        return result
    }

    /** `PUT /me/preferences`: one choice of the Language and formats section (specs/018). */
    suspend fun savePreferences(change: PreferencesChange): ApiResult<UserAnswer> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        return keep(client, client.put("/api/v1/me/preferences", change.toJson()) { parseUserAnswer(it, clock()) })
    }

    /** `PUT /me/timezone`. */
    suspend fun saveTimezone(timezone: String): ApiResult<UserAnswer> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val body = buildJsonObject { put("timezone", timezone) }
        return keep(client, client.put("/api/v1/me/timezone", body.toString()) { parseUserAnswer(it, clock()) })
    }

    /** `PUT /me/vault-list`. */
    suspend fun saveVaultList(shown: Boolean): ApiResult<UserAnswer> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val body = buildJsonObject { put("shows_vault_list", shown) }
        return keep(client, client.put("/api/v1/me/vault-list", body.toString()) { parseUserAnswer(it, clock()) })
    }

    /** `GET /languages`, kept in memory; the person's language is described in the copy. */
    suspend fun languages(): ApiResult<List<Language>> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val result = client.get("/api/v1/languages", ::parseLanguages)
        if (result is ApiResult.Success) {
            lists = Lists(client, languages = result.value, zones = listsOf(client).zones)
            redescribe(client)
        }
        return result
    }

    /** `GET /timezones`, kept in memory; the person's zone is described in the copy. */
    suspend fun timezones(): ApiResult<List<TimeZoneEntry>> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val result = client.get("/api/v1/timezones", ::parseTimeZones)
        if (result is ApiResult.Success) {
            lists = Lists(client, languages = listsOf(client).languages, zones = result.value)
            redescribe(client)
        }
        return result
    }

    private fun storedOwner(): Owner? = (sessions.state.value as? SessionState.SignedIn)?.let { Owner(it.instanceUrl, it.user.id) }

    private fun storedUser(): SignedInUser? = (sessions.state.value as? SessionState.SignedIn)?.user

    /** A list arrived: the stored person's language and zone get their descriptions. */
    private suspend fun redescribe(client: ApiClient) {
        val user = storedUser() ?: return
        val described = describe(user, user, listsOf(client).languages, listsOf(client).zones)
        if (described != user && sessions.apiClient() === client) client.keepUser(described)
    }

    /** Keeps what a successful answer says: the person with the session, the rest in memory. */
    private suspend fun keep(
        client: ApiClient,
        result: ApiResult<UserAnswer>,
        photoChanged: Boolean = false,
    ): ApiResult<UserAnswer> {
        if (result !is ApiResult.Success) return result
        val known = listsOf(client)
        val answer = result.value.copy(user = describe(result.value.user, storedUser(), known.languages, known.zones))
        client.keepUser(answer.user)
        // A list that arrived meanwhile may have been written over: describe again with what is known now.
        redescribe(client)
        if (sessions.apiClient() === client) {
            val version = (extras.value?.takeIf { it.client === client }?.photoVersion ?: 0) + if (photoChanged) 1 else 0
            extras.value = Extras(client, answer.photoUrl, answer.features, isCopy = false, photoVersion = version)
            storedOwner()?.let { copy?.replace(it, AccountPart.Photo, answer.photoUrl.orEmpty(), clock()) }
        }
        return ApiResult.Success(answer)
    }
}
