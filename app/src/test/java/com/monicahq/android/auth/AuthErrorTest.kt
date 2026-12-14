/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.security.cert.CertificateException
import javax.net.ssl.SSLHandshakeException

/** How a failed handshake is told apart: the server's own certificate, or the person's client certificate (specs/025, R5). */
class AuthErrorTest {
    @Test
    fun `the alert for a missing client certificate means one is required`() {
        assertEquals(AuthError.CertificateRequired, AuthError.from(SSLHandshakeException("Received fatal alert: certificate_required")))
        assertEquals(AuthError.CertificateRequired, AuthError.from(SSLHandshakeException("Received fatal alert: handshake_failure")))
        assertEquals(
            AuthError.CertificateRequired,
            AuthError.from(SSLHandshakeException("... TLSV13_ALERT_CERTIFICATE_REQUIRED ...")),
        )
    }

    @Test
    fun `the alerts for a refused client certificate mean it was rejected`() {
        listOf(
            "bad_certificate",
            "unknown_ca",
            "certificate_expired",
            "certificate_unknown",
            "certificate_revoked",
            "unsupported_certificate",
        ).forEach { alert ->
            assertEquals(alert, AuthError.CertificateRejected, AuthError.from(SSLHandshakeException("Received fatal alert: $alert")))
        }
        assertEquals(AuthError.CertificateRejected, AuthError.from(SSLHandshakeException("SSLV3_ALERT_BAD_CERTIFICATE")))
        assertEquals(AuthError.CertificateRejected, AuthError.from(SSLHandshakeException("tlsv1 alert unknown ca")))
    }

    @Test
    fun `the alert is found behind other failures of the same host`() {
        val first = IOException("Failed to connect")
        first.addSuppressed(SSLHandshakeException("Received fatal alert: bad_certificate"))

        assertEquals(AuthError.CertificateRejected, AuthError.from(first))
    }

    @Test
    fun `the server's own certificate failing validation stays a certificate error, whatever the alert says`() {
        val failure = SSLHandshakeException("(bad_certificate) PKIX path building failed")
        failure.initCause(CertificateException("unable to find valid certification path"))

        assertEquals(AuthError.Certificate, AuthError.from(failure))
    }

    @Test
    fun `other handshake failures are still a certificate error`() {
        assertEquals(AuthError.Certificate, AuthError.from(SSLHandshakeException("Unsupported protocol")))
    }

    @Test
    fun `only the three client certificate errors say so`() {
        val client = listOf(AuthError.CertificateRequired, AuthError.CertificateRejected, AuthError.CertificateUnavailable)

        assertTrue(client.all { it.isClientCertificate })
        assertFalse(AuthError.Certificate.isClientCertificate)
        assertFalse(AuthError.Unreachable.isClientCertificate)
    }
}
