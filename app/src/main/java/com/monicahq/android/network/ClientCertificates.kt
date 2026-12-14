/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.network

import android.content.Context
import android.security.KeyChain
import java.security.PrivateKey
import java.security.cert.X509Certificate

/** A client certificate's private key and chain, as the system store hands them out. */
class ClientCertificateMaterial(
    val key: PrivateKey,
    val chain: Array<X509Certificate>,
)

/**
 * The certificates the person installed on the phone. The app never copies one: it keeps the alias
 * the system gave it and asks for the key when a connection needs it (specs/025, FR-003).
 */
fun interface ClientCertificates {
    /** The key and chain of [alias], or null when it is gone or the app no longer has access. May block. */
    fun material(alias: String): ClientCertificateMaterial?
}

/** No certificate at all: what an instance check uses when none is chosen. */
object NoClientCertificates : ClientCertificates {
    override fun material(alias: String): ClientCertificateMaterial? = null
}

/**
 * The Android system store of user certificates ("VPN & app user certificates"). `KeyChain` blocks,
 * so this is only called on network threads, during a handshake or from an IO dispatcher.
 */
class KeyChainCertificates(
    private val context: Context,
) : ClientCertificates {
    override fun material(alias: String): ClientCertificateMaterial? =
        try {
            val key = KeyChain.getPrivateKey(context, alias)
            val chain = KeyChain.getCertificateChain(context, alias)
            if (key == null || chain.isNullOrEmpty()) null else ClientCertificateMaterial(key, chain)
        } catch (e: Exception) {
            // Interrupted, or the system's key chain service is unavailable: nothing to present.
            null
        }
}
