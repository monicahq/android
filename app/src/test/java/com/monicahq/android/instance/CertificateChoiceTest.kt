/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.instance

import com.monicahq.android.network.CertificateSelection
import com.monicahq.android.network.ClientCertificateKeyManager
import com.monicahq.android.network.FakeClientCertificates
import com.monicahq.android.network.HttpClients
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CertificateChoiceTest {
    private val data = FakePreferencesDataStore()
    private val keyManager = ClientCertificateKeyManager(FakeClientCertificates())
    private val choice = CertificateChoice(data, keyManager, HttpClients.create(keyManager))

    @Test
    fun `nothing is chosen at first`() =
        runTest {
            assertNull(choice.alias("https://monica.example.com"))
        }

    @Test
    fun `a certificate is kept for the instance it was chosen for`() =
        runTest {
            choice.apply("https://monica.example.com", "work")

            assertEquals("work", choice.alias("https://monica.example.com"))
            assertEquals(CertificateSelection("monica.example.com", 443, "work"), keyManager.selection)
        }

    @Test
    fun `another instance never gets it, even when the old choice was not erased`() =
        runTest {
            choice.apply("https://a.example.com", "work")

            assertNull(choice.alias("https://b.example.com"))
        }

    @Test
    fun `applying another instance forgets the previous certificate`() =
        runTest {
            choice.apply("https://a.example.com", "work")

            choice.apply("https://b.example.com", null)

            assertNull(choice.alias("https://a.example.com"))
            assertNull(keyManager.selection)
        }

    @Test
    fun `removing the certificate clears the choice and the selection`() =
        runTest {
            choice.apply("https://monica.example.com:8443", "work")
            assertEquals(CertificateSelection("monica.example.com", 8443, "work"), keyManager.selection)

            choice.apply("https://monica.example.com:8443", null)

            assertNull(choice.alias("https://monica.example.com:8443"))
            assertNull(keyManager.selection)
        }

    @Test
    fun `the stored choice is selected again at start`() =
        runTest {
            choice.apply("https://monica.example.com", "work")
            val restartedKeyManager = ClientCertificateKeyManager(FakeClientCertificates())

            CertificateChoice(data, restartedKeyManager, HttpClients.create(restartedKeyManager)).load("https://monica.example.com")

            assertEquals("work", restartedKeyManager.selection?.alias)
        }

    @Test
    fun `at start another saved address selects nothing`() =
        runTest {
            choice.apply("https://a.example.com", "work")
            val restartedKeyManager = ClientCertificateKeyManager(FakeClientCertificates())

            CertificateChoice(data, restartedKeyManager, HttpClients.create(restartedKeyManager)).load("https://b.example.com")

            assertNull(restartedKeyManager.selection)
        }

    @Test
    fun `no certificate is ever selected for plain http`() =
        runTest {
            choice.apply("http://monica.test", "work")

            assertNull(keyManager.selection)
        }
}
