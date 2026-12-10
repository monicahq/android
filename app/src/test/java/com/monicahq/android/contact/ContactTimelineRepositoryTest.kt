/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.network.ApiResult
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactTimelineRepositoryTest {
    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val repository = graph.contactTimelineRepository

    @After
    fun tearDown() = monica.close()

    /** [count] past life events, newest first, one a month back from November 2026; even ones are meals. */
    private fun events(count: Int): List<String> =
        (1..count).map { i ->
            val month =
                java.time.LocalDate
                    .of(2026, 11, 1)
                    .minusMonths((i - 1).toLong())
            ContactJson.lifeEvent(
                "e$i",
                "Event $i",
                month.toString(),
                listOf("c1" to "Chandler Bing", "p$i" to "Friend $i"),
                typeId = if (i % 2 == 0) "meal" else "trip",
            )
        }

    private suspend fun signedIn(lifeEvents: List<String> = events(3)) {
        graph.signIn(monica)
        monica.addVaults("Personal")
        monica.contactPages["vault-1/c1"] =
            FakeMonica.ContactFixture(contact = ContactJson.contact("c1", "Chandler Bing"), lifeEvents = lifeEvents)
        monica.requests.clear()
    }

    private suspend fun first(filter: TimelineFilter = TimelineFilter()): WholeTimeline =
        (repository.firstPage("vault-1", "c1", filter) as ApiResult.Success).value

    private suspend fun next(
        loaded: WholeTimeline,
        filter: TimelineFilter = TimelineFilter(),
    ): WholeTimeline = (repository.nextPage("vault-1", "c1", filter, loaded) as ApiResult.Success).value

    // US1: pages

    @Test
    fun `the first page comes with the periods and the instance's today`() =
        runTest {
            signedIn()

            val timeline = first()

            assertEquals(listOf("e1", "e2", "e3"), timeline.events.map { it.id })
            assertEquals(listOf("Friend 1"), timeline.events[0].participants)
            assertEquals(3, timeline.total)
            assertNull(timeline.nextPage)
            assertEquals("2026-12-07", timeline.today)
            assertEquals(listOf("upcoming", "past", "2026"), timeline.slices.map { it.slice })
            assertEquals(1, monica.requests.count { it.url.encodedPath == "/api/v1/vaults/vault-1/life-events" })
            val list = monica.requests.first { it.url.encodedPath == "/api/v1/vaults/vault-1/life-events" }.url
            assertEquals("c1", list.queryParameter("contact"))
            assertEquals("25", list.queryParameter("per_page"))
            assertNull(list.queryParameter("slice"))
        }

    @Test
    fun `further pages are appended until every life event has come`() =
        runTest {
            signedIn(events(60))

            val one = first()
            val two = next(one)
            val three = next(two)

            assertEquals(2, one.nextPage)
            assertEquals(50, two.events.size)
            assertEquals(60, three.events.size)
            assertNull(three.nextPage)
            assertEquals(
                60,
                three.events
                    .map { it.id }
                    .distinct()
                    .size,
            )
        }

    @Test
    fun `a life event already loaded is not shown twice`() =
        runTest {
            signedIn(events(30))
            val one = first()
            // The timeline moved on the web: the second page starts with the last row of the first.
            monica.contactPages["vault-1/c1"] =
                monica.contactPages.getValue("vault-1/c1").let { it.copy(lifeEvents = listOf(it.lifeEvents[24]) + it.lifeEvents) }

            val two = next(one)

            assertEquals(30, two.events.size)
            assertEquals(
                30,
                two.events
                    .map { it.id }
                    .distinct()
                    .size,
            )
        }

    @Test
    fun `an empty page ends the list, even short of the total`() =
        runTest {
            signedIn(events(30))
            val one = first()
            monica.overrides["/api/v1/vaults/vault-1/life-events"] = {
                FakeMonica.json("""{"data":[],"meta":{"page":2,"per_page":25,"total":30}}""")
            }

            assertNull(next(one).nextPage)
        }

    @Test
    fun `the load fails when the periods cannot be read`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/life-event-slices"] = { FakeMonica.json("{}", code = 500) }

            assertTrue(repository.firstPage("vault-1", "c1", TimelineFilter()) is ApiResult.Failed)
        }

    @Test
    fun `a contact the instance no longer knows is removed from the copy`() =
        runTest {
            signedIn()
            first()
            monica.contactPages.remove("vault-1/c1")

            assertEquals(ApiResult.NotFound, repository.firstPage("vault-1", "c1", TimelineFilter()))
            assertNull(repository.cached("vault-1", "c1"))
        }

    @Test
    fun `signed out, nothing is asked`() =
        runTest {
            assertEquals(ApiResult.Discarded, repository.firstPage("vault-1", "c1", TimelineFilter()))
        }

    // US2: filters

    @Test
    fun `a period and a type are sent to the list and to the periods`() =
        runTest {
            signedIn(events(30))

            val timeline = first(TimelineFilter(slice = "2025", typeId = "meal"))

            val list = monica.requests.first { it.url.encodedPath.endsWith("/life-events") }.url
            assertEquals("2025", list.queryParameter("slice"))
            assertEquals("meal", list.queryParameter("life_event_type"))
            val slices = monica.requests.first { it.url.encodedPath.endsWith("/life-event-slices") }.url
            assertEquals("meal", slices.queryParameter("life_event_type"))
            assertNull(slices.queryParameter("slice"))
            assertTrue(timeline.events.all { it.happenedOn.startsWith("2025") })
            assertEquals(6, timeline.events.size)
        }

    @Test
    fun `a filtered timeline is not kept`() =
        runTest {
            signedIn()

            first(TimelineFilter(typeId = "meal"))

            assertNull(repository.cached("vault-1", "c1"))
        }

    @Test
    fun `a period no longer listed is refused`() =
        runTest {
            signedIn()

            assertTrue(repository.firstPage("vault-1", "c1", TimelineFilter(slice = "later")) is ApiResult.Invalid)
        }

    @Test
    fun `every life event type is read, grouped by category`() =
        runTest {
            signedIn()
            monica.lifeEventCategories += ContactJson.lifeEventCategory("social", "Social", 1)
            repeat(130) { monica.lifeEventTypes += ContactJson.lifeEventType("t$it", "Type $it", "social", it) }

            val groups = (repository.eventTypes() as ApiResult.Success).value

            assertEquals(1, groups.size)
            assertEquals(130, groups.single().types.size)
            assertEquals(2, monica.requests.count { it.url.encodedPath == "/api/v1/life-event-types" })
        }

    @Test
    fun `types that cannot be read say so`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/life-event-types"] = { FakeMonica.json("{}", code = 500) }

            assertEquals(ApiResult.Failed(AuthError.ServerError), repository.eventTypes())
        }

    // US3: the copy

    @Test
    fun `the unfiltered timeline is kept with every page loaded`() =
        runTest {
            signedIn(events(30))
            graph.now = 1_800_000_000_000

            val two = next(first())

            val kept = repository.cached("vault-1", "c1")
            assertEquals(two, kept?.value)
            assertEquals(1_800_000_000_000, kept?.syncedAt)
        }

    @Test
    fun `the kept timeline goes when the session ends`() =
        runTest {
            signedIn()
            first()

            graph.sessionManager.logOut()

            assertNull(repository.cached("vault-1", "c1"))
        }
}
