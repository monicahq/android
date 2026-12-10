/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.MonicaApplication
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.auth.SessionState
import com.monicahq.android.network.ApiResult
import com.monicahq.android.vault.takeCharacters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** How often a reminder comes back, as the design offers it (specs/010-add-contact-reminder/data-model.md). */
enum class Repeat(
    /** The API's `cadence`. */
    val cadence: String,
    @param:StringRes val label: Int,
    /** The helper line under the time, a whole sentence per choice so it translates. */
    @param:StringRes val helper: Int,
) {
    Once("once", R.string.reminder_add_once, R.string.reminder_add_helper_once),
    Weekly("weekly", R.string.reminder_add_every_week, R.string.reminder_add_helper_weekly),
    Monthly("monthly", R.string.reminder_add_every_month, R.string.reminder_add_helper_monthly),
    Yearly("yearly", R.string.reminder_add_every_year, R.string.reminder_add_helper_yearly),
}

/** A reminder written by hand about one contact, as it is sent. */
data class NewReminder(
    val name: String,
    val startsOn: LocalDate,
    val repeat: Repeat,
    val time: LocalTime,
    /** Left out of the request when null: the instance then uses the person's own zone. */
    val timezone: String?,
)

/** The "Add a reminder" sheet. Errors in `String` are the instance's own words. */
data class AddReminderUiState(
    val open: Boolean = false,
    val contactName: String = "",
    val name: String = "",
    val date: LocalDate? = null,
    val repeat: Repeat = Repeat.Once,
    val time: LocalTime = DEFAULT_TIME,
    val timezone: String? = null,
    /** The first day the date picker offers. */
    val today: LocalDate = LocalDate.MIN,
    val saving: Boolean = false,
    val nameError: String? = null,
    val dateError: String? = null,
    val timeError: String? = null,
    /** A refusal about anything else, or naming no field (an archived contact). */
    val generalError: String? = null,
    val connectionError: AuthError? = null,
    /** The instance accepted it: the screen closes the sheet, then calls [AddReminderViewModel.addedShown]. */
    val added: Boolean = false,
) {
    val canAdd: Boolean get() = name.isNotBlank() && date != null && !saving

    /** The count shows as the name nears what the instance takes. */
    val nameCountShown: Boolean get() = name.codePointCount(0, name.length) >= COUNT_FROM

    val nameLength: Int get() = name.codePointCount(0, name.length)

    companion object {
        val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)
        const val MAX_NAME_LENGTH = 255
        private const val COUNT_FROM = 230
    }
}

/**
 * Adds a reminder about one contact, as the web's form does with the design's choices: a name, a
 * first date, how often it comes back and the hour. The instance decides what it accepts (research R6).
 */
class AddReminderViewModel(
    private val vaultId: String,
    private val contactId: String,
    private val repository: ContactRepository,
    private val timezone: () -> String?,
    private val today: () -> LocalDate,
) : ViewModel() {
    private val state = MutableStateFlow(AddReminderUiState())
    val uiState: StateFlow<AddReminderUiState> = state.asStateFlow()

    /** Opens an empty sheet about [contactName]. */
    fun open(contactName: String) {
        state.value = AddReminderUiState(open = true, contactName = contactName, timezone = timezone(), today = today())
    }

    fun onNameChange(name: String) {
        state.update {
            it.copy(name = name.takeCharacters(AddReminderUiState.MAX_NAME_LENGTH), nameError = null, generalError = null)
        }
    }

    fun onDateChange(date: LocalDate) {
        state.update { if (it.saving) it else it.copy(date = date, dateError = null, timeError = null, generalError = null) }
    }

    /** Ignored while saving: what is shown must stay what was sent. */
    fun onRepeatChange(repeat: Repeat) {
        state.update { if (it.saving) it else it.copy(repeat = repeat, timeError = null, generalError = null) }
    }

    fun onTimeChange(time: LocalTime) {
        state.update { if (it.saving) it else it.copy(time = time, timeError = null, generalError = null) }
    }

    fun add() {
        val form = state.value
        val date = form.date
        if (!form.canAdd || date == null) return
        state.update {
            it.copy(saving = true, nameError = null, dateError = null, timeError = null, generalError = null, connectionError = null)
        }
        viewModelScope.launch {
            val result =
                repository.addReminder(
                    vaultId,
                    contactId,
                    NewReminder(name = form.name.trim(), startsOn = date, repeat = form.repeat, time = form.time, timezone = form.timezone),
                )
            state.update { it.after(result) }
        }
    }

    private fun AddReminderUiState.after(result: ApiResult<Unit>): AddReminderUiState =
        when (result) {
            is ApiResult.Success -> {
                copy(saving = false, added = true)
            }

            is ApiResult.Invalid -> {
                val other =
                    result.fields
                        .filterKeys { it !in FORM_FIELDS }
                        .values
                        .firstOrNull()
                copy(
                    saving = false,
                    nameError = result.fields["name"],
                    dateError = result.fields["starts_on"],
                    timeError = result.fields["time"],
                    // A refusal naming no field of the form is shown as the instance put it.
                    generalError = other ?: result.message.takeIf { result.fields.isEmpty() },
                )
            }

            is ApiResult.Failed -> {
                copy(saving = false, connectionError = result.error)
            }

            // The contact or its vault went away meanwhile.
            ApiResult.NotFound -> {
                copy(saving = false, connectionError = AuthError.ServerError)
            }

            // The app is leaving the signed-in screens.
            ApiResult.SessionEnded, ApiResult.Discarded -> {
                copy(saving = false)
            }
        }

    /** Cancel, the scrim, a swipe or back: nothing is sent and nothing is kept. Not while sending. */
    fun close() {
        state.update { if (it.saving) it else AddReminderUiState() }
    }

    fun addedShown() {
        state.value = AddReminderUiState()
    }

    companion object {
        private val FORM_FIELDS = setOf("name", "starts_on", "time")

        fun factory(
            vaultId: String,
            contactId: String,
        ) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MonicaApplication
                AddReminderViewModel(
                    vaultId = vaultId,
                    contactId = contactId,
                    repository = app.contactRepository,
                    timezone = { (app.sessionManager.state.value as? SessionState.SignedIn)?.user?.timezone },
                    today = { LocalDate.now() },
                )
            }
        }
    }
}

/** The date picker works in UTC midnights: the calendar day it means, whatever the phone's zone (research R5). */
fun localDateFromPicker(utcMillis: Long): LocalDate = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

/** The date picker's day as UTC midnight milliseconds. */
fun pickerMillis(date: LocalDate): Long = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** A reminder cannot start before today, so the picker offers today and later. */
fun isSelectable(
    utcMillis: Long,
    today: LocalDate,
): Boolean = !localDateFromPicker(utcMillis).isBefore(today)
