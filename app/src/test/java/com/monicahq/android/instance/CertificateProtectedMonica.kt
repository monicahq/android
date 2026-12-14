/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.instance

import com.monicahq.android.network.FakeClientCertificates
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.io.Closeable
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/**
 * A Monica behind a proxy that requires a client certificate: an HTTPS server that refuses any client
 * not holding a certificate signed by its authority. [store] is a phone holding a valid certificate
 * (alias `valid`) and one from another authority (alias `foreign`).
 */
class CertificateProtectedMonica(
    requireCertificate: Boolean = true,
) : Closeable {
    private val authority = HeldCertificate.Builder().certificateAuthority(0).build()
    private val otherAuthority = HeldCertificate.Builder().certificateAuthority(0).build()
    val store =
        FakeClientCertificates().apply {
            install(
                "valid",
                HeldCertificate
                    .Builder()
                    .commonName("phone")
                    .signedBy(authority)
                    .build(),
            )
            install(
                "foreign",
                HeldCertificate
                    .Builder()
                    .commonName("phone")
                    .signedBy(otherAuthority)
                    .build(),
            )
        }

    /** What a phone trusts to reach this server. */
    val trustManager: X509TrustManager =
        HandshakeCertificates
            .Builder()
            .addTrustedCertificate(authority.certificate)
            .build()
            .trustManager

    private val server = MockWebServer()
    val requests = CopyOnWriteArrayList<RecordedRequest>()
    val url: String get() = server.url("/").toString().trimEnd('/')

    init {
        val certificate =
            HeldCertificate
                .Builder()
                .addSubjectAlternativeName("localhost")
                .signedBy(authority)
                .build()
        val tls =
            HandshakeCertificates
                .Builder()
                .heldCertificate(certificate, authority.certificate)
                .addTrustedCertificate(authority.certificate)
                .build()
        // TLS 1.2: a refused client certificate then fails the handshake with the server's alert. With
        // TLS 1.3 the client finishes first and may only see a closed connection, which tests cannot pin.
        val context = SSLContext.getInstance("TLSv1.2").apply { init(arrayOf(tls.keyManager), arrayOf(tls.trustManager), null) }
        server.useHttps(context.socketFactory)
        if (requireCertificate) server.requireClientAuth()
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    requests += request
                    val body =
                        when (request.url.encodedPath) {
                            "/api/v1/status" -> {
                                """{"status":"ok","mobile":{"api_version":1,"client_id":"app","scope":"api","registration_enabled":true}}"""
                            }

                            else -> {
                                """{"issuer":"$url","authorization_endpoint":"$url/oauth/authorize","token_endpoint":"$url/oauth/token",
                                |"revocation_endpoint":"$url/oauth/revoke","code_challenge_methods_supported":["S256"]}
                                """.trimMargin()
                            }
                        }
                    return MockResponse
                        .Builder()
                        .addHeader("Content-Type", "application/json")
                        .body(body)
                        .build()
                }
            }
        server.start()
    }

    override fun close() = server.close()
}
