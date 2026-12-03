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
import com.monicahq.android.vault.takeCharacters
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The "Add a reminder" sheet of a contact (specs/010-contact-reminder-add/data-model.md). Errors in
 * `String` are the instance's own words.
 */
data class NewReminderUiState(
    val open: Boolean = false,
    /** For "About {name}". */
    val contactName: String = "",
    val name: String = "",
    /** Null until a date is picked. */
    val startsOn: LocalDate? = null,
    val cadence: ReminderCadence = ReminderCadence.Once,
    /** The number of "Every [n] months", as typed. */
    val intervalText: String = "1",
    val time: LocalTime = NewReminder.DEFAULT_TIME,
    /** The instance's zone for the person, else the phone's, until the person picks one. */
    val timeZone: String = "UTC",
    /** The person picked [timeZone]: a late answer from the instance does not replace it. */
    val timeZoneChosen: Boolean = false,
    /** Today in [timeZone]: the calendar offers nothing earlier. */
    val firstSelectableDay: LocalDate = LocalDate.of(1970, 1, 1),
    /** Change / Done: the time and time zone controls show. */
    val timeOpen: Boolean = false,
    val saving: Boolean = false,
    val fieldErrors: Map<ReminderField, String> = emptyMap(),
    /** A refusal naming no field of the form. */
    val generalError: String? = null,
    val connectionError: AuthError? = null,
    /** The contact is gone: the contact screen says so. Cleared with [NewReminderViewModel.contactGoneShown]. */
    val contactGone: Boolean = false,
    /** The reminder exists. Cleared with [NewReminderViewModel.addedShown]. */
    val added: Boolean = false,
    /**
     * After a refusal, the first field it names, in the form's order: the focus moves there so its
     * message is read. Cleared with [NewReminderViewModel.focusMoved].
     */
    val focusField: ReminderField? = null,
) {
    val interval: Int? get() = parseInterval(intervalText)

    val canAdd: Boolean
        get() = name.isNotBlank() && startsOn != null && (cadence == ReminderCadence.Once || interval != null) && !saving

    /** The "Every [n] months" number is shown wrong: something was typed that is not 1 to 99. */
    val intervalInvalid: Boolean get() = cadence != ReminderCadence.Once && interval == null
}

/**
 * Adds a reminder about one contact, with the web form's fields. The instance decides what it
 * accepts, and its refusals show under the field they name. Every field is kept in [saved], so a
 * rotation or the process being stopped leaves the sheet as it was.
 */
