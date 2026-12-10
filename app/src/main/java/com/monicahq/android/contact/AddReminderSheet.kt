/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import android.content.res.Configuration
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.ui.theme.colours
import com.monicahq.android.vault.VaultColour
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** What the sheet can ask for. */
data class AddReminderActions(
    val onNameChange: (String) -> Unit = {},
    val onDateChange: (LocalDate) -> Unit = {},
    val onRepeatChange: (Repeat) -> Unit = {},
    val onTimeChange: (LocalTime) -> Unit = {},
    val onAdd: () -> Unit = {},
    val onClose: () -> Unit = {},
)

/**
 * "Add a reminder", over the contact's page: the design's Android frame as a Material modal bottom
 * sheet, with the platform's date and time pickers (specs/010-add-contact-reminder, research R4).
 * Stateless: only whether a picker is open lives here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddReminderSheet(
    state: AddReminderUiState,
    actions: AddReminderActions,
) {
    val saving by rememberUpdatedState(state.saving)
    // A request in flight is never left behind: the sheet stays until the instance answers.
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            // Opens fully: no half-open state for a short form.
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            confirmValueChange = { it != SheetValue.Hidden || !saving },
        )
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = { if (!saving) actions.onClose() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        AddReminderContent(state, actions, onPickDate = { pickingDate = true }, onPickTime = { pickingTime = true })
    }
    if (pickingDate) {
        ReminderDatePicker(state, onDate = actions.onDateChange, onDone = { pickingDate = false })
    }
    if (pickingTime) {
        ReminderTimePicker(state.time, onTime = actions.onTimeChange, onDone = { pickingTime = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddReminderContent(
    state: AddReminderUiState,
    actions: AddReminderActions,
    onPickDate: () -> Unit,
    onPickTime: () -> Unit,
    /** False in previews, where nothing can take focus. */
    focusOnOpen: Boolean = true,
) {
    val title = stringResource(R.string.contact_add_reminder)
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (focusOnOpen) {
            // The sheet's window must be attached and laid out before the field can take focus.
            withFrameNanos {}
            nameFocus.requestFocus()
        }
    }
    // A refusal of the name moves focus back to it, so TalkBack reads the instance's words.
    LaunchedEffect(state.nameError) {
        if (state.nameError != null) {
            withFrameNanos {}
            nameFocus.requestFocus()
        }
    }
    // The design's hairline is too faint for a field (3:1 needed); the focused label is text.
    val fieldColors =
        OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            focusedLabelColor = MaterialTheme.colorScheme.onSurface,
            focusedBorderColor = MaterialTheme.colorScheme.onSurface,
        )
    // Scrolls so that nothing is cut with the largest font or the keyboard open.
    Column(
        modifier =
            Modifier
                .semantics { paneTitle = title }
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SheetTitle(title, state.contactName)
        NameField(state, actions.onNameChange, fieldColors, Modifier.focusRequester(nameFocus))
        DateAndRepeat(state, actions.onRepeatChange, onPickDate, fieldColors)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NotificationTime(state, onPickTime)
        val problem = state.generalError ?: state.connectionError?.let { stringResource(it.message) }
        Column {
            // Always in the tree, so TalkBack announces the error when its text appears.
            LiveError(problem, MaterialTheme.typography.bodyMedium, Modifier.padding(bottom = if (problem != null) 16.dp else 0.dp))
            Buttons(state, actions)
        }
    }
}

