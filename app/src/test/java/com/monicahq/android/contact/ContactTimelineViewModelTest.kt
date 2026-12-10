/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.FakeMonica
import com.monicahq.android.MainDispatcherRule
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ContactTimelineViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica()
    private val graph = TestGraph()

    /** Holds the view models, cleared after each test so none keeps working once its test ended. */
    private val store = ViewModelStore()

    @After
    fun tearDown() {
        store.clear()
        monica.close()
    }

    private var created = 0

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()): ContactTimelineViewModel {
        val factory =
            viewModelFactory {
                initializer { ContactTimelineViewModel("vault-1", "c1", "Chandler Bing", graph.contactTimelineRepository, saved) }
            }
        return ViewModelProvider.create(store, factory)["${created++}", ContactTimelineViewModel::class]
    }

    private suspend fun ContactTimelineViewModel.awaitState(predicate: (ContactTimelineUiState) -> Boolean): ContactTimelineUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    /** The list answered by the instance, and the types read. */
    private suspend fun ContactTimelineViewModel.awaitLoaded(): ContactTimelineUiState =
        awaitState {
            val list = it.list as? TimelineListState.Loaded
            list != null && list.staleSince == null && it.types !is TypesState.Loading
        }

    private fun ContactTimelineUiState.ids(): List<String> = (list as TimelineListState.Loaded).timeline.events.map { it.id }

    /**
     * [count] life events, newest first: two upcoming (2027), then one a month back from November 2026.
     * Even ones are meals, odd ones trips.
     */
    private fun events(count: Int): List<String> =
        (1..count).map { i ->
            val date =
                if (i <= 2) {
                    "2027-0${3 - i}-01"
                } else {
                    java.time.LocalDate
                        .of(2026, 11, 1)
                        .minusMonths((i - 3).toLong())
                        .toString()
                }
            ContactJson.lifeEvent("e$i", "Event $i", date, listOf("c1" to "Chandler Bing"), typeId = if (i % 2 == 0) "meal" else "trip")
        }

    private suspend fun signedIn(lifeEvents: List<String> = events(5)) {
        graph.signIn(monica)
        monica.addVaults("Personal")
        monica.contactPages["vault-1/c1"] =
            FakeMonica.ContactFixture(contact = ContactJson.contact("c1", "Chandler Bing"), lifeEvents = lifeEvents)
        monica.lifeEventCategories += ContactJson.lifeEventCategory("social", "Social", 1)
        monica.lifeEventTypes += ContactJson.lifeEventType("meal", "Meal", "social", 1)
        monica.lifeEventTypes += ContactJson.lifeEventType("trip", "Trip", "social", 2)
    }

    private fun listRequests() = monica.requests.filter { it.url.encodedPath == "/api/v1/vaults/vault-1/life-events" }

    // US1: the whole timeline

    @Test
    fun `the timeline loads in sections, upcoming first, with the contact's name`() =
        runTest {
            signedIn()

            val state = viewModel().awaitLoaded()

            assertEquals("Chandler Bing", state.contactName)
            assertEquals(listOf("e1", "e2", "e3", "e4", "e5"), state.ids())
            assertEquals(listOf(SectionHeading.Upcoming, SectionHeading.Year(2026)), state.sections.map { it.heading })
            assertEquals(listOf(2, 3), state.sections.map { it.count })
            assertNull(state.empty)
        }

    @Test
    fun `a contact with no life event says nothing is there yet`() =
        runTest {
            signedIn(emptyList())

            assertEquals(TimelineEmpty.NothingYet, viewModel().awaitLoaded().empty)
        }

    @Test
    fun `scrolling near the end loads the next page once`() =
        runTest {
            signedIn(events(60))
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.visibleUntil(10)
            assertEquals(1, listRequests().size)
            viewModel.visibleUntil(20)
            viewModel.visibleUntil(21)

            assertEquals(50, viewModel.awaitState { (it.list as? TimelineListState.Loaded)?.timeline?.events?.size == 50 }.ids().size)
            assertEquals(2, listRequests().size)
        }

    @Test
    fun `a page that fails keeps the rows and offers to try again`() =
        runTest {
            signedIn(events(30))
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.overrides["/api/v1/vaults/vault-1/life-events"] = { FakeMonica.json("{}", code = 500) }

            viewModel.visibleUntil(24)
            val failed = viewModel.awaitState { it.loadMoreError != null }
            assertEquals(AuthError.ServerError, failed.loadMoreError)
            assertEquals(25, failed.ids().size)

            monica.overrides.clear()
            viewModel.tryAgainLoadMore()
            assertEquals(30, viewModel.awaitState { (it.list as? TimelineListState.Loaded)?.timeline?.events?.size == 30 }.ids().size)
        }

    @Test
    fun `without a copy, a failure shows the error and Try again loads`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/life-events"] = { FakeMonica.json("{}", code = 500) }
            val viewModel = viewModel()

            assertEquals(TimelineListState.Failed(AuthError.ServerError), viewModel.awaitState { it.list is TimelineListState.Failed }.list)

            monica.overrides.clear()
            viewModel.tryAgain()
            assertEquals(5, viewModel.awaitLoaded().ids().size)
        }

    @Test
    fun `a contact the instance no longer knows says so`() =
        runTest {
            signedIn()
            monica.contactPages.remove("vault-1/c1")

            assertEquals(TimelineListState.ContactNotFound, viewModel().awaitState { it.list == TimelineListState.ContactNotFound }.list)
        }

    // US2: filters

    @Test
    fun `the types are offered grouped by category`() =
        runTest {
            signedIn()

            val types = viewModel().awaitLoaded().types

            assertEquals(
                TypesState.Loaded(
                    listOf(EventTypeGroup("Social", listOf(EventTypeChoice("meal", "Meal"), EventTypeChoice("trip", "Trip")))),
                ),
                types,
            )
        }

    @Test
    fun `choosing a period reloads from the first page with only that period`() =
        runTest {
            signedIn(events(30))
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            viewModel.openSheet(FilterSheet.Period)

            viewModel.choosePeriod("2025")
            val state = viewModel.awaitState { it.filter.slice == "2025" && it.list is TimelineListState.Loaded }

            assertNull(state.openSheet)
            assertTrue(state.ids().isNotEmpty())
            assertTrue(
                (state.list as TimelineListState.Loaded)
                    .timeline.events
                    .all { it.happenedOn.startsWith("2025") },
            )
            assertEquals("1", listRequests().last().url.queryParameter("page"))
        }

    @Test
    fun `choosing a type keeps the period and counts each period for that type`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.chooseType("meal")
            val state = viewModel.awaitState { it.filter.typeId == "meal" && it.list is TimelineListState.Loaded }

            assertEquals(listOf("e2", "e4"), state.ids())
            assertEquals(PeriodChoice("upcoming", 1), state.periods.main[1])
        }

    @Test
    fun `the same choice again only closes the sheet`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            val asked = listRequests().size
            viewModel.openSheet(FilterSheet.Period)

            viewModel.choosePeriod(null)

            assertNull(viewModel.uiState.value.openSheet)
            assertEquals(asked, listRequests().size)
        }

    @Test
    fun `nothing matching says so, and clearing the filters brings everything back`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.choosePeriod("2019")
            assertEquals(
                TimelineEmpty.NothingMatches,
                viewModel
                    .awaitState {
                        it.filter.slice == "2019" &&
                            it.list is TimelineListState.Loaded
                    }.empty,
            )

            viewModel.clearFilters()
            val state = viewModel.awaitState { !it.filter.isSet && it.list is TimelineListState.Loaded }
            assertEquals(5, state.ids().size)
        }

    @Test
    fun `a period no longer listed falls back to every period`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()

            viewModel.choosePeriod("later")

            val state = viewModel.awaitState { it.list is TimelineListState.Loaded && !it.filter.isSet }
            assertEquals(5, state.ids().size)
        }

    @Test
    fun `the types failing leaves them unavailable, periods still work`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/life-event-types"] = { FakeMonica.json("{}", code = 500) }
            val viewModel = viewModel()

            assertEquals(TypesState.Unavailable, viewModel.awaitLoaded().types)
            viewModel.choosePeriod("upcoming")
            assertEquals(
                listOf("e2", "e1"),
                viewModel.awaitState { it.filter.slice == "upcoming" && it.list is TimelineListState.Loaded }.ids(),
            )
        }

    @Test
    fun `the filters survive the screen being created anew`() =
        runTest {
            signedIn()
            val saved = SavedStateHandle()
            val first = viewModel(saved)
            first.awaitLoaded()
            first.chooseType("trip")
            first.awaitState { it.filter.typeId == "trip" && it.list is TimelineListState.Loaded }

            val again = viewModel(saved).awaitLoaded()

            assertEquals(TimelineFilter(typeId = "trip"), again.filter)
            assertEquals(listOf("e1", "e3", "e5"), again.ids())
        }

    // US3: offline

    @Test
    fun `offline, the copy shows with the time it was received`() =
        runTest {
            signedIn(events(30))
            graph.now = 1_800_000_000_000
            val online = viewModel()
            online.awaitLoaded()
            online.visibleUntil(24)
            online.awaitState { (it.list as? TimelineListState.Loaded)?.timeline?.events?.size == 30 }
            monica.close()

            val state = viewModel().awaitState { it.staleSince != null }

            assertEquals(1_800_000_000_000, state.staleSince)
            assertEquals(30, state.ids().size)
        }

    @Test
    fun `offline, the rest of the timeline is not asked for`() =
        runTest {
            signedIn(events(30))
            viewModel().awaitLoaded()
            monica.overrides["/api/v1/vaults/vault-1/life-events"] = { FakeMonica.json("{}", code = 500) }
            val viewModel = viewModel()
            val stale = viewModel.awaitState { it.staleSince != null }
            val asked = listRequests().size

            viewModel.visibleUntil(24)

            assertTrue(stale.moreNeedsConnection)
            assertFalse(viewModel.uiState.value.loadingMore)
            assertEquals(asked, listRequests().size)
        }

    @Test
    fun `the copy shows at once and the answer replaces it`() =
        runTest {
            signedIn()
            viewModel().awaitLoaded()
            monica.contactPages["vault-1/c1"] = monica.contactPages.getValue("vault-1/c1").copy(lifeEvents = events(6))
            monica.overrides["/api/v1/vaults/vault-1/life-events"] = {
                FakeMonica.delayed(FakeMonica.json("""{"data":[],"meta":{"total":0}}"""), 300)
            }
            val viewModel = viewModel()

            assertEquals(5, viewModel.awaitState { it.list is TimelineListState.Loaded }.ids().size)
            assertEquals(TimelineEmpty.NothingYet, viewModel.awaitState { it.empty != null }.empty)
        }

    @Test
    fun `a filter chosen offline is refused and the copy stays`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.close()

            viewModel.chooseType("meal")
            val state = viewModel.awaitState { it.filterNeedsConnection }

            assertFalse(state.filter.isSet)
            assertEquals(5, state.ids().size)
            viewModel.filterMessageShown()
            assertFalse(viewModel.uiState.value.filterNeedsConnection)
        }

    @Test
    fun `never loaded online, offline shows the connection error`() =
        runTest {
            signedIn()
            monica.close()

            assertTrue(viewModel().awaitState { it.list is TimelineListState.Failed }.list is TimelineListState.Failed)
        }

    @Test
    fun `a refresh reloads, and a failed one is said once and keeps the rows`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitLoaded()
            monica.contactPages["vault-1/c1"] = monica.contactPages.getValue("vault-1/c1").copy(lifeEvents = events(6))

            viewModel.refresh()
            assertEquals(
                6,
                viewModel.awaitState { !it.refreshing && (it.list as? TimelineListState.Loaded)?.timeline?.events?.size == 6 }.ids().size,
            )

            monica.overrides["/api/v1/vaults/vault-1/life-events"] = { FakeMonica.json("{}", code = 500) }
            viewModel.refresh()
            val failed = viewModel.awaitState { !it.refreshing && it.refreshError != null }
            assertEquals(AuthError.ServerError, failed.refreshError)
            assertEquals(6, failed.ids().size)
            viewModel.refreshErrorShown()
            assertNull(viewModel.uiState.value.refreshError)
        }
}
