/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.FakeMonica
import com.monicahq.android.MainDispatcherRule
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.auth.SessionState
import com.monicahq.android.offline.Owner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ContactEditViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val store = ViewModelStore()
    private val photos = FakePhotoSource()

    @After
    fun tearDown() {
        store.clear()
        monica.close()
    }

    private var created = 0

    private fun viewModel(): ContactEditViewModel {
        val factory =
            viewModelFactory {
                initializer {
                    ContactEditViewModel("vault-1", "c1", graph.contactRepository, graph.templateRepository, graph.avatarRepository, photos)
                }
            }
        return ViewModelProvider.create(store, factory)["${created++}", ContactEditViewModel::class]
    }

    private suspend fun ContactEditViewModel.awaitState(predicate: (ContactEditUiState) -> Boolean): ContactEditUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    /** The contact and the template section answered. */
    private suspend fun ContactEditViewModel.awaitReady(): ContactEditUiState =
        awaitState { it.contact !is EditContactState.Loading && it.template != TemplateSection.Loading }

    private fun chandler(
        isMe: Boolean = false,
        isArchived: Boolean = false,
        isPartial: Boolean = false,
        hasAvatar: Boolean = false,
        nameWays: Int = 1,
    ) = ContactJson.contact(
        "c1",
        "Chandler Bing",
        firstName = "Chandler",
        lastName = "Bing",
        nickname = "Chan",
        isMe = isMe,
        isArchived = isArchived,
        isPartial = isPartial,
        hasAvatar = hasAvatar,
        structureVersionId = 11,
        nameWays = nameWays,
        templateName = "Family",
    )

    private suspend fun signedIn(contact: String = chandler()) {
        graph.signIn(monica)
        monica.addVaults("Personal")
        monica.contactPages["vault-1/c1"] = FakeMonica.ContactFixture(contact = contact)
        monica.templates += listOf(TemplateJson.template("t1", "Family", position = 1), TemplateJson.template("t2", "Work", position = 2))
        monica.templateVersions["t1"] = listOf(TemplateJson.version("11", 1))
        monica.templateVersions["t2"] = listOf(TemplateJson.version("21", 1))
        monica.requests.clear()
    }

    private val namePath = "/api/v1/vaults/vault-1/contacts/c1/name"

    /** Reads the contact once so the phone keeps a copy, then cuts the instance off. */
    private suspend fun offlineWithCopy() {
        signedIn()
        graph.contactRepository.part("vault-1", "c1", ContactPart.Contact)
        monica.close()
    }

    // Opening

    @Test
    fun `the screen opens on the contact as the instance has them, with the name parts`() =
        runTest {
            signedIn(chandler(nameWays = 2))

            val state = viewModel().awaitReady()

            val ready = state.contact as EditContactState.Ready
            assertEquals("Chandler Bing", ready.header.name)
            assertNull(ready.staleSince)
            assertEquals(ContactName(firstName = "Chandler", lastName = "Bing", nickname = "Chan"), state.name.fields)
            assertEquals(state.name.fields, state.name.baseline)
            assertTrue(ready.header.otherNameWays)
        }

    @Test
    fun `offline, the copy shows marked not up to date, and the template says it cannot reach the instance`() =
        runTest {
            offlineWithCopy()

            val state = viewModel().awaitReady()

            assertEquals(graph.now, state.staleSince)
            assertTrue(state.offline)
            assertEquals("Chandler", state.name.fields.firstName)
            assertTrue(state.template is TemplateSection.Failed)
        }

    @Test
    fun `a copy kept before name parts were read needs a connection for the name`() =
        runTest {
            signedIn()
            val signedIn = graph.sessionManager.state.value as SessionState.SignedIn
            graph.offlineCopy.contacts.replace(
                Owner(signedIn.instanceUrl, signedIn.user.id),
                "vault-1",
                "c1",
                ContactHeader("c1", "Chandler Bing"),
                graph.now,
            )
            monica.close()

            val state = viewModel().awaitReady()

            assertTrue(state.offline)
            assertTrue(state.name.needsConnection)
        }

    @Test
    fun `a contact gone from the instance is not found, and nothing kept shows the error with Try again`() =
        runTest {
            signedIn()
            monica.contactPages.remove("vault-1/c1")

            assertEquals(EditContactState.NotFound, viewModel().awaitState { it.contact != EditContactState.Loading }.contact)

            monica.contactPages["vault-1/c1"] = FakeMonica.ContactFixture(contact = chandler())
            monica.overrides["/api/v1/vaults/vault-1/contacts/c1"] = { FakeMonica.json("{}", 503) }
            val viewModel = viewModel()
            val failed = viewModel.awaitState { it.contact is EditContactState.Failed }
            assertEquals(EditContactState.Failed(AuthError.Unavailable), failed.contact)

            monica.overrides.clear()
            viewModel.tryAgain()
            assertTrue(viewModel.awaitReady().contact is EditContactState.Ready)
        }

    // The name (US1)

    @Test
    fun `saving sends only what changed, then says edited and closes`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()
            var whileSaving: ContactEditUiState? = null
            monica.overrides[namePath] = {
                whileSaving = viewModel.uiState.value
                FakeMonica.json("""{"data":${ContactJson.contact("c1", "Chandler Bingg", firstName = "Chandler", lastName = "Bingg")}}""")
            }

            viewModel.edit(NameField.LastName, "Bingg ")
            viewModel.edit(NameField.Nickname, "")
            viewModel.save()

            val state = viewModel.awaitState { it.closed }
            assertEquals(true, whileSaving?.name?.saving)
            assertEquals(
                """{"last_name":"Bingg","nickname":null}""",
                monica
                    .requestsTo(namePath)
                    .single()
                    .body
                    ?.utf8(),
            )
            assertTrue(state.edited)
            assertEquals("Chandler Bingg", state.header?.name)
            assertFalse(state.name.saving)
        }

    @Test
    fun `saving with nothing changed closes without asking the instance`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.edit(NameField.FirstName, "Chandler ")
            viewModel.save()

            val state = viewModel.awaitState { it.closed }
            assertFalse(state.edited)
            assertTrue(monica.requestsTo(namePath).isEmpty())
        }

    @Test
    fun `a refused name puts each message on its field and keeps the text`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()
            monica.overrides[namePath] = {
                FakeMonica.json("""{"message":"Invalid.","errors":{"first_name":["The first name is required."],"other":["x"]}}""", 422)
            }

            viewModel.edit(NameField.FirstName, "")
            viewModel.save()

            val state = viewModel.awaitState { it.name.fieldErrors.isNotEmpty() }
            assertEquals(mapOf(NameField.FirstName to "The first name is required."), state.name.fieldErrors)
            assertNull(state.name.message)
            assertEquals("", state.name.fields.firstName)
            assertFalse(state.closed)

            // Typing in the field takes its message away.
            viewModel.edit(NameField.FirstName, "C")
            assertTrue(
                viewModel.uiState.value.name.fieldErrors
                    .isEmpty(),
            )
        }

    @Test
    fun `a refusal tied to no field is said in the section`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()
            monica.overrides[namePath] = { FakeMonica.json("""{"message":"Not now."}""", 422) }

            viewModel.edit(NameField.FirstName, "Joey")
            viewModel.save()

            assertEquals(EditMessage.Refused("Not now."), viewModel.awaitState { it.name.message != null }.name.message)
        }

    @Test
    fun `offline, the text stays and the section says so`() =
        runTest {
            offlineWithCopy()
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.edit(NameField.FirstName, "Joey")
            viewModel.save()

            val state = viewModel.awaitState { it.name.message != null }
            assertTrue(state.name.message is EditMessage.Failed)
            assertEquals("Joey", state.name.fields.firstName)
            assertFalse(state.closed)
        }

    @Test
    fun `a second save while saving sends once`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()
            monica.overrides[namePath] = {
                viewModel.save()
                FakeMonica.json("""{"data":${chandler()}}""")
            }

            viewModel.edit(NameField.FirstName, "Joey")
            viewModel.save()

            viewModel.awaitState { it.closed }
            assertEquals(1, monica.requestsTo(namePath).size)
        }

    @Test
    fun `a missing contact while saving shows not found`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()
            monica.overrides[namePath] = { FakeMonica.json("{}", 404) }

            viewModel.edit(NameField.FirstName, "Joey")
            viewModel.save()

            assertEquals(EditContactState.NotFound, viewModel.awaitState { it.contact == EditContactState.NotFound }.contact)
        }

    @Test
    fun `back with changes asks first, Keep editing keeps them, Discard closes`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.back()
            assertTrue(viewModel.uiState.value.closed)

            val other = viewModel()
            other.awaitReady()
            other.edit(NameField.FirstName, "Joey")
            other.back()
            assertEquals(EditDialog.Discard, other.uiState.value.dialog)
            other.dismissDialog()
            assertEquals(EditDialog.None, other.uiState.value.dialog)
            assertEquals("Joey", other.uiState.value.name.fields.firstName)
            assertFalse(other.uiState.value.closed)
            other.back()
            other.discard()
            assertTrue(other.uiState.value.closed)
            assertTrue(monica.requestsTo(namePath).isEmpty())
        }

    // Deletion (US2)

    @Test
    fun `deleting asks, then sends once and names who was deleted`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.askDelete()
            assertEquals(EditDialog.Delete, viewModel.uiState.value.dialog)
            viewModel.dismissDialog()
            assertEquals(EditDialog.None, viewModel.uiState.value.dialog)

            viewModel.askDelete()
            viewModel.confirmDelete()
            viewModel.confirmDelete()

            val state = viewModel.awaitState { it.deleted != null }
            assertEquals("Chandler Bing", state.deleted)
            assertEquals(1, monica.requestsTo("/api/v1/vaults/vault-1/contacts/c1").count { it.method == "DELETE" })
        }

    @Test
    fun `the Me contact cannot be deleted, and a refusal shows the instance's words`() =
        runTest {
            signedIn(chandler(isMe = true))
            val viewModel = viewModel()
            val state = viewModel.awaitReady()

            assertEquals(Refusal.Me, state.deletionRefusal)
            viewModel.askDelete()
            assertEquals(EditDialog.None, viewModel.uiState.value.dialog)

            // The copy said otherwise: the instance refuses.
            viewModel.confirmDelete()
            val refused = viewModel.awaitState { it.deletion.message != null }
            assertEquals(EditMessage.Refused("The contact that represents you stays."), refused.deletion.message)
            assertNull(refused.deleted)
        }

    @Test
    fun `deleting offline says so and deletes nothing`() =
        runTest {
            offlineWithCopy()
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.confirmDelete()

            val state = viewModel.awaitState { it.deletion.message != null }
            assertTrue(state.deletion.message is EditMessage.Failed)
            assertNull(state.deleted)
        }

    // The photo (US3)

    @Test
    fun `a picked photo is sent, shown and said edited`() =
        runTest {
            signedIn()
            photos.photos["content://picked"] = PickedPhoto("image/png", byteArrayOf(4, 2))
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.photoPicked("content://picked")

            val state = viewModel.awaitState { it.photo.message != null }
            assertEquals(PhotoMessage.Saved, state.photo.message)
            assertEquals(PhotoWork.None, state.photo.working)
            assertTrue(state.edited)
            assertTrue(state.header?.avatarUrl != null)
            assertEquals(1, monica.requests.count { it.method == "POST" })
            viewModel.awaitState { it.photo.avatar != null }
        }

    @Test
    fun `no photo picked changes nothing`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.photoPicked(null)

            assertEquals(PhotoSection(), viewModel.uiState.value.photo)
        }

    @Test
    fun `a photo too big or of the wrong type is refused without a request`() =
        runTest {
            signedIn()
            photos.photos["content://big"] = PickedPhoto("image/jpeg", null)
            photos.photos["content://gif"] = PickedPhoto("image/gif", byteArrayOf(1))
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.photoPicked("content://big")
            assertEquals(PhotoMessage.TooBig, viewModel.awaitState { it.photo.message != null }.photo.message)
            viewModel.photoPicked("content://gif")
            assertEquals(PhotoMessage.WrongType, viewModel.awaitState { it.photo.message == PhotoMessage.WrongType }.photo.message)
            viewModel.photoPicked("content://unreadable")
            viewModel.awaitState { it.photo.working == PhotoWork.None && it.photo.message == PhotoMessage.WrongType }

            assertEquals(0, monica.requests.count { it.method == "POST" })
        }

    @Test
    fun `a taken photo is sent and its file deleted afterwards, and not taking one deletes it too`() =
        runTest {
            signedIn()
            photos.photos[photos.cameraUri()] = PickedPhoto("image/jpeg", byteArrayOf(7))
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.photoTaken(ok = true)

            viewModel.awaitState { it.photo.message == PhotoMessage.Saved }
            assertEquals(1, photos.deleted)
            viewModel.photoTaken(ok = false)
            assertEquals(2, photos.deleted)
            assertEquals(photos.cameraUri(), viewModel.cameraUri())
        }

    @Test
    fun `without a camera app the section says so`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.noCameraApp()

            assertEquals(PhotoMessage.NoCameraApp, viewModel.uiState.value.photo.message)
        }

    @Test
    fun `uploads off, a refusal and an unreachable instance are each said`() =
        runTest {
            signedIn()
            photos.photos["content://picked"] = PickedPhoto("image/png", byteArrayOf(1))
            val viewModel = viewModel()
            viewModel.awaitReady()
            val path = "/api/v1/vaults/vault-1/contacts/c1/avatar"

            monica.uploadsOff = true
            viewModel.photoPicked("content://picked")
            assertEquals(PhotoMessage.UploadsOff, viewModel.awaitState { it.photo.message != null }.photo.message)

            monica.overrides[path] = { FakeMonica.json("""{"message":"The storage is full."}""", 422) }
            viewModel.photoPicked("content://picked")
            assertEquals(
                PhotoMessage.Refused("The storage is full."),
                viewModel.awaitState { it.photo.message is PhotoMessage.Refused }.photo.message,
            )

            monica.overrides[path] = { FakeMonica.json("{}", 503) }
            viewModel.photoPicked("content://picked")
            assertEquals(
                PhotoMessage.Failed(AuthError.Unavailable),
                viewModel.awaitState { it.photo.message is PhotoMessage.Failed }.photo.message,
            )
            assertFalse(viewModel.uiState.value.edited)
        }

    @Test
    fun `removing the photo asks first, then draws the initials again`() =
        runTest {
            signedIn(chandler(hasAvatar = true))
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.askRemovePhoto()
            assertEquals(EditDialog.RemovePhoto, viewModel.uiState.value.dialog)
            viewModel.confirmRemovePhoto()

            val state = viewModel.awaitState { it.photo.message != null }
            assertEquals(PhotoMessage.Removed, state.photo.message)
            assertNull(state.header?.avatarUrl)
            assertNull(state.photo.avatar)
            assertTrue(state.edited)
            // Without a photo, there is nothing to remove.
            viewModel.askRemovePhoto()
            assertEquals(EditDialog.None, viewModel.uiState.value.dialog)
        }

    @Test
    fun `leaving the screen deletes the camera's file`() =
        runTest {
            signedIn()
            viewModel().awaitReady()

            store.clear()

            assertEquals(1, photos.deleted)
        }

    // Partial (US4)

    @Test
    fun `a full contact can be made partial after asking, and the section goes`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            val ready = viewModel.awaitReady()
            assertTrue(ready.partialShown)

            viewModel.askPartial()
            assertEquals(EditDialog.MakePartial, viewModel.uiState.value.dialog)
            viewModel.confirmPartial()

            val state = viewModel.awaitState { it.done != null }
            assertEquals(EditDone.Partial, state.done)
            assertFalse(state.partialShown)
            assertTrue(state.edited)
            viewModel.doneShown()
            assertNull(viewModel.uiState.value.done)
        }

    @Test
    fun `a partial contact has no section, the Me contact and an archived one are refused`() =
        runTest {
            signedIn(chandler(isPartial = true))
            assertFalse(viewModel().awaitReady().partialShown)

            monica.contactPages["vault-1/c1"] = FakeMonica.ContactFixture(contact = chandler(isMe = true))
            val me = viewModel()
            assertEquals(Refusal.Me, me.awaitReady().partialRefusal)
            me.askPartial()
            assertEquals(EditDialog.None, me.uiState.value.dialog)

            monica.contactPages["vault-1/c1"] = FakeMonica.ContactFixture(contact = chandler(isArchived = true))
            val archived = viewModel()
            assertEquals(Refusal.Archived, archived.awaitReady().partialRefusal)
            // The instance refuses too, in its own words.
            archived.confirmPartial()
            assertEquals(
                EditMessage.Refused("This contact stays full."),
                archived.awaitState { it.partial.message != null }.partial.message,
            )
        }

    @Test
    fun `the dialog says where to find a contact without relationships`() =
        runTest {
            signedIn()
            graph.contactRepository.part("vault-1", "c1", ContactPart.Relationships)

            assertTrue(viewModel().awaitReady().partial.noRelationship)
        }

    @Test
    fun `making partial offline says so`() =
        runTest {
            offlineWithCopy()
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.confirmPartial()

            assertTrue(viewModel.awaitState { it.partial.message != null }.partial.message is EditMessage.Failed)
        }

    // The template (US5)

    @Test
    fun `the template section lists the choices with the current one ticked`() =
        runTest {
            signedIn()

            val section = viewModel().awaitReady().template as TemplateSection.Ready

            assertEquals(listOf("t1", "t2"), section.choices.map { it.id })
            assertEquals("t1", section.current?.id)
        }

    @Test
    fun `nothing to move to hides the section, a failure shows Try again`() =
        runTest {
            signedIn()
            monica.templates.clear()
            monica.templates += TemplateJson.template("t1", "Family")

            val viewModel = viewModel()
            assertEquals(TemplateSection.Hidden, viewModel.awaitReady().template)

            monica.overrides["/api/v1/templates"] = { FakeMonica.json("{}", 503) }
            val failing = viewModel()
            assertEquals(TemplateSection.Failed(AuthError.Unavailable), failing.awaitReady().template)
        }

    @Test
    fun `choosing shows the preview, Cancel clears it, the current choice shows nothing`() =
        runTest {
            signedIn()
            monica.templatePreview =
                """{"is_change":true,"set_aside":[{"label":"Birthday","section":"Dates","count":1}],"brought_back":[],""" +
                """"reminders_stopped":[],"reminders_restarted":[],"hidden_count":2}"""
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.chooseTemplate("t2", "21")

            val section =
                viewModel
                    .awaitState {
                        (it.template as? TemplateSection.Ready)?.preview is PreviewState.Ready
                    }.template as TemplateSection.Ready
            assertEquals(TemplatePick("t2", "21"), section.chosen)
            val preview = section.preview as PreviewState.Ready
            assertEquals(listOf(PreviewGroupKind.SetAside), preview.groups.map { it.kind })
            assertEquals(2, preview.hiddenCount)
            assertEquals(
                "template=t2&structure_version_id=21",
                monica
                    .requestsTo("/api/v1/vaults/vault-1/contacts/c1/template-preview")
                    .single()
                    .url.query,
            )

            viewModel.cancelTemplate()
            assertEquals(null, (viewModel.uiState.value.template as TemplateSection.Ready).chosen)

            viewModel.chooseTemplate("t1", "11")
            assertEquals(PreviewState.None, (viewModel.uiState.value.template as TemplateSection.Ready).preview)
        }

    @Test
    fun `a refused preview says why and keeps Change template inactive`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/contacts/c1/template-preview"] = {
                FakeMonica.json("""{"message":"No.","errors":{"template":["This template is not active."]}}""", 422)
            }
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.chooseTemplate("t2", "21")
            val section = viewModel.awaitState { (it.template as? TemplateSection.Ready)?.preview is PreviewState.Refused }.template

            assertEquals(PreviewState.Refused("This template is not active."), (section as TemplateSection.Ready).preview)
            viewModel.changeTemplate()
            assertTrue(monica.requestsTo("/api/v1/vaults/vault-1/contacts/c1/template").isEmpty())
        }

    @Test
    fun `Change template applies it, reloads the section and says edited`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()
            viewModel.chooseTemplate("t2", "21")
            viewModel.awaitState { (it.template as? TemplateSection.Ready)?.preview is PreviewState.Ready }

            viewModel.changeTemplate()

            val state = viewModel.awaitState { it.done == EditDone.Template && (it.template as? TemplateSection.Ready)?.chosen == null }
            assertEquals("Work", state.header?.templateName)
            assertEquals("t2", (state.template as TemplateSection.Ready).current?.id)
            assertTrue(state.edited)
            assertEquals(
                """{"template":"t2","structure_version_id":21}""",
                monica
                    .requestsTo("/api/v1/vaults/vault-1/contacts/c1/template")
                    .single()
                    .body
                    ?.utf8(),
            )
        }

    @Test
    fun `a refused or unreachable change is said, the choice kept`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()
            viewModel.chooseTemplate("t2", "21")
            viewModel.awaitState { (it.template as? TemplateSection.Ready)?.preview is PreviewState.Ready }
            val path = "/api/v1/vaults/vault-1/contacts/c1/template"

            monica.overrides[path] = { FakeMonica.json("""{"message":"No.","errors":{"template":["Not now."]}}""", 422) }
            viewModel.changeTemplate()
            val refused =
                viewModel
                    .awaitState {
                        (it.template as? TemplateSection.Ready)?.message != null
                    }.template as TemplateSection.Ready
            assertEquals(EditMessage.Refused("Not now."), refused.message)
            assertEquals(TemplatePick("t2", "21"), refused.chosen)

            monica.overrides[path] = { FakeMonica.json("{}", 503) }
            viewModel.changeTemplate()
            val failed = viewModel.awaitState { (it.template as? TemplateSection.Ready)?.message is EditMessage.Failed }
            assertFalse(failed.edited)
        }

    @Test
    fun `Read more opens the consequences and Show less closes them`() =
        runTest {
            signedIn()
            val viewModel = viewModel()
            viewModel.awaitReady()

            viewModel.toggleConsequences()
            assertTrue((viewModel.uiState.value.template as TemplateSection.Ready).consequencesOpen)
            viewModel.toggleConsequences()
            assertFalse((viewModel.uiState.value.template as TemplateSection.Ready).consequencesOpen)
        }
}

/** Photos the test hands out by address, and how often the camera's file was deleted. */
class FakePhotoSource : PhotoSource {
    val photos = mutableMapOf<String, PickedPhoto>()
    var deleted = 0

    override suspend fun read(uri: String): PickedPhoto? = photos[uri]

    val files = mutableMapOf<String, ReadFile>()

    override suspend fun readFile(
        uri: String,
        limit: Long,
    ): ReadFile? = files[uri]?.let { if (it.size > limit) ReadFile(it.name, it.mediaType, it.size, null) else it }

    override fun cameraUri(): String = "content://camera.jpg"

    override fun deleteCamera() {
        deleted++
    }
}
