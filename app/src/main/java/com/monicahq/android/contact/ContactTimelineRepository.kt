/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SessionState
import com.monicahq.android.network.ApiClient
import com.monicahq.android.network.ApiResult
import com.monicahq.android.offline.Cached
import com.monicahq.android.offline.OfflineCopy
import com.monicahq.android.offline.Owner
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder

/**
 * A contact's whole timeline, read page by page from `GET /vaults/{v}/life-events?contact=` with the
 * periods of `GET /vaults/{v}/life-event-slices` (specs/015-contact-timeline/contracts/api.md). The
 * instance filters, orders and counts. Only the unfiltered list is kept on the phone, as a part of the
 * contact's copy, so it is erased with the rest of the contact.
 *
 * The client is taken from [sessions] at each call and never kept, as in the other repositories.
 */
class ContactTimelineRepository(
    private val sessions: SessionManager,
    private val offlineCopy: OfflineCopy,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** The unfiltered timeline kept on the phone, shown before (or instead of) the instance's answer. */
    suspend fun cached(
        vaultId: String,
        contactId: String,
    ): Cached<WholeTimeline>? {
        val kept = offlineCopy.contacts.one(vaultId, contactId, ContactPart.WholeTimeline) ?: return null
        return (kept.value as? WholeTimeline)?.let { Cached(it, kept.syncedAt) }
    }

    /** The first page of the timeline under [filter], with its periods. Both answer, or it fails. */
    suspend fun firstPage(
        vaultId: String,
        contactId: String,
        filter: TimelineFilter,
    ): ApiResult<WholeTimeline> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val (page, slices) =
            coroutineScope {
                val page = async { client.get(listPath(vaultId, contactId, filter, 1)) { lifeEventPage(it, contactId) } }
                val slices =
                    async {
                        client.get("/api/v1/vaults/$vaultId/life-event-slices?contact=$contactId" + typeParameter(filter)) {
                            json.decodeFromString(SliceList.serializer(), it)
                        }
                    }
                page.await() to slices.await()
            }
        val failure = page.failure() ?: slices.failure()
        if (failure != null) {
            if (failure == ApiResult.NotFound) offlineCopy.contacts.remove(owner, vaultId, contactId)
            return failure
        }
        val first = (page as ApiResult.Success).value
        val periods = (slices as ApiResult.Success).value
        val timeline =
            WholeTimeline(
                events = first.events.distinctBy { it.id },
                nextPage = null,
                total = first.total,
                slices = periods.data.mapNotNull { it.toSlice() },
                today = periods.meta.today,
            ).withNext(page = 1, received = first.received)
        keep(owner, vaultId, contactId, filter, timeline)
        return ApiResult.Success(timeline)
    }

    /** The next page after [loaded], appended to it; a life event already loaded is dropped. */
    suspend fun nextPage(
        vaultId: String,
        contactId: String,
        filter: TimelineFilter,
        loaded: WholeTimeline,
    ): ApiResult<WholeTimeline> {
        val number = loaded.nextPage ?: return ApiResult.Success(loaded)
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val result = client.get(listPath(vaultId, contactId, filter, number)) { lifeEventPage(it, contactId) }
        if (result !is ApiResult.Success) {
            if (result == ApiResult.NotFound) offlineCopy.contacts.remove(owner, vaultId, contactId)
            @Suppress("UNCHECKED_CAST")
            return result as ApiResult<WholeTimeline>
        }
        val known = loaded.events.mapTo(mutableSetOf()) { it.id }
        val events = loaded.events + result.value.events.filter { known.add(it.id) }
        val timeline = loaded.copy(events = events, total = result.value.total).withNext(page = number, received = result.value.received)
        keep(owner, vaultId, contactId, filter, timeline)
        return ApiResult.Success(timeline)
    }

    /** Every life event type of the account, grouped by category for the Event type sheet. Not kept. */
    suspend fun eventTypes(): ApiResult<List<EventTypeGroup>> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val categories =
            client.everyPage("/api/v1/life-event-categories") { body ->
                json.decodeFromString(CategoryList.serializer(), body).let { list ->
                    list.data.mapNotNull { it.toCategory() } to list.meta.total
                }
            }
        if (categories !is ApiResult.Success) {
            @Suppress("UNCHECKED_CAST")
            return categories as ApiResult<List<EventTypeGroup>>
        }
        val types =
            client.everyPage("/api/v1/life-event-types") { body ->
                json.decodeFromString(TypeList.serializer(), body).let { list ->
                    list.data.mapNotNull { it.toType() } to list.meta.total
                }
            }
        if (types !is ApiResult.Success) {
            @Suppress("UNCHECKED_CAST")
            return types as ApiResult<List<EventTypeGroup>>
        }
        return ApiResult.Success(eventTypeGroups(categories.value, types.value))
    }

    /** Reads [path] page after page until every item has come, or a page comes empty. */
    private suspend fun <T> ApiClient.everyPage(
        path: String,
        parse: (String) -> Pair<List<T>, Int>,
    ): ApiResult<List<T>> {
        val items = mutableListOf<T>()
        for (page in 1..MAX_PAGES) {
            val result = get("$path?page=$page&per_page=$MAX_PER_PAGE") { parse(it) }
            if (result !is ApiResult.Success) {
                @Suppress("UNCHECKED_CAST")
                return result as ApiResult<List<T>>
            }
            val (rows, total) = result.value
            items += rows
            if (rows.isEmpty() || page * MAX_PER_PAGE >= total) break
        }
        return ApiResult.Success(items)
    }

    /** Only the whole, unfiltered timeline is kept (research R5). */
    private suspend fun keep(
        owner: Owner,
        vaultId: String,
        contactId: String,
        filter: TimelineFilter,
        timeline: WholeTimeline,
    ) {
        if (!filter.isSet) offlineCopy.contacts.replace(owner, vaultId, contactId, timeline, clock())
    }

    /** Whom an answer will be kept for; taken before the call, so a later sign-out drops the write. */
    private fun owner(): Owner? = (sessions.state.value as? SessionState.SignedIn)?.let { Owner(it.instanceUrl, it.user.id) }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        /** Life events in one page: the API's default. */
        const val PAGE_SIZE = 25

        /** The most the instance gives in one page. */
        const val MAX_PER_PAGE = 100

        /** A safety stop for a list that never ends. */
        const val MAX_PAGES = 50

        fun listPath(
            vaultId: String,
            contactId: String,
            filter: TimelineFilter,
            page: Int,
        ): String =
            "/api/v1/vaults/$vaultId/life-events?contact=$contactId&page=$page&per_page=$PAGE_SIZE" +
                (filter.slice?.let { "&slice=${encode(it)}" } ?: "") + typeParameter(filter)

        fun typeParameter(filter: TimelineFilter): String = filter.typeId?.let { "&life_event_type=${encode(it)}" } ?: ""

        fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}

