/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import com.monicahq.android.auth.SignedInUser
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of what Profile lets the person do (data-model.md `ProfileUiState`, "Validation"). */
class ProfileTest {
    private val user = SignedInUser(id = "7", name = "Jane Doe", email = "jane@example.com", firstName = "Jane", lastName = "Doe")

    private val ready =
        ProfileUiState.Ready(
            initials = "JD",
            saved = user,
            firstName = "Jane",
            lastName = "Doe",
            email = "jane@example.com",
            features = ProfileFeatures(available = true, uploads = true, hasPassword = true, hasSubscription = false),
        )

    @Test
    fun `names are saved only when changed, with a first name, online and idle`() {
        assertFalse(ready.canSaveName)
        assertTrue(ready.copy(lastName = "Smith").canSaveName)
        assertFalse(ready.copy(firstName = " ").canSaveName)
        assertFalse(ready.copy(lastName = "Smith", nameWork = Work.Sending).canSaveName)
        assertFalse(ready.copy(lastName = "Smith", staleSince = 1L).canSaveName)
    }

    @Test
    fun `the photo can be chosen only when the instance takes files and nothing is sent`() {
        assertTrue(ready.canChoosePhoto)
        assertFalse(ready.copy(features = ready.features.copy(uploads = false)).canChoosePhoto)
        assertFalse(ready.copy(photoWork = PhotoWork.Uploading).canChoosePhoto)
        assertFalse(ready.copy(features = ProfileFeatures.none).canChoosePhoto)
        assertFalse(ready.canRemovePhoto)
        assertTrue(ready.copy(hasPhoto = true).canRemovePhoto)
    }

    @Test
    fun `a new address needs a change, a password on the account and the endpoint`() {
        assertFalse(ready.canSaveEmail)
        assertFalse(ready.copy(email = " jane@example.com ").canSaveEmail)
        assertTrue(ready.copy(email = "new@example.com").canSaveEmail)
        val noPassword = ready.copy(email = "new@example.com", features = ready.features.copy(hasPassword = false))
        assertFalse(noPassword.canSaveEmail)
        assertTrue(noPassword.needsWeb)
        assertFalse(noPassword.canDeleteAccount)
    }

    @Test
    fun `a password dialog confirms only with a password and nothing under way`() {
        assertFalse(ready.canConfirmPassword)
        assertTrue(ready.copy(password = "x").canConfirmPassword)
        assertFalse(ready.copy(password = "x", deleting = true).canConfirmPassword)
        assertFalse(ready.copy(password = "x", emailWork = Work.Sending).canConfirmPassword)
    }
}
