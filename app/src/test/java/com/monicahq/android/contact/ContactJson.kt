/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// The JSON a Monica instance writes for one contact's page, with the field names of its resources
// (ContactResource, ContactPagesResource, reminder and relationship resources, GroupMembershipResource,
// LifeEventResource), for FakeMonica.ContactFixture (specs/009-contact-page/contracts/contact-page.md).

object ContactJson {
    fun contact(
        id: String,
        name: String,
        initials: String = "CB",
        avatarColour: String = "#a855f7",
        hasAvatar: Boolean = false,
        isFavourite: Boolean = false,
        isArchived: Boolean = false,
        isPartial: Boolean = false,
        isMe: Boolean = false,
        age: Int? = null,
        templateName: String? = "Basic contact",
        lastInteractionAt: Long? = null,
        firstName: String? = null,
        lastName: String? = null,
        nickname: String? = null,
        structureVersionId: Int? = 1,
        /** How many ways the name is written. */
        nameWays: Int = 1,
    ): String =
        buildJsonObject {
            put("type", "contact")
            put("id", id)
            put(
                "attributes",
                buildJsonObject {
                    put("name", name)
                    put("initials", initials)
                    put("avatar_colour", avatarColour)
                    put("avatar", if (hasAvatar) buildJsonObject { put("id", "file-$id") } else JsonNull)
                    put("is_favourite", isFavourite)
                    put("is_archived", isArchived)
                    put("is_partial", isPartial)
                    put("is_me", isMe)
                    put("age", age)
                    put("template_name", templateName)
                    put("last_interaction_at", lastInteractionAt)
                    put("prefix", null as String?)
                    put("first_name", firstName)
                    put("middle_name", null as String?)
                    put("last_name", lastName)
                    put("suffix", null as String?)
                    put("nickname", nickname)
                    put("maiden_name", null as String?)
                    put("structure_version_id", structureVersionId)
                    put("name_representations", JsonArray(List(nameWays) { buildJsonObject { put("position", it + 1) } }))
                },
            )
        }.toString()

    fun page(
        id: String,
        label: String,
        vararg sections: JsonObject,
    ): JsonObject =
        buildJsonObject {
            put("id", id)
            put("key", label.lowercase().replace(' ', '-'))
            put("label", label)
            put("position", 1)
            put("sections", JsonArray(sections.toList()))
        }

    fun pages(vararg pages: JsonObject): String = JsonArray(pages.toList()).toString()

    fun section(
        id: String,
        title: String,
        vararg fields: JsonObject,
    ): JsonObject =
        buildJsonObject {
            put("id", id)
            put("title", title)
            put("position", 1)
            put("fields", JsonArray(fields.toList()))
        }

    fun field(
        id: String,
        label: String,
        type: String = "text",
        value: String? = null,
        input: JsonElement? = value?.let { JsonPrimitive(it) },
        isHidden: Boolean = false,
        fileName: String? = null,
        rows: List<List<JsonObject>>? = null,
        labelWording: String? = null,
        /** Keys an instance with specs/011's additions writes, put as given. */
        extra: JsonObject? = null,
    ): JsonObject =
        buildJsonObject {
            put("id", id)
            put("key", label.lowercase())
            put("label", label)
            put("type", type)
            put("is_required", false)
            put("is_sensitive", isHidden)
            put("is_hidden", isHidden)
            put("value", value)
            put(
                "input",
                input?.let {
                    buildJsonObject {
                        put("value", it)
                        put("label_wording", labelWording)
                    }
                } ?: JsonNull,
            )
            put(
                "file",
                fileName?.let {
                    buildJsonObject {
                        put("id", "file-$id")
                        put("name", it)
                        put("url", "https://monica.test/files/$id")
                    }
                } ?: JsonNull,
            )
            put(
                "rows",
                rows?.let { list ->
                    buildJsonArray {
                        list.forEachIndexed { i, fields ->
                            add(
                                buildJsonObject {
                                    put("id", 100 + i)
                                    put("position", i)
                                    put("fields", JsonArray(fields))
                                },
                            )
                        }
                    }
                } ?: JsonNull,
            )
            extra?.forEach { (key, value) -> put(key, value) }
        }

    fun occurrence(
        id: String,
        reminder: String,
        name: String,
        date: String,
        category: String?,
        answer: String? = null,
        cancelledReason: String? = null,
    ): String =
        buildJsonObject {
            put("type", "reminder_occurrence")
            put("id", id)
            put(
                "attributes",
                buildJsonObject {
                    put("reminder", reminder)
                    put("name", name)
                    put("date", date)
                    put("category", category)
                    put("answer", answer)
                    put("cancelled_reason", cancelledReason)
                },
            )
            put(
                "links",
                buildJsonObject {
                    put("answer", if (answer == null && cancelledReason == null) "https://monica.test/answer/$id" else null)
                },
            )
        }.toString()

