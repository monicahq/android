/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.network

import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import javax.net.ssl.SSLSessionContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager

/** The certificate [alias] is for the instance at [host] and [port], and for no other. */
data class CertificateSelection(
    val host: String,
    val port: Int,
    val alias: String,
)

/**
 * Presents the selected client certificate during a TLS handshake, and only to the selected host and
 * port (specs/025, FR-005). It fails closed: when the peer is not known to be the selected one, or
 * the system no longer holds the certificate, it presents nothing. The selection can be replaced
 * while clients using this manager are alive.
 */
class ClientCertificateKeyManager(
    private val certificates: ClientCertificates,
    selection: CertificateSelection? = null,
) : X509ExtendedKeyManager() {
    @Volatile
    private var current: CertificateSelection? = selection

    /** The sessions the client's TLS context remembers, set by [HttpClients]; see [forgetSessions]. */
    @Volatile
    internal var sessions: SSLSessionContext? = null

    /**
     * What is presented, and to whom. Replacing it also forgets the TLS sessions already negotiated: a
     * resumed session skips client authentication and would go on presenting the previous identity (or
     * none) after the person changed or removed the certificate.
     */
    var selection: CertificateSelection?
        get() = current
        set(value) {
            current = value
            forgetSessions()
        }

    private fun forgetSessions() {
        val context = sessions ?: return
        context.ids.toList().forEach { context.getSession(it)?.invalidate() }
    }

    override fun chooseClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        socket: Socket?,
    ): String? {
        val selected = selection ?: return null
        val session = (socket as? SSLSocket)?.handshakeSession ?: return null
        val sameServer = session.peerHost.equals(selected.host, ignoreCase = true) && session.peerPort == selected.port
        return selected.alias.takeIf { sameServer && certificates.material(it) != null }
    }

    override fun getPrivateKey(alias: String?): PrivateKey? = alias?.let { certificates.material(it)?.key }

    override fun getCertificateChain(alias: String?): Array<X509Certificate>? = alias?.let { certificates.material(it)?.chain }

    // Only a client presents a certificate here, and only the one chosen.
    override fun getClientAliases(
        keyType: String?,
        issuers: Array<out Principal>?,
    ): Array<String>? = selection?.let { arrayOf(it.alias) }

    override fun getServerAliases(
        keyType: String?,
        issuers: Array<out Principal>?,
    ): Array<String>? = null

    override fun chooseServerAlias(
        keyType: String?,
        issuers: Array<out Principal>?,
        socket: Socket?,
    ): String? = null
}
