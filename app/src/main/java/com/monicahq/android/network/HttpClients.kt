/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.network

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Builds the app's HTTP client. Every client the app uses derives from [create]. */
object HttpClients {
    /**
     * Redirects are never followed: a redirect could carry a request, and its credentials, to
     * another server. A `3xx` answer is shown as "your instance moved" instead. There is no logging
     * interceptor in any build, so tokens never reach the logs.
     */
    fun create(
        keyManager: ClientCertificateKeyManager? = null,
        trustManager: X509TrustManager? = null,
    ): OkHttpClient =
        OkHttpClient
            .Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .apply { if (keyManager != null) presenting(keyManager, trustManager) }
            .build()

    /**
     * A client for checking an instance with a certificate that is not saved yet (specs/025, R4): the
     * same as [base] but presenting [selection]. It has its own connections, so none opened without
     * the certificate, or with another, is reused.
     */
    fun withCertificate(
        base: OkHttpClient,
        selection: CertificateSelection,
        certificates: ClientCertificates,
    ): OkHttpClient =
        base
            .newBuilder()
            .connectionPool(ConnectionPool())
            .presenting(ClientCertificateKeyManager(certificates, selection), base.x509TrustManager)
            .build()

    /** Servers are trusted as on any other connection: by the platform's own trust manager. */
    private fun OkHttpClient.Builder.presenting(
        keyManager: ClientCertificateKeyManager,
        trustManager: X509TrustManager?,
    ): OkHttpClient.Builder {
        val trust = trustManager ?: platformTrustManager()
        // TLS 1.3 (which still negotiates 1.2), or 1.2 where the system has no 1.3 context (Android 9).
        val context = runCatching { SSLContext.getInstance("TLSv1.3") }.getOrElse { SSLContext.getInstance("TLSv1.2") }
        context.init(arrayOf<KeyManager>(keyManager), arrayOf(trust), null)
        keyManager.sessions = context.clientSessionContext
        return sslSocketFactory(context.socketFactory, trust)
    }

    private fun platformTrustManager(): X509TrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
    }
}

/** A finished exchange: the status code and the whole body, already read. */
class HttpAnswer(
    val code: Int,
    /** As received: a photo is bytes, not text. */
    val bytes: ByteArray,
) {
    /** The body as text; every JSON answer is UTF-8. */
    val body: String by lazy { bytes.decodeToString() }
}

/**
 * Runs the call on OkHttp's threads and reads the whole body there, so no network work ever runs
 * on the caller's thread (Android refuses network on the main thread). Cancelling the coroutine,
 * or the client's dispatcher, cancels the call.
 */
suspend fun Call.fetch(): HttpAnswer =
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(
            object : Callback {
                override fun onResponse(
                    call: Call,
                    response: Response,
                ) {
                    try {
                        val answer = response.use { HttpAnswer(it.code, it.body.bytes()) }
                        continuation.resume(answer)
                    } catch (e: IOException) {
                        continuation.resumeWithException(e)
                    }
                }

                override fun onFailure(
                    call: Call,
                    e: IOException,
                ) {
                    continuation.resumeWithException(e)
                }
            },
        )
    }
