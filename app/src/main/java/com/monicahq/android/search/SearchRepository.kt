/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.search

import com.monicahq.android.auth.AuthError
import com.monicahq.android.auth.SessionManager
import com.monicahq.android.contact.LinkedRecord
import com.monicahq.android.contact.PeopleFilter
import com.monicahq.android.contact.RecordKind
import com.monicahq.android.contact.RelationTarget
import com.monicahq.android.network.ApiResult
import com.monicahq.android.offline.OfflineCopy
import com.monicahq.android.vault.Vault
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.text.Collator

/** How a search ended. */
sealed interface SearchOutcome {
    data class Found(
        val results: SearchResults,
    ) : SearchOutcome

    /** Offline, and no People list of the scope is kept on the phone (FR-015b). */
    data object NeedsConnection : SearchOutcome

    /** The instance's search engine cannot be reached (FR-016). */
    data object Unavailable : SearchOutcome

    /** The instance found the text too short, should its rule ever differ from the app's. */
    data object TooShort : SearchOutcome

    data class Failed(
        val error: AuthError,
    ) : SearchOutcome

    /** The session ended, or the answer belongs to an older one: nothing to show. */
    data object Discarded : SearchOutcome
}

/**
 * The vault search, people only (specs/008-contact-search/contracts/vault-search.md). Online, the
 * instance answers and nothing is kept (FR-015). When it cannot be reached, the first page is
 * searched in the People lists already kept on the phone instead (research R3).
 *
 * The client is taken from [sessions] at each call and never kept, as in `PeopleRepository`.
 */