    fun reminder(
        id: String,
        cadence: String,
        interval: Int = 1,
    ): String =
        buildJsonObject {
            put("type", "reminder")
            put("id", id)
            put(
                "attributes",
                buildJsonObject {
                    put("cadence", cadence)
                    put("interval", interval)
                },
            )
        }.toString()

    /** A relationship between [a] and [b], each `id to name`. */
    fun relationship(
        id: String,
        typeId: String,
        typeName: String,
        a: Pair<String, String>,
        b: Pair<String, String>,
        roleA: String? = null,
        roleB: String? = null,
        status: String = "current",
        aPartial: Boolean = false,
        bPartial: Boolean = false,
        aPhoto: Boolean? = null,
        bPhoto: Boolean? = null,
    ): String =
        buildJsonObject {
            put("type", "relationship")
            put("id", id)
            put(
                "attributes",
                buildJsonObject {
                    put(
                        "relationship_type",
                        buildJsonObject {
                            put("id", typeId)
                            put("name", typeName)
                            put("is_symmetric", roleA == roleB)
                        },
                    )
                    put("status", status)
                    put("contact_a", person(a, roleA, aPartial, aPhoto))
                    put("contact_b", person(b, roleB, bPartial, bPhoto))
                },
            )
        }.toString()

    private fun person(
        who: Pair<String, String>,
        role: String?,
        partial: Boolean,
        photo: Boolean?,
    ) = buildJsonObject {
        put("id", who.first)
        put("slug", who.second.lowercase().replace(' ', '-'))
        put("name", who.second)
        put("is_partial", partial)
        put("role", role)
        // Null: an instance from before the photos were sent; false: no photo; true: a photo.
        if (photo != null) {
            put("avatar_colour", "#22c55e")
            put("avatar", if (photo) buildJsonObject { put("id", "f-${who.first}") } else JsonNull)
        }
    }

    fun relationshipType(
        id: String,
        behaviour: String?,
    ): String =
        buildJsonObject {
            put("type", "relationship_type")
            put("id", id)
            put("attributes", buildJsonObject { put("system_behavior", behaviour) })
        }.toString()

    fun membership(
        id: String,
        group: String,
        joinedOn: String? = null,
        leftOn: String? = null,
        role: String? = null,
    ): String =
        buildJsonObject {
            put("type", "group_membership")
            put("id", id)
            put(
                "attributes",
                buildJsonObject {
                    put(
                        "group",
                        buildJsonObject {
                            put("id", "g-$id")
                            put("name", group)
                        },
                    )
                    put("role", role)
                    put("joined_on", joinedOn)
                    put("left_on", leftOn)
                    put("is_current", leftOn == null)
                },
            )
        }.toString()

    /** A life event; [participants] are `id to name`, the contact included. */
    fun lifeEvent(
        id: String,
        name: String,
        happenedOn: String,
        participants: List<Pair<String, String>>,
        location: String? = null,
        narrative: String? = null,
        precision: String = "day",
        typeId: String? = null,
    ): String =
        buildJsonObject {
            put("type", "life_event")
            put("id", id)
            put(
                "attributes",
                buildJsonObject {
                    put("name", name)
                    if (typeId != null) {
                        put(
                            "life_event_type",
                            buildJsonObject {
                                put("id", typeId)
                                put("name", typeId)
                            },
                        )
                    }
                    put("happened_on", happenedOn)
                    put("date_precision", precision)
                    put("location", location)
                    put("narrative", narrative)
                    put(
                        "participants",
                        buildJsonArray {
                            participants.forEachIndexed { i, (pid, pname) ->
                                add(
                                    buildJsonObject {
                                        put("id", pid)
                                        put("name", pname)
                                        put("position", i)
                                    },
                                )
                            }
                        },
                    )
                },
            )
        }.toString()

    /** A life event category (`GET /life-event-categories`). */
    fun lifeEventCategory(
        id: String,
        name: String,
        position: Int,
    ): String =
        buildJsonObject {
            put("type", "life_event_category")
            put("id", id)
            put(
                "attributes",
                buildJsonObject {
                    put("name", name)
                    put("position", position)
                    put("is_active", true)
                },
            )
        }.toString()

    /** A life event type (`GET /life-event-types`), filed under [categoryId]. */
    fun lifeEventType(
        id: String,
        name: String,
        categoryId: String,
        position: Int,
    ): String =
        buildJsonObject {
            put("type", "life_event_type")
            put("id", id)
            put(
                "attributes",
                buildJsonObject {
                    put("life_event_category_id", categoryId)
                    put("name", name)
                    put("position", position)
                    put("is_active", true)
                },
            )
        }.toString()
}
