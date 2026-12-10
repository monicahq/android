/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.knowledge

import kotlinx.serialization.json.JsonPrimitive

/** The instance's Knowledge answers, as specs/020-knowledge-folders-notes/contracts/api.md shows them. */
object KnowledgeJson {
    /** One `data` object of `GET /knowledge/folders`; [notes] and [lists] are `id to title`. */
    fun folder(
        id: String,
        name: String,
        position: Int = 1,
        notes: List<Pair<String, String>> = emptyList(),
        lists: List<Pair<String, String>> = emptyList(),
    ): String =
        """{"type":"knowledge_folder","id":"$id","attributes":{"name":${quoted(name)},"position":$position,""" +
            """"note_count":${notes.size},"list_count":${lists.size},"notes":${refs(notes)},"lists":${refs(lists)},""" +
            """"created_at":1773331200,"updated_at":1773331200},"links":{"web":"https://monica.test/vaults/v/knowledge"}}"""

    /** One `data` object of `GET /knowledge/notes`, without its text. */
    fun note(
        id: String,
        title: String,
        folderId: String = "f1",
        folderName: String = "Home",
        createdAt: Long = 1_773_331_200,
        updatedAt: Long? = 1_773_417_600,
    ): String =
        """{"type":"knowledge_note","id":"$id","attributes":${attributes(
            title,
            folderId,
            folderName,
            createdAt,
            updatedAt,
            body = null,
        )}}"""

    /** The whole answer of `GET /knowledge/notes/{note}`. */
    fun noteWithBody(
        id: String,
        title: String,
        body: String?,
        folderName: String = "Home",
        createdAt: Long = 1_773_331_200,
        updatedAt: Long? = 1_773_417_600,
    ): String =
        """{"data":{"type":"knowledge_note","id":"$id","attributes":""" +
            attributes(title, "f1", folderName, createdAt, updatedAt, body = body ?: NO_BODY) + "}}"

    /** Wraps `data` objects as a listing answers them. */
    fun list(items: List<String>): String = """{"data":[${items.joinToString(",")}]}"""

    private const val NO_BODY = "\u0000"

    private fun attributes(
        title: String,
        folderId: String,
        folderName: String,
        createdAt: Long,
        updatedAt: Long?,
        body: String?,
    ): String {
        val text =
            when (body) {
                null -> ""
                NO_BODY -> ""","body":null,"headings":[]"""
                else -> ""","body":${quoted(body)},"headings":[]"""
            }
        return """{"title":${quoted(title)},"folder":{"id":"$folderId","name":${quoted(folderName)}},""" +
            """"created_at":$createdAt,"updated_at":${updatedAt ?: "null"}$text}"""
    }

    private fun refs(items: List<Pair<String, String>>): String =
        items.joinToString(",", "[", "]") { (id, title) -> """{"id":"$id","title":${quoted(title)}}""" }

    private fun quoted(text: String) = JsonPrimitive(text).toString()
}
