/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.knowledge

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.math.BigInteger
import java.text.Collator
import java.util.Locale
import java.util.concurrent.TimeUnit

// A vault's Knowledge: its folders, their notes and lists, and one note read whole
// (specs/020-knowledge-folders-notes/data-model.md).

/** A vault's Knowledge as its Contents shows it: every folder in the vault's order. */
@Serializable
data class KnowledgeContents(
    val folders: List<FolderContents>,
) {
    val noteCount: Int get() = folders.sumOf { folder -> folder.documents.count { it is Document.Note } }

    val listCount: Int get() = folders.sumOf { folder -> folder.documents.count { it is Document.ListDoc } }

    /** Every note named in some folder. */
    val noteIds: Set<String> get() =
        folders.flatMapTo(mutableSetOf()) { folder ->
            folder.documents.filterIsInstance<Document.Note>().map {
                it.id
            }
        }

    /** The same contents without the note [noteId], which the instance says no longer exists. */
    fun withoutNote(noteId: String): KnowledgeContents =
        copy(
            folders =
                folders.map { folder ->
                    folder.copy(documents = folder.documents.filterNot { it is Document.Note && it.id == noteId })
                },
        )
}

/** One folder with its notes and lists together, ordered by title (research R4). */
@Serializable
data class FolderContents(
    val id: String,
    val name: String,
    val documents: List<Document>,
)

/** Something a folder holds. */
@Serializable
sealed interface Document {
    val id: String
    val title: String

    /** A note, opened in the app. */
    @Serializable
    @SerialName("note")
    data class Note(
        override val id: String,
        override val title: String,
        /** Milliseconds; null when the notes listing did not name it (deleted between the two answers). */
        val editedAt: Long?,
    ) : Document

    /** A list: shown by its title, not openable in the app yet. */
    @Serializable
    @SerialName("list")
    data class ListDoc(
        override val id: String,
        override val title: String,
    ) : Document
}

/** One note read whole. */
@Serializable
data class KnowledgeNote(
    val id: String,
    val title: String,
    val folderName: String?,
    /** Milliseconds: when it last changed, else when it was written. */
    val editedAt: Long?,
    /** The Markdown exactly as written; null or blank for an empty note. */
    val body: String?,
)

/** A folder as `GET /knowledge/folders` gives it. */
data class KnowledgeFolder(
    val id: String,
    val name: String,
    val position: Int,
    val notes: List<DocumentRef>,
    val lists: List<DocumentRef>,
)

/** A note or a list named by a folder. */
data class DocumentRef(
    val id: String,
    val title: String,
)

/** A note as `GET /knowledge/notes` gives it, without its text. */
data class NoteSummary(
    val id: String,
    val title: String,
    val folderId: String?,
    /** Milliseconds. */
    val createdAt: Long?,
    /** Milliseconds; null when never edited. */
    val updatedAt: Long?,
)

/**
 * The Contents of the vault from its two listings (research R1): the folders give the structure and
 * the order, the notes the date of each note. A note in no folder of the answer is dropped.
 */
fun joinContents(
    folders: List<KnowledgeFolder>,
    notes: List<NoteSummary>,
    titles: Comparator<String> = titleOrder(Locale.getDefault()),
): KnowledgeContents {
    val dates = notes.associate { it.id to (it.updatedAt ?: it.createdAt) }
    val order = documentOrder(titles)
    return KnowledgeContents(
        folders.map { folder ->
            val documents =
                folder.notes.map { Document.Note(it.id, it.title, dates[it.id]) } +
                    folder.lists.map { Document.ListDoc(it.id, it.title) }
            FolderContents(folder.id, folder.name, documents.sortedWith(order))
        },
    )
}

/** Notes and lists together by title; a note before a list of the same title, then by id, so the order is stable. */
private fun documentOrder(titles: Comparator<String>): Comparator<Document> =
    Comparator<Document> { a, b -> titles.compare(a.title, b.title) }
        .thenBy { if (it is Document.Note) 0 else 1 }
        .thenBy { it.id }

/**
 * Titles as the web orders them (`LocaleCollation::sortKey`): in [locale]'s alphabet, case and
 * accents ignored, numbers by their value, so "Trip 2" comes before "Trip 10".
 */
