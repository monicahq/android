/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class PhotoFetcherTest {
    private val monica = FakeMonica()
    private val graph = TestGraph()

    // One thread, as viewModelScope runs on the main thread only.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private val received = ConcurrentHashMap<String, Avatar>()
    private val fetcher = PhotoFetcher(graph.avatarRepository, scope) { url, avatar -> received[url] = avatar }

    @After
    fun tearDown() {
        scope.cancel()
        monica.close()
    }

    private suspend fun signedIn(): List<String> {
        graph.signIn(monica)
        monica.addVaults("Personal")
        monica.avatars["c1"] = byteArrayOf(1)
        monica.avatars["c2"] = byteArrayOf(2)
        monica.requests.clear()
        return listOf(monica.avatarUrl("vault-1", "c1"), monica.avatarUrl("vault-1", "c2"), monica.avatarUrl("vault-1", "gone"))
    }

    private fun photoRequests() = monica.requests.count { it.url.encodedPath.endsWith("/avatar") }

    private suspend fun settled() =
        withContext(Dispatchers.Default) {
            withTimeout(5_000) {
                scope.coroutineContext.job.children
                    .toList()
                    .joinAll()
            }
        }

    @Test
    fun `only the photos not on screen are fetched, and a missing one is skipped`() =
        runTest {
            val (one, two, gone) = signedIn()

            fetcher.fetch(listOf(one, two, two, gone), shown = setOf(one))
            settled()

            assertEquals(mapOf(two to Avatar(byteArrayOf(2))), received.toMap())
            assertEquals(2, photoRequests())
        }

    @Test
    fun `a photo being fetched is not asked again`() =
        runTest {
            val (one) = signedIn()

            fetcher.fetch(listOf(one), shown = emptySet())
            fetcher.fetch(listOf(one), shown = emptySet())
            settled()

            assertEquals(setOf(one), received.keys)
            assertEquals(1, photoRequests())
        }

    @Test
    fun `a photo fetched before can be fetched again once it left the screen`() =
        runTest {
            val (one) = signedIn()
            fetcher.fetch(listOf(one), shown = emptySet())
            settled()

            fetcher.fetch(listOf(one), shown = emptySet())
            settled()

            // The second ask is answered by the avatar repository's memory: still one request.
            assertEquals(1, photoRequests())
            assertEquals(setOf(one), received.keys)
        }
}
