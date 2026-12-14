/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.instance

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.monicahq.android.network.CertificateSelection
import com.monicahq.android.network.ClientCertificateKeyManager
import kotlinx.coroutines.flow.first
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

/**
 * The client certificate the person chose for the saved instance (specs/025). Only the system's
 * alias is kept, never the certificate or its key, in the same store as the session, which is
 * excluded from backups and device transfers. The alias is stored with the address it was chosen
 * for and only read back for that address: changing instance makes the choice vanish, whatever
 * else happens, so a certificate is never presented to an instance it was not chosen for.
 */
class CertificateChoice(
    private val dataStore: DataStore<Preferences>,
    private val keyManager: ClientCertificateKeyManager,
    private val client: OkHttpClient,
) {
    /** The alias chosen for [instance], or null when none, or when it was chosen for another address. */
    suspend fun alias(instance: String): String? {
        val stored = dataStore.data.first()
        return stored[ALIAS_KEY]?.takeIf { stored[INSTANCE_KEY] == instance }
    }

    /** Makes the stored choice for [instance] the one connections present. Called once at start. */
    suspend fun load(instance: String) = select(instance, alias(instance))

    /**
     * Saves [alias] for [instance] (null removes it) and makes it the one connections present. Idle
     * connections are closed, so the next request negotiates TLS again with the new choice.
     */
    suspend fun apply(
        instance: String,
        alias: String?,
    ) {
        dataStore.edit {
            if (alias == null) {
                it.remove(ALIAS_KEY)
                it.remove(INSTANCE_KEY)
            } else {
                it[ALIAS_KEY] = alias
                it[INSTANCE_KEY] = instance
            }
        }
        select(instance, alias)
    }

    private fun select(
        instance: String,
        alias: String?,
    ) {
        val url = instance.toHttpUrlOrNull()
        keyManager.selection = if (alias != null && url != null && url.isHttps) CertificateSelection(url.host, url.port, alias) else null
        client.connectionPool.evictAll()
    }

    private companion object {
        val ALIAS_KEY = stringPreferencesKey("client_certificate_alias")
        val INSTANCE_KEY = stringPreferencesKey("client_certificate_instance")
    }
}
