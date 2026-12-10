/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class KnowledgeTest {
    private val english = titleOrder(Locale.ENGLISH)

    // Parsing

    @Test
    fun `folders keep the answer's order, their notes and their lists`() {
        val folders =
            parseFolders(
                KnowledgeJson.list(
                    listOf(
                        KnowledgeJson.folder("f2", "Travel", position = 1, notes = listOf("n1" to "Japan")),
                        KnowledgeJson.folder("f1", "Home", position = 2, lists = listOf("l1" to "Paint colours")),
                    ),
                ),
            )

        assertEquals(listOf("f2", "f1"), folders.map { it.id })
        assertEquals(KnowledgeFolder("f2", "Travel", 1, listOf(DocumentRef("n1", "Japan")), emptyList()), folders[0])
        assertEquals(listOf(DocumentRef("l1", "Paint colours")), folders[1].lists)
    }

    @Test
    fun `a folder without an id or a name, and a document without an id, are dropped`() {
        val body =
            """{"data":[{"id":"f1","attributes":{"name":" ","notes":[],"lists":[]}},""" +
                """{"attributes":{"name":"No id"}},""" +
                """{"id":"f3","attributes":{"name":"Kept","notes":[{"title":"No id"},{"id":"n1","title":"Kept"}],""" +
                """"lists":[],"something_new":true}}]}"""

        val folders = parseFolders(body)

        assertEquals(listOf("f3"), folders.map { it.id })
        assertEquals(listOf(DocumentRef("n1", "Kept")), folders.single().notes)
    }

    @Test
    fun `notes have their dates in milliseconds, and no update date stays null`() {
        val notes =
            parseNotes(
                KnowledgeJson.list(
                    listOf(
                        KnowledgeJson.note("n1", "Japan", folderId = "f2", createdAt = 100, updatedAt = 200),
                        KnowledgeJson.note("n2", "Never edited", createdAt = 300, updatedAt = null),
                    ),
                ),
            )

        assertEquals(NoteSummary("n1", "Japan", "f2", 100_000, 200_000), notes[0])
        assertNull(notes[1].updatedAt)
        assertEquals(300_000L, notes[1].createdAt)
    }

    @Test
    fun `a note read whole was edited when it last changed, else when it was written`() {
        val edited =
            parseNote(KnowledgeJson.noteWithBody("n1", "Japan", "# Tokyo", folderName = "Travel", createdAt = 100, updatedAt = 200))
        val written = parseNote(KnowledgeJson.noteWithBody("n2", "Empty", body = null, createdAt = 100, updatedAt = null))

        assertEquals(KnowledgeNote("n1", "Japan", "Travel", 200_000, "# Tokyo"), edited)
        assertEquals(100_000L, written.editedAt)
        assertNull(written.body)
    }

    // Joining

    @Test
    fun `each note takes its date from the notes listing`() {
        val folders =
            listOf(KnowledgeFolder("f1", "Home", 1, listOf(DocumentRef("n1", "Kitchen"), DocumentRef("n2", "Garden")), emptyList()))
        val notes = listOf(NoteSummary("n1", "Kitchen", "f1", 100, 200), NoteSummary("n2", "Garden", "f1", 300, null))

        val contents = joinContents(folders, notes, english)

        assertEquals(
            listOf(Document.Note("n2", "Garden", 300), Document.Note("n1", "Kitchen", 200)),
            contents.folders.single().documents,
        )
    }

    @Test
    fun `a note the notes listing does not name has no date, and a note in no folder is dropped`() {
        val folders = listOf(KnowledgeFolder("f1", "Home", 1, listOf(DocumentRef("n1", "Kitchen")), emptyList()))
        val notes = listOf(NoteSummary("n9", "Elsewhere", "f9", 100, null))

        val contents = joinContents(folders, notes, english)

        assertEquals(listOf(Document.Note("n1", "Kitchen", null)), contents.folders.single().documents)
        assertEquals(setOf("n1"), contents.noteIds)
    }

    @Test
    fun `an empty folder has no document, and folders keep their order`() {
        val folders =
            listOf(KnowledgeFolder("f2", "Travel", 1, emptyList(), emptyList()), KnowledgeFolder("f1", "Home", 2, emptyList(), emptyList()))

        val contents = joinContents(folders, emptyList(), english)

        assertEquals(listOf("f2", "f1"), contents.folders.map { it.id })
        assertTrue(contents.folders.all { it.documents.isEmpty() })
    }

    // Order (research R4)

    @Test
    fun `notes and lists are together by title, case and accents ignored`() {
        val folders =
            listOf(
                KnowledgeFolder(
                    "f1",
                    "Home",
                    1,
                    notes = listOf(DocumentRef("n1", "Zebra"), DocumentRef("n2", "éclair")),
                    lists = listOf(DocumentRef("l1", "Apples"), DocumentRef("l2", "Eclairs")),
                ),
            )

        val titles =
            joinContents(folders, emptyList(), english)
                .folders
                .single()
                .documents
                .map { it.title }

        assertEquals(listOf("Apples", "éclair", "Eclairs", "Zebra"), titles)
    }

    @Test
    fun `numbers are ordered by their value`() {
        val sorted = listOf("Trip 10", "Trip 2", "Trip 1", "trip 2b").sortedWith(english)

        assertEquals(listOf("Trip 1", "Trip 2", "trip 2b", "Trip 10"), sorted)
    }

    @Test
    fun `equal titles put the note first, then order by id`() {
        val folders =
            listOf(
                KnowledgeFolder(
                    "f1",
                    "Home",
                    1,
                    notes = listOf(DocumentRef("n2", "Books"), DocumentRef("n1", "Books")),
                    lists = listOf(DocumentRef("l1", "Books")),
                ),
            )

        val ids =
            joinContents(folders, emptyList(), english)
                .folders
                .single()
                .documents
                .map { it.id }

        assertEquals(listOf("n1", "n2", "l1"), ids)
    }

    // Counts and changes

    @Test
    fun `the vault's notes and lists are counted`() {
        val contents =
            KnowledgeContents(
                listOf(
                    FolderContents("f1", "Home", listOf(Document.Note("n1", "A", null), Document.ListDoc("l1", "B"))),
                    FolderContents("f2", "Travel", listOf(Document.Note("n2", "C", null))),
                    FolderContents("f3", "Health", emptyList()),
                ),
            )

        assertEquals(2, contents.noteCount)
        assertEquals(1, contents.listCount)
        assertEquals(setOf("n1", "n2"), contents.noteIds)
    }

    @Test
    fun `a note no longer existing leaves the contents, its folder staying`() {
        val contents =
            KnowledgeContents(
                listOf(FolderContents("f1", "Home", listOf(Document.Note("n1", "A", null), Document.ListDoc("n1", "Same id")))),
            )

        val left = contents.withoutNote("n1")

        assertEquals(listOf(Document.ListDoc("n1", "Same id")), left.folders.single().documents)
    }

    @Test
    fun `the contents and a note read back from their JSON`() {
        val contents =
            KnowledgeContents(listOf(FolderContents("f1", "Home", listOf(Document.Note("n1", "A", 5), Document.ListDoc("l1", "B")))))
        val note = KnowledgeNote("n1", "A", "Home", 5, "**bold**")

        assertEquals(
            contents,
            knowledgeJson.decodeFromString(
                KnowledgeContents.serializer(),
                knowledgeJson.encodeToString(KnowledgeContents.serializer(), contents),
            ),
        )
        assertEquals(
            note,
            knowledgeJson.decodeFromString(KnowledgeNote.serializer(), knowledgeJson.encodeToString(KnowledgeNote.serializer(), note)),
        )
    }
}
