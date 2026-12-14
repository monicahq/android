/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.welcome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.MonicaApplication
import com.monicahq.android.auth.AuthError
import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SessionState
import com.monicahq.android.auth.SignInManager
import com.monicahq.android.instance.CertificateChoice
import com.monicahq.android.instance.CheckResult
import com.monicahq.android.instance.DEFAULT_INSTANCE_URL
import com.monicahq.android.instance.InstanceChecker
import com.monicahq.android.instance.InstanceRepository
import com.monicahq.android.instance.instanceHost
import com.monicahq.android.instance.normalizeInstanceUrl
import com.monicahq.android.instance.showsCertificateChoice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the instance sheet shows while it is open. [switchFrom] is set while the person confirms
 * leaving the instance they are signed in to, whose address it holds.
 */
data class InstanceSheetState(
    val draft: String,
    val isChecking: Boolean = false,
    val error: AuthError? = null,
    val switchFrom: String? = null,
    /** Counts failed checks, so the same error after a second attempt is still announced. */
    val failedAttempts: Int = 0,
    /** The system's name for the client certificate chosen for this address, or null for none (specs/025). */
    val certificateAlias: String? = null,
    /** False for the hosted service and for plain http, which never take a client certificate (specs/025, FR-001). */
    val showCertificate: Boolean = false,
)

/**
 * The instance sheet: an address is checked against the instance before it is saved, and leaving
 * the instance the person is signed in to signs them out first.
 */
class InstanceSheetViewModel(
    private val instanceRepository: InstanceRepository,
    private val checker: InstanceChecker,
    private val sessionManager: SessionManager,
    private val signInManager: SignInManager,
    private val certificate: CertificateChoice,
) : ViewModel() {
    private val sheet = MutableStateFlow<InstanceSheetState?>(null)

    /** Null while the sheet is closed. */
    val uiState: StateFlow<InstanceSheetState?> = sheet.asStateFlow()

    /** The address that passed the check, waiting for the person to confirm the switch. */
    private var checkedUrl: String? = null

    /** The certificate that passed the check along with [checkedUrl]. */
    private var checkedAlias: String? = null

    /** The address the alias in the sheet was chosen for: another address forgets it (specs/025, FR-009). */
    private var certificateInstance: String? = null

    fun open() {
        viewModelScope.launch {
            val saved = instanceRepository.url.first()
            val alias = certificate.alias(saved)
            certificateInstance = saved.takeIf { alias != null }
            sheet.value = InstanceSheetState(draft = saved, certificateAlias = alias, showCertificate = showsCertificateChoice(saved))
        }
    }

    fun onDraftChange(draft: String) {
        sheet.update { it?.takeUnless { it.isChecking }?.withDraft(draft) ?: it }
    }

    /** Puts the official instance in the field. Nothing is saved until [save]. */
    fun resetDraft() {
        sheet.update { it?.takeUnless { it.isChecking }?.withDraft(DEFAULT_INSTANCE_URL) ?: it }
    }

    /** The person picked [alias] in the system chooser, or null when they left it without picking. */
    fun onCertificateChosen(alias: String?) {
        if (alias == null) return
        sheet.update {
            if (it == null || it.isChecking || !it.showCertificate) {
                it
            } else {
                certificateInstance = normalizeInstanceUrl(it.draft, allowHttp = true)
                it.copy(certificateAlias = alias, error = null)
            }
        }
    }

    fun removeCertificate() {
        sheet.update { it?.takeUnless { it.isChecking }?.copy(certificateAlias = null, error = null) ?: it }
    }

    /**
     * The sheet for a new [draft]: the certificate row follows the address, and a certificate chosen for
     * another address is forgotten, so it is never presented to an instance it was not chosen for.
     */
    private fun InstanceSheetState.withDraft(draft: String): InstanceSheetState {
        val show = showsCertificateChoice(draft)
        val keep = show && certificateAlias != null && normalizeInstanceUrl(draft, allowHttp = true) == certificateInstance
        return copy(draft = draft, error = null, showCertificate = show, certificateAlias = certificateAlias.takeIf { keep })
    }

    fun dismiss() {
        sheet.value = null
    }

    /** Checks the draft, then saves it, or asks first when it signs the person out. */
    fun save() {
        val current = sheet.value?.takeUnless { it.isChecking || it.switchFrom != null } ?: return
        sheet.value = current.copy(isChecking = true, error = null)
        viewModelScope.launch {
            when (val result = checker.check(current.draft, current.certificateAlias)) {
                is CheckResult.Failed -> {
                    sheet.update { it?.copy(isChecking = false, error = result.error, failedAttempts = it.failedAttempts + 1) }
                }

                is CheckResult.Compatible -> {
                    // The person closed the sheet while the instance was being checked.
                    if (sheet.value == null) return@launch
                    val saved = instanceRepository.url.first()
                    val session = sessionManager.state.value
                    when {
                        result.url == saved -> {
                            // Same instance: only the certificate may change, and the session stays.
                            certificate.apply(result.url, current.certificateAlias)
                            sheet.value = null
                        }

                        session is SessionState.SignedIn -> {
                            checkedUrl = result.url
                            checkedAlias = current.certificateAlias
                            sheet.update { it?.copy(isChecking = false, switchFrom = instanceHost(session.instanceUrl)) }
                        }

                        else -> {
                            switchTo(result.url, current.certificateAlias)
                        }
                    }
                }
            }
        }
    }

    fun confirmSwitch() {
        val url = checkedUrl ?: return
        val alias = checkedAlias
        checkedUrl = null
        checkedAlias = null
        viewModelScope.launch {
            sessionManager.logOut()
            switchTo(url, alias)
        }
    }

    fun cancelSwitch() {
        checkedUrl = null
        checkedAlias = null
        sheet.update { it?.copy(switchFrom = null) }
    }

    /** A sign-in started on the previous instance must never complete on the new one. */
    private suspend fun switchTo(
        url: String,
        alias: String?,
    ) {
        signInManager.cancel()
        instanceRepository.setUrl(url)
        // Saved after the address: the choice of the previous instance is dropped with it (specs/025, FR-009).
        certificate.apply(url, alias)
        sheet.value = null
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MonicaApplication
                    InstanceSheetViewModel(
                        app.instanceRepository,
                        app.instanceChecker,
                        app.sessionManager,
                        app.signInManager,
                        app.certificateChoice,
                    )
                }
            }
    }
}
