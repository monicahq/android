/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Says which vault's contacts were just changed from the app, so the screens kept behind the
 * contact's page (People, the vault dashboard) read them again (specs/012-contact-favourite, research R3).
 */
class ContactChanges {
    private val said = MutableSharedFlow<String>(extraBufferCapacity = BUFFER)

    /** Ids of vaults whose contacts changed. Nothing is replayed to a later listener. */
    val changes: SharedFlow<String> = said.asSharedFlow()

    fun changed(vaultId: String) {
        said.tryEmit(vaultId)
    }

    private companion object {
        const val BUFFER = 8
    }
}
