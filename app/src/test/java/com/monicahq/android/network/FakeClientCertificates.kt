/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.network

import okhttp3.tls.HeldCertificate

/** A phone's certificate store with whatever the test put in it. */
class FakeClientCertificates : ClientCertificates {
    private val held = mutableMapOf<String, HeldCertificate>()
    val asked = mutableListOf<String>()

    fun install(
        alias: String,
        certificate: HeldCertificate,
    ) {
        held[alias] = certificate
    }

    /** The certificate installed under [alias], to install it again under another one. */
    fun heldCertificate(alias: String): HeldCertificate = held.getValue(alias)

    fun remove(alias: String) {
        held.remove(alias)
    }

    override fun material(alias: String): ClientCertificateMaterial? {
        asked += alias
        val certificate = held[alias] ?: return null
        return ClientCertificateMaterial(certificate.keyPair.private, arrayOf(certificate.certificate))
    }
}
