/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// The JSON a Monica instance writes for templates and their versions (TemplateResource,
// StructureVersionResource), for FakeMonica.templates and FakeMonica.templateVersions.

object TemplateJson {
    fun template(
        id: String,
        name: String,
        appliesTo: String = "contact",
        isActive: Boolean = true,
        position: Int = 1,
        publishedVersionNumber: Int? = 1,
    ): String =
        buildJsonObject {
            put("type", "template")
            put("id", id)
            put(
                "attributes",
                buildJsonObject {
                    put("name", name)
                    put("applies_to", appliesTo)
                    put("is_active", isActive)
                    put("position", position)
                    put("published_version_number", publishedVersionNumber)
                },
            )
        }.toString()

    fun version(
        id: String,
        number: Int,
        status: String = "published",
        /** Seconds since 1970. */
        publishedAt: Long? = 1_700_000_000,
    ): String =
        buildJsonObject {
            put("type", "structure_version")
            put("id", id)
            put(
                "attributes",
                buildJsonObject {
                    put("version_number", number)
                    put("status", status)
                    put("published_at", publishedAt)
                },
            )
        }.toString()
}
