package com.monicahq.android.contact

import android.content.res.Configuration
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.ui.theme.colours
import com.monicahq.android.vault.VaultColour
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Everything the "Add a reminder" sheet can ask for. */
data class NewReminderActions(
    val onClose: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onDateChange: (LocalDate) -> Unit = {},
    val onCadenceChange: (ReminderCadence) -> Unit = {},
    val onIntervalChange: (String) -> Unit = {},
    val onToggleTime: () -> Unit = {},
    val onTimeChange: (LocalTime) -> Unit = {},
    val onTimeZoneChange: (String) -> Unit = {},
    val onAdd: () -> Unit = {},
    /** The focus reached the field a refusal named. */
    val onFocusMoved: () -> Unit = {},
)

/**
 * "Add a reminder", as in the design's Android frame and the web form (specs/010-contact-reminder-add):
 * what about, the date, how often, and when on the day. The platform's own sheet, pickers and menus.
 * Stateless: everything comes from [uiState], every action goes back through [actions].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewReminderSheet(
    uiState: NewReminderUiState,
    actions: NewReminderActions,
) {
    val saving by rememberUpdatedState(uiState.saving)
    // Nothing closes the sheet while the reminder is being sent (FR-008).
    val sheetState =
        rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || !saving })
    ModalBottomSheet(
        onDismissRequest = actions.onClose,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        NewReminderForm(uiState, actions)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewReminderForm(
    uiState: NewReminderUiState,
    actions: NewReminderActions,
) {
    val title = stringResource(R.string.reminder_add_title)
    val focus = remember { ReminderField.entries.associateWith { FocusRequester() } }
    val keyboard = LocalSoftwareKeyboardController.current
    // The cursor waits in the first field, keyboard up, as on the web.
    LaunchedEffect(Unit) {
        withFrameNanos {}
        focus.getValue(ReminderField.Name).requestFocus()
        keyboard?.show()
    }
    // After a refusal, the focus goes to the first field named, whose message is then read.
    LaunchedEffect(uiState.focusField) {
        val field = uiState.focusField ?: return@LaunchedEffect
        withFrameNanos {}
        try {
            focus.getValue(field).requestFocus()
        } catch (_: IllegalStateException) {
            // The field is not on screen: its message still shows under it.
        }
        actions.onFocusMoved()
    }
    // Scrolls, so nothing is cut at the largest font or with the keyboard open.
    Column(
        modifier =
            Modifier
                .semantics { paneTitle = title }
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SheetTitle(title, uiState.contactName)
        NameField(uiState, actions.onNameChange, focus.getValue(ReminderField.Name))
        // Side by side, as in the design; one under the other once they no longer fit.
        val fieldWidth = 150.dp * LocalDensity.current.fontScale
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            DateField(
                uiState,
                actions.onDateChange,
                Modifier.widthIn(min = fieldWidth).weight(1f).focusRequester(focus.getValue(ReminderField.StartsOn)),
            )
            RepeatField(uiState.cadence, actions.onCadenceChange, Modifier.widthIn(min = fieldWidth).weight(1f))
        }
        if (uiState.cadence != ReminderCadence.Once) EveryRow(uiState, actions.onIntervalChange, focus.getValue(ReminderField.Interval))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NotificationTime(uiState, actions, focus)
        Problems(uiState)
        Buttons(uiState, actions)
    }
}

@Composable
private fun SheetTitle(
    title: String,
    contactName: String,
) {
    val colours = VaultColour.Amber.colours()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colours.tint), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.ic_reminder),
                contentDescription = null,
                tint = colours.initial,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            if (contactName.isNotEmpty()) {
                Text(
                    stringResource(R.string.reminder_about, contactName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A field's label, with "required" in words after it, lighter (never colour alone). */
@Composable
private fun RequiredLabel(text: String) {
    val required = stringResource(R.string.reminder_required)
    val lighter = MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        buildAnnotatedString {
            append(text)
            append(' ')
            withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = lighter)) { append(required) }
        },
    )
}

