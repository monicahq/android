/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.knowledge

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.network.ApiResult
import com.monicahq.android.offline.Cached
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeRepositoryTest {
    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val repository = graph.knowledgeRepository
    private val vault = "vault-1"

    @After
    fun tearDown() = monica.close()

    /** A vault with Home (two notes, a list) and an empty Travel. */
    private suspend fun signedIn() {
        graph.signIn(monica)
        monica.addVaults("Personal")
        monica.knowledgeFolders[vault] =
            listOf(
                KnowledgeJson.folder("f1", "Home", notes = listOf("n1" to "Kitchen", "n2" to "Garden"), lists = listOf("l1" to "Books")),
                KnowledgeJson.folder("f2", "Travel", position = 2),
            )
        monica.knowledgeNotes[vault] =
            listOf(
                KnowledgeJson.note("n2", "Garden", createdAt = 100, updatedAt = null),
                KnowledgeJson.note("n1", "Kitchen", createdAt = 100, updatedAt = 200),
            )
        monica.knowledgeNoteAnswers["$vault/n1"] = KnowledgeJson.noteWithBody("n1", "Kitchen", "# Paint", createdAt = 100, updatedAt = 200)
        monica.requests.clear()
    }

    private fun <T> ApiResult<T>.value(): T = (this as ApiResult.Success).value

    private val expected =
        KnowledgeContents(
            listOf(
                FolderContents(
                    "f1",
                    "Home",
                    listOf(
                        Document.ListDoc("l1", "Books"),
                        Document.Note("n2", "Garden", 100_000),
                        Document.Note("n1", "Kitchen", 200_000),
                    ),
                ),
                FolderContents("f2", "Travel", emptyList()),
            ),
        )

    // Contents

    @Test
    fun `the folders and notes are asked for, joined and kept`() =
        runTest {
            signedIn()

            val contents = repository.contents(vault).value()

            assertEquals(expected, contents)
            assertEquals(1, monica.requestsTo("/api/v1/vaults/$vault/knowledge/folders").size)
            assertEquals(1, monica.requestsTo("/api/v1/vaults/$vault/knowledge/notes").size)
            assertEquals(Cached(expected, graph.now), repository.cachedContents(vault))
        }

    @Test
    fun `when one of the two listings fails, the load fails and the copy stays`() =
        runTest {
            signedIn()
            repository.contents(vault)
            val keptAt = graph.now
            graph.now += 1_000
            monica.overrides["/api/v1/vaults/$vault/knowledge/notes"] = { FakeMonica.json("{}", code = 500) }

            val result = repository.contents(vault)

            assertTrue(result is ApiResult.Failed)
            assertEquals(Cached(expected, keptAt), repository.cachedContents(vault))
        }

    @Test
    fun `a listing the instance refuses gives its refusal`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/$vault/knowledge/folders"] =
                { FakeMonica.json("""{"message":"No.","errors":{}}""", code = 422) }

            assertEquals(ApiResult.Invalid("No.", emptyMap()), repository.contents(vault))
        }

    @Test
    fun `offline, the load fails as unreachable`() =
        runTest {
            signedIn()
            monica.close()

            assertEquals(ApiResult.Failed(AuthError.Unreachable), repository.contents(vault))
        }

    @Test
    fun `a vault the instance no longer knows leaves the copy`() =
        runTest {
            signedIn()
            repository.contents(vault)
            monica.vaults.clear()

            assertEquals(ApiResult.NotFound, repository.contents(vault))
            assertNull(repository.cachedContents(vault))
        }

    @Test
    fun `nothing is asked once the session has ended`() =
        runTest {
            assertEquals(ApiResult.Discarded, repository.contents(vault))
        }

    @Test
    fun `a note no longer listed leaves the copy with the next contents`() =
        runTest {
            signedIn()
            repository.contents(vault)
            repository.note(vault, "n1")
            assertEquals(1, graph.offlineCopy.knowledgeNoteCount)
            monica.knowledgeFolders[vault] = listOf(KnowledgeJson.folder("f1", "Home", notes = listOf("n2" to "Garden")))

            repository.contents(vault)

            assertNull(repository.cachedNote(vault, "n1"))
            assertEquals(0, graph.offlineCopy.knowledgeNoteCount)
        }

    @Test
    fun `an answer arriving after a sign-out is not kept`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/$vault/knowledge/folders"] = {
                FakeMonica.delayed(FakeMonica.json(KnowledgeJson.list(emptyList())), 300)
            }
            val owner = checkNotNull(graph.offlineCopy.owner)

            coroutineScope {
                val call = async { repository.contents(vault) }
                delay(100)
                graph.offlineCopy.erase()
                graph.offlineCopy.openOrErase(owner.copy(userId = "someone-else"), graph.now)
                call.await()
            }

            assertNull(repository.cachedContents(vault))
        }

    @Test
    fun `a copy that cannot be read back is no copy`() =
        runTest {
            signedIn()
            val owner = checkNotNull(graph.offlineCopy.owner)
            graph.offlineCopy.knowledge.replaceContents(owner, vault, "not json", emptySet(), graph.now)
            graph.offlineCopy.knowledge.replaceNote(owner, vault, "n1", "not json", graph.now)

            assertNull(repository.cachedContents(vault))
            assertNull(repository.cachedNote(vault, "n1"))
        }

    // A note

    @Test
    fun `a note is read whole and kept`() =
        runTest {
            signedIn()

            val note = repository.note(vault, "n1").value()

            assertEquals(KnowledgeNote("n1", "Kitchen", "Home", 200_000, "# Paint"), note)
            assertEquals(Cached(note, graph.now), repository.cachedNote(vault, "n1"))
        }

    @Test
    fun `a note the instance no longer knows leaves the copy and the contents`() =
        runTest {
            signedIn()
            repository.contents(vault)
            val listedAt = graph.now
            repository.note(vault, "n1")
            graph.now += 1_000
            monica.knowledgeNoteAnswers.remove("$vault/n1")

            assertEquals(ApiResult.NotFound, repository.note(vault, "n1"))

            assertNull(repository.cachedNote(vault, "n1"))
            val left = checkNotNull(repository.cachedContents(vault))
            assertEquals(setOf("n2"), left.value.noteIds)
            assertEquals(listedAt, left.syncedAt)
        }

    @Test
    fun `a note that fails keeps its copy`() =
        runTest {
            signedIn()
            val note = repository.note(vault, "n1").value()
            val readAt = graph.now
            graph.now += 1_000
            monica.close()

            assertEquals(ApiResult.Failed(AuthError.Unreachable), repository.note(vault, "n1"))
            assertEquals(Cached(note, readAt), repository.cachedNote(vault, "n1"))
        }

    @Test
    fun `no note is asked once the session has ended`() =
        runTest {
            assertEquals(ApiResult.Discarded, repository.note(vault, "n1"))
        }

    // Session end

    @Test
    fun `everything kept goes when the session ends`() =
        runTest {
            signedIn()
            repository.contents(vault)
            repository.note(vault, "n1")

            graph.offlineCopy.erase()

            assertNull(repository.cachedContents(vault))
            assertNull(repository.cachedNote(vault, "n1"))
            assertEquals(0, graph.offlineCopy.knowledgeNoteCount)
        }
}
