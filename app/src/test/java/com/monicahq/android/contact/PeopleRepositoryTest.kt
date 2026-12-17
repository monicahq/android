/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import com.monicahq.android.network.ApiResult
import com.monicahq.android.offline.Cached
import com.monicahq.android.vault.VaultColour
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class PeopleRepositoryTest {
    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val repository = graph.peopleRepository

    @After
    fun tearDown() = monica.close()

    private suspend fun signedIn(vararg contacts: FakeMonica.Contact): FakeMonica {
        graph.signIn(monica)
        monica.addVaults("Personal", "Family")
        monica.contacts["vault-1"] = contacts.toList()
        monica.requests.clear()
        return monica
    }

    private fun people(count: Int): Array<FakeMonica.Contact> =
        (1..count).map { FakeMonica.Contact("c${"%03d".format(it)}", "Person ${"%03d".format(it)}") }.toTypedArray()

    private suspend fun page(
        filter: PeopleFilter = PeopleFilter.Everybody,
        query: String = "",
        number: Int = 1,
        loaded: PeopleList? = null,
    ): PeopleList = (repository.page("vault-1", filter, query, number, loaded) as ApiResult.Success).value

    private fun lastQuery(): Map<String, String?> {
        val url = monica.requests.last().url
        return url.queryParameterNames.associateWith { url.queryParameter(it) }
    }

    @Test
    fun `a page asks for the filter by name, fifty at a time`() =
        runTest {
            signedIn()

            page(PeopleFilter.Partial, number = 2)

            assertEquals(
                "/api/v1/vaults/vault-1/contacts",
                monica.requests
                    .last()
                    .url.encodedPath,
            )
            assertEquals(
                mapOf("filter" to "names-only", "sort" to "name", "direction" to "asc", "page" to "2", "per_page" to "50"),
                lastQuery(),
            )
        }

    @Test
    fun `a search is sent trimmed and encoded`() =
        runTest {
            signedIn()

            page(query = "  Ross & Rachel ")

            assertEquals("Ross & Rachel", lastQuery()["query"])
        }

    @Test
    fun `a contact comes with everything its row shows`() =
        runTest {
            signedIn(
                FakeMonica.Contact(
                    "c1",
                    "Pam Beesly",
                    isFavourite = true,
                    hasAvatar = true,
                    avatarColour = "#22C55E",
                    lastInteractionAt = 1_756_166_400,
                    emails = listOf("pam@example.com", "pammy@example.com"),
                    phones = listOf("+1 570 555 0162 (Work)"),
                ),
                FakeMonica.Contact("c2", "Regis Freyd", isMe = true, avatarColour = "#123456"),
            )

            val list = page()

            assertEquals(
                PeopleList(
                    PeopleFilter.Everybody,
                    listOf(
                        PersonListed(
                            id = "c1",
                            name = "Pam Beesly",
                            avatarUrl = monica.avatarUrl("vault-1", "c1"),
                            colour = VaultColour.Green,
                            isFavourite = true,
                            details = listOf("pam@example.com", "pammy@example.com", "+1 570 555 0162 (Work)"),
                            lastSpokeAt = TimeUnit.SECONDS.toMillis(1_756_166_400),
                        ),
                        PersonListed(id = "c2", name = "Regis Freyd", colour = VaultColour.Slate, isMe = true),
                    ),
                    total = 2,
                    nextPage = null,
                ),
                list,
            )
        }

    @Test
    fun `a partial contact says so`() =
        runTest {
            signedIn(FakeMonica.Contact("c1", "Charles Bing", isPartial = true))

            assertTrue(page(PeopleFilter.Partial).rows.single().isPartial)
        }

    @Test
    fun `a contact without an id or a name is left out, not the page`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/contacts"] = {
                FakeMonica.json(
                    """{"data":[{"id":"c1","attributes":{"name":"Pam"}},{"attributes":{"name":"Nobody"}},{"id":"c3","attributes":{}}],""" +
                        """"meta":{"total":1}}""",
                )
            }

            val list = page()

            assertEquals(listOf("Pam"), list.rows.map { it.name })
            // Rows the instance sent count even when the total says less.
            assertEquals(1, list.total)
        }

    @Test
    fun `the next page is known until everybody is loaded`() =
        runTest {
            signedIn(*people(120))

            val first = page()
            val second = page(number = 2, loaded = first)
            val third = page(number = 3, loaded = second)

            assertEquals(50 to 2, first.rows.size to first.nextPage)
            assertEquals(100 to 3, second.rows.size to second.nextPage)
            assertEquals(120, third.rows.size)
            assertNull(third.nextPage)
            assertEquals(120, third.total)
            assertEquals(
                120,
                third.rows
                    .map { it.id }
                    .distinct()
                    .size,
            )
        }

    @Test
    fun `a person already loaded is not listed twice`() =
        runTest {
            signedIn(*people(60))
            val first = page()
            // Somebody was added on the web: the second page starts with the last person of the first.
            monica.contacts["vault-1"] = listOf(FakeMonica.Contact("c000", "Person 000")) + people(60)

            val second = page(number = 2, loaded = first)

            // c050 came twice: 50 + 11 - 1.
            assertEquals(60, second.rows.size)
            assertEquals(second.rows.map { it.id }.distinct(), second.rows.map { it.id })
            assertEquals(3, second.nextPage)
        }

    @Test
    fun `a page without a search is kept, every page loaded, without photos`() =
        runTest {
            signedIn(*people(60))
            graph.now = 1_800_000_000_000L
            val first = page()
            val second = page(number = 2, loaded = first)

            assertEquals(Cached(second, graph.now), repository.cached("vault-1", PeopleFilter.Everybody))
        }

    @Test
    fun `a photo address is kept, so its photo shows offline`() =
        runTest {
            signedIn(FakeMonica.Contact("c1", "Pam Beesly", hasAvatar = true))

            page()

            assertNotNull(
                repository
                    .cached("vault-1", PeopleFilter.Everybody)
                    ?.value
                    ?.rows
                    ?.single()
                    ?.avatarUrl,
            )
        }

    @Test
    fun `a search is never kept`() =
        runTest {
            signedIn(*people(3))

            page(query = "Person 001")

            assertNull(repository.cached("vault-1", PeopleFilter.Everybody))
        }

    @Test
    fun `each filter is kept on its own`() =
        runTest {
            signedIn(FakeMonica.Contact("c1", "Pam", isFavourite = true), FakeMonica.Contact("c2", "Jim"))

            page(PeopleFilter.Favourites)

            assertEquals(
                listOf("Pam"),
                repository
                    .cached("vault-1", PeopleFilter.Favourites)
                    ?.value
                    ?.rows
                    ?.map { it.name },
            )
            assertNull(repository.cached("vault-1", PeopleFilter.Everybody))
        }

    @Test
    fun `a total is asked with one person per page`() =
        runTest {
            signedIn(FakeMonica.Contact("c1", "Pam", isFavourite = true), FakeMonica.Contact("c2", "Jim", isFavourite = true))

            assertEquals(ApiResult.Success(2), repository.total("vault-1", PeopleFilter.Favourites, query = "  "))
            assertEquals(mapOf("filter" to "favourites", "per_page" to "1"), lastQuery())

            assertEquals(ApiResult.Success(1), repository.total("vault-1", PeopleFilter.Favourites, query = "Pam"))
            assertEquals("Pam", lastQuery()["query"])
        }

    @Test
    fun `a vault that is gone is not found`() =
        runTest {
            signedIn()

            assertEquals(ApiResult.NotFound, repository.page("gone", PeopleFilter.Everybody, "", 1, null))
        }

    @Test
    fun `a refused request is invalid`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/contacts"] = {
                FakeMonica.json("""{"message":"The query is too long.","errors":{"query":["Too long."]}}""", code = 422)
            }

            assertTrue(repository.page("vault-1", PeopleFilter.Everybody, "", 1, null) is ApiResult.Invalid)
        }

    @Test
    fun `a failure keeps the copy as it was`() =
        runTest {
            signedIn(*people(3))
            page()
            val kept = repository.cached("vault-1", PeopleFilter.Everybody)
            monica.overrides["/api/v1/vaults/vault-1/contacts"] = { FakeMonica.json("{}", code = 500) }

            assertTrue(repository.page("vault-1", PeopleFilter.Everybody, "", 1, null) is ApiResult.Failed)
            assertEquals(kept, repository.cached("vault-1", PeopleFilter.Everybody))
        }
}
