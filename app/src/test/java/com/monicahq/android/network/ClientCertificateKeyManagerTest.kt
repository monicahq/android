/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.network

import com.monicahq.android.auth.AuthError
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.net.ssl.SSLContext

/** A real TLS handshake with a server that requires a client certificate, as a proxy in front of Monica does. */
class ClientCertificateKeyManagerTest {
    private val authority = HeldCertificate.Builder().certificateAuthority(0).build()
    private val otherAuthority = HeldCertificate.Builder().certificateAuthority(0).build()
    private val serverCertificate =
        HeldCertificate
            .Builder()
            .addSubjectAlternativeName("localhost")
            .signedBy(authority)
            .build()
    private val valid =
        HeldCertificate
            .Builder()
            .commonName("phone")
            .signedBy(authority)
            .build()
    private val foreign =
        HeldCertificate
            .Builder()
            .commonName("phone")
            .signedBy(otherAuthority)
            .build()
    private val store =
        FakeClientCertificates().apply {
            install("valid", valid)
            install("foreign", foreign)
        }
    private val server = MockWebServer()

    /** The server trusts only [authority], and presents a certificate the app's client trusts. */
    private val serverTls =
        HandshakeCertificates
            .Builder()
            .heldCertificate(serverCertificate, authority.certificate)
            .addTrustedCertificate(authority.certificate)
            .build()
    private val clientTrust =
        HandshakeCertificates
            .Builder()
            .addTrustedCertificate(authority.certificate)
            .build()
            .trustManager

    init {
        // TLS 1.2, so that the server's alert is read by the client instead of lost to a closed connection.
        val context = SSLContext.getInstance("TLSv1.2").apply { init(arrayOf(serverTls.keyManager), arrayOf(serverTls.trustManager), null) }
        server.useHttps(context.socketFactory)
        server.requireClientAuth()
        server.enqueue(MockResponse.Builder().body("ok").build())
        server.enqueue(MockResponse.Builder().body("ok").build())
        server.start()
    }

    @After
    fun tearDown() = server.close()

    private fun selection(
        alias: String,
        host: String = server.hostName,
        port: Int = server.port,
    ) = CertificateSelection(host, port, alias)

    private fun client(selection: CertificateSelection?): OkHttpClient =
        HttpClients.create(ClientCertificateKeyManager(store, selection), clientTrust)

    private suspend fun OkHttpClient.get(): Result<Int> =
        runCatching { newCall(Request.Builder().url(server.url("/")).build()).fetch().code }

    private val refusals = setOf(AuthError.CertificateRequired, AuthError.CertificateRejected, AuthError.Unreachable)

    /** What the person is told when the handshake fails. */
    private suspend fun OkHttpClient.error(): AuthError? = get().exceptionOrNull()?.let(AuthError::from)

    @Test
    fun `the chosen certificate is accepted by a server that requires one`() =
        runTest {
            assertEquals(Result.success(200), client(selection("valid")).get())
        }

    @Test
    fun `without a certificate the handshake is refused`() =
        runTest {
            assertTrue(client(null).get().isFailure)
            assertTrue(client(null).error() in refusals)
        }

    @Test
    fun `a certificate from another authority is refused`() =
        runTest {
            // The alert can be lost to a closed connection (a race): Unreachable then stands for it.
            assertTrue(client(selection("foreign")).error() in refusals)
        }

    @Test
    fun `a certificate chosen for another host or port is never presented`() =
        runTest {
            assertTrue(client(selection("valid", host = "other.example")).get().isFailure)
            assertTrue(client(selection("valid", port = server.port + 1)).get().isFailure)
        }

    @Test
    fun `a certificate the system no longer holds presents nothing`() =
        runTest {
            store.remove("valid")

            assertTrue(client(selection("valid")).get().isFailure)
        }

    @Test
    fun `the selection can be replaced while the client lives`() =
        runTest {
            val manager = ClientCertificateKeyManager(store, selection("foreign"))
            val client = HttpClients.create(manager, clientTrust)
            assertTrue(client.get().isFailure)

            manager.selection = selection("valid")
            client.connectionPool.evictAll()

            assertEquals(Result.success(200), client.get())
        }

    @Test
    fun `a candidate client presents its certificate with connections of its own`() =
        runTest {
            val shared = client(null)

            val candidate = HttpClients.withCertificate(shared, selection("valid"), store)

            assertEquals(Result.success(200), candidate.get())
            assertTrue(shared.get().isFailure)
        }

    @Test
    fun `the key manager answers from the system store only`() {
        val manager = ClientCertificateKeyManager(store, selection("valid"))

        assertNotNull(manager.getPrivateKey("valid"))
        assertEquals(valid.certificate, manager.getCertificateChain("valid")?.first())
        assertNull(manager.getPrivateKey("missing"))
        assertNull(manager.getServerAliases("RSA", null))
        assertEquals(listOf("valid"), manager.getClientAliases("RSA", null)?.toList())
    }
}
