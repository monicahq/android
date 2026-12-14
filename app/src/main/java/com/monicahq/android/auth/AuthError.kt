/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.auth

import androidx.annotation.StringRes
import com.monicahq.android.R
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.security.GeneralSecurityException
import javax.net.ssl.SSLException

/**
 * Everything that can go wrong while checking an instance, signing in or talking to it, in the
 * words the person reads. Exception messages are never kept: they can hold addresses or tokens.
 */
enum class AuthError(
    @param:StringRes val message: Int,
) {
    InvalidAddress(R.string.auth_error_invalid_address),
    HttpsRequired(R.string.auth_error_https_required),
    Unreachable(R.string.auth_error_unreachable),
    Timeout(R.string.auth_error_timeout),
    Certificate(R.string.auth_error_certificate),

    /** The instance asks for a client certificate and none was presented (specs/025). */
    CertificateRequired(R.string.auth_error_certificate_required),

    /** A client certificate was presented and the instance does not accept it (specs/025). */
    CertificateRejected(R.string.auth_error_certificate_rejected),

    /** The chosen client certificate is no longer on the phone, or the app lost access to it (specs/025). */
    CertificateUnavailable(R.string.auth_error_certificate_unavailable),
    Moved(R.string.auth_error_moved),
    NotMonica(R.string.auth_error_not_monica),
    MonicaTooOld(R.string.auth_error_monica_too_old),
    AppTooOld(R.string.auth_error_app_too_old),
    NoAppSignIn(R.string.auth_error_no_app_sign_in),
    RegistrationClosed(R.string.auth_error_registration_closed),
    Cancelled(R.string.auth_error_cancelled),
    SignUpUnfinished(R.string.auth_error_sign_up_unfinished),
    Denied(R.string.auth_error_denied),
    SignInFailed(R.string.auth_error_sign_in_failed),
    SessionExpired(R.string.auth_error_session_expired),
    SessionRevoked(R.string.auth_error_session_revoked),
    NotAllowed(R.string.auth_error_not_allowed),
    ServerError(R.string.auth_error_server),

    /** The instance answered 503: down for maintenance, or a service it needs (search) is. */
    Unavailable(R.string.auth_error_unavailable),

    /** The instance answered 429: too many requests, or too many password checks in a minute (specs/017). */
    TooManyRequests(R.string.auth_error_too_many),

    /** Not a failure: the person deleted their account, said once on the welcome screen as information (specs/017). */
    AccountDeleted(R.string.account_deleted),
    ;

    /** True for the three errors about the person's own client certificate (specs/025). */
    val isClientCertificate: Boolean get() = this == CertificateRequired || this == CertificateRejected || this == CertificateUnavailable

    companion object {
        /**
         * The error a failed network call stands for. When every address of a host fails, OkHttp
         * throws the first failure and attaches the others as suppressed: a certificate problem
         * on any of them is what the person needs to know.
         */
        fun from(throwable: Throwable): AuthError {
            val related = reachable(throwable)
            clientCertificateProblem(related)?.let { return it }
            if (related.any { it is SSLException }) return Certificate
            return when (throwable) {
                // InterruptedIOException covers OkHttp's call timeout.
                is SocketTimeoutException, is InterruptedIOException -> Timeout

                // Unknown host, refused connection, no route, connection reset.
                is IOException -> Unreachable

                else -> ServerError
            }
        }

        /** Every throwable reachable through causes and suppressed failures, each once, [throwable] first. */
        private fun reachable(throwable: Throwable): List<Throwable> {
            val seen = LinkedHashSet<Throwable>()
            val pending = ArrayDeque(listOf(throwable))
            while (pending.isNotEmpty()) {
                val next = pending.removeFirst()
                if (!seen.add(next)) continue
                next.cause?.let(pending::addLast)
                pending.addAll(next.suppressed)
            }
            return seen.toList()
        }

        /**
         * A TLS handshake the instance (or its proxy) ended because of the *client's* certificate, told
         * from the server's own certificate failing validation, which is [Certificate]. The alert names
         * are the only thing that tells them apart; they are read, never kept. Both the JDK ("Received
         * fatal alert: bad_certificate") and Conscrypt ("...ALERT_BAD_CERTIFICATE") spell them in the message.
         */
        private fun clientCertificateProblem(related: List<Throwable>): AuthError? {
            if (related.none { it is SSLException }) return null
            // The server's own certificate failing validation always carries a GeneralSecurityException cause.
            if (related.any { it is GeneralSecurityException }) return null
            val text = related.joinToString(" ") { it.message.orEmpty() }.lowercase().replace(' ', '_')
            return when {
                "certificate_required" in text || "handshake_failure" in text -> CertificateRequired
                REJECTED_ALERTS.any { it in text } -> CertificateRejected
                else -> null
            }
        }

        private val REJECTED_ALERTS =
            listOf(
                "bad_certificate",
                "unknown_ca",
                "certificate_expired",
                "certificate_unknown",
                "unsupported_certificate",
                "certificate_revoked",
            )
    }
}
