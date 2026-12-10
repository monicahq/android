/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.vault

import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SessionState
import com.monicahq.android.network.ApiClient
import com.monicahq.android.network.ApiResult
import com.monicahq.android.offline.Cached
import com.monicahq.android.offline.OfflineCopy
import com.monicahq.android.offline.Owner
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import java.util.concurrent.TimeUnit

/**
 * The sections of a vault's dashboard, read from the instance's vault endpoints and kept on the
 * phone, one section at a time (specs/006-vault-detail/contracts/vault-dashboard.md). The
 * endpoints live here while the dashboard is their only reader; they move to their own
 * repositories when the timeline, reminders and contacts screens arrive (research R3).
 *
 * The client is taken from [sessions] at each call and never kept, as in [VaultRepository].
 */
class VaultDashboardRepository(
    private val sessions: SessionManager,
    private val offlineCopy: OfflineCopy,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** The section kept on the phone, shown before (or instead of) the instance's answer. */
    suspend fun cachedSection(
        vaultId: String,
        kind: SectionKind,
    ): Cached<SectionContent>? = offlineCopy.sections.one(vaultId, kind)

    /**
     * One section of the vault, from the instance, kept on the phone when it answers. Recently viewed
     * on an instance without `sort=last-viewed` answers [ApiResult.Invalid].
     */
    suspend fun section(
        vaultId: String,
        kind: SectionKind,
    ): ApiResult<SectionContent> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val result =
            when (kind) {
                SectionKind.Timeline -> {
                    client.get("/api/v1/vaults/$vaultId/life-events?slice=past&per_page=${SectionContent.ROWS_SHOWN}") {
                        json.decodeFromString(LifeEventPage.serializer(), it).toSection()
                    }
                }

                SectionKind.Attention -> {
                    client.get("/api/v1/vaults/$vaultId/reminder-occurrences?per_page=${SectionContent.ROWS_SHOWN}") {
                        json.decodeFromString(OccurrencePage.serializer(), it).toSection()
                    }
                }

                SectionKind.Favourites -> {
                    client.get("/api/v1/vaults/$vaultId/contacts?filter=favourites&per_page=${SectionContent.ROWS_SHOWN}") {
                        json.decodeFromString(ContactPage.serializer(), it).toFavourites(client.avatarBase(vaultId))
                    }
                }

                SectionKind.Recent -> {
                    client.get("/api/v1/vaults/$vaultId/contacts?sort=last-viewed&direction=desc&per_page=${SectionContent.RECENT_MAX}") {
                        json.decodeFromString(ContactPage.serializer(), it).toRecent(client.avatarBase(vaultId))
                    }
                }
            }
        if (result is ApiResult.Success) offlineCopy.sections.replace(owner, vaultId, result.value, clock())
        return result
    }

    /** Whom an answer will be kept for; taken before the call, so a later sign-out drops the write. */
    private fun owner(): Owner? = (sessions.state.value as? SessionState.SignedIn)?.let { Owner(it.instanceUrl, it.user.id) }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** Where the photos of a vault's contacts are served: the address the API documents for a key. */
private fun ApiClient.avatarBase(vaultId: String): String = "$instanceUrl/api/v1/vaults/$vaultId/contacts"

@Serializable
private data class SectionPageMeta(
    val total: Int = 0,
)

@Serializable
private data class LifeEventPage(
    val data: List<LifeEventObject> = emptyList(),
    val meta: SectionPageMeta = SectionPageMeta(),
)

@Serializable
private data class LifeEventObject(
    val id: String? = null,
    val attributes: LifeEventAttributes? = null,
)

@Serializable
private data class LifeEventAttributes(
    val name: String? = null,
    val participants: List<Participant> = emptyList(),
    @SerialName("happened_on") val happenedOn: String? = null,
    @SerialName("date_precision") val datePrecision: String? = null,
)

@Serializable
private data class Participant(
    val name: String? = null,
)

@Serializable
private data class OccurrencePage(
    val data: List<OccurrenceObject> = emptyList(),
    val meta: SectionPageMeta = SectionPageMeta(),
)

@Serializable
private data class OccurrenceObject(
    val id: String? = null,
    val attributes: OccurrenceAttributes? = null,
)

@Serializable
private data class OccurrenceAttributes(
    val name: String? = null,
    val date: String? = null,
    val category: String? = null,
    val subject: SubjectObject? = null,
)

