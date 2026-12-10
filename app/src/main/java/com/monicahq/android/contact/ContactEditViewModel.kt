/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.MonicaApplication
import com.monicahq.android.auth.AuthError
import com.monicahq.android.network.ApiResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The edit screen of one contact: what the template does not decide about them, as on the web's
 * edit page (specs/014-contact-edit). Each section changes on its own; every write needs the
 * instance, and a section that could not reach it keeps what was typed and says so.
 */
class ContactEditViewModel(
    private val vaultId: String,
    private val contactId: String,
    private val contacts: ContactRepository,
    private val templates: TemplateRepository,
    private val avatars: AvatarRepository,
    private val photos: PhotoSource,
) : ViewModel() {
    private val state = MutableStateFlow(ContactEditUiState())
    val uiState: StateFlow<ContactEditUiState> = state.asStateFlow()

    private var loading: Job? = null

    init {
        load()
    }

    /** The screen, or its template list, failed: read everything again. */
    fun tryAgain() {
        loading?.cancel()
        state.update {
            it.copy(
                contact =
                    if (it.header ==
                        null
                    ) {
                        EditContactState.Loading
                    } else {
                        it.contact
                    },
                template = TemplateSection.Loading,
            )
        }
        load()
    }

    // The name (US1)

    fun edit(
        field: NameField,
        text: String,
    ) {
        state.update { it.copy(name = it.name.copy(fields = it.name.fields.with(field, text), fieldErrors = it.name.fieldErrors - field)) }
    }

    /** Sends the parts that changed; nothing changed closes the screen without asking the instance. */
    fun save() {
        val name = state.value.name
        if (name.saving || name.needsConnection) return
        val changes = name.changes
        if (changes.isEmpty()) return state.update { it.copy(closed = true) }
        state.update { it.copy(name = it.name.copy(saving = true, message = null, fieldErrors = emptyMap())) }
        viewModelScope.launch {
            val result = contacts.updateName(vaultId, contactId, changes)
            state.update {
                val saved = it.name.copy(saving = false)
                when (result) {
                    is ApiResult.Success -> {
                        val parts = result.value.nameParts ?: it.name.fields
                        it.copy(
                            contact = EditContactState.Ready(result.value),
                            name = NameSection(fields = parts, baseline = parts),
                            edited = true,
                            closed = true,
                        )
                    }

                    is ApiResult.Invalid -> {
                        val errors =
                            result.fields
                                .mapNotNull { (key, text) ->
                                    NameField.fromKey(key)?.let { field -> field to text }
                                }.toMap()
                        it.copy(
                            name =
                                saved.copy(
                                    fieldErrors = errors,
                                    message = if (errors.isEmpty()) EditMessage.Refused(result.message) else null,
                                ),
                        )
                    }

                    is ApiResult.Failed -> {
                        it.copy(name = saved.copy(message = EditMessage.Failed(result.error)))
                    }

                    ApiResult.NotFound -> {
                        it.copy(contact = EditContactState.NotFound, name = saved)
                    }

                    ApiResult.SessionEnded, ApiResult.Discarded -> {
                        it.copy(name = saved)
                    }
                }
            }
        }
    }

    /** Back, from the top bar, the phone or Cancel: changed name parts are not dropped without asking. */
    fun back() {
        state.update { if (it.name.changes.isNotEmpty()) it.copy(dialog = EditDialog.Discard) else it.copy(closed = true) }
    }

    fun discard() {
        state.update { it.copy(dialog = EditDialog.None, closed = true) }
    }

    fun dismissDialog() {
        state.update { it.copy(dialog = EditDialog.None) }
    }

    // Deletion (US2)

    fun askDelete() {
        state.update { if (it.header != null && it.deletionRefusal == null) it.copy(dialog = EditDialog.Delete) else it }
    }

    fun confirmDelete() {
        val current = state.value
        val header = current.header ?: return
        if (current.deletion.deleting) return
        state.update { it.copy(dialog = EditDialog.None, deletion = DeletionSection(deleting = true)) }
        viewModelScope.launch {
            val result = contacts.delete(vaultId, contactId)
            state.update {
                when (result) {
                    is ApiResult.Success -> it.copy(deletion = DeletionSection(), deleted = header.name)
                    is ApiResult.Invalid -> it.copy(deletion = DeletionSection(message = EditMessage.Refused(result.message)))
                    is ApiResult.Failed -> it.copy(deletion = DeletionSection(message = EditMessage.Failed(result.error)))
                    else -> it.copy(deletion = DeletionSection())
                }
            }
        }
    }

    // The photo (US3)

    /** Where the camera app writes the photo it takes. */
    fun cameraUri(): String = photos.cameraUri()

    /** The person picked a photo, or came back without one ([uri] null). */
    fun photoPicked(uri: String?) {
        uri ?: return
        upload(uri, afterwards = {})
    }

    /** The camera app came back, with a photo when [ok]. */
    fun photoTaken(ok: Boolean) {
        if (ok) upload(photos.cameraUri(), afterwards = photos::deleteCamera) else photos.deleteCamera()
    }

    fun noCameraApp() {
        photos.deleteCamera()
        state.update { it.copy(photo = it.photo.copy(message = PhotoMessage.NoCameraApp)) }
    }

    private fun upload(
        uri: String,
        afterwards: () -> Unit,
    ) {
        if (state.value.photo.working != PhotoWork.None) return afterwards()
        state.update { it.copy(photo = it.photo.copy(working = PhotoWork.Uploading, message = null)) }
        viewModelScope.launch {
            try {
                val picked = photos.read(uri)
                val check = picked?.let { checkPhoto(it) } ?: PhotoCheck.WrongType
                if (check !is PhotoCheck.Ok) {
                    val message = if (check == PhotoCheck.TooBig) PhotoMessage.TooBig else PhotoMessage.WrongType
                    return@launch state.update { it.copy(photo = it.photo.copy(working = PhotoWork.None, message = message)) }
                }
                when (val answer = contacts.putPhoto(vaultId, contactId, check.bytes, check.mediaType)) {
                    PhotoAnswer.UploadsOff -> photoDone(message = PhotoMessage.UploadsOff)
                    is PhotoAnswer.Done -> photoAnswered(answer.result, PhotoMessage.Saved)
                }
            } finally {
                afterwards()
            }
        }
    }

    fun askRemovePhoto() {
        state.update { if (it.header?.avatarUrl != null) it.copy(dialog = EditDialog.RemovePhoto) else it }
    }

    fun confirmRemovePhoto() {
        if (state.value.photo.working != PhotoWork.None) return
        state.update { it.copy(dialog = EditDialog.None, photo = it.photo.copy(working = PhotoWork.Removing, message = null)) }
        viewModelScope.launch { photoAnswered(contacts.removePhoto(vaultId, contactId), PhotoMessage.Removed) }
    }

    private fun photoAnswered(
        result: ApiResult<ContactHeader>,
        done: PhotoMessage,
    ) {
        when (result) {
            is ApiResult.Success -> {
                state.update {
                    it.copy(
                        contact = EditContactState.Ready(result.value),
                        photo = PhotoSection(message = done),
                        edited = true,
                    )
                }
                fetchFace(result.value)
            }

            is ApiResult.Invalid -> {
                photoDone(PhotoMessage.Refused(result.message))
            }

            is ApiResult.Failed -> {
                photoDone(PhotoMessage.Failed(result.error))
            }

            ApiResult.NotFound -> {
                state.update { it.copy(contact = EditContactState.NotFound, photo = it.photo.copy(working = PhotoWork.None)) }
            }

            ApiResult.SessionEnded, ApiResult.Discarded -> {
                photoDone(message = null)
            }
        }
    }

    private fun photoDone(message: PhotoMessage?) {
        state.update { it.copy(photo = it.photo.copy(working = PhotoWork.None, message = message)) }
    }

    private fun fetchFace(header: ContactHeader) {
        val url = header.avatarUrl ?: return
        viewModelScope.launch {
            val face = avatars.avatar(url)
            state.update { if (it.header?.avatarUrl == url) it.copy(photo = it.photo.copy(avatar = face)) else it }
        }
    }

    // Partial (US4)

    fun askPartial() {
        state.update { if (it.partialShown && it.partialRefusal == null) it.copy(dialog = EditDialog.MakePartial) else it }
    }

    fun confirmPartial() {
        if (state.value.partial.working) return
        state.update { it.copy(dialog = EditDialog.None, partial = it.partial.copy(working = true, message = null)) }
        viewModelScope.launch {
            val result = contacts.setPartial(vaultId, contactId)
            state.update {
                val idle = it.partial.copy(working = false)
                when (result) {
                    is ApiResult.Success -> {
                        it.copy(contact = EditContactState.Ready(result.value), partial = idle, edited = true, done = EditDone.Partial)
                    }

                    is ApiResult.Invalid -> {
                        it.copy(
                            partial =
                                idle.copy(
                                    message =
                                        EditMessage.Refused(result.fields["partial"] ?: result.message),
                                ),
                        )
                    }

                    is ApiResult.Failed -> {
                        it.copy(partial = idle.copy(message = EditMessage.Failed(result.error)))
                    }

                    ApiResult.NotFound -> {
                        it.copy(contact = EditContactState.NotFound, partial = idle)
                    }

                    ApiResult.SessionEnded, ApiResult.Discarded -> {
                        it.copy(partial = idle)
                    }
                }
            }
        }
    }

    // The template (US5)

    /** Shows what moving to [templateId] at [versionId] would do; the current choice clears it. */
    fun chooseTemplate(
        templateId: String,
        versionId: String,
    ) {
        val section = state.value.template as? TemplateSection.Ready ?: return
        if (section.changing) return
        val version =
            section.choices
                .firstOrNull { it.id == templateId }
                ?.versions
                ?.firstOrNull { it.id == versionId } ?: return
        if (version.isCurrent) return cancelTemplate()
        val pick = TemplatePick(templateId, versionId)
        updateTemplate { it.copy(chosen = pick, preview = PreviewState.Loading, message = null) }
        viewModelScope.launch {
            val result = contacts.previewTemplate(vaultId, contactId, templateId, versionId)
            val preview =
                when (result) {
                    is ApiResult.Success -> PreviewState.Ready(previewGroups(result.value), result.value.hiddenCount)
                    is ApiResult.Invalid -> PreviewState.Refused(result.fields["template"] ?: result.message)
                    is ApiResult.Failed -> PreviewState.Failed(result.error)
                    ApiResult.NotFound -> PreviewState.Failed(AuthError.ServerError)
                    ApiResult.SessionEnded, ApiResult.Discarded -> PreviewState.None
                }
            // A later choice replaced this one: its own preview comes.
            updateTemplate { if (it.chosen == pick) it.copy(preview = preview) else it }
        }
    }

    fun cancelTemplate() {
        updateTemplate { it.copy(chosen = null, preview = PreviewState.None, message = null) }
    }

    fun toggleConsequences() {
        updateTemplate { it.copy(consequencesOpen = !it.consequencesOpen) }
    }

    fun changeTemplate() {
        val section = state.value.template as? TemplateSection.Ready ?: return
        val pick = section.chosen ?: return
        if (section.changing || section.preview !is PreviewState.Ready) return
        updateTemplate { it.copy(changing = true, message = null) }
        viewModelScope.launch {
            when (val result = contacts.changeTemplate(vaultId, contactId, pick.templateId, pick.versionId)) {
                is ApiResult.Success -> {
                    state.update { it.copy(contact = EditContactState.Ready(result.value), edited = true, done = EditDone.Template) }
                    loadTemplates(result.value)
                }

                is ApiResult.Invalid -> {
                    updateTemplate { it.copy(changing = false, message = EditMessage.Refused(result.fields["template"] ?: result.message)) }
                }

                is ApiResult.Failed -> {
                    updateTemplate { it.copy(changing = false, message = EditMessage.Failed(result.error)) }
                }

                ApiResult.NotFound -> {
                    state.update { it.copy(contact = EditContactState.NotFound) }
                }

                ApiResult.SessionEnded, ApiResult.Discarded -> {
                    updateTemplate { it.copy(changing = false) }
                }
            }
        }
    }

    private fun updateTemplate(change: (TemplateSection.Ready) -> TemplateSection.Ready) {
        state.update { current -> (current.template as? TemplateSection.Ready)?.let { current.copy(template = change(it)) } ?: current }
    }

    /** The snackbar was shown. */
    fun doneShown() {
        state.update { it.copy(done = null) }
    }

    // Reading

    private fun load() {
        loading =
            viewModelScope.launch {
                val cached = contacts.cachedPart(vaultId, contactId, ContactPart.Contact)
                (cached?.value as? ContactHeader)?.let { header -> state.update { if (it.header == null) shown(it, header, null) else it } }
                (contacts.cachedPart(vaultId, contactId, ContactPart.Relationships)?.value as? ContactRelationships)?.let { links ->
                    state.update { it.copy(partial = it.partial.copy(noRelationship = links.total == 0)) }
                }
                when (val result = contacts.part(vaultId, contactId, ContactPart.Contact)) {
                    is ApiResult.Success -> {
                        val header = result.value as ContactHeader
                        state.update { shown(it, header, null) }
                        fetchFace(header)
                        loadTemplates(header)
                    }

                    ApiResult.NotFound -> {
                        state.update { it.copy(contact = EditContactState.NotFound) }
                    }

                    ApiResult.SessionEnded, ApiResult.Discarded -> {}

                    is ApiResult.Failed -> {
                        unreachable(result.error)
                    }

                    is ApiResult.Invalid -> {
                        unreachable(AuthError.ServerError)
                    }
                }
            }
    }

    /** No answer: the copy stays, marked as not up to date; without one, the error shows. */
    private suspend fun unreachable(error: AuthError) {
        val since = contacts.cachedPart(vaultId, contactId, ContactPart.Contact)?.syncedAt
        state.update {
            val header = it.header
            if (header != null && since != null) {
                shown(it, header, since).copy(template = TemplateSection.Failed(error))
            } else {
                it.copy(contact = EditContactState.Failed(error))
            }
        }
    }

    /**
     * Shows [header]. The name fields follow it while nothing was typed; once something was, they keep
     * it, and only the baseline moves.
     */
    private fun shown(
        current: ContactEditUiState,
        header: ContactHeader,
        staleSince: Long?,
    ): ContactEditUiState {
        val parts = header.nameParts
        val untouched = current.name.baseline == null || current.name.fields == current.name.baseline
        val name =
            when {
                parts == null -> current.name
                untouched -> current.name.copy(fields = parts, baseline = parts)
                else -> current.name.copy(baseline = parts)
            }
        return current.copy(contact = EditContactState.Ready(header, staleSince), name = name)
    }

    private suspend fun loadTemplates(header: ContactHeader) {
        val section =
            when (val result = templates.contactTemplates()) {
                is ApiResult.Success -> {
                    val choices = templateChoices(result.value, header.structureVersionId)
                    if (choices.isEmpty()) TemplateSection.Hidden else TemplateSection.Ready(choices)
                }

                is ApiResult.Failed -> {
                    TemplateSection.Failed(result.error)
                }

                is ApiResult.Invalid -> {
                    TemplateSection.Failed(AuthError.ServerError)
                }

                ApiResult.NotFound -> {
                    TemplateSection.Hidden
                }

                ApiResult.SessionEnded, ApiResult.Discarded -> {
                    return
                }
            }
        state.update { it.copy(template = section) }
    }

    override fun onCleared() {
        photos.deleteCamera()
    }

    companion object {
        fun factory(
            vaultId: String,
            contactId: String,
        ) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MonicaApplication
                ContactEditViewModel(
                    vaultId,
                    contactId,
                    app.contactRepository,
                    app.templateRepository,
                    app.avatarRepository,
                    app.photoSource,
                )
            }
        }
    }
}