class NewReminderViewModel(
    private val vaultId: String,
    private val contactId: String,
    private val repository: ContactRepository,
    private val saved: SavedStateHandle,
    private val clock: () -> Long = System::currentTimeMillis,
    private val systemZone: () -> String = { ZoneId.systemDefault().id },
) : ViewModel() {
    private val state = MutableStateFlow(restore())
    val uiState: StateFlow<NewReminderUiState> = state.asStateFlow()

    private var zoneLookup: Job? = null

    /** Add on the Reminders block: an empty form, 09:00 in the person's own zone. */
    fun open(contactName: String) {
        if (state.value.open) return
        val zone = systemZone()
        set { NewReminderUiState(open = true, contactName = contactName, timeZone = zone, firstSelectableDay = today(zone)) }
        zoneLookup =
            viewModelScope.launch {
                val own = repository.ownTimeZone() as? ApiResult.Success ?: return@launch
                set { if (it.open && !it.timeZoneChosen) it.copy(timeZone = own.value, firstSelectableDay = today(own.value)) else it }
            }
    }

    /** Cancel, back, the background or a swipe: nothing is sent, what was typed is dropped. Ignored while sending. */
    fun close() {
        if (state.value.saving) return
        zoneLookup?.cancel()
        set { NewReminderUiState(added = it.added, contactGone = it.contactGone) }
    }

    fun onNameChange(name: String) = edit(ReminderField.Name) { it.copy(name = name.takeCharacters(NewReminder.MAX_NAME_LENGTH)) }

    fun onDateChange(date: LocalDate) = edit(ReminderField.StartsOn) { it.copy(startsOn = date) }

    fun onCadenceChange(cadence: ReminderCadence) = edit(ReminderField.Interval) { it.copy(cadence = cadence) }

    /** At most three characters: nothing longer can be valid, and the field stays small. */
    fun onIntervalChange(text: String) = edit(ReminderField.Interval) { it.copy(intervalText = text.take(3)) }

    fun toggleTime() = set { it.copy(timeOpen = !it.timeOpen) }

    fun onTimeChange(time: LocalTime) = edit(ReminderField.Time) { it.copy(time = time) }

    fun onTimeZoneChange(zone: String) =
        edit(ReminderField.TimeZone) { it.copy(timeZone = zone, timeZoneChosen = true, firstSelectableDay = today(zone)) }

    /** Sends the reminder once: a second tap while it is sent does nothing. */
    fun add() {
        val form = state.value
        val startsOn = form.startsOn
        if (!form.canAdd || startsOn == null) return
        set { it.copy(saving = true, fieldErrors = emptyMap(), generalError = null, connectionError = null) }
        viewModelScope.launch {
            val reminder =
                NewReminder(
                    name = form.name,
                    startsOn = startsOn,
                    cadence = form.cadence,
                    interval = form.interval ?: 1,
                    time = form.time,
                    timeZone = form.timeZone,
                )
            val result = repository.addReminder(vaultId, contactId, reminder)
            set { it.after(result) }
        }
    }

    fun addedShown() = set { it.copy(added = false) }

    fun contactGoneShown() = set { it.copy(contactGone = false) }

    fun focusMoved() = set { it.copy(focusField = null) }

    private fun NewReminderUiState.after(result: ApiResult<Unit>): NewReminderUiState =
        when (result) {
            is ApiResult.Success -> {
                NewReminderUiState(added = true)
            }

            is ApiResult.Invalid -> {
                val named = result.fields.mapNotNull { (key, message) -> ReminderField.fromApi(key)?.let { it to message } }.toMap()
                val other =
                    result.fields
                        .filterKeys { ReminderField.fromApi(it) == null }
                        .values
                        .firstOrNull()
                copy(
                    saving = false,
                    fieldErrors = named,
                    // A refusal naming no field of the form is shown as the instance put it.
                    generalError = other ?: result.message.takeIf { named.isEmpty() },
                    // A refused time or zone is shown where it can be changed.
                    timeOpen = timeOpen || ReminderField.Time in named || ReminderField.TimeZone in named,
                    // ReminderField lists the fields in the form's order.
                    focusField = ReminderField.entries.firstOrNull { it in named },
                )
            }

            is ApiResult.Failed -> {
                copy(saving = false, connectionError = result.error)
            }

            ApiResult.NotFound -> {
                NewReminderUiState(contactGone = true)
            }

            // The app is leaving the signed-in screens.
            ApiResult.SessionEnded, ApiResult.Discarded -> {
                NewReminderUiState()
            }
        }

    /** Changes the form, clearing what the instance said about [field]. */
    private fun edit(
        field: ReminderField,
        change: (NewReminderUiState) -> NewReminderUiState,
    ) = set { if (it.saving) it else change(it).copy(fieldErrors = it.fieldErrors - field) }

    private fun set(change: (NewReminderUiState) -> NewReminderUiState) {
        state.update(change)
        save(state.value)
    }

    private fun today(zone: String): LocalDate = firstSelectableDay(zone, clock())

    private fun save(form: NewReminderUiState) {
        saved[OPEN] = form.open
        saved[CONTACT_NAME] = form.contactName
        saved[NAME] = form.name
        saved[STARTS_ON] = form.startsOn?.toEpochDay()
        saved[CADENCE] = form.cadence.name
        saved[INTERVAL] = form.intervalText
        saved[TIME] = form.time.toSecondOfDay()
        saved[ZONE] = form.timeZone
        saved[ZONE_CHOSEN] = form.timeZoneChosen
        saved[TIME_OPEN] = form.timeOpen
    }

    /** The sheet as it was before a rotation or the process being stopped. A request lost with it was not sent. */
    private fun restore(): NewReminderUiState {
        if (saved.get<Boolean>(OPEN) != true) return NewReminderUiState()
        val zone = saved.get<String>(ZONE) ?: systemZone()
        return NewReminderUiState(
            open = true,
            contactName = saved.get<String>(CONTACT_NAME).orEmpty(),
            name = saved.get<String>(NAME).orEmpty(),
            startsOn = saved.get<Long>(STARTS_ON)?.let(LocalDate::ofEpochDay),
            cadence = ReminderCadence.fromStored(saved.get<String>(CADENCE)),
            intervalText = saved.get<String>(INTERVAL) ?: "1",
            time = saved.get<Int>(TIME)?.let { LocalTime.ofSecondOfDay(it.toLong()) } ?: NewReminder.DEFAULT_TIME,
            timeZone = zone,
            timeZoneChosen = saved.get<Boolean>(ZONE_CHOSEN) == true,
            firstSelectableDay = today(zone),
            timeOpen = saved.get<Boolean>(TIME_OPEN) == true,
        )
    }

    companion object {
        private const val OPEN = "reminder.open"
        private const val CONTACT_NAME = "reminder.contactName"
        private const val NAME = "reminder.name"
        private const val STARTS_ON = "reminder.startsOn"
        private const val CADENCE = "reminder.cadence"
        private const val INTERVAL = "reminder.interval"
        private const val TIME = "reminder.time"
        private const val ZONE = "reminder.zone"
        private const val ZONE_CHOSEN = "reminder.zoneChosen"
        private const val TIME_OPEN = "reminder.timeOpen"

        fun factory(
            vaultId: String,
            contactId: String,
        ) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MonicaApplication
                NewReminderViewModel(vaultId, contactId, app.contactRepository, createSavedStateHandle())
            }
        }
    }
}
