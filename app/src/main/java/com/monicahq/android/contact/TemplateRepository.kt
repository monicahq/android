/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.auth.SessionManager
import com.monicahq.android.network.ApiClient
import com.monicahq.android.network.ApiResult
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

/**
 * The account's contact templates a contact can move to, each with its published versions
 * (specs/014-contact-edit/research.md, R6). Read when the edit screen opens, never kept on the phone.
 */
class TemplateRepository(
    private val sessions: SessionManager,
) {
    /**
     * Every active contact template with a published version, in the account's order, with its
     * published versions newest first. One failed read fails the whole list.
     */
    suspend fun contactTemplates(): ApiResult<List<ContactTemplate>> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val templates = allPages(client, "/api/v1/templates", TemplateObject.serializer())
        if (templates !is ApiResult.Success) return templates.asFailure()
        val kept =
            templates.value
                .filter { it.attributes.appliesTo == "contact" && it.attributes.isActive && it.attributes.publishedVersionNumber != null }
                .sortedBy { it.attributes.position }
        return ApiResult.Success(
            kept.map { template ->
                val versions = allPages(client, "/api/v1/templates/${template.id}/versions", VersionObject.serializer())
                if (versions !is ApiResult.Success) return versions.asFailure()
                ContactTemplate(
                    id = template.id,
                    name = template.attributes.name.orEmpty(),
                    versions =
                        versions.value
                            .filter { it.attributes.status == "published" }
                            .sortedByDescending { it.attributes.versionNumber }
                            .map {
                                PublishedVersion(
                                    it.id,
                                    it.attributes.versionNumber,
                                    it.attributes.publishedAt?.let(TimeUnit.SECONDS::toMillis),
                                )
                            },
                )
            },
        )
    }

    /** Every item of a paged list, until the instance's total is reached. */
    private suspend fun <T> allPages(
        client: ApiClient,
        path: String,
        item: KSerializer<T>,
    ): ApiResult<List<T>> {
        val items = mutableListOf<T>()
        var page = 1
        while (true) {
            val result = client.get("$path?per_page=$PER_PAGE&page=$page") { json.decodeFromString(TemplateListPage.serializer(item), it) }
            if (result !is ApiResult.Success) return result.asFailure()
            items += result.value.data
            if (result.value.data.isEmpty() || items.size >= result.value.meta.total || page >= MAX_PAGES) return ApiResult.Success(items)
            page++
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val PER_PAGE = 100
        const val MAX_PAGES = 50
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T> ApiResult<*>.asFailure(): ApiResult<T> = this as ApiResult<T>

@Serializable
private data class TemplatePageMeta(
    val total: Int = 0,
)

@Serializable
private data class TemplateListPage<T>(
    val data: List<T> = emptyList(),
    val meta: TemplatePageMeta = TemplatePageMeta(),
)

@Serializable
private data class TemplateObject(
    val id: String,
    val attributes: TemplateAttributes = TemplateAttributes(),
)

@Serializable
private data class TemplateAttributes(
    val name: String? = null,
    @SerialName("applies_to") val appliesTo: String? = null,
    @SerialName("is_active") val isActive: Boolean = false,
    val position: Int = 0,
    @SerialName("published_version_number") val publishedVersionNumber: Int? = null,
)

@Serializable
private data class VersionObject(
    val id: String,
    val attributes: VersionAttributes = VersionAttributes(),
)

@Serializable
private data class VersionAttributes(
    @SerialName("version_number") val versionNumber: Int = 0,
    val status: String? = null,
    /** Seconds since 1970. */
    @SerialName("published_at") val publishedAt: Long? = null,
)