@Composable
private fun SheetTitle(
    title: String,
    contactName: String,
) {
    val colours = VaultColour.Amber.colours()
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colours.tint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_reminder),
                contentDescription = null,
                tint = colours.initial,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Text(
                stringResource(R.string.reminder_add_about, contactName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** An error that TalkBack announces as it appears: the node stays, only its text changes. */
@Composable
private fun LiveError(
    text: String?,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        if (text != null) Text(text = text, style = style, color = MaterialTheme.colorScheme.error)
    }
}

/** A field's label, with "required" after it as the design writes it. */
@Composable
private fun RequiredLabel(label: String) {
    Text("$label (${stringResource(R.string.reminder_add_required)})")
}

@Composable
private fun NameField(
    state: AddReminderUiState,
    onNameChange: (String) -> Unit,
    colors: androidx.compose.material3.TextFieldColors,
    modifier: Modifier,
) {
    val error = state.nameError
    OutlinedTextField(
        value = state.name,
        onValueChange = onNameChange,
        label = { RequiredLabel(stringResource(R.string.reminder_add_name)) },
        placeholder = { Text(stringResource(R.string.reminder_add_name_placeholder)) },
        isError = error != null,
        supportingText =
            when {
                error != null -> {
                    { Text(error) }
                }

                state.nameCountShown -> {
                    {
                        val spoken =
                            stringResource(R.string.reminder_add_count_spoken, state.nameLength, AddReminderUiState.MAX_NAME_LENGTH)
                        Text(
                            stringResource(R.string.reminder_add_count, state.nameLength, AddReminderUiState.MAX_NAME_LENGTH),
                            modifier = Modifier.semantics { contentDescription = spoken },
                        )
                    }
                }

                else -> {
                    null
                }
            },
        singleLine = true,
        readOnly = state.saving,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        shape = RoundedCornerShape(8.dp),
        colors = colors,
        // Screen readers read this message instead of Material's generic "Invalid input".
        modifier = modifier.fillMaxWidth().semantics { error?.let { error(it) } },
    )
}

/** Date and Repeat side by side, stacked when the width or the font size leaves no room. */
@Composable
private fun DateAndRepeat(
    state: AddReminderUiState,
    onRepeatChange: (Repeat) -> Unit,
    onPickDate: () -> Unit,
    colors: androidx.compose.material3.TextFieldColors,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 340.dp && fontScale < 1.3f) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateField(state, onPickDate, colors, Modifier.weight(1f))
                RepeatField(state, onRepeatChange, colors, Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                DateField(state, onPickDate, colors, Modifier.fillMaxWidth())
                RepeatField(state, onRepeatChange, colors, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun DateField(
    state: AddReminderUiState,
    onPickDate: () -> Unit,
    colors: androidx.compose.material3.TextFieldColors,
    modifier: Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    // Tapping anywhere on the field opens the picker, as the platform's date fields do.
    LaunchedEffect(interaction, state.saving) {
        interaction.interactions.collect { if (it is PressInteraction.Release && !state.saving) onPickDate() }
    }
    val error = state.dateError
    val chooseDate = stringResource(R.string.reminder_add_choose_date)
    val pick = { if (!state.saving) onPickDate() }
    OutlinedTextField(
        value = state.date?.let { formatDate(it) }.orEmpty(),
        onValueChange = {},
        readOnly = true,
        label = { RequiredLabel(stringResource(R.string.reminder_add_date)) },
        trailingIcon = {
            IconButton(onClick = onPickDate, enabled = !state.saving) {
                Icon(
                    painterResource(R.drawable.ic_calendar),
                    contentDescription = chooseDate,
                    modifier = Modifier.size(18.dp),
                )
            }
        },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        interactionSource = interaction,
        shape = RoundedCornerShape(8.dp),
        colors = colors,
        // TalkBack's double tap and a keyboard's Enter open the picker too, not only a finger.
        modifier =
            modifier
                .onPreviewKeyEvent { event ->
                    val activates = event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.DirectionCenter
                    if (activates && event.type == KeyEventType.KeyUp) pick()
                    activates
                }.semantics {
                    error?.let { error(it) }
                    onClick(label = chooseDate) {
                        pick()
                        true
                    }
                },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepeatField(
    state: AddReminderUiState,
    onRepeatChange: (Repeat) -> Unit,
    colors: androidx.compose.material3.TextFieldColors,
    modifier: Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it && !state.saving },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = stringResource(state.repeat.label),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.reminder_add_repeat)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            colors = colors,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Repeat.entries.forEach { repeat ->
                DropdownMenuItem(
                    text = { Text(stringResource(repeat.label)) },
                    onClick = {
                        onRepeatChange(repeat)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}

@Composable
private fun NotificationTime(
    state: AddReminderUiState,
    onPickTime: () -> Unit,
) {
    val time = formatTime(state.time)
    val shown = state.timezone?.let { stringResource(R.string.reminder_add_time_zone, time, it) } ?: time
    // Read without the middle dot: "Notification time: 09:00, Europe/Paris".
    val spoken = state.timezone?.let { stringResource(R.string.reminder_add_time_zone_spoken, time, it) } ?: time
    val spokenLine = stringResource(R.string.reminder_add_time, spoken)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.reminder_add_time, shown),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).semantics { contentDescription = spokenLine },
            )
            // Holds the visible "Change", so Voice Access finds it by what it shows.
            val choose = stringResource(R.string.reminder_add_change_time)
            TextButton(
                onClick = onPickTime,
                enabled = !state.saving,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = choose },
            ) {
                Text(stringResource(R.string.reminder_add_change))
            }
        }
        LiveError(state.timeError, MaterialTheme.typography.bodySmall)
        Text(
            text = stringResource(state.repeat.helper),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Buttons(
    state: AddReminderUiState,
    actions: AddReminderActions,
) {
    val saving = stringResource(R.string.reminder_add_saving)
    // Buttons are 48 dp high rather than the design's 40 dp: touch targets. They wrap onto two
    // lines when the labels do not fit side by side (large font, long translation).
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(
            onClick = actions.onClose,
            enabled = !state.saving,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.reminder_add_cancel))
        }
        Button(
            onClick = actions.onAdd,
            enabled = state.canAdd,
            modifier = Modifier.heightIn(min = 48.dp).semantics { if (state.saving) stateDescription = saving },
        ) {
            if (state.saving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(stringResource(R.string.reminder_add_submit), modifier = Modifier.padding(start = 8.dp))
            } else {
                Text(stringResource(R.string.reminder_add_submit))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderDatePicker(
    state: AddReminderUiState,
    onDate: (LocalDate) -> Unit,
    onDone: () -> Unit,
) {
    val today = state.today
    val picker =
        rememberDatePickerState(
            initialSelectedDateMillis = pickerMillis(state.date ?: today),
            yearRange = today.year..(today.year + YEARS_AHEAD),
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = isSelectable(utcTimeMillis, today)

                    override fun isSelectableYear(year: Int) = year >= today.year
                },
        )
    DatePickerDialog(
        onDismissRequest = onDone,
        confirmButton = {
            TextButton(
                onClick = {
                    picker.selectedDateMillis?.let { onDate(localDateFromPicker(it)) }
                    onDone()
                },
                enabled = picker.selectedDateMillis != null,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.reminder_add_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDone, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.reminder_add_cancel)) }
        },
    ) {
        DatePicker(state = picker)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimePicker(
    time: LocalTime,
    onTime: (LocalTime) -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val picker =
        rememberTimePickerState(initialHour = time.hour, initialMinute = time.minute, is24Hour = DateFormat.is24HourFormat(context))
    var mode by remember { mutableStateOf(TimePickerDisplayMode.Picker) }
    TimePickerDialog(
        onDismissRequest = onDone,
        title = { TimePickerDialogDefaults.Title(displayMode = mode) },
        confirmButton = {
            TextButton(
                onClick = {
                    onTime(LocalTime.of(picker.hour, picker.minute))
                    onDone()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.reminder_add_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDone, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.reminder_add_cancel)) }
        },
        modeToggleButton = {
            TimePickerDialogDefaults.DisplayModeToggle(
                onDisplayModeChange = {
                    mode = if (mode == TimePickerDisplayMode.Picker) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker
                },
                displayMode = mode,
            )
        },
    ) {
        if (mode == TimePickerDisplayMode.Picker) {
            TimePicker(state = picker)
        } else {
            androidx.compose.material3.TimeInput(state = picker)
        }
    }
}

/** The date in the phone's language, e.g. "10 Jan 2027". */
@Composable
private fun formatDate(date: LocalDate): String {
    val locale = locale()
    return remember(date, locale) { date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) }
}

/** The time as the phone writes it: "18:30", or "6:30 PM" on a 12-hour phone. */
@Composable
private fun formatTime(time: LocalTime): String {
    val context = LocalContext.current
    val locale = locale()
    val is24 = DateFormat.is24HourFormat(context)
    return remember(time, locale, is24) {
        time.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (is24) "Hm" else "hma"), locale))
    }
}

