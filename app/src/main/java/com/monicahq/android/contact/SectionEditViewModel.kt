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
import com.monicahq.android.network.ApiResult
import com.monicahq.android.network.SentFile
import com.monicahq.android.search.SearchRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** A list opened above the editor to fill one field. */
sealed interface Picker {
    val path: FieldPath

    /** The countries of an address, filtered by [query]; null while they are read. */
    data class Countries(
        override val path: FieldPath,
        val query: String = "",
        val countries: List<Country>? = null,
        val failed: Boolean = false,
    ) : Picker {
        /** What the list shows: the countries whose name holds [query], case and accents aside. */
        val shown: List<Country>
            get() {
                val all = countries.orEmpty()
                val wanted = fold(query.trim())
                return if (wanted.isEmpty()) all else all.filter { fold(it.name).contains(wanted) }
            }
    }

    /** What a relation may name, found by [query]. */
    data class Records(
        override val path: FieldPath,
        val target: RelationTarget,
        val query: String = "",
        val results: List<LinkedRecord> = emptyList(),
        val searching: Boolean = false,
        val failed: Boolean = false,
    ) : Picker
}

/** Row [row] (counted from 1) of the repeating field [fieldId] was just removed. */
data class RowRemoved(
    val fieldId: String,
    val row: Int,
)

/** The section editor (specs/016-contact-section-edit/data-model.md, "Screen state"). */
data class SectionEditUiState(
    val loading: Boolean = true,
    val draft: SectionDraft? = null,
    /** The section, or the contact, no longer exists. */
    val gone: Boolean = false,
    val errors: Map<FieldPath, CheckMessage> = emptyMap(),
    val message: SectionMessage? = null,
    /** Where focus goes, asked again each time [focusTick] grows. */
    val focus: FieldPath? = null,
    val focusTick: Int = 0,
    val saving: Boolean = false,
    val askDiscard: Boolean = false,
    val picker: Picker? = null,
    /** The row last removed, said aloud under its repeating field. */
    val rowRemoved: RowRemoved? = null,
    /** Something changed on the instance: the contact's page reads it again. */
    val edited: Boolean = false,
    val closed: Boolean = false,
)

/**
 * Edits one section of a contact's page. It opens at once on the pages already kept on the phone,
 * which the contact's screen has just read from the instance, and writes only through Save, sending
 * only what changed (research R4, R8). What is typed survives process death in [handle].
 */
