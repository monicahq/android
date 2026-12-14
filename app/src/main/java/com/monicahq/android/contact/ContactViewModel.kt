/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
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

/** What the contact page shows (specs/009-contact-page/data-model.md, "UI state"). */
data class ContactUiState(
    val header: HeaderState = HeaderState.Loading,
    /** Every part but the header, each on its own. */
    val parts: Map<ContactPart, PartState> = LISTED_PARTS.associateWith { PartState.Loading },
    /** The key of the tab chosen: [ContactTab.OVERVIEW], a page id or [ContactTab.RELATIONSHIPS]. */
    val savedTab: String = ContactTab.OVERVIEW,
    val reminderFilter: ReminderFilter = ReminderFilter.All,
    /** The contact's photo, once fetched. */
    val avatar: Avatar? = null,
    /** Said once, then cleared with [ContactViewModel.messageShown]. */
    val message: ContactMessage? = null,
    /** Pictures of image and avatar fields, by content address, once fetched; memory only. */
    val pictures: Map<String, Avatar> = emptyMap(),
    /** The content address of the picture shown full screen, or null. */
    val openedPicture: String? = null,
    /** The id of the file being downloaded to be opened, or null. */
    val openingFile: String? = null,
    /** A file ready to hand to another app, once; cleared with [ContactViewModel.fileHandled]. */
    val fileToOpen: FileResult.Saved? = null,
    /** The favourite mark is being changed on the instance: the star waits and ignores taps. */
    val savingFavourite: Boolean = false,
) {
    /**
     * Something on screen is the copy kept on the phone and the instance could not be reached: when
     * the oldest of those copies was received. Null when everything shown is the latest answer.
     */
    val staleSince: Long?
        get() =
            (
                listOfNotNull((header as? HeaderState.Loaded)?.staleSince) +
                    parts.values.mapNotNull { (it as? PartState.Loaded)?.staleSince }
            ).minOrNull()

    val pages: ContactPages? get() = loaded(ContactPart.Pages)

    /**
     * The sections of the template tabs can be edited: their pages were read from the instance during
     * this visit, not shown from the copy (specs/016-contact-section-edit, research R10).
     */
    val canEditSections: Boolean
        get() = (parts[ContactPart.Pages] as? PartState.Loaded)?.let { it.staleSince == null } == true

    val relationships: ContactRelationships? get() = loaded(ContactPart.Relationships)

    val reminders: ContactReminders? get() = loaded(ContactPart.Reminders)

    val tabs: List<ContactTab> get() = tabs(pages, relationships?.total)

    /** The tab on screen: the one chosen while it exists, else Overview. */
    val selectedTab: ContactTab get() = selectedTab(savedTab, tabs)

    val reach: Reach get() = reachableBy(pages)

    val quickActions: List<QuickAction> get() = quickActions(reach)

    /** The file of the picture shown full screen, found again on the pages. */
    val openedPictureFile: FieldFile?
        get() =
            openedPicture?.let { url ->
                pages?.pages.orEmpty().firstNotNullOfOrNull { page -> pictureFiles(page).firstOrNull { it.contentUrl == url } }
            }

    fun part(part: ContactPart): PartState = parts[part] ?: PartState.Loading

    private inline fun <reified T : ContactPartContent> loaded(part: ContactPart): T? = (parts[part] as? PartState.Loaded)?.content as? T

    companion object {
        /** The parts below the header, each loaded and kept on its own. The whole timeline has its own screen. */
        val LISTED_PARTS =
            listOf(ContactPart.Pages, ContactPart.Reminders, ContactPart.Relationships, ContactPart.Groups, ContactPart.Timeline)
    }
}

sealed interface HeaderState {
    data object Loading : HeaderState

    data class Loaded(
        val header: ContactHeader,
        /** Shown from the copy because the instance could not be reached: since when. */
        val staleSince: Long? = null,
    ) : HeaderState

    /** Deleted, moved out of the vault, or never there. */
    data object NotFound : HeaderState

