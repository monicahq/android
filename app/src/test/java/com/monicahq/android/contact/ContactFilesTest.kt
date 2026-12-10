/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class ContactFilesTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val folder by lazy { File(temporary.root, ContactFiles.FOLDER) }
    private val files by lazy { ContactFiles(graph.sessionManager, folder, Dispatchers.Unconfined, clock = { graph.now }) }
    private val path = "/api/v1/vaults/vault-1/contacts/c1/files/d1/content"
    private val bytes = "Beets sold: 1,042".toByteArray()

    @After
    fun tearDown() = monica.close()

    private suspend fun signedIn() {
        graph.signIn(monica)
        monica.overrides[path] = {
            MockResponse
                .Builder()
                .addHeader("Content-Type", "application/pdf")
                .body(Buffer().write(bytes))
                .build()
        }
    }

    private fun lease(
        name: String = "lease.pdf",
        contentUrl: String? = "${monica.url}$path",
    ) = FieldFile("d1", name, "application/pdf", bytes.size.toLong(), contentUrl)

    @Test
    fun `a file is written under its own folder with its name and type`() =
        runTest {
            signedIn()

            val saved = files.download(lease()) as FileResult.Saved

            assertEquals(File(File(folder, "d1"), "lease.pdf"), saved.path)
            assertEquals("application/pdf", saved.mimeType)
            assertArrayEquals(bytes, saved.path.readBytes())
            assertEquals("*/*", monica.requestsTo(path).single().headers["Accept"])
        }

    @Test
    fun `a name cannot leave its folder`() =
        runTest {
            signedIn()

            val saved = files.download(lease(name = "../../shared_prefs/auth.xml")) as FileResult.Saved

            assertEquals(
                folder.canonicalFile,
                saved.path.parentFile
                    ?.parentFile
                    ?.canonicalFile,
            )
            assertEquals("_.._shared_prefs_auth.xml", saved.path.name)
        }

    @Test
    fun `unsafe names are cleaned and never empty`() {
        assertEquals("file", ContactFiles.safeName(".."))
        assertEquals("file", ContactFiles.safeName("  "))
        assertEquals("a_b_c", ContactFiles.safeName("a/b\\c"))
        assertEquals("env", ContactFiles.safeName(".env"))
    }

    @Test
    fun `an unreachable instance means not available offline`() =
        runTest {
            signedIn()
            monica.close()

            assertEquals(FileResult.Offline, files.download(lease()))
            assertFalse(folder.exists())
        }

    @Test
    fun `a refused or gone file fails`() =
        runTest {
            signedIn()
            monica.overrides[path] = { FakeMonica.json("{}", code = 404) }

            assertEquals(FileResult.Failed, files.download(lease()))
        }

    @Test
    fun `a file without a content address, on another server or without a session fails`() =
        runTest {
            assertEquals(FileResult.Failed, files.download(lease()))
            signedIn()

            assertEquals(FileResult.Failed, files.download(lease(contentUrl = null)))
            assertEquals(FileResult.Failed, files.download(lease(contentUrl = "https://elsewhere.test$path")))
            assertTrue(monica.requestsTo(path).isEmpty())
        }

    @Test
    fun `files older than a day go at the next download, newer ones stay`() =
        runTest {
            signedIn()
            val old = File(folder, "old").apply { mkdirs() }
            old.setLastModified(graph.now - TimeUnit.HOURS.toMillis(25))
            val recent = File(folder, "recent").apply { mkdirs() }
            recent.setLastModified(graph.now - TimeUnit.HOURS.toMillis(23))

            files.download(lease())

            assertFalse(old.exists())
            assertTrue(recent.exists())
        }

    @Test
    fun `erasing removes every file opened`() =
        runTest {
            signedIn()
            files.download(lease())

            files.erase()

            assertFalse(folder.exists())
        }
}