@Composable
private fun locale(): Locale =
    LocalConfiguration.current.locales
        .get(0)

/** How far ahead the date picker lets one go. */
private const val YEARS_AHEAD = 10

private val previewToday: LocalDate = LocalDate.of(2026, 12, 3)

@Composable
private fun Preview(state: AddReminderUiState) {
    MonicaTheme {
        Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
            AddReminderContent(state, AddReminderActions(), onPickDate = {}, onPickTime = {}, focusOnOpen = false)
        }
    }
}

private val previewEmpty =
    AddReminderUiState(open = true, contactName = "Chandler Bing", timezone = "Europe/Paris", today = previewToday)

private val previewFilled =
    previewEmpty.copy(name = "Ask how the new job is going", date = LocalDate.of(2027, 1, 10), repeat = Repeat.Monthly)

@Preview(name = "Empty, light", showBackground = true)
@Preview(name = "Empty, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AddReminderEmptyPreview() = Preview(previewEmpty)

@Preview(name = "Filled, French", locale = "fr", showBackground = true)
@Composable
private fun AddReminderFrenchPreview() = Preview(previewFilled)

@Preview(name = "Saving", showBackground = true)
@Composable
private fun AddReminderSavingPreview() = Preview(previewFilled.copy(saving = true))

@Preview(name = "Refused", showBackground = true)
@Composable
private fun AddReminderRefusedPreview() =
    Preview(
        previewFilled.copy(
            repeat = Repeat.Once,
            timeError = "The time for this reminder has already passed today.",
            generalError = "This contact is archived, so a reminder about them would never be sent.",
        ),
    )

@Preview(name = "Offline", showBackground = true)
@Composable
private fun AddReminderOfflinePreview() = Preview(previewFilled.copy(connectionError = AuthError.Unreachable))

@Preview(name = "Large font", showBackground = true, fontScale = 2f, heightDp = 1400)
@Composable
private fun AddReminderLargeFontPreview() = Preview(previewFilled)