    /** No copy to show: the whole screen says the error, with Try again. */
    data class Failed(
        val error: AuthError,
    ) : HeaderState
}

sealed interface PartState {
    data object Loading : PartState

    data class Loaded(
        val content: ContactPartContent,
        /** Shown from the copy because the instance could not be reached: since when. */
        val staleSince: Long? = null,
    ) : PartState

    /** No copy to show: the block or tab says the error, with Try again. */
    data class Failed(
        val error: AuthError,
    ) : PartState

    /** Groups switched off on the instance: the block is left out. */
    data object Unavailable : PartState
}

sealed interface ContactMessage {
    /** No app on the phone can make a call, write a message or an email. */
    data class NoAppFor(
        val action: QuickAction,
    ) : ContactMessage

    /** A reminder about the contact was accepted by the instance. */
    data object ReminderAdded : ContactMessage

    /** No app on the phone can open a field's link, address or file. */
    data object NoAppForField : ContactMessage

    /** A file could not be fetched from the instance. */
    data object FileUnavailable : ContactMessage

    /** A file or picture asked for without a connection. */
    data object NotAvailableOffline : ContactMessage

    /** The instance now has the contact as a favourite. */
    data object FavouriteAdded : ContactMessage

    /** The instance no longer has the contact as a favourite. */
    data object FavouriteRemoved : ContactMessage

    /** The favourite mark could not be changed: the instance could not be reached, or failed. */
    data class FavouriteFailed(
        val error: AuthError,
    ) : ContactMessage

    /** The instance refused to change the favourite mark, in its own words. */
    data class FavouriteRefused(
        val message: String,
    ) : ContactMessage
}

/**
 * One contact's page: the header and five parts, each loaded on its own so one failing leaves the
 * others (FR-013). The copy kept on the phone shows at once, then the instance's answer.
 */
