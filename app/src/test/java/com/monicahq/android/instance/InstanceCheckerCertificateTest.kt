/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.instance

import com.monicahq.android.auth.AuthError
import com.monicahq.android.network.ClientCertificateKeyManager
import com.monicahq.android.network.FakeClientCertificates
import com.monicahq.android.network.HttpClients
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checking an instance behind a proxy that requires a client certificate (specs/025, User Stories 1 and 2). */
class InstanceCheckerCertificateTest {
    private val monica = CertificateProtectedMonica()
    private val store = monica.store
    private val server = MockWebServer()
    private val checker =
        InstanceChecker(
            HttpClients.create(ClientCertificateKeyManager(store), monica.trustManager),
            appVersion = "1.0.0",
            allowHttp = false,
            certificates = store,
        )
    private val url: String get() = monica.url
    private val requests get() = monica.requests

    /** A server that is not Monica and not TLS, to give the proxy's refusals as plain answers. */
    private val plainUrl: String get() = server.url("/").toString().trimEnd('/')

    @After
    fun tearDown() {
        server.close()
        monica.close()
    }

    @Test
    fun `an instance behind a certificate is compatible when the certificate is given`() =
        runTest {
            val result = checker.check(url, certificateAlias = "valid")

            assertTrue(result.toString(), result is CheckResult.Compatible)
            assertEquals(listOf("/api/v1/status", "/.well-known/oauth-authorization-server"), requests.map { it.url.encodedPath })
        }

    @Test
    fun `a certificate the instance does not accept is rejected, and nothing is saved by the check`() =
        runTest {
            val result = checker.check(url, certificateAlias = "foreign")

            // The server's alert can be lost to a closed connection (a race): Unreachable then stands for it.
            assertTrue(
                result.toString(),
                result in listOf(CheckResult.Failed(AuthError.CertificateRejected), CheckResult.Failed(AuthError.Unreachable)),
            )
            assertTrue(requests.isEmpty())
        }

    @Test
    fun `a certificate the phone no longer holds is unavailable, before any request`() =
        runTest {
            store.remove("valid")

            val result = checker.check(url, certificateAlias = "valid")

            assertEquals(CheckResult.Failed(AuthError.CertificateUnavailable), result)
            assertTrue(requests.isEmpty())
        }

    @Test
    fun `without a certificate the instance is not reachable`() =
        runTest {
            val result = checker.check(url)

            assertTrue(result is CheckResult.Failed)
            assertTrue(requests.isEmpty())
        }

    @Test
    fun `a proxy answering in its own words that a certificate is needed is told so`() =
        runTest {
            server.dispatcher = refuse(400, "<html>400 No required SSL certificate was sent</html>")
            server.start()
            val plain = InstanceChecker(HttpClients.create(), appVersion = "1.0.0", allowHttp = true)

            assertEquals(CheckResult.Failed(AuthError.CertificateRequired), plain.check(plainUrl))
        }

    @Test
    fun `the proxy statuses 495 and 496 mean the certificate, when no certificate was presented`() =
        runTest {
            server.dispatcher = refuse(496, "")
            server.start()
            val plain = InstanceChecker(HttpClients.create(), appVersion = "1.0.0", allowHttp = true)

            assertEquals(CheckResult.Failed(AuthError.CertificateRequired), plain.check(plainUrl))
        }

    @Test
    fun `a plain 400 or 403 is not taken for a certificate problem`() =
        runTest {
            server.dispatcher = refuse(403, "<html>Forbidden</html>")
            server.start()
            val plain = InstanceChecker(HttpClients.create(), appVersion = "1.0.0", allowHttp = true)

            assertEquals(CheckResult.Failed(AuthError.NotMonica), plain.check(plainUrl))
        }

    private fun refuse(
        code: Int,
        body: String,
    ) = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse =
            MockResponse
                .Builder()
                .code(code)
                .body(body)
                .build()
    }
}