@Composable
private fun NameField(
    uiState: NewReminderUiState,
    onChange: (String) -> Unit,
    focus: FocusRequester,
) {
    val error = uiState.fieldErrors[ReminderField.Name]
    OutlinedTextField(
        value = uiState.name,
        onValueChange = onChange,
        label = { RequiredLabel(stringResource(R.string.reminder_name_label)) },
        placeholder = { Text(stringResource(R.string.reminder_name_hint)) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        readOnly = uiState.saving,
        maxLines = 4,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth().focusRequester(focus).errorMessage(error),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(
    uiState: NewReminderUiState,
    onChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val error = uiState.fieldErrors[ReminderField.StartsOn]
    val saving by rememberUpdatedState(uiState.saving)
    val pickLabel = stringResource(R.string.reminder_pick_date)
    // A tap anywhere on the field opens the calendar, as well as its button.
    val interactions = remember { MutableInteractionSource() }
    LaunchedEffect(interactions) {
        interactions.interactions.collect { if (it is PressInteraction.Release && !saving) picking = true }
    }
    OutlinedTextField(
        value = uiState.startsOn?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)).orEmpty(),
        onValueChange = {},
        readOnly = true,
        label = { RequiredLabel(stringResource(R.string.reminder_date)) },
        trailingIcon = {
            IconButton(onClick = { picking = true }, enabled = !uiState.saving) {
                Icon(
                    painterResource(R.drawable.ic_calendar),
                    contentDescription = pickLabel,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        interactionSource = interactions,
        // TalkBack and a keyboard open the calendar too: a press only comes from a finger.
        modifier = modifier.opens(pickLabel, enabled = !uiState.saving) { picking = true }.errorMessage(error),
    )
    if (picking) {
        val first = uiState.firstSelectableDay
        val pickerState =
            rememberDatePickerState(
                initialSelectedDateMillis = uiState.startsOn?.toEpochDay()?.times(DAY_MILLIS),
                selectableDates =
                    object : SelectableDates {
                        override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                            LocalDate.ofEpochDay(Math.floorDiv(utcTimeMillis, DAY_MILLIS)) >= first

                        override fun isSelectableYear(year: Int): Boolean = year >= first.year
                    },
            )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { onChange(LocalDate.ofEpochDay(Math.floorDiv(it, DAY_MILLIS))) }
                        picking = false
                    },
                    enabled = pickerState.selectedDateMillis != null,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.reminder_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.reminder_cancel))
                }
            },
        ) { DatePicker(pickerState) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepeatField(
    cadence: ReminderCadence,
    onChange: (ReminderCadence) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = cadenceLabel(cadence),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(R.string.reminder_repeat)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ReminderCadence.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(cadenceLabel(option)) },
                    onClick = {
                        onChange(option)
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
private fun cadenceLabel(cadence: ReminderCadence): String =
    stringResource(
        when (cadence) {
            ReminderCadence.Once -> R.string.reminder_once
            ReminderCadence.Weekly -> R.string.reminder_weekly
            ReminderCadence.Monthly -> R.string.reminder_monthly
            ReminderCadence.Yearly -> R.string.reminder_yearly
        },
    )

/** "Every [3] months": the number sits where the language puts it (research R5). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EveryRow(
    uiState: NewReminderUiState,
    onChange: (String) -> Unit,
    focus: FocusRequester,
) {
    val plural =
        when (uiState.cadence) {
            ReminderCadence.Weekly -> R.plurals.reminder_every_weeks
            ReminderCadence.Yearly -> R.plurals.reminder_every_years
            else -> R.plurals.reminder_every_months
        }
    val count = uiState.interval ?: 1
    val (before, after) = splitAround(pluralStringResource(plural, count, NUMBER_MARKER), NUMBER_MARKER)
    // The field says the whole phrase, and that it must be filled; the words around it are not read again.
    val whole = stringResource(R.string.reminder_field_required, pluralStringResource(plural, count, uiState.intervalText.trim()))
    val error =
        uiState.fieldErrors[ReminderField.Interval] ?: stringResource(R.string.reminder_every_invalid).takeIf { uiState.intervalInvalid }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            if (before.isNotEmpty()) Text(before, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.clearAndSetSemantics {})
            OutlinedTextField(
                value = uiState.intervalText,
                onValueChange = onChange,
                readOnly = uiState.saving,
                singleLine = true,
                isError = error != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier =
                    Modifier
                        .width(88.dp * LocalDensity.current.fontScale)
                        .focusRequester(focus)
                        .semantics { contentDescription = whole }
                        .errorMessage(error),
            )
            if (after.isNotEmpty()) Text(after, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.clearAndSetSemantics {})
        }
        if (error != null) {
            // Read with the field (its error); shown here, under the whole row.
            Text(
                error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationTime(
    uiState: NewReminderUiState,
    actions: NewReminderActions,
    focus: Map<ReminderField, FocusRequester>,
) {
    val locale = LocalConfiguration.current.locales[0]
    val time = uiState.time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    append(stringResource(R.string.reminder_notification_time))
                    append(' ')
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) {
                        append(stringResource(R.string.reminder_time_line, time, zoneLabel(uiState.timeZone)))
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            // Announced as expanded or collapsed, as the web's aria-expanded.
            val state = stringResource(if (uiState.timeOpen) R.string.reminder_expanded else R.string.reminder_collapsed)
            TextButton(
                onClick = actions.onToggleTime,
                modifier =
                    Modifier.heightIn(min = 48.dp).semantics {
                        stateDescription = state
                        if (uiState.timeOpen) {
                            collapse {
                                actions.onToggleTime()
                                true
                            }
                        } else {
                            expand {
                                actions.onToggleTime()
                                true
                            }
                        }
                    },
            ) { Text(stringResource(if (uiState.timeOpen) R.string.reminder_done else R.string.reminder_change)) }
        }
        if (uiState.timeOpen) {
            TimeField(uiState, time, actions.onTimeChange, focus.getValue(ReminderField.Time))
            TimeZoneField(uiState, actions.onTimeZoneChange, focus.getValue(ReminderField.TimeZone))
        }
        Text(
            stringResource(R.string.reminder_helper),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeField(
    uiState: NewReminderUiState,
    shown: String,
    onChange: (LocalTime) -> Unit,
    focus: FocusRequester,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val error = uiState.fieldErrors[ReminderField.Time]
    val saving by rememberUpdatedState(uiState.saving)
    val pickLabel = stringResource(R.string.reminder_pick_time)
    val interactions = remember { MutableInteractionSource() }
    LaunchedEffect(interactions) {
        interactions.interactions.collect { if (it is PressInteraction.Release && !saving) picking = true }
    }
    OutlinedTextField(
        value = shown,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        label = { Text(stringResource(R.string.reminder_time)) },
        trailingIcon = {
            IconButton(onClick = { picking = true }, enabled = !uiState.saving) {
                Icon(
                    painterResource(R.drawable.ic_clock),
                    contentDescription = pickLabel,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        interactionSource = interactions,
        modifier =
            Modifier
                .fillMaxWidth()
                .focusRequester(
                    focus,
                ).opens(pickLabel, enabled = !uiState.saving) { picking = true }
                .errorMessage(error),
    )
    if (picking) {
        val pickerState =
            rememberTimePickerState(
                initialHour = uiState.time.hour,
                initialMinute = uiState.time.minute,
                is24Hour = DateFormat.is24HourFormat(LocalContext.current),
            )
        TimePickerDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(R.string.reminder_time)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onChange(LocalTime.of(pickerState.hour, pickerState.minute))
                        picking = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.reminder_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.reminder_cancel))
                }
            },
        ) { TimePicker(pickerState) }
    }
}

/** The zone, chosen by typing part of its name (research R3). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeZoneField(
    uiState: NewReminderUiState,
    onChange: (String) -> Unit,
    focus: FocusRequester,
) {
    val choices = remember { timeZoneChoices(ZoneId.getAvailableZoneIds()) }
    var expanded by remember { mutableStateOf(false) }
    var query by rememberSaveable(uiState.timeZone) { mutableStateOf(zoneLabel(uiState.timeZone)) }
    val error = uiState.fieldErrors[ReminderField.TimeZone]
    val shown = remember(query) { matching(choices, if (query == zoneLabel(uiState.timeZone)) "" else query).take(MAX_ZONES_SHOWN) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                expanded = true
            },
            readOnly = uiState.saving,
            singleLine = true,
            label = { Text(stringResource(R.string.reminder_time_zone)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                    .errorMessage(error),
        )
        // The platform's menu keeps the keyboard on the field, and lets Tab, the arrows and TalkBack into the list.
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                query = zoneLabel(uiState.timeZone)
            },
        ) {
            if (shown.isEmpty()) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.reminder_no_zone)) },
                    onClick = {},
                    enabled = false,
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
            shown.forEach { zone ->
                DropdownMenuItem(
                    text = { Text(zoneLabel(zone)) },
                    onClick = {
                        onChange(zone)
                        query = zoneLabel(zone)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}

/** A refusal naming no field, or the instance out of reach: above the buttons, read out when it shows. */
@Composable
private fun Problems(uiState: NewReminderUiState) {
    val text = uiState.generalError ?: uiState.connectionError?.let { stringResource(it.message) } ?: return
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun Buttons(
    uiState: NewReminderUiState,
    actions: NewReminderActions,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = actions.onClose, enabled = !uiState.saving, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.reminder_cancel))
        }
        Button(onClick = actions.onAdd, enabled = uiState.canAdd, modifier = Modifier.heightIn(min = 48.dp)) {
            if (uiState.saving) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.reminder_adding), modifier = Modifier.padding(start = 8.dp))
            } else {
                Text(stringResource(R.string.reminder_add))
            }
        }
    }
}