class ContactViewModel(
    private val vaultId: String,
    private val contactId: String,
    private val contacts: ContactRepository,
    private val avatars: AvatarRepository,
    private val saved: SavedStateHandle,
    private val pictureRepository: AvatarRepository = avatars,
    private val files: ContactFiles? = null,
) : ViewModel() {
    private val state =
        MutableStateFlow(
            ContactUiState(
                savedTab = saved.get<String>(TAB_KEY) ?: ContactTab.OVERVIEW,
                reminderFilter = ReminderFilter.fromStored(saved.get<String>(FILTER_KEY)),
                openedPicture = saved.get<String>(PICTURE_KEY),
            ),
        )
    val uiState: StateFlow<ContactUiState> = state.asStateFlow()

    private var loading: Job? = null

    private val photos = PhotoFetcher(avatars, viewModelScope) { _, avatar -> state.update { it.copy(avatar = avatar) } }

    private val pictures =
        PhotoFetcher(
            pictureRepository,
            viewModelScope,
        ) { url, picture -> state.update { it.copy(pictures = it.pictures + (url to picture)) } }

    init {
        load()
    }

    /** The whole screen failed: start again. */
    fun tryAgain() {
        loading?.cancel()
        state.update {
            it.copy(header = HeaderState.Loading, parts = ContactUiState.LISTED_PARTS.associateWith { PartState.Loading })
        }
        load()
    }

    /** One block or tab failed: ask for it again, the others stay. */
    fun retry(part: ContactPart) {
        if (part == ContactPart.Contact) return tryAgain()
        setPart(part, PartState.Loading)
        viewModelScope.launch { loadPart(part) }
    }

    fun selectTab(key: String) {
        saved[TAB_KEY] = key
        state.update { it.copy(savedTab = key) }
        fetchPictures()
    }

    /** Shows the picture at [contentUrl] full screen. */
    fun openPicture(contentUrl: String) {
        saved[PICTURE_KEY] = contentUrl
        state.update { it.copy(openedPicture = contentUrl) }
    }

    fun closePicture() {
        saved[PICTURE_KEY] = null
        state.update { it.copy(openedPicture = null) }
    }

    /** Downloads [file] so the screen can hand it to another app; one at a time. */
    fun openFile(file: FieldFile) {
        val files = files ?: return
        if (state.value.openingFile != null) return
        state.update { it.copy(openingFile = file.id) }
        viewModelScope.launch {
            val result = files.download(file)
            state.update {
                when (result) {
                    is FileResult.Saved -> it.copy(openingFile = null, fileToOpen = result)
                    FileResult.Offline -> it.copy(openingFile = null, message = ContactMessage.NotAvailableOffline)
                    FileResult.Failed -> it.copy(openingFile = null, message = ContactMessage.FileUnavailable)
                }
            }
        }
    }

    /** The screen handed the file to another app, or tried to. */
    fun fileHandled() {
        state.update { it.copy(fileToOpen = null) }
    }

    /** The phone has no app for a field's link, address or file: say so once. */
    fun noAppForField() {
        state.update { it.copy(message = ContactMessage.NoAppForField) }
    }

    /** Fetches the pictures of the template page on screen, if it is one. */
    private fun fetchPictures() {
        val page = (state.value.selectedTab as? ContactTab.Page)?.page ?: return
        pictures.fetch(picturesOf(page), state.value.pictures.keys)
    }

    /** Fetches the photos of the people the relationships name, each address once. */
    private fun fetchRelatedPhotos() {
        val links = state.value.relationships?.links ?: return
        pictures.fetch(links.mapNotNull { it.other.avatarUrl }, state.value.pictures.keys)
    }

    fun selectReminderFilter(filter: ReminderFilter) {
        saved[FILTER_KEY] = filter.stored
        state.update { it.copy(reminderFilter = filter) }
    }

    /** The phone has no app for [action]: say so once. */
    fun noAppFor(action: QuickAction) {
        state.update { it.copy(message = ContactMessage.NoAppFor(action)) }
    }

    /**
     * A reminder was added from the sheet: read the reminders again from the instance, keeping the
     * list on screen until the answer replaces it (specs/010-add-contact-reminder, research R2).
     */
    fun reminderAdded() {
        state.update { it.copy(message = ContactMessage.ReminderAdded) }
        viewModelScope.launch { loadPart(ContactPart.Reminders) }
    }

    /**
     * The star was tapped: ask the instance for the opposite of the mark shown. The star changes only
     * to what the instance answers (specs/012-contact-favourite/data-model.md, "Events and transitions").
     */
    fun toggleFavourite() {
        val current = state.value
        val shown = (current.header as? HeaderState.Loaded)?.header ?: return
        if (current.savingFavourite) return
        state.update { it.copy(savingFavourite = true) }
        viewModelScope.launch {
            val result = contacts.setFavourite(vaultId, contactId, !shown.isFavourite)
            state.update {
                when (result) {
                    is ApiResult.Success -> {
                        val header = result.value
                        it.copy(
                            header = HeaderState.Loaded(header),
                            savingFavourite = false,
                            message = if (header.isFavourite) ContactMessage.FavouriteAdded else ContactMessage.FavouriteRemoved,
                        )
                    }

                    is ApiResult.Failed -> {
                        it.copy(savingFavourite = false, message = ContactMessage.FavouriteFailed(result.error))
                    }

                    is ApiResult.Invalid -> {
                        it.copy(savingFavourite = false, message = ContactMessage.FavouriteRefused(result.message))
                    }

                    ApiResult.NotFound -> {
                        it.copy(header = HeaderState.NotFound, savingFavourite = false)
                    }

                    // The app is leaving the signed-in screens.
                    ApiResult.SessionEnded, ApiResult.Discarded -> {
                        it.copy(savingFavourite = false)
                    }
                }
            }
        }
    }

    /**
     * The contact was changed from their edit screen: read the header and every part again, keeping
     * what is on screen until the answers replace it (specs/014-contact-edit, research R8).
     */
    fun edited() {
        viewModelScope.launch {
            launch { loadHeader() }
            ContactUiState.LISTED_PARTS.forEach { part -> launch { loadPart(part) } }
        }
    }

    fun messageShown() {
        state.update { it.copy(message = null) }
    }

    private fun load() {
        loading =
            viewModelScope.launch {
                launch { loadHeader() }
                ContactUiState.LISTED_PARTS.forEach { part -> launch { loadPart(part) } }
            }
    }

    private suspend fun loadHeader() {
        if (state.value.header == HeaderState.Loading) {
            (contacts.cachedPart(vaultId, contactId, ContactPart.Contact)?.value as? ContactHeader)?.let { cached ->
                state.update { if (it.header == HeaderState.Loading) it.copy(header = HeaderState.Loaded(cached)) else it }
            }
        }
        val error =
            when (val result = contacts.part(vaultId, contactId, ContactPart.Contact)) {
                is ApiResult.Success -> {
                    val header = result.value as ContactHeader
                    state.update { it.copy(header = HeaderState.Loaded(header)) }
                    header.avatarUrl?.let { photos.fetch(listOf(it), emptySet()) }
                    return
                }

                ApiResult.NotFound -> {
                    state.update { it.copy(header = HeaderState.NotFound) }
                    return
                }

                // The app is leaving the signed-in screens.
                ApiResult.SessionEnded, ApiResult.Discarded -> {
                    return
                }

                is ApiResult.Failed -> {
                    result.error
                }

                is ApiResult.Invalid -> {
                    AuthError.ServerError
                }
            }
        val shown = state.value.header
        val since = contacts.cachedPart(vaultId, contactId, ContactPart.Contact)?.syncedAt
        // A header on screen stays, marked as not up to date; without one, the error shows.
        val next = if (shown is HeaderState.Loaded && since != null) shown.copy(staleSince = since) else HeaderState.Failed(error)
        state.update { it.copy(header = next) }
    }

    private suspend fun loadPart(part: ContactPart) {
        if (state.value.part(part) == PartState.Loading) {
            contacts.cachedPart(vaultId, contactId, part)?.let { cached ->
                updatePart(part) { if (it == PartState.Loading) PartState.Loaded(cached.value) else it }
            }
        }
        val error =
            when (val result = contacts.part(vaultId, contactId, part)) {
                is ApiResult.Success -> {
                    setPart(part, PartState.Loaded(result.value))
                    return
                }

                ApiResult.NotFound if part == ContactPart.Groups -> {
                    setPart(part, PartState.Unavailable)
                    return
                }

                // The contact is gone (the header says so); the app is leaving the signed-in screens.
                ApiResult.NotFound, ApiResult.SessionEnded, ApiResult.Discarded -> {
                    return
                }

                is ApiResult.Failed -> {
                    result.error
                }

                is ApiResult.Invalid -> {
                    AuthError.ServerError
                }
            }
        val cached = contacts.cachedPart(vaultId, contactId, part)
        setPart(part, if (cached != null) PartState.Loaded(cached.value, staleSince = cached.syncedAt) else PartState.Failed(error))
    }

    private fun setPart(
        part: ContactPart,
        value: PartState,
    ) = updatePart(part) { value }

    private fun updatePart(
        part: ContactPart,
        change: (PartState) -> PartState,
    ) {
        state.update { it.copy(parts = it.parts + (part to change(it.part(part)))) }
        if (part == ContactPart.Pages) fetchPictures()
        if (part == ContactPart.Relationships) fetchRelatedPhotos()
    }

    companion object {
        private const val TAB_KEY = "tab"
        private const val FILTER_KEY = "reminderFilter"
        private const val PICTURE_KEY = "picture"

        fun factory(
            vaultId: String,
            contactId: String,
        ) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MonicaApplication
                ContactViewModel(
                    vaultId,
                    contactId,
                    app.contactRepository,
                    app.avatarRepository,
                    createSavedStateHandle(),
                    pictureRepository = app.pictureRepository,
                    files = app.contactFiles,
                )
            }
        }
    }
}
