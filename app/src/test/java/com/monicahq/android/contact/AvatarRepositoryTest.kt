/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.TimeUnit

class AvatarRepositoryTest {
    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val repository = graph.avatarRepository
    private val photo = byteArrayOf(1, 2, 3)

    @After
    fun tearDown() = monica.close()

    private suspend fun signedInWithPhotos(count: Int = 1): List<String> {
        graph.signIn(monica)
        monica.addVaults("Personal")
        val urls =
            (1..count).map { n ->
                monica.avatars["c$n"] = byteArrayOf(n.toByte())
                monica.avatarUrl("vault-1", "c$n")
            }
        monica.requests.clear()
        return urls
    }

    private fun photoRequests() = monica.requests.count { it.url.encodedPath.endsWith("/avatar") }

    @Test
    fun `a photo is fetched with the session`() =
        runTest {
            val url = signedInWithPhotos().single()
            monica.avatars["c1"] = photo

            assertEquals(Avatar(photo), repository.avatar(url))
        }

    @Test
    fun `a photo asked again within the hour comes from memory`() =
        runTest {
            val url = signedInWithPhotos().single()
            repository.avatar(url)
            graph.now += TimeUnit.MINUTES.toMillis(59)

            repository.avatar(url)

            assertEquals(1, photoRequests())
        }

    @Test
    fun `a forgotten photo is fetched again, as it now is`() =
        runTest {
            val url = signedInWithPhotos().single()
            repository.avatar(url)
            monica.avatars["c1"] = photo

            repository.forget(url)

            assertEquals(Avatar(photo), repository.avatar(url))
            assertEquals(2, photoRequests())
        }

    @Test
    fun `after an hour the photo is fetched again`() =
        runTest {
            val url = signedInWithPhotos().single()
            repository.avatar(url)
            graph.now += TimeUnit.MINUTES.toMillis(61)

            repository.avatar(url)

            assertEquals(2, photoRequests())
        }

    @Test
    fun `a missing photo is nothing, and is asked again next time`() =
        runTest {
            graph.signIn(monica)
            monica.addVaults("Personal")
            val url = monica.avatarUrl("vault-1", "nobody")

            assertNull(repository.avatar(url))
            assertNull(repository.avatar(url))
            assertEquals(2, photoRequests())
        }

    @Test
    fun `a failure is nothing`() =
        runTest {
            val url = signedInWithPhotos().single()
            monica.overrides["/api/v1/vaults/vault-1/contacts/c1/avatar"] = { FakeMonica.json("{}", code = 500) }

            assertNull(repository.avatar(url))
        }

    @Test
    fun `a new session starts with an empty memory, even for the same person`() =
        runTest {
            val url = signedInWithPhotos().single()
            repository.avatar(url)
            graph.sessionManager.logOut()
            graph.signIn(monica)

            repository.avatar(url)

            assertEquals(2, photoRequests())
        }

    @Test
    fun `nothing is fetched while signed out`() =
        runTest {
            val url = signedInWithPhotos().single()
            graph.sessionManager.logOut()

            assertNull(repository.avatar(url))
            assertEquals(0, photoRequests())
        }

    @Test
    fun `past the limit, the photo used least recently is forgotten`() =
        runTest {
            val urls = signedInWithPhotos(AvatarRepository.MAX_ENTRIES + 1)
            urls.dropLast(1).forEach { repository.avatar(it) }
            // Used again, so the second one is now the least recent.
            repository.avatar(urls[0])
            repository.avatar(urls.last())
            monica.requests.clear()

            repository.avatar(urls[0])
            repository.avatar(urls[1])

            assertEquals(1, photoRequests())
        }

    @Test
    fun `a smaller memory, as the pictures of fields use, keeps fewer`() =
        runTest {
            val pictures = AvatarRepository(graph.sessionManager, clock = { graph.now }, maxEntries = 2)
            val urls = signedInWithPhotos(3)
            urls.forEach { pictures.avatar(it) }
            monica.requests.clear()

            pictures.avatar(urls[2])
            pictures.avatar(urls[0])

            assertEquals(1, photoRequests())
        }

    @Test
    fun `two photos with the same bytes are equal`() {
        assertEquals(Avatar(byteArrayOf(1, 2)), Avatar(byteArrayOf(1, 2)))
        assertEquals(Avatar(byteArrayOf(1, 2)).hashCode(), Avatar(byteArrayOf(1, 2)).hashCode())
        assertNotEquals(Avatar(byteArrayOf(1, 2)), Avatar(byteArrayOf(2, 1)))
    }
}