/** The instance's [message] about a field, read by TalkBack with the field instead of a generic "Invalid input". */
private fun Modifier.errorMessage(message: String?): Modifier = if (message == null) this else semantics { error(message) }

/** A read-only field that opens a picker: double tap with TalkBack, or Enter, opens it as a finger tap does. */
private fun Modifier.opens(
    label: String,
    enabled: Boolean,
    open: () -> Unit,
): Modifier =
    semantics {
        onClick(label) {
            if (enabled) open()
            enabled
        }
    }

private const val DAY_MILLIS = 86_400_000L

/** Stands for the number while a phrase is split around it. */
private const val NUMBER_MARKER = "\u0000"

/** Enough to find a zone by typing; the rest shows as the person types more. */
private const val MAX_ZONES_SHOWN = 50

// Previews: the form alone, since a sheet does not draw in a preview.

private val previewForm =
    NewReminderUiState(
        open = true,
        contactName = "Chandler Bing",
        timeZone = "Europe/Paris",
        firstSelectableDay = LocalDate.of(2026, 12, 3),
    )

@Composable
private fun FormPreview(state: NewReminderUiState) {
    MonicaTheme {
        Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow).padding(top = 16.dp)) {
            NewReminderForm(state, NewReminderActions())
        }
    }
}

@Preview(name = "Empty, light", showBackground = true)
@Preview(name = "Empty, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NewReminderEmptyPreview() = FormPreview(previewForm)

@Preview(name = "Filled, light", showBackground = true)
@Preview(name = "Filled, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NewReminderFilledPreview() =
    FormPreview(previewForm.copy(name = "Ask how the new job is going", startsOn = LocalDate.of(2026, 12, 8)))

@Preview(name = "Monthly ×3, time open, French", showBackground = true, locale = "fr", heightDp = 900)
@Composable
private fun NewReminderRepeatFrenchPreview() =
    FormPreview(
        previewForm.copy(
            name = "Lui demander comment se passe son nouveau travail",
            startsOn = LocalDate.of(2026, 12, 8),
            cadence = ReminderCadence.Monthly,
            intervalText = "3",
            timeOpen = true,
        ),
    )

@Preview(name = "Saving", showBackground = true)
@Composable
private fun NewReminderSavingPreview() =
    FormPreview(previewForm.copy(name = "Ask how the new job is going", startsOn = LocalDate.of(2026, 12, 8), saving = true))

@Preview(name = "Refused, light", showBackground = true, heightDp = 900)
@Preview(name = "Offline, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, heightDp = 900)
@Composable
private fun NewReminderErrorsPreview() =
    FormPreview(
        previewForm.copy(
            name = "Ask how the new job is going",
            startsOn = LocalDate.of(2026, 12, 3),
            timeOpen = true,
            fieldErrors = mapOf(ReminderField.Time to "The time for this reminder has already passed today."),
            connectionError = AuthError.Unreachable,
        ),
    )