fun titleOrder(locale: Locale): Comparator<String> {
    val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
    return Comparator { a, b ->
        val left = chunks(a)
        val right = chunks(b)
        for (i in 0 until minOf(left.size, right.size)) {
            val x = left[i]
            val y = right[i]
            val compared =
                if (x.first().isDigit() && y.first().isDigit()) {
                    BigInteger(x).compareTo(BigInteger(y))
                } else {
                    collator.compare(x, y)
                }
            if (compared != 0) return@Comparator compared
        }
        left.size.compareTo(right.size)
    }
}

/** "Trip 10 days" → ["Trip ", "10", " days"]: runs of digits apart from the rest. */
private fun chunks(text: String): List<String> = digitsOrNot.findAll(text).map { it.value }.toList()

private val digitsOrNot = Regex("\\d+|\\D+")

// The instance's answers (specs/020-knowledge-folders-notes/contracts/api.md)

/** A field the instance leaves out reads as null, so the answer classes need no default (and no generated branch for it). */
internal val knowledgeJson =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

/** `GET /knowledge/folders`: a folder without an id or a name is dropped, and so is a note or list without an id. */
fun parseFolders(body: String): List<KnowledgeFolder> =
    knowledgeJson.decodeFromString(FolderList.serializer(), body).data.orEmpty().mapNotNull { folder ->
        val attributes = folder.attributes ?: return@mapNotNull null
        val name = attributes.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val id = folder.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        KnowledgeFolder(
            id = id,
            name = name,
            position = attributes.position ?: 0,
            notes = attributes.notes.orEmpty().mapNotNull { it.toRef() },
            lists = attributes.lists.orEmpty().mapNotNull { it.toRef() },
        )
    }

/** `GET /knowledge/notes`: a note without an id is dropped. */
fun parseNotes(body: String): List<NoteSummary> =
    knowledgeJson.decodeFromString(NoteList.serializer(), body).data.orEmpty().mapNotNull { note ->
        val id = note.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val attributes = note.attributes
        NoteSummary(
            id = id,
            title = attributes?.title.orEmpty(),
            folderId = attributes?.folder?.id,
            createdAt = attributes?.createdAt?.let(TimeUnit.SECONDS::toMillis),
            updatedAt = attributes?.updatedAt?.let(TimeUnit.SECONDS::toMillis),
        )
    }

/** `GET /knowledge/notes/{note}`. A note without an id cannot be shown: the answer is refused. */
fun parseNote(body: String): KnowledgeNote {
    val note = knowledgeJson.decodeFromString(NoteAnswer.serializer(), body).data
    val id = requireNotNull(note?.id?.takeIf { it.isNotBlank() }) { "A note without an id." }
    val attributes = note.attributes
    val created = attributes?.createdAt?.let(TimeUnit.SECONDS::toMillis)
    val updated = attributes?.updatedAt?.let(TimeUnit.SECONDS::toMillis)
    return KnowledgeNote(
        id = id,
        title = attributes?.title.orEmpty(),
        folderName = attributes?.folder?.name,
        editedAt = updated ?: created,
        body = attributes?.body,
    )
}

@Serializable
private data class FolderList(
    val data: List<FolderObject>?,
)

@Serializable
private data class FolderObject(
    val id: String?,
    val attributes: FolderAttributes?,
)

@Serializable
private data class FolderAttributes(
    val name: String?,
    val position: Int?,
    val notes: List<RefObject>?,
    val lists: List<RefObject>?,
)

@Serializable
private data class RefObject(
    val id: String?,
    val title: String?,
) {
    fun toRef(): DocumentRef? = id?.takeIf { it.isNotBlank() }?.let { DocumentRef(it, title.orEmpty()) }
}

@Serializable
private data class NoteList(
    val data: List<NoteObject>?,
)

@Serializable
private data class NoteAnswer(
    val data: NoteObject?,
)

@Serializable
private data class NoteObject(
    val id: String?,
    val attributes: NoteAttributes?,
)

@Serializable
private data class NoteAttributes(
    val title: String?,
    val folder: FolderRef?,
    @SerialName("created_at") val createdAt: Long?,
    @SerialName("updated_at") val updatedAt: Long?,
    val body: String?,
)

@Serializable
private data class FolderRef(
    val id: String?,
    val name: String?,
)
