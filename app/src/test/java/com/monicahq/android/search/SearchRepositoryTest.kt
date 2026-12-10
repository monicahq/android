/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.search

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.contact.LinkedRecord
import com.monicahq.android.contact.PeopleFilter
import com.monicahq.android.contact.RecordKind
import com.monicahq.android.contact.RelationTarget
import com.monicahq.android.network.ApiResult
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchRepositoryTest {
    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val repository = graph.searchRepository

    @After
    fun tearDown() = monica.close()

    private val dwight =
        FakeMonica.Searchable("dwight", "Dwight Schrute", values = listOf("Employer" to "Schrute Farms", "Beet farms" to null))
    private val pam = FakeMonica.Searchable("pam", "Pam Beesly")

    private suspend fun signedIn(vararg work: FakeMonica.Searchable) {
        graph.signIn(monica)
        monica.addVaults("Work", "Family")
        monica.searchable["vault-1"] = work.toList()
        monica.requests.clear()
    }

    private fun people(count: Int): Array<FakeMonica.Searchable> =
        (1..count).map { FakeMonica.Searchable("c${"%03d".format(it)}", "Person ${"%03d".format(it)}") }.toTypedArray()

    private suspend fun search(
        text: String,
        scope: SearchScope = SearchScope.Vault,
        page: Int = 1,
        loaded: SearchResults? = null,
    ): SearchOutcome = repository.search("vault-1", text, scope, page, loaded)

    private suspend fun found(
        text: String,
        scope: SearchScope = SearchScope.Vault,
        page: Int = 1,
        loaded: SearchResults? = null,
    ): SearchResults = (search(text, scope, page, loaded) as SearchOutcome.Found).results

    private fun lastQuery(): Map<String, String?> {
        val url = monica.requests.last().url
        return url.queryParameterNames.associateWith { url.queryParameter(it) }
    }

    // US1: online

    @Test
    fun `a search asks for the people group of the vault, twenty-five at a time`() =
        runTest {
            signedIn()

            search("  Ross & Rachel ", page = 1)

            assertEquals(
                "/api/v1/vaults/vault-1/search",
                monica.requests
                    .last()
                    .url.encodedPath,
            )
            assertEquals(
                mapOf("query" to "Ross & Rachel", "scope" to "vault", "group" to "people", "page" to "1", "per_page" to "25"),
                lastQuery(),
            )
        }

    @Test
    fun `a person comes with where the words were found`() =
        runTest {
            signedIn(dwight, pam)

            assertEquals(
                listOf(PersonFound("dwight", "Dwight Schrute", "vault-1", "Work", matched = Matched("Employer", "Schrute Farms"))),
                found("farms").people,
            )
            assertEquals(listOf(PersonFound("pam", "Pam Beesly", "vault-1", "Work")), found("pam").people)
            // A link or a sensitive value: the label alone.
            assertEquals(Matched("Beet farms", null), found("beet").people.single().matched)
        }

    @Test
    fun `an archived person says so`() =
        runTest {
            signedIn(FakeMonica.Searchable("toby", "Toby Flenderson", archived = true))

            assertEquals(true, found("toby").people.single().archived)
        }

    @Test
    fun `a record that is not a contact, or misses what a row needs, is skipped`() =
        runTest {
            signedIn(FakeMonica.Searchable("beets", "Pam's beets", type = "entity"), pam)

            assertEquals(listOf("pam"), found("pam").people.map { it.id })

            monica.overrides["/api/v1/vaults/vault-1/search"] = {
                FakeMonica.json(
                    """{"data":[{"group":"people","label":"People","total":2,"next_page":null,"results":[
                    {"type":"contact","id":"pam","name":"Pam Beesly","vault":{"id":"vault-1","name":"Work"}},
                    {"type":"contact","name":"Nameless","vault":{"id":"vault-1","name":"Work"}},
                    {"type":"contact","id":"x","vault":{"id":"vault-1","name":"Work"}},
                    {"type":"contact","id":"y","name":"No vault"}]}],"meta":{}}""",
                )
            }
            assertEquals(listOf("pam"), found("pam").people.map { it.id })
        }

    @Test
    fun `nobody found is an empty answer`() =
        runTest {
            signedIn(pam)

            assertEquals(SearchResults(emptyList(), total = 0, nextPage = null), found("zzzz"))
        }

    @Test
    fun `pages follow each other without repeating anybody`() =
        runTest {
            signedIn(*people(30))

            val first = found("person")
            assertEquals(25, first.people.size)
            assertEquals(30, first.total)
            assertEquals(2, first.nextPage)

            // The list moved on the instance meanwhile: page 2 starts with somebody already shown.
            monica.searchable["vault-1"] = listOf(FakeMonica.Searchable("c000", "Person 000")) + people(30)
            val second = found("person", page = 2, loaded = first)

            assertEquals(30, second.people.size)
            assertEquals(
                30,
                second.people
                    .map { it.id }
                    .toSet()
                    .size,
            )
            assertNull(second.nextPage)
        }

    @Test
    fun `an empty page ends the list even short of the total`() =
        runTest {
            signedIn(pam)
            monica.overrides["/api/v1/vaults/vault-1/search"] = {
                FakeMonica.json("""{"data":[{"group":"people","label":"People","total":40,"next_page":3,"results":[]}],"meta":{}}""")
            }

            val results = found("pam", page = 2, loaded = SearchResults(emptyList(), 40, 2))

            assertNull(results.nextPage)
        }

    @Test
    fun `a text the instance finds too short says so`() =
        runTest {
            signedIn(pam)

            assertEquals(SearchOutcome.TooShort, search("p!"))
        }

    @Test
    fun `online answers are never kept on the phone`() =
        runTest {
            signedIn(pam)

            found("pam")

            assertEquals(0, graph.offlineCopy.peopleListCount)
        }

    // US2: offline and errors

    /** Loads People of "Work" online, so the copy keeps it, then cuts the connection. */
    private suspend fun keptThenOffline(vararg contacts: FakeMonica.Contact) {
        monica.contacts["vault-1"] = contacts.toList()
        graph.vaultRepository.vaults()
        graph.now = 1_800_000_000_000
        graph.peopleRepository.page("vault-1", PeopleFilter.Everybody, "", 1, null)
        graph.now = 1_800_000_500_000
        graph.peopleRepository.page("vault-1", PeopleFilter.Favourites, "", 1, null)
        monica.close()
    }

    private val office =
        arrayOf(
            FakeMonica.Contact("pam", "Pam Beesly", isFavourite = true, emails = listOf("pam@dundermifflin.com")),
            FakeMonica.Contact("dwight", "Dwight Schrute"),
            FakeMonica.Contact("angela", "Angela Martin"),
        )

    @Test
    fun `offline, the kept people are searched by name and list columns`() =
        runTest {
            signedIn()
            keptThenOffline(*office)

            val results = found("dunder")

            assertEquals(listOf("pam"), results.people.map { it.id })
            assertEquals("Work", results.people.single().vaultName)
            assertNull(results.nextPage)
            // The oldest copy used.
            assertEquals(1_800_000_000_000, results.offlineSince)
        }

    @Test
    fun `offline, a person kept under several filters is listed once, by name`() =
        runTest {
            signedIn()
            keptThenOffline(*office)

            // Pam is kept under Everybody and Favourites.
            assertEquals(listOf("angela", "dwight", "pam"), found("e").people.map { it.id })
        }

    @Test
    fun `offline, values the copy does not hold are not found`() =
        runTest {
            signedIn()
            keptThenOffline(*office)

            val results = found("farms")

            assertEquals(emptyList<PersonFound>(), results.people)
            assertEquals(1_800_000_000_000, results.offlineSince)
        }

    @Test
    fun `offline without a copy, searching needs a connection`() =
        runTest {
            signedIn()
            monica.close()

            assertEquals(SearchOutcome.NeedsConnection, search("pam"))
        }

    @Test
    fun `a search engine down says so and never reads the copy`() =
        runTest {
            signedIn(pam)
            monica.searchUnavailable = true

            assertEquals(SearchOutcome.Unavailable, search("pam"))
        }

    @Test
    fun `other errors are shown, not the copy`() =
        runTest {
            signedIn(pam)
            monica.contacts["vault-1"] = office.toList()
            graph.peopleRepository.page("vault-1", PeopleFilter.Everybody, "", 1, null)

            monica.overrides["/api/v1/vaults/vault-1/search"] = { FakeMonica.json("{}", code = 500) }
            assertEquals(SearchOutcome.Failed(AuthError.ServerError), search("pam"))

            monica.overrides["/api/v1/vaults/vault-1/search"] = { FakeMonica.json("{}", code = 403) }
            assertEquals(SearchOutcome.Failed(AuthError.NotAllowed), search("pam"))

            monica.overrides["/api/v1/vaults/vault-1/search"] = { FakeMonica.json("{}", code = 404) }
            assertEquals(SearchOutcome.Failed(AuthError.ServerError), search("pam"))
        }

    @Test
    fun `a later page failing offline never falls back to the copy`() =
        runTest {
            signedIn(*people(30))
            val first = found("person")
            keptThenOffline(*office)

            assertEquals(SearchOutcome.Failed(AuthError.Unreachable), search("person", page = 2, loaded = first))
        }

    // US3: every vault

    @Test
    fun `every vault asks the account and says where each person is`() =
        runTest {
            signedIn(pam)
            monica.searchable["vault-2"] = listOf(FakeMonica.Searchable("zoe", "Zoé Martin"))

            val results = found("zo", SearchScope.Account)

            assertEquals("account", lastQuery()["scope"])
            assertEquals(listOf("Family"), results.people.map { it.vaultName })
        }

    @Test
    fun `offline, every vault searches the copies of every vault kept`() =
        runTest {
            signedIn()
            monica.contacts["vault-2"] = listOf(FakeMonica.Contact("zoe", "Zoé Martin"))
            graph.peopleRepository.page("vault-2", PeopleFilter.Everybody, "", 1, null)
            keptThenOffline(*office)

            val results = found("martin", SearchScope.Account)

            assertEquals(listOf("Angela Martin" to "Work", "Zoé Martin" to "Family"), results.people.map { it.name to it.vaultName })
            assertEquals(listOf("Angela Martin"), found("martin").people.map { it.name })
        }

    // A relation field's picker (specs/016-contact-section-edit)

    @Test
    fun `a relation to a contact asks for the people group and gets contacts`() =
        runTest {
            signedIn(dwight, pam)

            val found = repository.findForField("vault-1", " pam ", RelationTarget(RecordKind.Contact))

            assertEquals(ApiResult.Success(listOf(LinkedRecord(RecordKind.Contact, "pam", "Pam Beesly"))), found)
            assertEquals("people", lastQuery()["group"])
            assertEquals("pam", lastQuery()["query"])
        }

    @Test
    fun `a relation to an entity type asks for that type's group and keeps only entities`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/search"] = {
                FakeMonica.json(
                    """{"data":[{"group":"people","label":"People","results":[{"type":"contact","id":"c1","name":"Dunder"}]},
                    {"group":"entity-type-et1","label":"Organization","results":[{"type":"entity","id":"e1","name":"Dunder Mifflin"},
                    {"type":"possession","id":"x","name":"Dunder chair"},{"type":"entity","id":null,"name":"No id"}]}]}""",
                )
            }

            val found = repository.findForField("vault-1", "dunder", RelationTarget(RecordKind.Entity, "et1", "Organization"))

            assertEquals(
                ApiResult.Success(listOf(LinkedRecord(RecordKind.Entity, "e1", "Dunder Mifflin", entityType = "Organization"))),
                found,
            )
            assertEquals("entity-type-et1", lastQuery()["group"])
        }

    @Test
    fun `a relation to any entity asks every group, and a refused query finds nothing`() =
        runTest {
            signedIn()

            repository.findForField("vault-1", "du", RelationTarget(RecordKind.Entity))
            assertNull(lastQuery()["group"])

            assertEquals(
                ApiResult.Success(emptyList<LinkedRecord>()),
                repository.findForField("vault-1", "!", RelationTarget(RecordKind.Contact)),
            )
        }
}
