/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.instance

import com.monicahq.android.auth.AuthError
import com.monicahq.android.network.CertificateSelection
import com.monicahq.android.network.ClientCertificates
import com.monicahq.android.network.HttpClients
import com.monicahq.android.network.NoClientCertificates
import com.monicahq.android.network.fetch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** The outcome of checking an address. */
sealed interface CheckResult {
    data class Compatible(
        val url: String,
        val configuration: InstanceConfiguration,
    ) : CheckResult

    data class Failed(
        val error: AuthError,
    ) : CheckResult
}

/**
 * Tells whether an address is a Monica the app can sign in to, and learns how: Monica's status,
 * then its OAuth description. It never saves anything; the caller saves the address once it is
 * [CheckResult.Compatible].
 */
class InstanceChecker(
    private val client: OkHttpClient,
    private val appVersion: String,
    private val allowHttp: Boolean,
    private val certificates: ClientCertificates = NoClientCertificates,
    /** The system store blocks, so [certificates] is only asked from here. */
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /**
     * Checks [input]. With [certificateAlias] the instance is reached presenting that client
     * certificate (specs/025), which is only used for this check: nothing is saved here.
     */
    suspend fun check(
        input: String,
        certificateAlias: String? = null,
    ): CheckResult {
        val url =
            normalizeInstanceUrl(input, allowHttp)
                ?: return CheckResult.Failed(if (requiresHttps(input, allowHttp)) AuthError.HttpsRequired else AuthError.InvalidAddress)
        val client = clientFor(url, certificateAlias) ?: return CheckResult.Failed(AuthError.CertificateUnavailable)
        val selected = certificateAlias != null && url.startsWith("https://")

        val status =
            when (val answer = get(client, selected, "$url/api/v1/status", StatusDocument.serializer(), missing = AuthError.NotMonica)) {
                is Answer.Failed -> return CheckResult.Failed(answer.error)
                is Answer.Ok -> answer.value
            }
        val mobile = status.mobile
        if (mobile == null || mobile.apiVersion < 1) return CheckResult.Failed(AuthError.MonicaTooOld)
        val minimum = mobile.minimumAndroidVersion
        if (minimum != null && compareVersions(appVersion, minimum) < 0) return CheckResult.Failed(AuthError.AppTooOld)
        if (mobile.clientId.isBlank()) return CheckResult.Failed(AuthError.NoAppSignIn)

        val server =
            when (
                val answer =
                    get(
                        client,
                        selected,
                        "$url/.well-known/oauth-authorization-server",
                        AuthorizationServerDocument.serializer(),
                        missing = AuthError.NoAppSignIn,
                    )
            ) {
                is Answer.Failed -> return CheckResult.Failed(answer.error)
                is Answer.Ok -> answer.value
            }
        val endpoints = listOfNotNull(server.authorizationEndpoint, server.tokenEndpoint, server.revocationEndpoint)
        val compatible =
            normalizeInstanceUrl(server.issuer, allowHttp = true) == url &&
                endpoints.all { isUnderBase(it, url) } &&
                "S256" in server.codeChallengeMethods
        if (!compatible) return CheckResult.Failed(AuthError.NoAppSignIn)

        return CheckResult.Compatible(
            url,
            InstanceConfiguration(
                issuer = url,
                authorizationEndpoint = server.authorizationEndpoint,
                tokenEndpoint = server.tokenEndpoint,
                revocationEndpoint = server.revocationEndpoint,
                clientId = mobile.clientId,
                scope = mobile.scope,
                registrationEnabled = mobile.registrationEnabled,
            ),
        )
    }

    private sealed interface Answer<out T> {
        data class Ok<T>(
            val value: T,
        ) : Answer<T>

        data class Failed(
            val error: AuthError,
        ) : Answer<Nothing>
    }

    /**
     * The client to check [url] with: the shared one, or one presenting [alias]. Null when [alias] is
     * not in the system store any more, before any request is made. A certificate is only ever
     * presented over HTTPS.
     */
    private suspend fun clientFor(
        url: String,
        alias: String?,
    ): OkHttpClient? {
        val address = url.toHttpUrl()
        if (alias == null || !address.isHttps) return client
        if (withContext(dispatcher) { certificates.material(alias) } == null) return null
        return HttpClients.withCertificate(client, CertificateSelection(address.host, address.port, alias), certificates)
    }

    /**
     * [missing] is the error when the document is absent or is not the expected JSON. [selected] says a
     * client certificate is presented: a proxy refusing the connection then rejects it, rather than
     * requiring one.
     */
    private suspend fun <T> get(
        client: OkHttpClient,
        selected: Boolean,
        url: String,
        serializer: KSerializer<T>,
        missing: AuthError,
    ): Answer<T> =
        try {
            client
                .newCall(
                    Request
                        .Builder()
                        .url(url)
                        .header("Accept", "application/json")
                        .build(),
                ).fetch()
                .let { response ->
                    when (response.code) {
                        in 200..299 -> {
                            runCatching { json.decodeFromString(serializer, response.body) }
                                .fold({ Answer.Ok(it) }, { Answer.Failed(missing) })
                        }

                        in 300..399 -> {
                            Answer.Failed(AuthError.Moved)
                        }

                        in 500..599 -> {
                            Answer.Failed(AuthError.ServerError)
                        }

                        // A proxy that wants a client certificate answers for Monica, in its own words.
                        in PROXY_REFUSALS -> {
                            val refusal = if (selected) AuthError.CertificateRejected else AuthError.CertificateRequired
                            Answer.Failed(
                                if (response.code >= 495 ||
                                    response.body.contains("certificate", ignoreCase = true)
                                ) {
                                    refusal
                                } else {
                                    missing
                                },
                            )
                        }

                        else -> {
                            Answer.Failed(missing)
                        }
                    }
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A handshake refused for want of a certificate is "rejected" once one was presented.
            val error = AuthError.from(e)
            Answer.Failed(if (selected && error == AuthError.CertificateRequired) AuthError.CertificateRejected else error)
        }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        /**
         * What a proxy answers when the client certificate is missing or refused: 495 and 496 always
         * mean it; nginx's 400 and some 403 only do when the page says "certificate" (a plain 400 or
         * 403 is any web server, and stays "not a Monica").
         */
        val PROXY_REFUSALS = listOf(400, 403, 495, 496)
    }
}

/** Compares dotted version numbers part by part ("1.10" is after "1.9"); missing parts count as 0. */
fun compareVersions(
    a: String,
    b: String,
): Int {
    val left = a.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val right = b.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(left.size, right.size)) {
        val difference = left.getOrElse(i) { 0 } - right.getOrElse(i) { 0 }
        if (difference != 0) return difference
    }
    return 0
}
