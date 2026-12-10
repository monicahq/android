/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SessionState
import com.monicahq.android.network.ApiResult
import com.monicahq.android.offline.Cached
import com.monicahq.android.offline.OfflineCopy
import com.monicahq.android.offline.Owner
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * The people of a vault, read from `GET /vaults/{vault}/contacts` and kept on the phone one filter
 * at a time (specs/007-people-list/contracts/people-list.md). The instance orders, filters, searches
 * and counts; this only reads its answers.
 *
 * The client is taken from [sessions] at each call and never kept, as in `VaultRepository`.
 */
class PeopleRepository(
    private val sessions: SessionManager,
    private val offlineCopy: OfflineCopy,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** The filter's list kept on the phone, shown before (or instead of) the instance's answer. */
    suspend fun cached(
        vaultId: String,
        filter: PeopleFilter,
    ): Cached<PeopleList>? = offlineCopy.people.one(vaultId, filter)

    /**
     * Page [page] of the filter, matching [query] when it is not blank, added after [loaded] (the
     * pages before it; ignored for the first page). A person already loaded is dropped, should the
     * list have moved on the web meanwhile. Without a search, the whole list loaded so far is kept.
     */
    suspend fun page(
        vaultId: String,
        filter: PeopleFilter,
        query: String,
        page: Int,
        loaded: PeopleList?,
    ): ApiResult<PeopleList> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val search = query.trim()
        val path =
            "/api/v1/vaults/$vaultId/contacts?filter=${filter.apiValue}&sort=name&direction=asc&page=$page" +
                "&per_page=${PeopleList.PAGE_SIZE}" + search.asParameter()
        val avatarBase = "${client.instanceUrl}/api/v1/vaults/$vaultId/contacts"
        val result =
            client.get(path) { body ->
                val answer = json.decodeFromString(ContactListPage.serializer(), body)
                val before = if (page > 1) loaded?.rows.orEmpty() else emptyList()
                val known = before.mapTo(mutableSetOf()) { it.id }
                val rows = before + answer.data.mapNotNull { it.toPerson(avatarBase) }.filter { known.add(it.id) }
                val total = maxOf(answer.meta.total, rows.size)
                PeopleList(
                    filter = filter,
                    rows = rows,
                    total = total,
                    // An empty page ends the list, even short of the total.
                    nextPage = if (rows.size < total && answer.data.isNotEmpty()) page + 1 else null,
                )
            }
        if (result is ApiResult.Success && search.isEmpty()) offlineCopy.people.replace(owner, vaultId, result.value, clock())
        return result
    }

    /** How many people the filter holds, matching [query] when it is not blank. */
    suspend fun total(
        vaultId: String,
        filter: PeopleFilter,
        query: String = "",
    ): ApiResult<Int> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        return client.get("/api/v1/vaults/$vaultId/contacts?filter=${filter.apiValue}&per_page=1" + query.trim().asParameter()) { body ->
            val answer = json.decodeFromString(ContactListPage.serializer(), body)
            maxOf(answer.meta.total, answer.data.size)
        }
    }

    /** Whom an answer will be kept for; taken before the call, so a later sign-out drops the write. */
    private fun owner(): Owner? = (sessions.state.value as? SessionState.SignedIn)?.let { Owner(it.instanceUrl, it.user.id) }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

private fun String.asParameter(): String = if (isEmpty()) "" else "&query=" + URLEncoder.encode(this, "UTF-8")

@Serializable
private data class ContactListPage(
    val data: List<ListedContact> = emptyList(),
    val meta: ListMeta = ListMeta(),
)

@Serializable
private data class ListMeta(
    val total: Int = 0,
)

@Serializable
private data class ListedContact(
    val id: String? = null,
    val attributes: ListedAttributes? = null,
    val columns: List<ListedColumn> = emptyList(),
)

@Serializable
private data class ListedAttributes(
    val name: String? = null,
    @SerialName("avatar_colour") val avatarColour: String? = null,
    /** Only whether it is null matters: the photo is fetched from the contact's avatar address. */
    val avatar: JsonElement? = null,
    @SerialName("is_favourite") val isFavourite: Boolean = false,
    @SerialName("is_partial") val isPartial: Boolean = false,
    @SerialName("is_me") val isMe: Boolean = false,
    /** Seconds since 1970. */
    @SerialName("last_interaction_at") val lastInteractionAt: Long? = null,
)

@Serializable
private data class ListedColumn(
    val source: String? = null,
    val values: List<String> = emptyList(),
)

/** A contact missing what its row needs is left out rather than failing the page. */
private fun ListedContact.toPerson(avatarBase: String): PersonListed? {
    val id = id ?: return null
    val attributes = attributes ?: return null
    return PersonListed(
        id = id,
        name = attributes.name ?: return null,
        avatarUrl = if (attributes.avatar == null || attributes.avatar is JsonNull) null else "$avatarBase/$id/avatar",
        colour = faceColour(attributes.avatarColour),
        isFavourite = attributes.isFavourite,
        isPartial = attributes.isPartial,
        isMe = attributes.isMe,
        // Last spoke has its own place on the right of the row (research R5).
        details = columns.filter { it.source != LAST_SPOKE }.flatMap { it.values }.filter { it.isNotBlank() },
        lastSpokeAt = attributes.lastInteractionAt?.let { TimeUnit.SECONDS.toMillis(it) },
    )
}

private const val LAST_SPOKE = "last-spoke"