class SearchRepository(
    private val sessions: SessionManager,
    private val offlineCopy: OfflineCopy,
    private val collator: () -> Collator = { Collator.getInstance() },
) {
    /** Page [page] of the people [text] finds in [scope], added after [loaded] (ignored for page 1). */
    suspend fun search(
        vaultId: String,
        text: String,
        scope: SearchScope,
        page: Int,
        loaded: SearchResults?,
    ): SearchOutcome {
        val client = sessions.apiClient() ?: return SearchOutcome.Discarded
        val query = text.trim().take(SEARCH_MAX_LENGTH)
        val path =
            "/api/v1/vaults/$vaultId/search?query=${URLEncoder.encode(query, "UTF-8")}&scope=${scope.apiValue}" +
                "&group=people&page=$page&per_page=$PAGE_SIZE"
        val result =
            client.get(path) { body ->
                val answer = json.decodeFromString(SearchAnswer.serializer(), body)
                val group = answer.data.firstOrNull { it.group == PEOPLE }
                val found = group?.results.orEmpty().mapNotNull { it.toPerson() }
                val before = if (page > 1) loaded?.people.orEmpty() else emptyList()
                val known = before.mapTo(mutableSetOf()) { it.id }
                val people = before + found.filter { known.add(it.id) }
                SearchResults(
                    people = people,
                    total = maxOf(group?.total ?: 0, people.size),
                    // An empty page ends the list, even short of the total.
                    nextPage = group?.nextPage?.takeIf { found.isNotEmpty() },
                )
            }
        return when (result) {
            is ApiResult.Success -> SearchOutcome.Found(result.value)
            is ApiResult.Invalid -> SearchOutcome.TooShort
            ApiResult.NotFound -> SearchOutcome.Failed(AuthError.ServerError)
            ApiResult.SessionEnded, ApiResult.Discarded -> SearchOutcome.Discarded
            is ApiResult.Failed -> failed(result.error, vaultId, query, scope, page)
        }
    }

    /**
     * What a relation field may name, found by [text] in the vault (specs/016-contact-section-edit,
     * research R7): contacts with [target] of kind contact, records of one kind with its id, or of any
     * kind without. Online only, nothing kept (server search). A text too short finds nothing.
     */
    suspend fun findForField(
        vaultId: String,
        text: String,
        target: RelationTarget,
    ): ApiResult<List<LinkedRecord>> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val query = text.trim().take(SEARCH_MAX_LENGTH)
        val group =
            when {
                target.kind == RecordKind.Contact -> "&group=$PEOPLE"
                target.entityTypeId != null -> "&group=$ENTITY_GROUP${target.entityTypeId}"
                else -> ""
            }
        val path = "/api/v1/vaults/$vaultId/search?query=${URLEncoder.encode(query, "UTF-8")}&per_page=$PAGE_SIZE$group"
        val result =
            client.get(path) { body ->
                json.decodeFromString(SearchAnswer.serializer(), body).data.flatMap { found ->
                    val key = found.group.orEmpty()
                    val wanted = if (target.kind == RecordKind.Contact) key == PEOPLE else key.startsWith(ENTITY_GROUP)
                    if (!wanted) return@flatMap emptyList()
                    found.results.mapNotNull { it.toRecord(found.label) }
                }
            }
        return if (result is ApiResult.Invalid) ApiResult.Success(emptyList()) else result
    }

    private suspend fun failed(
        error: AuthError,
        vaultId: String,
        query: String,
        scope: SearchScope,
        page: Int,
    ): SearchOutcome =
        when {
            error == AuthError.Unavailable -> SearchOutcome.Unavailable

            // Offline: only the first page falls back; a later one offers Try again under the rows.
            page == 1 && (error == AuthError.Unreachable || error == AuthError.Timeout) -> offline(vaultId, query, scope)

            else -> SearchOutcome.Failed(error)
        }

    /** The kept People lists of the scope, searched on the phone (FR-015a). */
    private suspend fun offline(
        vaultId: String,
        query: String,
        scope: SearchScope,
    ): SearchOutcome {
        val vaults: List<Vault> =
            when (scope) {
                SearchScope.Vault -> {
                    listOfNotNull(offlineCopy.vaults.one(vaultId)?.value)
                }

                SearchScope.Account -> {
                    offlineCopy.vaults
                        .all()
                        ?.value
                        .orEmpty()
                }
            }
        val lists: List<Pair<KeptPeople, Long>> =
            vaults.flatMap { vault ->
                PeopleFilter.entries.mapNotNull { filter ->
                    offlineCopy.people.one(vault.id, filter)?.let { KeptPeople(vault.id, vault.name, it.value) to it.syncedAt }
                }
            }
        if (lists.isEmpty()) return SearchOutcome.NeedsConnection
        val people = offlineResults(lists.map { it.first }, words(query), collator())
        return SearchOutcome.Found(
            SearchResults(people = people, total = people.size, nextPage = null, offlineSince = lists.minOf { it.second }),
        )
    }

    companion object {
        /** The instance's default page size (research R9). */
        const val PAGE_SIZE = 25
        private const val PEOPLE = "people"
        private const val ENTITY_GROUP = "entity-type-"
        private val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
private data class SearchAnswer(
    val data: List<SearchGroup> = emptyList(),
)

@Serializable
private data class SearchGroup(
    val group: String? = null,
    val label: String? = null,
    val total: Int = 0,
    @SerialName("next_page") val nextPage: Int? = null,
    val results: List<SearchRecord> = emptyList(),
)

@Serializable
private data class SearchRecord(
    val type: String? = null,
    val id: String? = null,
    val name: String? = null,
    val vault: SearchVault? = null,
    val archived: Boolean = false,
    val matched: SearchMatched? = null,
)

@Serializable
private data class SearchVault(
    val id: String? = null,
    val name: String? = null,
)

@Serializable
private data class SearchMatched(
    val label: String? = null,
    val excerpt: String? = null,
)

/** A record that is not a contact, or misses what its row needs, is left out rather than failing the page. */
private fun SearchRecord.toPerson(): PersonFound? {
    if (type != "contact") return null
    return PersonFound(
        id = id ?: return null,
        name = name ?: return null,
        vaultId = vault?.id ?: return null,
        vaultName = vault.name.orEmpty(),
        archived = archived,
        matched = matched?.label?.let { Matched(it, matched.excerpt) },
    )
}

/** A record a relation can name; a contact or an entity, [kind] the name of the group it was found in. */
private fun SearchRecord.toRecord(kind: String?): LinkedRecord? {
    val id = id ?: return null
    val name = name ?: return null
    return when (type) {
        "contact" -> LinkedRecord(RecordKind.Contact, id, name)
        "entity" -> LinkedRecord(RecordKind.Entity, id, name, entityType = kind)
        else -> null
    }
}
