/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import com.monicahq.android.network.ApiResult
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateRepositoryTest {
    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val repository = graph.templateRepository

    @After
    fun tearDown() = monica.close()

    private suspend fun signedIn() {
        graph.signIn(monica)
        monica.requests.clear()
    }

    @Test
    fun `only active contact templates with a published version are kept, in the account's order`() =
        runTest {
            signedIn()
            monica.templates +=
                listOf(
                    TemplateJson.template("t3", "Work", position = 3),
                    TemplateJson.template("t1", "Family", position = 1),
                    TemplateJson.template("off", "Old", isActive = false),
                    TemplateJson.template("draft", "Draft only", publishedVersionNumber = null),
                    TemplateJson.template("thing", "Bicycle", appliesTo = "entity"),
                )
            monica.templateVersions["t1"] =
                listOf(TemplateJson.version("11", 1, publishedAt = 1_600_000_000), TemplateJson.version("12", 2))
            monica.templateVersions["t3"] = listOf(TemplateJson.version("31", 1), TemplateJson.version("32", 2, status = "draft"))

            val templates = (repository.contactTemplates() as ApiResult.Success).value

            assertEquals(
                listOf(
                    ContactTemplate(
                        "t1",
                        "Family",
                        listOf(PublishedVersion("12", 2, 1_700_000_000_000), PublishedVersion("11", 1, 1_600_000_000_000)),
                    ),
                    ContactTemplate("t3", "Work", listOf(PublishedVersion("31", 1, 1_700_000_000_000))),
                ),
                templates,
            )
            // The versions of templates left out are never asked for.
            assertTrue(monica.requests.none { it.url.encodedPath.contains("/off/") || it.url.encodedPath.contains("/thing/") })
        }

    @Test
    fun `every page of templates is read`() =
        runTest {
            signedIn()
            monica.templates += (1..130).map { TemplateJson.template("t$it", "Template $it", position = it) }
            (1..130).forEach { monica.templateVersions["t$it"] = listOf(TemplateJson.version("$it", 1)) }

            val templates = (repository.contactTemplates() as ApiResult.Success).value

            assertEquals(130, templates.size)
            assertEquals(2, monica.requestsTo("/api/v1/templates").size)
        }

    @Test
    fun `one failed read fails the whole list`() =
        runTest {
            signedIn()
            monica.templates += TemplateJson.template("t1", "Family")
            monica.overrides["/api/v1/templates/t1/versions"] = { FakeMonica.json("{}", 500) }

            assertTrue(repository.contactTemplates() is ApiResult.Failed)
        }

    @Test
    fun `nothing is read once the session ended`() =
        runTest {
            assertEquals(ApiResult.Discarded, repository.contactTemplates())
        }
}
