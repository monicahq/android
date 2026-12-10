/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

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

class AccountLogsRepositoryTest {
    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val repository = graph.accountLogsRepository

    @After
    fun tearDown() = monica.close()

    private suspend fun signedIn(
        logs: Int = 3,
        emails: Int = 3,
    ) {
        graph.signIn(monica)
        monica.logs += (logs downTo 1).map { LogsJson.log("$it", description = "Entry $it") }
        monica.emailsSent += (emails downTo 1).map { LogsJson.email("$it") }
        monica.requests.clear()
    }

    private fun <T> ApiResult<T>.value(): T = (this as ApiResult.Success).value

    private fun failing(path: String) {
        monica.overrides[path] = { FakeMonica.json("{}", code = 500) }
    }

    // Activity

    @Test
    fun `the activity comes newest first, 25 at a time, and is kept`() =
        runTest {
            signedIn(logs = 30)

            val page = repository.activity().value()

            assertEquals(25, page.items.size)
            assertEquals("30", page.items.first().id)
            assertEquals(30, page.total)
            assertEquals(2, page.nextPage)
            val asked = monica.requestsTo("/api/v1/logs").single().url
            assertEquals("1", asked.queryParameter("page"))
            assertEquals("25", asked.queryParameter("per_page"))
            assertEquals(Cached(page, graph.now), repository.cachedActivity())
        }

    @Test
    fun `older entries are appended until the first one, and kept too`() =
        runTest {
            signedIn(logs = 30)
            val first = repository.activity().value()
            graph.now += 1_000

            val all = repository.moreActivity(first).value()

            assertEquals(30, all.items.size)
            assertEquals("1", all.items.last().id)
            assertNull(all.nextPage)
            assertEquals(Cached(all, graph.now), repository.cachedActivity())
        }

    @Test
    fun `an entry written meanwhile never shows an older one twice`() =
        runTest {
            signedIn(logs = 30)
            val first = repository.activity().value()
            monica.logs.add(0, LogsJson.log("31"))

            val all = repository.moreActivity(first).value()

            assertEquals(30, all.items.size)
            assertEquals(
                30,
                all.items
                    .map { it.id }
                    .distinct()
                    .size,
            )
            assertEquals(31, all.total)
            assertEquals(3, all.nextPage)
        }

    @Test
    fun `nothing is asked once every entry is loaded`() =
        runTest {
            signedIn(logs = 2)
            val all = repository.activity().value()

            assertEquals(all, repository.moreActivity(all).value())
            assertEquals(1, monica.requestsTo("/api/v1/logs").size)
        }

    @Test
    fun `a failing instance keeps the copy as it was`() =
        runTest {
            signedIn()
            val kept = repository.activity().value()
            failing("/api/v1/logs")

            assertEquals(ApiResult.Failed(AuthError.ServerError), repository.activity())
            assertEquals(kept, repository.cachedActivity()?.value)
        }

    @Test
    fun `signed out, nothing is asked or kept`() =
        runTest {
            assertEquals(ApiResult.Discarded, repository.activity())
            assertNull(repository.cachedActivity())
            assertTrue(monica.requests.isEmpty())
        }

    // Emails

    @Test
    fun `the latest five emails are asked for alone, with how many there are`() =
        runTest {
            signedIn(emails = 8)

            val latest = repository.latestEmails().value()

            assertEquals(listOf("8", "7", "6", "5", "4"), latest.items.map { it.id })
            assertEquals(8, latest.total)
            assertEquals(
                "5",
                monica
                    .requestsTo("/api/v1/emails-sent")
                    .single()
                    .url
                    .queryParameter("per_page"),
            )
            assertEquals(latest, repository.cachedLatestEmails()?.value)
            assertNull(repository.cachedEmails())
        }

    @Test
    fun `every email comes 25 at a time, kept apart from the latest five`() =
        runTest {
            signedIn(emails = 30)

            val first = repository.emails().value()
            val all = repository.moreEmails(first).value()

            assertEquals(25, first.items.size)
            assertEquals(30, all.items.size)
            assertNull(all.nextPage)
            assertEquals(all, repository.cachedEmails()?.value)
            assertNull(repository.cachedLatestEmails())
        }

    @Test
    fun `an email's copy is read and kept`() =
        runTest {
            signedIn()
            monica.emailCopies["2"] = LogsJson.emailWithBody("2", "<p>Hello</p>")

            val copy = repository.email("2")

            assertEquals(ApiResult.Success(Cached(EmailCopy("2", "<p>Hello</p>"), graph.now)), copy)
        }

    @Test
    fun `offline, an email read before comes from the copy, another one fails`() =
        runTest {
            signedIn()
            monica.emailCopies["2"] = LogsJson.emailWithBody("2", "<p>Hello</p>")
            val readAt = graph.now
            repository.email("2")
            graph.now += 60_000
            monica.close()

            assertEquals(ApiResult.Success(Cached(EmailCopy("2", "<p>Hello</p>"), readAt)), repository.email("2"))
            assertEquals(ApiResult.Failed(AuthError.Unreachable), repository.email("3"))
        }

    @Test
    fun `an email the instance does not know is not found`() =
        runTest {
            signedIn()

            assertEquals(ApiResult.NotFound, repository.email("99"))
        }

    // US3: session end

    @Test
    fun `everything kept goes when the session ends`() =
        runTest {
            signedIn()
            monica.emailCopies["1"] = LogsJson.emailWithBody("1", "Hi")
            repository.activity()
            repository.latestEmails()
            repository.emails()
            repository.email("1")
            assertEquals(4, graph.offlineCopy.accountPartCount)

            graph.offlineCopy.erase()

            assertNull(repository.cachedActivity())
            assertNull(repository.cachedLatestEmails())
            assertNull(repository.cachedEmails())
            assertEquals(0, graph.offlineCopy.accountPartCount)
        }

    @Test
    fun `an answer arriving after a sign-out is not kept`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/logs"] = {
                FakeMonica.delayed(FakeMonica.json("""{"data":[${LogsJson.log("1")}],"meta":{"total":1}}"""), 300)
            }
            val owner = checkNotNull(graph.offlineCopy.owner)

            coroutineScope {
                val call = async { repository.activity() }
                delay(100)
                graph.offlineCopy.erase()
                graph.offlineCopy.openOrErase(owner.copy(userId = "someone-else"), graph.now)
                call.await()
            }

            assertNull(repository.cachedActivity())
        }

    @Test
    fun `a copy that cannot be read back is no copy`() =
        runTest {
            signedIn()
            graph.offlineCopy.account.replace(checkNotNull(graph.offlineCopy.owner), AccountPart.Activity, "not json", graph.now)

            assertNull(repository.cachedActivity())
        }
}
