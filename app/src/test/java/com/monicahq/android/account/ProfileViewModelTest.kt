/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import androidx.lifecycle.viewModelScope
import com.monicahq.android.FakeMonica
import com.monicahq.android.MainDispatcherRule
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.auth.SessionState
import com.monicahq.android.auth.SignOutReason
import com.monicahq.android.contact.FakePhotoSource
import com.monicahq.android.contact.MAX_PHOTO_BYTES
import com.monicahq.android.contact.PickedPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProfileViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica().apply { profileEndpoints = true }
    private val graph = TestGraph()
    private val photos = FakePhotoSource()

    /** Every view model made, stopped after the test: a request still running must not outlive it. */
    private val made = mutableListOf<ProfileViewModel>()

    @After
    fun tearDown() {
        made.forEach { it.viewModelScope.cancel() }
        monica.close()
    }

    private suspend fun viewModel(signIn: Boolean = true): ProfileViewModel {
        if (signIn) graph.signIn(monica)
        return ProfileViewModel(graph.profileRepository, graph.avatarRepository, photos).also { made += it }
    }

    private suspend fun ProfileViewModel.until(test: (ProfileUiState) -> Boolean): ProfileUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(test) } }

    private suspend fun ProfileViewModel.ready(test: (ProfileUiState.Ready) -> Boolean = { true }): ProfileUiState.Ready =
        until { it is ProfileUiState.Ready && test(it) } as ProfileUiState.Ready

    // Loading and offline (US2, US6)

    @Test
    fun `the person shows once the instance answered, with what it offers`() =
        runTest {
            monica.person = monica.person.copy(firstName = "Janet")
            val viewModel = viewModel()

            val state = viewModel.ready()
            assertEquals("Janet", state.firstName)
            assertEquals("Doe", state.lastName)
            assertEquals("jane@example.com", state.email)
            assertEquals("JD", state.initials)
            assertTrue(state.features.available)
            assertNull(state.staleSince)
        }

    @Test
    fun `offline, the copy kept with the session shows, says so and takes no change`() =
        runTest {
            graph.signIn(monica)
            monica.close()
            val viewModel = viewModel(signIn = false)

            val state = viewModel.ready()
            assertEquals(graph.now, state.staleSince)
            assertEquals("Jane", state.firstName)
            viewModel.nameChanged(NameKey.First, "Janet")
            val edited = viewModel.ready { it.firstName == "Janet" }
            assertFalse(edited.canSaveName)
            assertFalse(edited.canChoosePhoto)
            assertFalse(edited.canSaveEmail)
            assertFalse(edited.canDeleteAccount)
        }

    @Test
    fun `without a dated copy, offline is a failure that can be tried again`() =
        runTest {
            graph.signIn(monica)
            graph.store.saveSession(checkNotNull(graph.store.session()).let { it.copy(user = it.user.copy(syncedAt = null)) })
            graph.sessionManager.load()
            val address = monica.url
            monica.close()
            val viewModel = viewModel(signIn = false)

            assertEquals(ProfileUiState.Failed(AuthError.Unreachable), viewModel.until { it is ProfileUiState.Failed })
            assertTrue(address.isNotEmpty())
        }

    @Test
    fun `an older instance takes the name only`() =
        runTest {
            monica.profileEndpoints = false
            val viewModel = viewModel()

            val state = viewModel.ready()
            assertFalse(state.features.available)
            assertFalse(state.canChoosePhoto)
            assertFalse(state.canDeleteAccount)
            viewModel.emailChanged("new@example.com")
            assertFalse(viewModel.ready { it.email == "new@example.com" }.canSaveEmail)
            viewModel.nameChanged(NameKey.Last, "Smith")
            assertTrue(viewModel.ready { it.lastName == "Smith" }.canSaveName)
        }

    // The names (US2)

    @Test
    fun `changed names are saved together and confirmed`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()
            viewModel.nameChanged(NameKey.First, "Janet ")
            viewModel.nameChanged(NameKey.Last, "Smith")

            viewModel.saveName()

            val state = viewModel.ready { it.message == ProfileMessage.NameSaved }
            assertEquals("Janet", state.firstName)
            assertEquals("Janet Smith", state.saved.name)
            assertEquals(Work.Idle, state.nameWork)
            assertFalse(state.canSaveName)
            viewModel.messageShown()
            assertNull(viewModel.ready().message)
        }

    @Test
    fun `nothing changed or a blank first name cannot be saved`() =
        runTest {
            val viewModel = viewModel()
            assertFalse(viewModel.ready().canSaveName)

            viewModel.nameChanged(NameKey.First, "  ")
            assertFalse(viewModel.ready { it.firstName == "  " }.canSaveName)
            viewModel.saveName()
            assertTrue(monica.requestsTo("/api/v1/me").none { it.method == "PUT" })
        }

    @Test
    fun `a refused name shows the instance's message under its field, keeping what was typed`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()
            val long = "J".repeat(256)
            viewModel.nameChanged(NameKey.First, long)

            viewModel.saveName()

            val state = viewModel.ready { it.nameErrors.isNotEmpty() }
            assertEquals("The first name may not be greater than 255 characters.", state.nameErrors[NameKey.First])
            assertEquals(long, state.firstName)
            viewModel.nameChanged(NameKey.First, "Jane")
            assertNull(viewModel.ready { it.firstName == "Jane" }.nameErrors[NameKey.First])
        }

    @Test
    fun `a name that cannot reach the instance keeps the drafts and says why`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()
            viewModel.nameChanged(NameKey.Last, "Smith")
            monica.overrides["/api/v1/me"] = { FakeMonica.json("{}", code = 500) }

            viewModel.saveName()

            val state = viewModel.ready { it.nameFailure != null }
            assertEquals(AuthError.ServerError, state.nameFailure)
            assertEquals("Smith", state.lastName)
        }

    // The photo (US3)

    @Test
    fun `a picked photo is checked, sent and shown`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()
            photos.photos["content://a"] = PickedPhoto("image/png", byteArrayOf(9, 9))

            viewModel.photoPicked("content://a")

            val state = viewModel.ready { it.message == ProfileMessage.PhotoSaved && it.photo != null }
            assertTrue(state.hasPhoto)
            assertEquals(PhotoWork.None, state.photoWork)
            // The photo shown is the one the instance serves back.
            assertTrue(state.photo?.bytes.contentEquals(monica.person.photo))
        }

    @Test
    fun `a photo too big, of another kind or unreadable is refused before sending`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()
            photos.photos["content://big"] = PickedPhoto("image/jpeg", null)
            photos.photos["content://gif"] = PickedPhoto("image/gif", byteArrayOf(1))

            viewModel.photoPicked("content://big")
            assertEquals(PhotoMessage.TooBig, viewModel.ready { it.photoMessage != null }.photoMessage)
            viewModel.photoPicked("content://gif")
            assertEquals(PhotoMessage.WrongType, viewModel.ready { it.photoMessage == PhotoMessage.WrongType }.photoMessage)
            viewModel.photoPicked("content://missing")
            assertEquals(PhotoMessage.Unreadable, viewModel.ready { it.photoMessage == PhotoMessage.Unreadable }.photoMessage)
            assertTrue(monica.requestsTo("/api/v1/me/photo").isEmpty())
            assertTrue(MAX_PHOTO_BYTES == 5 * 1024 * 1024)
        }

    @Test
    fun `without uploads, a photo cannot be chosen`() =
        runTest {
            monica.person = monica.person.copy(uploadsAvailable = false)
            val viewModel = viewModel()

            val state = viewModel.ready()
            assertFalse(state.canChoosePhoto)
            photos.photos["content://a"] = PickedPhoto("image/png", byteArrayOf(1))
            viewModel.photoPicked("content://a")
            assertTrue(monica.requestsTo("/api/v1/me/photo").isEmpty())
        }

    @Test
    fun `uploads switched off meanwhile are said as such`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()
            monica.person = monica.person.copy(uploadsAvailable = false)
            photos.photos["content://a"] = PickedPhoto("image/png", byteArrayOf(1))

            viewModel.photoPicked("content://a")

            assertEquals(PhotoMessage.UploadsOff, viewModel.ready { it.photoMessage != null }.photoMessage)
        }

    @Test
    fun `the photo is removed after asking, or kept when cancelled`() =
        runTest {
            monica.person = monica.person.copy(photo = byteArrayOf(1))
            val viewModel = viewModel()
            viewModel.ready { it.hasPhoto }

            viewModel.askRemovePhoto()
            assertEquals(ProfileDialog.RemovePhoto, viewModel.ready().dialog)
            viewModel.dismissDialog()
            assertEquals(ProfileDialog.None, viewModel.ready().dialog)
            assertTrue(monica.requestsTo("/api/v1/me/photo").isEmpty())

            viewModel.askRemovePhoto()
            viewModel.confirmRemovePhoto()

            val state = viewModel.ready { it.message == ProfileMessage.PhotoRemoved }
            assertFalse(state.hasPhoto)
            assertNull(state.photo)
        }

    // The email address (US4)

    @Test
    fun `a new address asks for the password, then waits for its confirmation`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()
            viewModel.emailChanged("new@example.com ")

            viewModel.saveEmail()
            assertEquals(ProfileDialog.EmailPassword, viewModel.ready().dialog)
            assertFalse(viewModel.ready().canConfirmPassword)
            viewModel.passwordChanged(FakeMonica.PASSWORD)
            viewModel.confirmEmail()

            val state = viewModel.ready { it.message == ProfileMessage.EmailSaved }
            assertEquals("new@example.com", state.email)
            assertFalse(state.saved.emailVerified)
            assertEquals(ProfileDialog.None, state.dialog)
            assertEquals("", state.password)
        }

    @Test
    fun `an unchanged address asks nothing`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()

            viewModel.saveEmail()

            assertEquals(ProfileDialog.None, viewModel.ready().dialog)
        }

    @Test
    fun `a wrong password stays in the dialog and is cleared`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()
            viewModel.emailChanged("new@example.com")
            viewModel.saveEmail()
            viewModel.passwordChanged("nope")

            viewModel.confirmEmail()

            val state = viewModel.ready { it.passwordError != null }
            assertEquals(FakeMonica.WRONG_PASSWORD, state.passwordError)
            assertEquals(ProfileDialog.EmailPassword, state.dialog)
            assertEquals("", state.password)
            assertEquals("jane@example.com", state.saved.email)
        }

    @Test
    fun `a taken address closes the dialog and shows under the field`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()
            viewModel.emailChanged(FakeMonica.TAKEN_EMAIL)
            viewModel.saveEmail()
            viewModel.passwordChanged(FakeMonica.PASSWORD)

            viewModel.confirmEmail()

            val state = viewModel.ready { it.emailError != null }
            assertEquals("The email has already been taken.", state.emailError)
            assertEquals(ProfileDialog.None, state.dialog)
            assertEquals("", state.password)
        }

    @Test
    fun `too many attempts are said in the dialog`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()
            monica.overrides["/api/v1/me/email"] = { FakeMonica.json("{}", code = 429) }
            viewModel.emailChanged("new@example.com")
            viewModel.saveEmail()
            viewModel.passwordChanged(FakeMonica.PASSWORD)

            viewModel.confirmEmail()

            assertEquals(AuthError.TooManyRequests, viewModel.ready { it.passwordFailure != null }.passwordFailure)
        }

    @Test
    fun `closing a dialog forgets the password typed`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()
            viewModel.emailChanged("new@example.com")
            viewModel.saveEmail()
            viewModel.passwordChanged("secret")
            viewModel.togglePasswordVisible()
            assertTrue(viewModel.ready().passwordVisible)

            viewModel.dismissDialog()

            val state = viewModel.ready()
            assertEquals("", state.password)
            assertFalse(state.passwordVisible)
            assertEquals(ProfileDialog.None, state.dialog)
        }

    @Test
    fun `an account without a password is sent to the web for the address and the deletion`() =
        runTest {
            monica.person = monica.person.copy(password = null)
            val viewModel = viewModel()
            viewModel.ready()
            viewModel.emailChanged("new@example.com")

            val state = viewModel.ready { it.email == "new@example.com" }
            assertTrue(state.needsWeb)
            assertFalse(state.canSaveEmail)
            assertFalse(state.canDeleteAccount)
            viewModel.saveEmail()
            viewModel.askDeleteAccount()
            assertEquals(ProfileDialog.None, viewModel.ready().dialog)
        }

    // The account (US5)

    @Test
    fun `the account is deleted with the password and the session ends`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()

            viewModel.askDeleteAccount()
            assertEquals(ProfileDialog.DeleteAccount, viewModel.ready().dialog)
            viewModel.confirmDeleteAccount()
            assertFalse(monica.accountDeleted)
            viewModel.passwordChanged(FakeMonica.PASSWORD)
            viewModel.confirmDeleteAccount()

            withContext(Dispatchers.Default) {
                withTimeout(5_000) { graph.sessionManager.state.first { it is SessionState.SignedOut } }
            }
            assertTrue(monica.accountDeleted)
            assertEquals(SessionState.SignedOut(SignOutReason.AccountDeleted), graph.sessionManager.state.value)
            assertEquals("", viewModel.ready().password)
        }

    @Test
    fun `a refused deletion stays in the dialog and keeps the account`() =
        runTest {
            val viewModel = viewModel()
            viewModel.ready()
            viewModel.askDeleteAccount()
            viewModel.passwordChanged("nope")

            viewModel.confirmDeleteAccount()

            val state = viewModel.ready { it.passwordError != null }
            assertEquals(FakeMonica.WRONG_PASSWORD, state.passwordError)
            assertEquals(ProfileDialog.DeleteAccount, state.dialog)
            assertFalse(state.deleting)
            assertFalse(monica.accountDeleted)
            viewModel.dismissDialog()
            assertEquals(ProfileDialog.None, viewModel.ready().dialog)
        }

    @Test
    fun `the deletion says a subscription stops when there is one`() =
        runTest {
            monica.person = monica.person.copy(hasSubscription = true)
            val viewModel = viewModel()

            assertTrue(viewModel.ready().features.hasSubscription)
        }

    @Test
    fun `the deletion cannot be confirmed while it is being sent`() =
        runTest {
            val viewModel = viewModel()
            assertNotNull(viewModel.ready())
            val sending = viewModel.ready().copy(dialog = ProfileDialog.DeleteAccount, password = "x", deleting = true)

            assertFalse(sending.canConfirmPassword)
        }
}
