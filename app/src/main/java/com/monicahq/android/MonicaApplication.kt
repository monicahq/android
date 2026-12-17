/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android

import android.app.Application
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.datastore.preferences.preferencesDataStore
import com.monicahq.android.account.AccountLogsRepository
import com.monicahq.android.account.ProfileRepository
import com.monicahq.android.auth.AuthStore
import com.monicahq.android.auth.KeystoreTokenCipher
import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SignInManager
import com.monicahq.android.auth.TokenEndpointClient
import com.monicahq.android.contact.AvatarRepository
import com.monicahq.android.contact.ContactChanges
import com.monicahq.android.contact.ContactFiles
import com.monicahq.android.contact.ContactRepository
import com.monicahq.android.contact.ContactTimelineRepository
import com.monicahq.android.contact.ContentPhotoSource
import com.monicahq.android.contact.PeopleRepository
import com.monicahq.android.contact.PhotoSource
import com.monicahq.android.contact.TemplateRepository
import com.monicahq.android.instance.CertificateChoice
import com.monicahq.android.instance.InstanceChecker
import com.monicahq.android.instance.InstanceRepository
import com.monicahq.android.knowledge.KnowledgeRepository
import com.monicahq.android.network.ClientCertificateKeyManager
import com.monicahq.android.network.HttpClients
import com.monicahq.android.network.KeyChainCertificates
import com.monicahq.android.offline.PhotoKind
import com.monicahq.android.offline.RoomOfflineCopy
import com.monicahq.android.search.SearchRepository
import com.monicahq.android.vault.VaultDashboardRepository
import com.monicahq.android.vault.VaultRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

private val Context.settings by preferencesDataStore(name = "settings")

/** Excluded from backups: the session never leaves the phone. */
private val Context.auth by preferencesDataStore(name = "auth")

/**
 * Creates the app's long-lived objects once. A plain container is enough while there are only a
 * few of them; Hilt comes when several screens share several dependencies.
 */
class MonicaApplication : Application() {
    /** Work that outlives any screen, such as reading the session at start. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val clientCertificates by lazy { KeyChainCertificates(this) }
    private val clientKeyManager by lazy { ClientCertificateKeyManager(clientCertificates) }
    private val httpClient by lazy { HttpClients.create(clientKeyManager) }
    private val tokenClient by lazy { TokenEndpointClient(httpClient) }
    private val authStore by lazy { AuthStore(auth, KeystoreTokenCipher()) }

    val instanceRepository: InstanceRepository by lazy { InstanceRepository(settings) }

    /** The client certificate chosen for the saved instance, presented by every connection to it (specs/025). */
    val certificateChoice: CertificateChoice by lazy { CertificateChoice(auth, clientKeyManager, httpClient) }

    /** Only debug builds may talk to an instance over plain http. */
    val instanceChecker: InstanceChecker by lazy {
        InstanceChecker(httpClient, appVersion = BuildConfig.VERSION_NAME, allowHttp = BuildConfig.DEBUG, certificates = clientCertificates)
    }

    /** Kept in `noBackupFilesDir`, which Android never backs up nor transfers to another phone. */
    private val offlineCopy by lazy {
        RoomOfflineCopy(
            context = this,
            directory = File(noBackupFilesDir, "offline"),
            cipher = KeystoreTokenCipher(KeystoreTokenCipher.OFFLINE_ALIAS),
            dispatcher = Dispatchers.IO,
            erasedWith = listOf(openedFilesDirectory),
        )
    }

    /** Files opened from a contact, handed to another app, and erased with the offline copy. */
    private val openedFilesDirectory by lazy { File(cacheDir, ContactFiles.FOLDER) }

    val sessionManager: SessionManager by lazy { SessionManager(authStore, tokenClient, httpClient, offlineCopy) }

    val vaultRepository: VaultRepository by lazy { VaultRepository(sessionManager, offlineCopy) }
    val avatarRepository: AvatarRepository by lazy { AvatarRepository(sessionManager, copy = offlineCopy.photos) }

    /** The signed-in person: the account button, the settings menu and Profile (specs/017). */
    val profileRepository: ProfileRepository by lazy { ProfileRepository(sessionManager, avatarRepository, copy = offlineCopy.account) }

    /** Pictures of image and avatar fields: fewer than faces since they are larger, in memory and in the copy. */
    val pictureRepository: AvatarRepository by lazy {
        AvatarRepository(sessionManager, maxEntries = PhotoKind.Picture.kept, copy = offlineCopy.photos, kind = PhotoKind.Picture)
    }
    val contactFiles: ContactFiles by lazy { ContactFiles(sessionManager, openedFilesDirectory, Dispatchers.IO) }
    val dashboardRepository: VaultDashboardRepository by lazy { VaultDashboardRepository(sessionManager, offlineCopy) }
    val peopleRepository: PeopleRepository by lazy { PeopleRepository(sessionManager, offlineCopy) }
    val searchRepository: SearchRepository by lazy { SearchRepository(sessionManager, offlineCopy) }

    /** Which vault's contacts were just changed from the app (specs/012-contact-favourite). */
    val contactChanges = ContactChanges()
    val contactRepository: ContactRepository by lazy {
        ContactRepository(sessionManager, offlineCopy, changes = contactChanges, avatars = avatarRepository)
    }
    val templateRepository: TemplateRepository by lazy { TemplateRepository(sessionManager) }
    val contactTimelineRepository: ContactTimelineRepository by lazy { ContactTimelineRepository(sessionManager, offlineCopy) }
    val accountLogsRepository: AccountLogsRepository by lazy { AccountLogsRepository(sessionManager, offlineCopy) }
    val knowledgeRepository: KnowledgeRepository by lazy { KnowledgeRepository(sessionManager, offlineCopy) }

    /** Photos picked or taken for a contact; the camera's lands with the opened files (specs/014). */
    val photoSource: PhotoSource by lazy { ContentPhotoSource(this, openedFilesDirectory, Dispatchers.IO) }

    val signInManager: SignInManager by lazy {
        SignInManager(authStore, instanceChecker, tokenClient, sessionManager, deviceName())
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            // The certificate comes first: renewing the session at start already needs it.
            certificateChoice.load(instanceRepository.url.first())
            sessionManager.load()
        }
    }

    /** The name the person gave the phone, so the web settings can tell their phones apart. */
    private fun deviceName(): String = Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME) ?: Build.MODEL
}
