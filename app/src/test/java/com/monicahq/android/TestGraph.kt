/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android

import com.monicahq.android.account.AccountLogsRepository
import com.monicahq.android.account.ProfileRepository
import com.monicahq.android.auth.AuthStore
import com.monicahq.android.auth.CompleteResult
import com.monicahq.android.auth.FakeTokenCipher
import com.monicahq.android.auth.REDIRECT_URI
import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SignInIntent
import com.monicahq.android.auth.SignInManager
import com.monicahq.android.auth.StartResult
import com.monicahq.android.auth.TokenEndpointClient
import com.monicahq.android.contact.AvatarRepository
import com.monicahq.android.contact.ContactChanges
import com.monicahq.android.contact.ContactRepository
import com.monicahq.android.contact.ContactTimelineRepository
import com.monicahq.android.contact.PeopleRepository
import com.monicahq.android.contact.TemplateRepository
import com.monicahq.android.instance.CertificateChoice
import com.monicahq.android.instance.FakePreferencesDataStore
import com.monicahq.android.instance.InstanceChecker
import com.monicahq.android.instance.InstanceRepository
import com.monicahq.android.knowledge.KnowledgeRepository
import com.monicahq.android.network.ClientCertificateKeyManager
import com.monicahq.android.network.FakeClientCertificates
import com.monicahq.android.network.HttpClients
import com.monicahq.android.offline.FakeOfflineCopy
import com.monicahq.android.search.SearchRepository
import com.monicahq.android.vault.VaultDashboardRepository
import com.monicahq.android.vault.VaultRepository
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals

/** The app's objects wired as in MonicaApplication, with fakes for storage and a clock tests move. */
class TestGraph(
    trustManager: javax.net.ssl.X509TrustManager? = null,
    clientCertificates: FakeClientCertificates = FakeClientCertificates(),
) {
    @Volatile
    var now = 1_700_000_000_000L

    val certificates = clientCertificates
    val keyManager = ClientCertificateKeyManager(certificates)
    val http = HttpClients.create(keyManager, trustManager)
    val authData = FakePreferencesDataStore()
    val certificateChoice = CertificateChoice(authData, keyManager, http)
    val store = AuthStore(authData, FakeTokenCipher())
    val tokenClient = TokenEndpointClient(http)
    val offlineCopy = FakeOfflineCopy()
    val sessionManager = SessionManager(store, tokenClient, http, offlineCopy, clock = { now })
    val checker = InstanceChecker(http, appVersion = "0.1.0", allowHttp = true, certificates = certificates)
    val signInManager = SignInManager(store, checker, tokenClient, sessionManager, deviceName = "Test phone", clock = { now })
    val instanceRepository = InstanceRepository(FakePreferencesDataStore())
    val vaultRepository = VaultRepository(sessionManager, offlineCopy, clock = { now })
    val avatarRepository = AvatarRepository(sessionManager, clock = { now }, copy = offlineCopy.photos)
    val profileRepository = ProfileRepository(sessionManager, avatarRepository, copy = offlineCopy.account, clock = { now })
    val dashboardRepository = VaultDashboardRepository(sessionManager, offlineCopy, clock = { now })
    val peopleRepository = PeopleRepository(sessionManager, offlineCopy, clock = { now })
    val searchRepository = SearchRepository(sessionManager, offlineCopy)
    val contactChanges = ContactChanges()
    val contactRepository =
        ContactRepository(sessionManager, offlineCopy, clock = { now }, changes = contactChanges, avatars = avatarRepository)
    val templateRepository = TemplateRepository(sessionManager)
    val contactTimelineRepository = ContactTimelineRepository(sessionManager, offlineCopy, clock = { now })
    val accountLogsRepository = AccountLogsRepository(sessionManager, offlineCopy, clock = { now })
    val knowledgeRepository = KnowledgeRepository(sessionManager, offlineCopy, clock = { now }, locale = { java.util.Locale.ENGLISH })

    /** Starts a sign-in on [monica] and returns the authorization address the browser would open. */
    suspend fun startSignIn(
        monica: FakeMonica,
        intent: SignInIntent = SignInIntent.LogIn,
    ): String {
        val start = signInManager.start(monica.url, intent)
        check(start is StartResult.OpenBrowser) { "sign-in did not start: $start" }
        return start.url
    }

    /** The address the browser would open the app with, for the sign-in that opened [authorizationUrl]. */
    fun callback(
        authorizationUrl: String,
        code: String = FakeMonica.CODE,
    ): String = "$REDIRECT_URI?code=$code&state=${authorizationUrl.toHttpUrl().queryParameter("state")}"

    /** Signs in on [monica] from start to end. */
    suspend fun signIn(monica: FakeMonica) {
        sessionManager.load()
        val url = startSignIn(monica)
        assertEquals(CompleteResult.SignedIn, signInManager.complete(callback(url)))
    }
}