/** Where the next page starts: none once every life event is loaded, or when a page came empty. */
private fun WholeTimeline.withNext(
    page: Int,
    received: Int,
): WholeTimeline {
    val total = maxOf(total, events.size)
    return copy(total = total, nextPage = if (events.size < total && received > 0) page + 1 else null)
}

/** The failure of a call, or null when it succeeded. */
private fun ApiResult<*>.failure(): ApiResult<WholeTimeline>? =
    @Suppress("UNCHECKED_CAST")
    if (this is ApiResult.Success) null else this as ApiResult<WholeTimeline>

// The instance's answers. A row missing what the screen needs is left out.

@Serializable
private data class SliceList(
    val data: List<SliceObject> = emptyList(),
    val meta: SliceMeta = SliceMeta(),
)

@Serializable
private data class SliceObject(
    val slice: String? = null,
    val count: Int = 0,
)

@Serializable
private data class SliceMeta(
    val today: String = "",
)

private fun SliceObject.toSlice(): TimelineSlice? {
    val slice = slice ?: return null
    val known = slice == UPCOMING || slice == PAST || (slice.length == 4 && slice.all { it.isDigit() })
    return if (known) TimelineSlice(slice, count) else null
}

@Serializable
private data class CategoryList(
    val data: List<CategoryObject> = emptyList(),
    val meta: CountMeta = CountMeta(),
)

@Serializable
private data class CategoryObject(
    val id: String? = null,
    val attributes: CategoryAttributes? = null,
)

@Serializable
private data class CategoryAttributes(
    val name: String? = null,
    val position: Int = 0,
)

private fun CategoryObject.toCategory(): EventCategory? {
    val attributes = attributes ?: return null
    return EventCategory(id ?: return null, attributes.name ?: return null, attributes.position)
}

@Serializable
private data class TypeList(
    val data: List<TypeObject> = emptyList(),
    val meta: CountMeta = CountMeta(),
)

@Serializable
private data class TypeObject(
    val id: String? = null,
    val attributes: TypeAttributes? = null,
)

@Serializable
private data class TypeAttributes(
    @SerialName("life_event_category_id") val categoryId: String? = null,
    val name: String? = null,
    val position: Int = 0,
)

private fun TypeObject.toType(): EventType? {
    val attributes = attributes ?: return null
    return EventType(id ?: return null, attributes.categoryId, attributes.name ?: return null, attributes.position)
}

@Serializable
private data class CountMeta(
    val total: Int = 0,
)
