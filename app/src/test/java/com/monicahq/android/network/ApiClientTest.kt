/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.network

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import com.monicahq.android.account.AccountPreferences
import com.monicahq.android.auth.AuthError
import com.monicahq.android.auth.SessionState
import com.monicahq.android.auth.SignOutReason
import com.monicahq.android.auth.SignedInUser
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiClientTest {
    private val monica = FakeMonica()
    private val elsewhere = FakeMonica()
    private val graph = TestGraph()

    @After
    fun tearDown() {
        monica.close()
        elsewhere.close()
    }

    private suspend fun signedInClient(): ApiClient {
        graph.signIn(monica)
        monica.requests.clear()
        return checkNotNull(graph.sessionManager.apiClient())
    }

    @Test
    fun `the person is read with the session's access token`() =
        runTest {
            val client = signedInClient()

            assertEquals(
                ApiResult.Success(
                    SignedInUser(
                        "7",
                        "Jane Doe",
                        "jane@example.com",
                        "Europe/Paris",
                        firstName = "Jane",
                        lastName = "Doe",
                        preferences = AccountPreferences(),
                    ),
                ),
                client.me(),
            )
            assertEquals("Bearer access-1", monica.requests.single().headers["Authorization"])
        }

    @Test
    fun `a 401 renews access once and retries`() =
        runTest {
            val client = signedInClient()
            monica.validAccessToken = "rotated-elsewhere"

            assertTrue(client.me() is ApiResult.Success)
            assertEquals(listOf("/api/v1/me", "/oauth/token", "/api/v1/me"), monica.requests.map { it.url.encodedPath })
            assertEquals("Bearer access-2", monica.requests.last().headers["Authorization"])
        }

    @Test
    fun `a second 401 ends the session without looping`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/me"] = { FakeMonica.json("""{"message":"Unauthenticated."}""", code = 401) }

            assertEquals(ApiResult.SessionEnded, client.me())
            assertEquals(3, monica.requests.size)
            assertEquals(SessionState.SignedOut(SignOutReason.Revoked), graph.sessionManager.state.value)
        }

    @Test
    fun `a 403 is not allowed and does not renew`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/me"] = { FakeMonica.json("{}", code = 403) }

            assertEquals(ApiResult.Failed(AuthError.NotAllowed), client.me())
            assertTrue(monica.requestsTo("/oauth/token").isEmpty())
        }

    @Test
    fun `a 500 is a server error and keeps the session`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/me"] = { FakeMonica.json("{}", code = 500) }

            assertEquals(ApiResult.Failed(AuthError.ServerError), client.me())
            assertTrue(graph.sessionManager.state.value is SessionState.SignedIn)
        }

    @Test
    fun `a 503 is unavailable and a 429 is too many requests, both keeping the session`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/me"] = { FakeMonica.json("{}", code = 503) }

            assertEquals(ApiResult.Failed(AuthError.Unavailable), client.me())
            assertTrue(graph.sessionManager.state.value is SessionState.SignedIn)

            monica.overrides["/api/v1/me"] = { FakeMonica.json("{}", code = 429) }
            assertEquals(ApiResult.Failed(AuthError.TooManyRequests), client.me())
            assertTrue(graph.sessionManager.state.value is SessionState.SignedIn)
        }

    @Test
    fun `an unexpected body is a server error`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/me"] = { FakeMonica.json("<html></html>") }

            assertEquals(ApiResult.Failed(AuthError.ServerError), client.me())
        }

    @Test
    fun `offline keeps the session`() =
        runTest {
            val client = signedInClient()
            monica.close()

            assertEquals(ApiResult.Failed(AuthError.Unreachable), client.me())
            assertTrue(graph.sessionManager.state.value is SessionState.SignedIn)
        }

    @Test
    fun `a redirect to another server is not followed, so no token reaches it`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/me"] = {
                MockResponse
                    .Builder()
                    .code(302)
                    .addHeader("Location", "${elsewhere.url}/api/v1/me")
                    .build()
            }

            assertEquals(ApiResult.Failed(AuthError.Moved), client.me())
            assertTrue(elsewhere.requests.isEmpty())
        }

    @Test
    fun `a name made only of an email falls back to the email`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/me"] = { FakeMonica.json("""{"data":{"id":"7","attributes":{"email":"jane@example.com"}}}""") }

            assertEquals(
                ApiResult.Success(SignedInUser("7", "jane@example.com", "jane@example.com", preferences = AccountPreferences())),
                client.me(),
            )
        }

    @Test
    fun `the time zone is read when the instance gives it, and null otherwise`() =
        runTest {
            val client = signedInClient()
            assertEquals("Europe/Paris", (client.me() as ApiResult.Success).value.timezone)

            monica.overrides["/api/v1/me"] = { FakeMonica.json("""{"data":{"id":"7","attributes":{"email":"jane@example.com"}}}""") }
            assertNull((client.me() as ApiResult.Success).value.timezone)
        }

    @Test
    fun `a 404 is not found and keeps the session`() =
        runTest {
            val client = signedInClient()

            assertEquals(ApiResult.NotFound, client.get("/api/v1/vaults/gone") { it })
            assertTrue(graph.sessionManager.state.value is SessionState.SignedIn)
        }

    @Test
    fun `a 422 carries the instance's message and the first message of each field`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/vaults"] = {
                FakeMonica.json(
                    """{"message":"The name is too long.","errors":{"name":["The name is too long.","Really."],"colour":["Not a colour."]}}""",
                    code = 422,
                )
            }

            assertEquals(
                ApiResult.Invalid("The name is too long.", mapOf("name" to "The name is too long.", "colour" to "Not a colour.")),
                client.post("/api/v1/vaults", "{}") { it },
            )
        }

    @Test
    fun `a 422 without fields still carries its message`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/vaults"] = { FakeMonica.json("""{"message":"Not now."}""", code = 422) }

            assertEquals(ApiResult.Invalid("Not now."), client.post("/api/v1/vaults", "{}") { it })
        }

    @Test
    fun `an unreadable 422 is a server error`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/vaults"] = { FakeMonica.json("<html></html>", code = 422) }

            assertEquals(ApiResult.Failed(AuthError.ServerError), client.post("/api/v1/vaults", "{}") { it })
        }

    @Test
    fun `a post sends its JSON body with the session's token`() =
        runTest {
            val client = signedInClient()

            assertTrue(client.post("/api/v1/vaults", """{"name":"Family"}""") { it } is ApiResult.Success)
            val request = monica.requestsTo("/api/v1/vaults").single()
            assertEquals("POST", request.method)
            assertEquals("""{"name":"Family"}""", request.body?.utf8())
            assertTrue(request.headers["Content-Type"].orEmpty().startsWith("application/json"))
            assertEquals("Bearer access-1", request.headers["Authorization"])
        }

    @Test
    fun `a post refused with 401 is renewed and sent once more`() =
        runTest {
            val client = signedInClient()
            monica.validAccessToken = "rotated-elsewhere"

            assertTrue(client.post("/api/v1/vaults", """{"name":"Family"}""") { it } is ApiResult.Success)
            assertEquals(listOf("/api/v1/vaults", "/oauth/token", "/api/v1/vaults"), monica.requests.map { it.url.encodedPath })
            assertEquals(1, monica.vaults.size)
        }

    @Test
    fun `a put sends its JSON body with the session's token`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/things"] = { FakeMonica.json("{}") }

            assertTrue(client.put("/api/v1/things", """{"favourite":true}""") { it } is ApiResult.Success)
            val request = monica.requestsTo("/api/v1/things").single()
            assertEquals("PUT", request.method)
            assertEquals("""{"favourite":true}""", request.body?.utf8())
            assertTrue(request.headers["Content-Type"].orEmpty().startsWith("application/json"))
            assertEquals("Bearer access-1", request.headers["Authorization"])
        }

    @Test
    fun `a put refused with 401 is renewed and sent once more as a put`() =
        runTest {
            val client = signedInClient()
            monica.validAccessToken = "rotated-elsewhere"
            monica.overrides["/api/v1/things"] = { request ->
                if (request.headers["Authorization"] == "Bearer ${monica.validAccessToken}") {
                    FakeMonica.json("{}")
                } else {
                    FakeMonica.json("""{"message":"Unauthenticated."}""", 401)
                }
            }

            assertTrue(client.put("/api/v1/things", """{"favourite":true}""") { it } is ApiResult.Success)
            assertEquals(listOf("/api/v1/things", "/oauth/token", "/api/v1/things"), monica.requests.map { it.url.encodedPath })
            assertEquals(listOf("PUT", "PUT"), monica.requestsTo("/api/v1/things").map { it.method })
        }

    @Test
    fun `a delete sends no body and a 204 is a success`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/things/1"] = { MockResponse.Builder().code(204).build() }

            assertEquals(ApiResult.Success(Unit), client.delete("/api/v1/things/1"))
            val request = monica.requestsTo("/api/v1/things/1").single()
            assertEquals("DELETE", request.method)
            assertEquals(0L, request.bodySize)
            assertEquals("Bearer access-1", request.headers["Authorization"])
        }

    @Test
    fun `a delete keeps the instance's refusals`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/things/1"] = { FakeMonica.json("""{"message":"No.","errors":{"contact":["Stays."]}}""", 422) }
            monica.overrides["/api/v1/things/2"] = { FakeMonica.json("{}", 404) }

            assertEquals(ApiResult.Invalid("No.", mapOf("contact" to "Stays.")), client.delete("/api/v1/things/1"))
            assertEquals(ApiResult.NotFound, client.delete("/api/v1/things/2"))
        }

    @Test
    fun `a delete refused with 401 is renewed and sent once more as a delete`() =
        runTest {
            val client = signedInClient()
            monica.validAccessToken = "rotated-elsewhere"
            monica.overrides["/api/v1/things/1"] = { request ->
                if (request.headers["Authorization"] == "Bearer ${monica.validAccessToken}") {
                    MockResponse.Builder().code(204).build()
                } else {
                    FakeMonica.json("""{"message":"Unauthenticated."}""", 401)
                }
            }

            assertEquals(ApiResult.Success(Unit), client.delete("/api/v1/things/1"))
            assertEquals(listOf("DELETE", "DELETE"), monica.requestsTo("/api/v1/things/1").map { it.method })
        }

    @Test
    fun `a delete answering a body gives it to be read`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/things/1"] = { FakeMonica.json("""{"done":true}""") }

            assertEquals(ApiResult.Success("""{"done":true}"""), client.deleteFor("/api/v1/things/1") { it })
            assertEquals("DELETE", monica.requestsTo("/api/v1/things/1").single().method)
        }

    @Test
    fun `a delete with a body sends it as JSON and a 204 is a success`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/things/1"] = { MockResponse.Builder().code(204).build() }

            assertEquals(ApiResult.Success(Unit), client.deleteWith("/api/v1/things/1", """{"password":"p"}""") { })
            val request = monica.requestsTo("/api/v1/things/1").single()
            assertEquals("DELETE", request.method)
            assertEquals("""{"password":"p"}""", request.body?.utf8())
            assertTrue(request.headers["Content-Type"].orEmpty().startsWith("application/json"))
        }

    @Test
    fun `the person's names, confirmation, photo and profile features are read`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/me"] = {
                FakeMonica.json(
                    """{"data":{"id":"7","attributes":{"first_name":"Jane","last_name":"","email":"jane@example.com",""" +
                        """"email_verified":false,"has_photo":true,"has_password":false,"uploads_available":true,""" +
                        """"has_subscription":true},"links":{"photo":"${monica.url}/api/v1/me/photo/96"}}}""",
                )
            }

            val answer =
                client.get("/api/v1/me") {
                    com.monicahq.android.account
                        .parseUserAnswer(it, syncedAt = 5)
                }
            val value = (answer as ApiResult.Success).value
            assertEquals("Jane", value.user.name)
            assertEquals("Jane", value.user.firstName)
            assertEquals(false, value.user.emailVerified)
            assertEquals(5L, value.user.syncedAt)
            assertEquals("${monica.url}/api/v1/me/photo/96", value.photoUrl)
            assertEquals(
                com.monicahq.android.account
                    .ProfileFeatures(available = true, uploads = true, hasPassword = false, hasSubscription = true),
                value.features,
            )
        }

    @Test
    fun `an instance without the profile endpoints offers the name only`() =
        runTest {
            val client = signedInClient()

            val answer =
                client.get("/api/v1/me") {
                    com.monicahq.android.account
                        .parseUserAnswer(it)
                }
            val value = (answer as ApiResult.Success).value
            assertEquals(com.monicahq.android.account.ProfileFeatures.none, value.features)
            assertNull(value.photoUrl)
        }

    @Test
    fun `a file is posted as a form with its field, name and type`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/things"] = { FakeMonica.json("{}") }

            val file = SentFile(byteArrayOf(1, 2, 3), "image/png", "photo.png")
            assertTrue(client.postFile("/api/v1/things", "avatar", file) { it } is ApiResult.Success)
            val request = monica.requestsTo("/api/v1/things").single()
            assertEquals("POST", request.method)
            assertTrue(request.headers["Content-Type"].orEmpty().startsWith("multipart/form-data"))
            val body = request.body?.utf8().orEmpty()
            assertTrue(body.contains("""name="avatar"; filename="photo.png""""))
            assertTrue(body.contains("Content-Type: image/png"))
            assertEquals("Bearer access-1", request.headers["Authorization"])
        }

    @Test
    fun `a file refused with 401 is renewed and sent whole once more`() =
        runTest {
            val client = signedInClient()
            monica.validAccessToken = "rotated-elsewhere"
            monica.overrides["/api/v1/things"] = { request ->
                if (request.headers["Authorization"] == "Bearer ${monica.validAccessToken}") {
                    FakeMonica.json("{}")
                } else {
                    FakeMonica.json("""{"message":"Unauthenticated."}""", 401)
                }
            }

            val file = SentFile(ByteArray(10) { 7 }, "image/jpeg", "photo.jpg")
            assertTrue(client.postFile("/api/v1/things", "avatar", file) { it } is ApiResult.Success)
            val sent = monica.requestsTo("/api/v1/things")
            assertEquals(2, sent.size)
            assertEquals(sent[0].bodySize, sent[1].bodySize)
        }

    @Test
    fun `a form is posted with its text parts in order and its files`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/things"] = { FakeMonica.json("{}") }

            val fields = listOf("_method" to "PUT", "fields[1]" to "Chef", "fields[2]" to "")
            val files = mapOf("fields[3]" to SentFile(byteArrayOf(1, 2), "application/pdf", "cv.pdf"))
            assertTrue(client.postForm("/api/v1/things", fields, files) { it } is ApiResult.Success)

            val request = monica.requestsTo("/api/v1/things").single()
            assertEquals("POST", request.method)
            assertTrue(request.headers["Content-Type"].orEmpty().startsWith("multipart/form-data"))
            val body = request.body?.utf8().orEmpty()
            val method = body.indexOf("""name="_method"""")
            val job = body.indexOf("""name="fields[1]"""")
            assertTrue(method in 0..<job)
            assertTrue(body.contains("Chef"))
            assertTrue(body.contains("""name="fields[2]""""))
            assertTrue(body.contains("""name="fields[3]"; filename="cv.pdf""""))
            assertTrue(body.contains("Content-Type: application/pdf"))
            assertEquals("Bearer access-1", request.headers["Authorization"])
        }

    @Test
    fun `a form refused with 401 is renewed and sent whole once more`() =
        runTest {
            val client = signedInClient()
            monica.validAccessToken = "rotated-elsewhere"
            monica.overrides["/api/v1/things"] = { request ->
                if (request.headers["Authorization"] == "Bearer ${monica.validAccessToken}") {
                    FakeMonica.json("{}")
                } else {
                    FakeMonica.json("""{"message":"Unauthenticated."}""", 401)
                }
            }

            assertTrue(client.postForm("/api/v1/things", listOf("a" to "b"), emptyMap()) { it } is ApiResult.Success)
            val sent = monica.requestsTo("/api/v1/things")
            assertEquals(2, sent.size)
            assertEquals(sent[0].bodySize, sent[1].bodySize)
        }

    @Test
    fun `a get stays a get and a post stays a post`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/things"] = { FakeMonica.json("{}") }

            client.get("/api/v1/things") { it }
            client.post("/api/v1/things", "{}") { it }
            assertEquals(listOf("GET", "POST"), monica.requestsTo("/api/v1/things").map { it.method })
        }

    @Test
    fun `a post redirected elsewhere is not followed, so neither token nor body reaches it`() =
        runTest {
            val client = signedInClient()
            monica.overrides["/api/v1/vaults"] = {
                MockResponse
                    .Builder()
                    .code(307)
                    .addHeader("Location", "${elsewhere.url}/api/v1/vaults")
                    .build()
            }

            assertEquals(ApiResult.Failed(AuthError.Moved), client.post("/api/v1/vaults", """{"name":"Family"}""") { it })
            assertTrue(elsewhere.requests.isEmpty())
        }

    @Test
    fun `answers given only to an accepted token confirm the offline copy`() =
        runTest {
            val client = signedInClient()
            for (code in listOf(200, 404, 422)) {
                graph.now += 1
                monica.overrides["/api/v1/me"] = { FakeMonica.json("""{"message":"x"}""", code = code) }

                client.me()

                assertEquals("after $code", graph.now, graph.offlineCopy.lastContactAt)
            }
        }

    @Test
    fun `a server error or a redirect never confirms the offline copy`() =
        runTest {
            val client = signedInClient()
            val before = graph.offlineCopy.lastContactAt
            graph.now += 1
            for (code in listOf(500, 302)) {
                monica.overrides["/api/v1/me"] = {
                    MockResponse
                        .Builder()
                        .code(code)
                        .addHeader("Location", "${elsewhere.url}/")
                        .build()
                }
                client.me()
            }

            // A refusal (401) ends the session and erases the copy: SessionOfflineCopyTest covers it.
            assertEquals(before, graph.offlineCopy.lastContactAt)
        }

    private val photo = byteArrayOf(0x52, 0x49, 0x46, 0x46, 0x00, -0x01, 0x10)

    private fun photoOn(monica: FakeMonica): String {
        monica.addVaults("Personal")
        monica.avatars["c1"] = photo
        return monica.avatarUrl("vault-1", "c1")
    }

    @Test
    fun `a photo is fetched whole, with the session's token`() =
        runTest {
            val client = signedInClient()
            val url = photoOn(monica)

            val result = client.getImage(url)

            assertArrayEquals(photo, (result as ApiResult.Success).value)
            val request = monica.requests.single()
            assertEquals("Bearer access-1", request.headers["Authorization"])
            assertEquals("image/*", request.headers["Accept"])
        }

    @Test
    fun `a photo on another server is never asked for, so the token stays home`() =
        runTest {
            val client = signedInClient()
            val url = photoOn(elsewhere)

            assertEquals(ApiResult.NotFound, client.getImage(url))
            assertTrue(elsewhere.requests.isEmpty())
        }

    @Test
    fun `an address that is not one is not found, without a request`() =
        runTest {
            val client = signedInClient()

            assertEquals(ApiResult.NotFound, client.getImage("not an address"))
            assertTrue(monica.requests.isEmpty())
        }

    @Test
    fun `a missing photo is not found`() =
        runTest {
            val client = signedInClient()
            monica.addVaults("Personal")

            assertEquals(ApiResult.NotFound, client.getImage(monica.avatarUrl("vault-1", "nobody")))
        }

    @Test
    fun `a photo refused with 401 is renewed and asked once more`() =
        runTest {
            val client = signedInClient()
            val url = photoOn(monica)
            monica.validAccessToken = "rotated-elsewhere"

            assertArrayEquals(photo, (client.getImage(url) as ApiResult.Success).value)
            assertEquals("Bearer access-2", monica.requests.last().headers["Authorization"])
        }

    @Test
    fun `a photo arriving after signing out is discarded`() =
        runTest {
            val client = signedInClient()
            val url = photoOn(monica)
            graph.sessionManager.logOut()

            assertEquals(ApiResult.Discarded, client.getImage(url))
        }
}