@Serializable
private data class SubjectObject(
    val type: String? = null,
    val id: String? = null,
    val name: String? = null,
)

@Serializable
private data class ContactPage(
    val data: List<ContactObject> = emptyList(),
    val meta: SectionPageMeta = SectionPageMeta(),
)

@Serializable
private data class ContactObject(
    val id: String? = null,
    val attributes: ContactAttributes? = null,
)

@Serializable
private data class ContactAttributes(
    val name: String? = null,
    /** Only whether it is null matters: the photo is fetched from the contact's avatar address. */
    val avatar: JsonElement? = null,
    /** Seconds since 1970. */
    @SerialName("last_consulted_at") val lastConsultedAt: Long? = null,
)

// A row missing what the screen needs is left out rather than failing the whole section.

private fun LifeEventPage.toSection(): TimelineSection {
    val rows =
        data
            .mapNotNull { event ->
                val id = event.id ?: return@mapNotNull null
                val attributes = event.attributes ?: return@mapNotNull null
                TimelineEntry(
                    id = id,
                    name = attributes.name ?: return@mapNotNull null,
                    participants = attributes.participants.mapNotNull { it.name },
                    happenedOn = attributes.happenedOn?.takeIf { isIsoDate(it) } ?: return@mapNotNull null,
                    precision = datePrecision(attributes.datePrecision),
                )
            }.take(SectionContent.ROWS_SHOWN)
    return TimelineSection(total = maxOf(meta.total, rows.size), rows = rows)
}

private fun OccurrencePage.toSection(): AttentionSection {
    val rows =
        data
            .mapNotNull { occurrence ->
                val attributes = occurrence.attributes ?: return@mapNotNull null
                AttentionDate(
                    id = occurrence.id,
                    name = attributes.name ?: return@mapNotNull null,
                    subject = attributes.subject?.toSubject(),
                    date = attributes.date?.takeIf { isIsoDate(it) } ?: return@mapNotNull null,
                    category = attentionCategory(attributes.category),
                )
            }.take(SectionContent.ROWS_SHOWN)
    return AttentionSection(total = maxOf(meta.total, rows.size), rows = rows)
}

private fun SubjectObject.toSubject(): Subject? {
    val id = id ?: return null
    val name = name ?: return null
    val type =
        when (type) {
            "contact" -> SubjectType.Contact
            "group" -> SubjectType.Group
            else -> SubjectType.Entity
        }
    return Subject(type, id, name)
}

private fun ContactPage.toFavourites(avatarBase: String): FavouritesSection {
    val rows = data.mapNotNull { it.toPersonRow(avatarBase) }.take(SectionContent.ROWS_SHOWN)
    return FavouritesSection(total = maxOf(meta.total, rows.size), rows = rows)
}

/** The contacts viewed, latest first; those never viewed come last and are left out, as on the web. */
private fun ContactPage.toRecent(avatarBase: String): RecentSection {
    val viewed = data.mapNotNull { it.toPersonRow(avatarBase) }.filter { it.viewedAt != null }.take(SectionContent.RECENT_MAX)
    return RecentSection(total = viewed.size, rows = viewed.take(SectionContent.ROWS_SHOWN))
}

private fun ContactObject.toPersonRow(avatarBase: String): PersonRow? {
    val id = id ?: return null
    val attributes = attributes ?: return null
    return PersonRow(
        id = id,
        name = attributes.name ?: return null,
        avatarUrl = if (attributes.avatar == null || attributes.avatar is JsonNull) null else "$avatarBase/$id/avatar",
        viewedAt = attributes.lastConsultedAt?.let { TimeUnit.SECONDS.toMillis(it) },
    )
}

private fun datePrecision(value: String?): DatePrecision =
    when (value) {
        "day" -> DatePrecision.Day
        "month" -> DatePrecision.Month
        "year" -> DatePrecision.Year
        "decade" -> DatePrecision.Decade
        else -> DatePrecision.Unknown
    }

private fun attentionCategory(value: String?): AttentionCategory =
    when (value) {
        "overdue" -> AttentionCategory.Overdue
        "today" -> AttentionCategory.Today
        else -> AttentionCategory.Upcoming
    }

private fun isIsoDate(value: String): Boolean = runCatching { java.time.LocalDate.parse(value) }.isSuccess
