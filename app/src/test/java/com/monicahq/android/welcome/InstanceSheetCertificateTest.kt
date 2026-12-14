/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.welcome

import com.monicahq.android.FakeMonica
import com.monicahq.android.MainDispatcherRule
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.instance.CertificateProtectedMonica
import com.monicahq.android.instance.HOSTED_INSTANCE_URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The client certificate of the instance sheet (specs/025): its states and its journeys. */
class InstanceSheetCertificateTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val protected = CertificateProtectedMonica()
    private val other = CertificateProtectedMonica()
    private val plain = FakeMonica()
    private val graph = TestGraph(protected.trustManager, protected.store)

    @After
    fun tearDown() {
        protected.close()
        other.close()
        plain.close()
    }

    private suspend fun viewModel(saved: String = plain.url): InstanceSheetViewModel {
        graph.instanceRepository.setUrl(saved)
        graph.certificateChoice.load(saved)
        graph.sessionManager.load()
        return InstanceSheetViewModel(
            graph.instanceRepository,
            graph.checker,
            graph.sessionManager,
            graph.signInManager,
            graph.certificateChoice,
        )
    }

    private suspend fun InstanceSheetViewModel.awaitSheet(predicate: (InstanceSheetState?) -> Boolean): InstanceSheetState? =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    private suspend fun InstanceSheetViewModel.openWith(draft: String) {
        open()
        onDraftChange(draft)
    }

    /** A request to the protected instance through the app's shared client, as every screen makes. */
    private suspend fun statusCode(monica: CertificateProtectedMonica = protected): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                graph.http
                    .newCall(Request.Builder().url(monica.url + "/api/v1/status").build())
                    .execute()
                    .use { it.code }
            }
        }

    @Test
    fun `a self-hosted address offers the certificate, set to none`() =
        runTest {
            val viewModel = viewModel()

            viewModel.openWith(protected.url)

            assertEquals(true, viewModel.uiState.value?.showCertificate)
            assertNull(viewModel.uiState.value?.certificateAlias)
        }

    @Test
    fun `the hosted service and plain http never offer it`() =
        runTest {
            val viewModel = viewModel()

            viewModel.openWith(HOSTED_INSTANCE_URL)
            assertFalse(viewModel.uiState.value?.showCertificate == true)

            viewModel.openWith("https://MY.monicahq.com/")
            assertFalse(viewModel.uiState.value?.showCertificate == true)

            viewModel.onDraftChange(plain.url)
            assertFalse(viewModel.uiState.value?.showCertificate == true)
        }

    @Test
    fun `choosing sets the certificate, clears the error, and leaving the chooser changes nothing`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(protected.url)

            viewModel.onCertificateChosen(null)
            assertNull(viewModel.uiState.value?.certificateAlias)

            viewModel.onCertificateChosen("valid")
            assertEquals("valid", viewModel.uiState.value?.certificateAlias)
        }

    @Test
    fun `a certificate cannot be chosen where none is offered`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(HOSTED_INSTANCE_URL)

            viewModel.onCertificateChosen("valid")

            assertNull(viewModel.uiState.value?.certificateAlias)
        }

    @Test
    fun `the chosen certificate is checked with, then saved with the address`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(protected.url)
            viewModel.onCertificateChosen("valid")

            viewModel.save()

            assertNull(viewModel.awaitSheet { it == null })
            assertEquals(protected.url, graph.instanceRepository.url.first())
            assertEquals("valid", graph.certificateChoice.alias(protected.url))
            assertEquals(Result.success(200), statusCode())
        }

    @Test
    fun `reopening the sheet shows the saved certificate`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(protected.url)
            viewModel.onCertificateChosen("valid")
            viewModel.save()
            viewModel.awaitSheet { it == null }

            viewModel.open()

            val sheet = viewModel.awaitSheet { it != null }
            assertEquals("valid", sheet?.certificateAlias)
            assertEquals(true, sheet?.showCertificate)
        }

    @Test
    fun `a refused certificate is announced and nothing is saved`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(protected.url)
            viewModel.onCertificateChosen("foreign")

            viewModel.save()

            val sheet = viewModel.awaitSheet { it?.error != null }
            // The server's alert can be lost to a closed connection (a race): Unreachable then stands for it.
            assertTrue(sheet?.error in listOf(AuthError.CertificateRejected, AuthError.Unreachable))
            assertEquals(1, sheet?.failedAttempts)
            assertEquals("foreign", sheet?.certificateAlias)
            assertEquals(plain.url, graph.instanceRepository.url.first())
            assertNull(graph.certificateChoice.alias(protected.url))
        }

    @Test
    fun `a certificate the phone lost is unavailable, and nothing is saved`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(protected.url)
            viewModel.onCertificateChosen("valid")
            protected.store.remove("valid")

            viewModel.save()

            assertEquals(AuthError.CertificateUnavailable, viewModel.awaitSheet { it?.error != null }?.error)
            assertEquals(plain.url, graph.instanceRepository.url.first())
        }

    @Test
    fun `changing the certificate of the saved instance keeps the session and asks nothing`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(protected.url)
            viewModel.onCertificateChosen("foreign")
            protected.store.install("renewed", protected.store.heldCertificate("valid"))
            viewModel.onCertificateChosen("valid")
            viewModel.save()
            viewModel.awaitSheet { it == null }

            viewModel.open()
            viewModel.awaitSheet { it != null }
            viewModel.onCertificateChosen("renewed")
            viewModel.save()

            assertNull(viewModel.awaitSheet { it == null })
            assertEquals("renewed", graph.certificateChoice.alias(protected.url))
            assertNull(viewModel.uiState.value?.switchFrom)
        }

    @Test
    fun `removing the certificate and saving stops presenting it`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(protected.url)
            viewModel.onCertificateChosen("valid")
            viewModel.save()
            viewModel.awaitSheet { it == null }
            assertEquals(Result.success(200), statusCode())

            viewModel.open()
            viewModel.awaitSheet { it != null }
            viewModel.removeCertificate()
            assertNull(viewModel.uiState.value?.certificateAlias)
            viewModel.save()
            viewModel.awaitSheet { it?.error != null || it == null }

            assertNull(graph.certificateChoice.alias(protected.url))
            assertTrue(statusCode().isFailure)
        }

    @Test
    fun `a failed check with another certificate keeps the previous one`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(protected.url)
            viewModel.onCertificateChosen("valid")
            viewModel.save()
            viewModel.awaitSheet { it == null }

            viewModel.open()
            viewModel.awaitSheet { it != null }
            viewModel.onCertificateChosen("foreign")
            viewModel.save()
            viewModel.awaitSheet { it?.error != null }

            assertEquals("valid", graph.certificateChoice.alias(protected.url))
            assertEquals(Result.success(200), statusCode())
        }

    @Test
    fun `another address forgets the certificate and never presents it`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(protected.url)
            viewModel.onCertificateChosen("valid")

            viewModel.onDraftChange(other.url)

            assertNull(viewModel.uiState.value?.certificateAlias)
            assertEquals(true, viewModel.uiState.value?.showCertificate)
        }

    @Test
    fun `switching to another instance drops the certificate of the first`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(protected.url)
            viewModel.onCertificateChosen("valid")
            viewModel.save()
            viewModel.awaitSheet { it == null }
            assertEquals(Result.success(200), statusCode())

            viewModel.open()
            viewModel.awaitSheet { it != null }
            viewModel.onDraftChange(plain.url)
            viewModel.save()
            viewModel.awaitSheet { it == null }

            assertEquals(plain.url, graph.instanceRepository.url.first())
            assertNull(graph.certificateChoice.alias(protected.url))
            assertNull(graph.keyManager.selection)
            // Nothing is presented to the first instance any more, and none was ever sent to the second.
            assertTrue(statusCode().isFailure)
            assertTrue(plain.requests.none { it.url.scheme == "https" })
        }

    @Test
    fun `restoring the default instance drops the certificate`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(protected.url)
            viewModel.onCertificateChosen("valid")

            viewModel.resetDraft()

            assertNull(viewModel.uiState.value?.certificateAlias)
        }

    @Test
    fun `signing out keeps the certificate of the same instance`() =
        runTest {
            val viewModel = viewModel()
            viewModel.openWith(protected.url)
            viewModel.onCertificateChosen("valid")
            viewModel.save()
            viewModel.awaitSheet { it == null }

            graph.sessionManager.logOut()
            viewModel.open()

            assertEquals("valid", viewModel.awaitSheet { it != null }?.certificateAlias)
        }
}
