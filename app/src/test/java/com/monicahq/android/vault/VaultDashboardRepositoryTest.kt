/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.vault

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

class VaultDashboardRepositoryTest {
    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val repository = graph.dashboardRepository

    @After
    fun tearDown() = monica.close()

    private suspend fun signedIn(): FakeMonica {
        graph.signIn(monica)
        monica.addVaults("Personal")
        monica.requests.clear()
        return monica
    }

    private suspend fun load(kind: SectionKind): SectionContent = (repository.section("vault-1", kind) as ApiResult.Success).value

    private fun lastQuery(): Map<String, String?> {
        val url = monica.requests.last().url
        return url.queryParameterNames.associateWith { url.queryParameter(it) }
    }

    @Test
    fun `the timeline asks for the three latest past life events`() =
        runTest {
            signedIn().lifeEvents["vault-1"] =
                listOf(
                    FakeMonica.LifeEvent("e1", "Trip to London", listOf("Phoebe Buffay", "Richard Burke"), "2026-11-23"),
                    FakeMonica.LifeEvent("e2", "Cooking class", listOf("Gunther"), "2026-11-13", precision = "month"),
                    FakeMonica.LifeEvent("e3", "Coffee", emptyList(), "2026-11-11", precision = "fortnight"),
                    FakeMonica.LifeEvent("e4", "Game night", emptyList(), "2026-11-07"),
                )

            val section = load(SectionKind.Timeline)

            assertEquals(
                "/api/v1/vaults/vault-1/life-events",
                monica.requests
                    .last()
                    .url.encodedPath,
            )
            assertEquals(mapOf("slice" to "past", "per_page" to "3"), lastQuery())
            assertEquals(
                TimelineSection(
                    total = 4,
                    rows =
                        listOf(
                            TimelineEntry(
                                "e1",
                                "Trip to London",
                                listOf("Phoebe Buffay", "Richard Burke"),
                                "2026-11-23",
                                DatePrecision.Day,
                            ),
                            TimelineEntry("e2", "Cooking class", listOf("Gunther"), "2026-11-13", DatePrecision.Month),
                            // A precision this app does not know is read as unknown.
                            TimelineEntry("e3", "Coffee", emptyList(), "2026-11-11", DatePrecision.Unknown),
                        ),
                ),
                section,
            )
        }

    @Test
    fun `needs your attention asks for the vault's dates, whatever they are about`() =
        runTest {
            signedIn().occurrences["vault-1"] =
                listOf(
                    FakeMonica.Occurrence("o1", "Call Joey", "2026-11-28", "overdue", Triple("contact", "c1", "Joey Tribbiani")),
                    FakeMonica.Occurrence(null, "Book club", "2026-12-02", "today", Triple("group", "g1", "Book club")),
                    FakeMonica.Occurrence("o3", "Insurance", "2026-12-05", "later", null),
                )

            val section = load(SectionKind.Attention)

            assertEquals(
                "/api/v1/vaults/vault-1/reminder-occurrences",
                monica.requests
                    .last()
                    .url.encodedPath,
            )
            assertEquals(mapOf("per_page" to "3"), lastQuery())
            assertEquals(
                AttentionSection(
                    total = 3,
                    rows =
                        listOf(
                            AttentionDate(
                                "o1",
                                "Call Joey",
                                Subject(SubjectType.Contact, "c1", "Joey Tribbiani"),
                                "2026-11-28",
                                AttentionCategory.Overdue,
                            ),
                            AttentionDate(
                                null,
                                "Book club",
                                Subject(SubjectType.Group, "g1", "Book club"),
                                "2026-12-02",
                                AttentionCategory.Today,
                            ),
                            AttentionDate("o3", "Insurance", null, "2026-12-05", AttentionCategory.Upcoming),
                        ),
                ),
                section,
            )
        }

    @Test
    fun `favourite people come by name, with a photo address only when they have a photo`() =
        runTest {
            signedIn().contacts["vault-1"] =
                listOf(
                    FakeMonica.Contact("c2", "Rachel Green", isFavourite = true, hasAvatar = true),
                    FakeMonica.Contact("c1", "Phoebe Buffay", isFavourite = true),
                    FakeMonica.Contact("c3", "Gunther"),
                    FakeMonica.Contact("c4", "Ross Geller", isFavourite = true),
                    FakeMonica.Contact("c5", "Monica Geller", isFavourite = true),
                )

            val section = load(SectionKind.Favourites)

            assertEquals(mapOf("filter" to "favourites", "per_page" to "3"), lastQuery())
            assertEquals(
                FavouritesSection(
                    total = 4,
                    rows =
                        listOf(
                            PersonRow("c5", "Monica Geller"),
                            PersonRow("c1", "Phoebe Buffay"),
                            PersonRow("c2", "Rachel Green", avatarUrl = monica.avatarUrl("vault-1", "c2")),
                        ),
                ),
                section,
            )
        }