class SectionEditViewModel(
    private val vaultId: String,
    private val contactId: String,
    private val sectionId: String,
    private val contacts: ContactRepository,
    private val search: SearchRepository,
    private val files: PhotoSource,
    private val handle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val state = MutableStateFlow(SectionEditUiState())
    val uiState: StateFlow<SectionEditUiState> = state.asStateFlow()

    private var countries: List<Country>? = null
    private var searching: Job? = null

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val pages = contacts.cachedPart(vaultId, contactId, ContactPart.Pages)?.value as? ContactPages
        val section = pages?.pages?.flatMap { it.sections }?.firstOrNull { it.id == sectionId }
        if (section == null) {
            state.update { it.copy(loading = false, gone = true) }
            return
        }
        val draft = sectionDraft(section)
        state.update { it.copy(loading = false, draft = draft.copy(values = restored(draft))) }
    }

    /** The values typed before the process was stopped, where they still fit the section. */
    private fun restored(draft: SectionDraft): Map<String, FieldDraft> {
        val saved = handle.get<String>(DRAFT_KEY) ?: return draft.values
        val typed = runCatching { json.decodeFromString(valuesSerializer, saved) }.getOrNull() ?: return draft.values
        return draft.values.mapValues { (id, value) -> typed[id]?.takeIf { it::class == value::class } ?: value }
    }

    // Typing

    private fun edit(
        path: FieldPath,
        change: (FieldDraft) -> FieldDraft,
    ) {
        state.update { ui ->
            val draft = ui.draft ?: return@update ui
            val next = draft.update(path, change)
            ui.copy(
                draft = next,
                errors = ui.errors - path,
                message = ui.message.takeUnless { it is SectionMessage.FieldsToReview && ui.errors.keys == setOf(path) },
            )
        }
        state.value.draft?.let { handle[DRAFT_KEY] = json.encodeToString(valuesSerializer, it.values) }
    }

    /** A text, a number or the text of a labelled email or phone. */
    fun setText(
        path: FieldPath,
        text: String,
    ) = edit(path) {
        when (it) {
            is FieldDraft.Text -> it.copy(text = text)
            is FieldDraft.Labelled -> it.copy(text = text)
            is FieldDraft.Number -> it.copy(text = text)
            else -> it
        }
    }

    fun setDuration(
        path: FieldPath,
        hours: String,
        minutes: String,
    ) = edit(path) { if (it is FieldDraft.Duration) FieldDraft.Duration(hours.digits(), minutes.digits()) else it }

    /** Yes, no, or unanswered (null). */
    fun setYesNo(
        path: FieldPath,
        answer: Boolean?,
    ) = edit(path) { if (it is FieldDraft.YesNo) FieldDraft.YesNo(answer) else it }

    /** The item of a single choice, or none. */
    fun pick(
        path: FieldPath,
        itemId: Long?,
    ) = edit(path) { if (it is FieldDraft.Choice) FieldDraft.Choice(itemId) else it }

    /** Ticks or unticks an item of a multiple choice. An item no longer offered can only be unticked. */
    fun toggle(
        path: FieldPath,
        itemId: Long,
    ) {
        val offered =
            state.value.draft
                ?.fieldAt(path)
                ?.offer
                ?.items
                ?.firstOrNull { it.id == itemId }
        edit(path) { draft ->
            if (draft !is FieldDraft.Choices) return@edit draft
            when {
                itemId in draft.itemIds -> draft.copy(itemIds = draft.itemIds - itemId)
                offered?.isActive == true -> draft.copy(itemIds = draft.itemIds + itemId)
                else -> draft
            }
        }
    }

    /** A wording typed beside a multiple choice: an offered item of that name is ticked, else it is added on save. */
    fun addNewChoice(
        path: FieldPath,
        wording: String,
    ) {
        val text = wording.trim()
        if (text.isEmpty()) return
        val match =
            state.value.draft
                ?.fieldAt(path)
                ?.offer
                ?.items
                ?.firstOrNull { it.isActive && it.label.equals(text, ignoreCase = true) }
        edit(path) { draft ->
            when {
                draft !is FieldDraft.Choices -> draft
                match != null -> draft.copy(itemIds = (draft.itemIds + match.id).distinct())
                draft.newChoices.any { it.equals(text, ignoreCase = true) } -> draft
                else -> draft.copy(newChoices = draft.newChoices + text)
            }
        }
    }

    fun removeNewChoice(
        path: FieldPath,
        wording: String,
    ) = edit(path) { if (it is FieldDraft.Choices) it.copy(newChoices = it.newChoices - wording) else it }

    /** The label beside an email, a phone or an address. */
    fun setLabel(
        path: FieldPath,
        labelId: Long?,
    ) = edit(path) {
        when (it) {
            is FieldDraft.Labelled -> it.copy(labelId = labelId)
            is FieldDraft.Address -> it.copy(labelId = labelId)
            else -> it
        }
    }

    /** The wording typed for the open label. */
    fun setWording(
        path: FieldPath,
        wording: String,
    ) = edit(path) {
        when (it) {
            is FieldDraft.Labelled -> it.copy(wording = wording)
            is FieldDraft.Address -> it.copy(wording = wording)
            else -> it
        }
    }

    fun setAddressPart(
        path: FieldPath,
        part: String,
        text: String,
    ) = edit(path) { if (it is FieldDraft.Address) it.copy(parts = it.parts + (part to text)) else it }

    /** A date picked, or cleared with null. */
    fun setDate(
        path: FieldPath,
        date: LocalDate?,
    ) = edit(path) { if (it is FieldDraft.Date) it.copy(date = date?.toString().orEmpty()) else it }

    fun setYearUnknown(
        path: FieldPath,
        unknown: Boolean,
    ) = edit(path) { if (it is FieldDraft.Date) it.copy(yearUnknown = unknown) else it }

    fun setReminderOn(
        path: FieldPath,
        on: Boolean,
    ) = edit(path) { if (it is FieldDraft.Date) it.copy(reminder = it.reminder.copy(on = on)) else it }

    /** How often the reminder rings: once, or every [interval] years. */
    fun setRepeat(
        path: FieldPath,
        cadence: String,
        interval: Int,
    ) = edit(path) { if (it is FieldDraft.Date) it.copy(reminder = it.reminder.copy(cadence = cadence, interval = interval)) else it }

    fun setReminderTime(
        path: FieldPath,
        time: LocalTime,
    ) = edit(path) {
        if (it is FieldDraft.Date) it.copy(reminder = it.reminder.copy(time = time.format(HOURS_MINUTES))) else it
    }

    // Rows (US3)

    /** Adds an empty row at the end, unless the field takes no more. */
    fun addRow(fieldId: String) {
        val draft = state.value.draft ?: return
        val field = draft.fieldAt(FieldPath(fieldId)) ?: return
        val rows = (draft.values[fieldId] as? FieldDraft.Rows)?.rows ?: return
        val max = field.offer?.maxRows
        if (max != null && rows.size >= max) return
        edit(FieldPath(fieldId)) { FieldDraft.Rows(rows + newRow(field)) }
        state.update {
            it.copy(
                rowRemoved = null,
                focus = FieldPath(fieldId, rows.size, rowFields(field).firstOrNull { f -> f.holdsValue }?.id),
                focusTick =
                    it.focusTick + 1,
            )
        }
    }

    /** Removes row [index]; the instance forgets it only when the section is saved. */
    fun removeRow(
        fieldId: String,
        index: Int,
    ) {
        val rows =
            state.value.draft
                ?.values
                ?.get(fieldId) as? FieldDraft.Rows ?: return
        if (index !in rows.rows.indices) return
        edit(FieldPath(fieldId)) { FieldDraft.Rows(rows.rows.filterIndexed { i, _ -> i != index }) }
        // Messages of the rows after it would point at the wrong row. Focus goes back to the field,
        // since the row's Remove button is gone with it.
        state.update { ui ->
            ui.copy(
                errors = ui.errors.filterKeys { it.fieldId != fieldId || it.row == null },
                rowRemoved = RowRemoved(fieldId, index + 1),
                focus = FieldPath(fieldId),
                focusTick = ui.focusTick + 1,
            )
        }
    }

    // Relations (US4)

    fun openRecords(path: FieldPath) {
        val target =
            state.value.draft
                ?.fieldAt(path)
                ?.offer
                ?.relation ?: return
        state.update { it.copy(picker = Picker.Records(path, target)) }
    }

    /** Searches what the relation may name; two characters at least, as the instance asks. */
    fun searchRecords(query: String) {
        val picker = state.value.picker as? Picker.Records ?: return
        state.update { it.copy(picker = picker.copy(query = query, searching = query.trim().length >= 2, failed = false)) }
        searching?.cancel()
        if (query.trim().length < 2) {
            state.update { ui -> ui.copy(picker = (ui.picker as? Picker.Records)?.copy(results = emptyList())) }
            return
        }
        searching =
            viewModelScope.launch {
                delay(SEARCH_PAUSE_MILLIS)
                val result = search.findForField(vaultId, query, picker.target)
                state.update { ui ->
                    val shown = ui.picker as? Picker.Records ?: return@update ui
                    ui.copy(
                        picker =
                            when (result) {
                                is ApiResult.Success -> shown.copy(results = result.value.filter { it.id != contactId }, searching = false)
                                else -> shown.copy(searching = false, failed = true)
                            },
                    )
                }
            }
    }

    fun pickRecord(record: LinkedRecord) {
        val path = state.value.picker?.path ?: return
        edit(path) { if (it is FieldDraft.Relation) FieldDraft.Relation(record) else it }
        closePicker()
    }

    fun clearRelation(path: FieldPath) = edit(path) { if (it is FieldDraft.Relation) FieldDraft.Relation(null) else it }

    // Countries (US2)

    fun openCountries(path: FieldPath) {
        state.update { it.copy(picker = Picker.Countries(path, countries = countries)) }
        if (countries == null) loadCountries()
    }

    fun retryCountries() {
        state.update { ui -> ui.copy(picker = (ui.picker as? Picker.Countries)?.copy(failed = false)) }
        loadCountries()
    }

    private fun loadCountries() {
        viewModelScope.launch {
            val result = contacts.countries()
            if (result is ApiResult.Success) countries = result.value
            state.update { ui ->
                val picker = ui.picker as? Picker.Countries ?: return@update ui
                ui.copy(picker = picker.copy(countries = countries, failed = result !is ApiResult.Success))
            }
        }
    }

    fun filterCountries(query: String) {
        state.update { ui -> ui.copy(picker = (ui.picker as? Picker.Countries)?.copy(query = query)) }
    }

    /** A country of the list, or none (null). */
    fun pickCountry(country: Country?) {
        val path = state.value.picker?.path ?: return
        edit(path) { if (it is FieldDraft.Address) it.copy(countryCode = country?.code.orEmpty(), countryName = "") else it }
        closePicker()
    }

    fun closePicker() {
        searching?.cancel()
        state.update { it.copy(picker = null) }
    }

    // Files (US4)

    /** A file or photo picked for [fieldId]; checked at once, read again on save. */
    fun filePicked(
        fieldId: String,
        uri: String?,
    ) {
        if (uri == null) return
        val path = FieldPath(fieldId)
        val offer =
            state.value.draft
                ?.fieldAt(path)
                ?.offer
        viewModelScope.launch {
            val read = files.readFile(uri, offer?.maxFileSize ?: Long.MAX_VALUE)
            if (read == null) {
                state.update { it.copy(errors = it.errors + (path to CheckMessage.Unreadable)) }
                return@launch
            }
            val picked = PickedFile(uri, read.name, read.mediaType, read.size)
            edit(path) { if (it is FieldDraft.File) it.copy(picked = picked) else it }
            checkFile(offer, picked)?.let { problem -> state.update { it.copy(errors = it.errors + (path to problem)) } }
        }
    }

    /** Takes the stored file, or the one just picked, away. */
    fun removeFile(fieldId: String) =
        edit(FieldPath(fieldId)) {
            when {
                it !is FieldDraft.File -> it
                it.picked != null -> it.copy(picked = null)
                else -> it.copy(kept = null)
            }
        }

    /** The stored file, removed by mistake, back. */
    fun keepFile(fieldId: String) {
        val stored =
            state.value.draft
                ?.baseline
                ?.get(fieldId) as? FieldDraft.File ?: return
        edit(FieldPath(fieldId)) { if (it is FieldDraft.File) it.copy(kept = stored.kept, picked = null) else it }
    }

    // Closing and saving

    /** Close or system back: with changes, asks first. */
    fun close() {
        val ui = state.value
        when {
            ui.saving -> Unit
            ui.draft?.isChanged == true -> state.update { it.copy(askDiscard = true) }
            else -> state.update { it.copy(closed = true) }
        }
    }

    fun keepEditing() = state.update { it.copy(askDiscard = false) }

    fun discard() {
        handle.remove<String>(DRAFT_KEY)
        state.update { it.copy(askDiscard = false, closed = true) }
    }

    /** The section is gone: the contact's page reads them again. */
    fun goneSeen() = state.update { it.copy(edited = true, closed = true) }

    fun save() {
        val ui = state.value
        val draft = ui.draft ?: return
        if (ui.saving) return
        val problems = checkDraft(draft) + ui.errors.filterValues { it == CheckMessage.Unreadable }
        if (problems.isNotEmpty()) {
            refuse(draft, problems, SectionMessage.FieldsToReview)
            return
        }
        val changes = draft.changes()
        if (changes.isEmpty) {
            state.update { it.copy(closed = true) }
            return
        }
        state.update { it.copy(saving = true, message = null) }
        viewModelScope.launch {
            val sent = readFiles(draft, changes) ?: return@launch
            val result = contacts.saveSection(vaultId, contactId, sectionId, changes, sent)
            when (result) {
                is ApiResult.Success -> {
                    handle.remove<String>(DRAFT_KEY)
                    state.update { it.copy(saving = false, edited = true, closed = true) }
                }

                is ApiResult.Invalid -> {
                    val refused = refusedBy(result, draft)
                    refuse(draft, refused.fields, refused.section?.let { SectionMessage.Instance(it) })
                }

                ApiResult.NotFound -> {
                    state.update { it.copy(saving = false, gone = true) }
                }

                is ApiResult.Failed -> {
                    state.update { it.copy(saving = false, message = SectionMessage.NotReached(result.error)) }
                }

                ApiResult.SessionEnded, ApiResult.Discarded -> {
                    state.update { it.copy(saving = false) }
                }
            }
        }
    }

    /** The picked files' bytes by form key, or null when one cannot be read any more (it is then marked). */
    private suspend fun readFiles(
        draft: SectionDraft,
        changes: SectionChanges,
    ): Map<String, SentFile>? {
        val sent = mutableMapOf<String, SentFile>()
        val problems = mutableMapOf<FieldPath, CheckMessage>()
        for ((key, picked) in changes.files) {
            val fieldId = key.removePrefix("fields[").removeSuffix("]")
            val offer = draft.fieldAt(FieldPath(fieldId))?.offer
            val max = offer?.maxFileSize ?: Long.MAX_VALUE
            val read = files.readFile(picked.uri, max)
            val bytes = read?.bytes
            when {
                read == null -> problems[FieldPath(fieldId)] = CheckMessage.Unreadable
                bytes == null -> problems[FieldPath(fieldId)] = CheckMessage.FileTooLarge(max)
                else -> sent[key] = SentFile(bytes, picked.mediaType, picked.name)
            }
        }
        if (problems.isEmpty()) return sent
        refuse(draft, problems, SectionMessage.FieldsToReview)
        return null
    }

    private fun refuse(
        draft: SectionDraft,
        problems: Map<FieldPath, CheckMessage>,
        message: SectionMessage?,
    ) {
        state.update {
            it.copy(
                saving = false,
                errors = problems,
                message = message,
                focus = firstInOrder(draft, problems.keys),
                focusTick = it.focusTick + 1,
            )
        }
    }

    companion object {
        private const val DRAFT_KEY = "section_draft"
        private const val SEARCH_PAUSE_MILLIS = 300L
        private val HOURS_MINUTES: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        private val json = Json { ignoreUnknownKeys = true }
        private val valuesSerializer = MapSerializer(String.serializer(), FieldDraft.serializer())

        fun factory(
            vaultId: String,
            contactId: String,
            sectionId: String,
        ) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MonicaApplication
                SectionEditViewModel(
                    vaultId,
                    contactId,
                    sectionId,
                    app.contactRepository,
                    app.searchRepository,
                    app.photoSource,
                    createSavedStateHandle(),
                )
            }
        }
    }
}

private fun String.digits(): String = filter { it.isDigit() }.take(MAX_DIGITS)

private const val MAX_DIGITS = 6

/** [text] lower case, without accents, to compare country names as people type them. */
private fun fold(text: String): String =
    java.text.Normalizer
        .normalize(text.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