    @Test
    fun `recently viewed keeps the five latest viewed and leaves the never viewed out`() =
        runTest {
            signedIn().contacts["vault-1"] =
                listOf(
                    FakeMonica.Contact("c1", "Nora Bing", lastConsultedAt = 1_800_000_000),
                    FakeMonica.Contact("c2", "Emma Geller Green", lastConsultedAt = 1_799_900_000),
                    FakeMonica.Contact("c3", "Susan Bunch"),
                    FakeMonica.Contact("c4", "Carol Willick", lastConsultedAt = 1_799_000_000),
                    FakeMonica.Contact("c5", "Ben Geller", lastConsultedAt = 1_798_000_000),
                )

            val section = load(SectionKind.Recent)

            assertEquals(mapOf("sort" to "last-viewed", "direction" to "desc", "per_page" to "5"), lastQuery())
            assertEquals(
                RecentSection(
                    total = 4,
                    rows =
                        listOf(
                            PersonRow("c1", "Nora Bing", viewedAt = 1_800_000_000_000),
                            PersonRow("c2", "Emma Geller Green", viewedAt = 1_799_900_000_000),
                            PersonRow("c4", "Carol Willick", viewedAt = 1_799_000_000_000),
                        ),
                ),
                section,
            )
        }

    @Test
    fun `an instance without the last viewed order refuses recently viewed`() =
        runTest {
            signedIn().supportsLastViewed = false

            assertTrue(repository.section("vault-1", SectionKind.Recent) is ApiResult.Invalid)
        }

    @Test
    fun `an empty section has a total of zero`() =
        runTest {
            signedIn()

            assertEquals(TimelineSection(0, emptyList()), load(SectionKind.Timeline))
            assertEquals(AttentionSection(0, emptyList()), load(SectionKind.Attention))
            assertEquals(FavouritesSection(0, emptyList()), load(SectionKind.Favourites))
            assertEquals(RecentSection(0, emptyList()), load(SectionKind.Recent))
        }

    @Test
    fun `a row missing what the screen needs is left out, and the total is never below the rows`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/life-events"] = {
                FakeMonica.json(
                    """{"data":[
                        {"id":"e1","attributes":{"name":"Kept","happened_on":"2026-11-01","date_precision":"day","participants":[]}},
                        {"id":"e2","attributes":{"happened_on":"2026-11-01"}},
                        {"id":"e3","attributes":{"name":"No date"}},
                        {"id":"e4","attributes":{"name":"Bad date","happened_on":"yesterday"}},
                        {"attributes":{"name":"No id","happened_on":"2026-11-01"}}
                    ],"meta":{"total":0}}""",
                )
            }

            assertEquals(
                TimelineSection(1, listOf(TimelineEntry("e1", "Kept", emptyList(), "2026-11-01", DatePrecision.Day))),
                load(SectionKind.Timeline),
            )
        }

    @Test
    fun `an answer that cannot be read is a server error`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/contacts"] = { FakeMonica.json("""{"data":"nope"}""") }

            assertEquals(ApiResult.Failed(AuthError.ServerError), repository.section("vault-1", SectionKind.Favourites))
        }

    @Test
    fun `a vault deleted on the web is not found`() =
        runTest {
            signedIn()

            assertEquals(ApiResult.NotFound, repository.section("gone", SectionKind.Timeline))
        }

    @Test
    fun `signed out, nothing is asked`() =
        runTest {
            assertEquals(ApiResult.Discarded, repository.section("vault-1", SectionKind.Timeline))
        }

    @Test
    fun `an answer is kept on the phone with its photo addresses`() =
        runTest {
            signedIn().contacts["vault-1"] = listOf(FakeMonica.Contact("c1", "Rachel Green", isFavourite = true, hasAvatar = true))
            graph.now = 1_800_000_000_000

            load(SectionKind.Favourites)

            val cached = repository.cachedSection("vault-1", SectionKind.Favourites)
            assertEquals(
                FavouritesSection(1, listOf(PersonRow("c1", "Rachel Green", avatarUrl = monica.avatarUrl("vault-1", "c1")))),
                cached?.value,
            )
            assertEquals(1_800_000_000_000, cached?.syncedAt)
        }

    @Test
    fun `recently viewed is kept with the contacts to open and when they were viewed`() =
        runTest {
            signedIn().contacts["vault-1"] = listOf(FakeMonica.Contact("c1", "Nora Bing", lastConsultedAt = 1_800_000_000))

            load(SectionKind.Recent)

            assertEquals(
                RecentSection(1, listOf(PersonRow("c1", "Nora Bing", viewedAt = 1_800_000_000_000))),
                repository.cachedSection("vault-1", SectionKind.Recent)?.value,
            )
        }

    @Test
    fun `a failure leaves the copy as it was`() =
        runTest {
            signedIn().lifeEvents["vault-1"] = listOf(FakeMonica.LifeEvent("e1", "Trip"))
            load(SectionKind.Timeline)
            monica.overrides["/api/v1/vaults/vault-1/life-events"] = { FakeMonica.json("{}", code = 500) }

            assertEquals(ApiResult.Failed(AuthError.ServerError), repository.section("vault-1", SectionKind.Timeline))
            assertEquals(1, repository.cachedSection("vault-1", SectionKind.Timeline)?.value?.total)
        }

    @Test
    fun `a vault that leaves takes its sections with it`() =
        runTest {
            signedIn().lifeEvents["vault-1"] = listOf(FakeMonica.LifeEvent("e1", "Trip"))
            graph.vaultRepository.vaults()
            load(SectionKind.Timeline)

            monica.vaults.clear()
            graph.vaultRepository.vaults()

            assertNull(repository.cachedSection("vault-1", SectionKind.Timeline))
        }

    @Test
    fun `a vault not found takes its sections with it`() =
        runTest {
            signedIn().lifeEvents["vault-1"] = listOf(FakeMonica.LifeEvent("e1", "Trip"))
            load(SectionKind.Timeline)

            monica.vaults.clear()
            graph.vaultRepository.vault("vault-1")

            assertNull(repository.cachedSection("vault-1", SectionKind.Timeline))
        }
}
