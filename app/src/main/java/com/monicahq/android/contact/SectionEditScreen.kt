/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import android.content.ActivityNotFoundException
import android.content.res.Configuration
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.ui.theme.MonicaTheme
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// The editor of one section of a contact's page (specs/016-contact-section-edit/contracts/screen.md):
// a full-screen dialog, one input per field by kind, the platform's own pickers. Stateless: every
// decision is in SectionEdit.kt and SectionEditViewModel.

/** Connects [SectionEditScreen] to its view model and to the phone's photo and document pickers. */
@Composable
fun SectionEditRoute(
    vaultId: String,
    contactId: String,
    sectionId: String,
    /** Something changed on the instance: the contact's page reads it again. */
    onEdited: () -> Unit,
    onClosed: () -> Unit,
    viewModel: SectionEditViewModel =
        viewModel(
            key = "section-edit-$vaultId-$contactId-$sectionId",
            factory = SectionEditViewModel.factory(vaultId, contactId, sectionId),
        ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // The field a picker was opened for; kept across the picker's activity.
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val photo =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            picking?.let { viewModel.filePicked(it, uri?.toString()) }
        }
    val document =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            picking?.let { viewModel.filePicked(it, uri?.toString()) }
        }
    LaunchedEffect(uiState.closed) {
        if (uiState.closed) {
            if (uiState.edited) onEdited()
            onClosed()
        }
    }
    BackHandler(enabled = !uiState.closed, onBack = viewModel::close)
    SectionEditScreen(
        uiState = uiState,
        actions =
            SectionEditActions(
                onClose = viewModel::close,
                onSave = viewModel::save,
                onKeepEditing = viewModel::keepEditing,
                onDiscard = viewModel::discard,
                onGoneSeen = viewModel::goneSeen,
                onText = viewModel::setText,
                onDuration = viewModel::setDuration,
                onYesNo = viewModel::setYesNo,
                onPick = viewModel::pick,
                onToggle = viewModel::toggle,
                onAddNewChoice = viewModel::addNewChoice,
                onRemoveNewChoice = viewModel::removeNewChoice,
                onLabel = viewModel::setLabel,
                onWording = viewModel::setWording,
                onAddressPart = viewModel::setAddressPart,
                onOpenCountries = viewModel::openCountries,
                onFilterCountries = viewModel::filterCountries,
                onPickCountry = viewModel::pickCountry,
                onRetryCountries = viewModel::retryCountries,
                onDate = viewModel::setDate,
                onYearUnknown = viewModel::setYearUnknown,
                onReminderOn = viewModel::setReminderOn,
                onRepeat = viewModel::setRepeat,
                onReminderTime = viewModel::setReminderTime,
                onAddRow = viewModel::addRow,
                onRemoveRow = viewModel::removeRow,
                onOpenRecords = viewModel::openRecords,
                onSearchRecords = viewModel::searchRecords,
                onPickRecord = viewModel::pickRecord,
                onClearRelation = viewModel::clearRelation,
                onClosePicker = viewModel::closePicker,
                onPickFile = { field ->
                    picking = field.id
                    try {
                        if (field.type == "image") {
                            photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        } else {
                            document.launch(
                                field.offer
                                    ?.acceptedTypes
                                    ?.ifEmpty { null }
                                    ?.toTypedArray() ?: arrayOf("*/*"),
                            )
                        }
                    } catch (_: ActivityNotFoundException) {
                        viewModel.filePicked(field.id, null)
                    }
                },
                onRemoveFile = viewModel::removeFile,
                onKeepFile = viewModel::keepFile,
            ),
    )
}

/** Everything the editor can ask for. */
data class SectionEditActions(
    val onClose: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onKeepEditing: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onGoneSeen: () -> Unit = {},
    val onText: (FieldPath, String) -> Unit = { _, _ -> },
    val onDuration: (FieldPath, String, String) -> Unit = { _, _, _ -> },
    val onYesNo: (FieldPath, Boolean?) -> Unit = { _, _ -> },
    val onPick: (FieldPath, Long?) -> Unit = { _, _ -> },
    val onToggle: (FieldPath, Long) -> Unit = { _, _ -> },
    val onAddNewChoice: (FieldPath, String) -> Unit = { _, _ -> },
    val onRemoveNewChoice: (FieldPath, String) -> Unit = { _, _ -> },
    val onLabel: (FieldPath, Long?) -> Unit = { _, _ -> },
    val onWording: (FieldPath, String) -> Unit = { _, _ -> },
    val onAddressPart: (FieldPath, String, String) -> Unit = { _, _, _ -> },
    val onOpenCountries: (FieldPath) -> Unit = {},
    val onFilterCountries: (String) -> Unit = {},
    val onPickCountry: (Country?) -> Unit = {},
    val onRetryCountries: () -> Unit = {},
    val onDate: (FieldPath, LocalDate?) -> Unit = { _, _ -> },
    val onYearUnknown: (FieldPath, Boolean) -> Unit = { _, _ -> },
    val onReminderOn: (FieldPath, Boolean) -> Unit = { _, _ -> },
    val onRepeat: (FieldPath, String, Int) -> Unit = { _, _, _ -> },
    val onReminderTime: (FieldPath, LocalTime) -> Unit = { _, _ -> },
    val onAddRow: (String) -> Unit = {},
    val onRemoveRow: (String, Int) -> Unit = { _, _ -> },
    val onOpenRecords: (FieldPath) -> Unit = {},
    val onSearchRecords: (String) -> Unit = {},
    val onPickRecord: (LinkedRecord) -> Unit = {},
    val onClearRelation: (FieldPath) -> Unit = {},
    val onClosePicker: () -> Unit = {},
    val onPickFile: (FieldShown) -> Unit = {},
    val onRemoveFile: (String) -> Unit = {},
    val onKeepFile: (String) -> Unit = {},
)

/** What one field's input needs from the screen. */
private class Inputs(
    val state: SectionEditUiState,
    val actions: SectionEditActions,
    val focus: (FieldPath) -> FocusRequester,
) {
    fun error(path: FieldPath): CheckMessage? = state.errors[path]
}

/** Where focus lands for a field: focusable in every input mode, unlike buttons in touch mode. */
private fun Modifier.fieldFocus(requester: FocusRequester): Modifier = focusRequester(requester).focusable()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionEditScreen(
    uiState: SectionEditUiState,
    actions: SectionEditActions,
) {
    val draft = uiState.draft
    val title = stringResource(R.string.section_edit_title, draft?.title.orEmpty())
    val requesters = remember { mutableMapOf<FieldPath, FocusRequester>() }
    val inputs = Inputs(uiState, actions) { path -> requesters.getOrPut(path) { FocusRequester() } }
    val list = rememberLazyListState()
    LaunchedEffect(uiState.focusTick) {
        val path = uiState.focus ?: return@LaunchedEffect
        val index = draft?.items?.indexOfFirst { it.field.id == path.fieldId } ?: -1
        if (index >= 0) list.animateScrollToItem(index)
        withFrameNanos {}
        // The input may not be on screen yet, or be read only: nothing to focus then.
        runCatching { requesters[path]?.requestFocus() }
    }
    Scaffold(
        modifier = Modifier.semantics { paneTitle = title },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = actions.onClose) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.section_edit_close))
                    }
                },
                title = { Text(title, maxLines = 2, modifier = Modifier.semantics { heading() }) },
                actions = {
                    // The button stays while saving, so TalkBack keeps its place and hears "Saving…".
                    TextButton(
                        onClick = actions.onSave,
                        enabled = draft != null && !uiState.saving,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        if (uiState.saving) {
                            CircularProgressIndicator(Modifier.padding(end = 8.dp).size(16.dp), strokeWidth = 2.dp)
                        }
                        Text(
                            stringResource(if (uiState.saving) R.string.edit_saving else R.string.section_edit_save),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                },
            )
        },
    ) { padding ->
        when {
            uiState.loading -> {
                val loading = stringResource(R.string.section_edit_loading)
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.semantics { contentDescription = loading })
                }
            }

            draft != null -> {
                // The notice stays above the list, so scrolling to a refused field does not cut it off.
                val firstLabel = uiState.focus?.let { draft.fieldAt(it)?.label }
                Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
                    SectionNotice(uiState.message, firstLabel, uiState.focusTick)
                    LazyColumn(
                        state = list,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (draft.items.isEmpty()) {
                            item(key = "nothing") { Text(stringResource(R.string.section_edit_nothing)) }
                        }
                        items(draft.items, key = { it.field.id }) { item ->
                            when (item) {
                                is DraftItem.Layout -> {
                                    LayoutItem(item.field)
                                }

                                is DraftItem.ReadOnly -> {
                                    ReadOnlyItem(item.field, item.reason)
                                }

                                is DraftItem.Editable -> {
                                    draft.values[item.field.id]?.let {
                                        FieldInput(
                                            item.field,
                                            FieldPath(item.field.id),
                                            it,
                                            inputs,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (uiState.askDiscard) {
        AlertDialog(
            onDismissRequest = actions.onKeepEditing,
            title = { Text(stringResource(R.string.section_edit_discard_title), modifier = Modifier.semantics { heading() }) },
            text = { Text(stringResource(R.string.section_edit_discard_text)) },
            confirmButton = { TextButton(onClick = actions.onDiscard) { Text(stringResource(R.string.section_edit_discard)) } },
            dismissButton = { TextButton(onClick = actions.onKeepEditing) { Text(stringResource(R.string.section_edit_keep_editing)) } },
        )
    }
    if (uiState.gone) {
        AlertDialog(
            onDismissRequest = actions.onGoneSeen,
            title = { Text(stringResource(R.string.section_edit_gone), modifier = Modifier.semantics { heading() }) },
            text = { Text(stringResource(R.string.section_edit_gone_text)) },
            confirmButton = { TextButton(onClick = actions.onGoneSeen) { Text(stringResource(R.string.section_edit_ok)) } },
        )
    }
    when (val picker = uiState.picker) {
        is Picker.Countries -> CountryPicker(picker, actions)
        is Picker.Records -> RecordPicker(picker, actions)
        null -> Unit
    }
}

/**
 * The message above the fields, read out as it appears. [firstLabel] names the first field to review;
 * [tick] grows with each refusal, so the same message is read out again.
 */
@Composable
private fun SectionNotice(
    message: SectionMessage?,
    firstLabel: String?,
    tick: Int,
) {
    // Empty for one frame at each refusal: a live region speaks only when its content changes.
    var shown by remember { mutableStateOf(message) }
    LaunchedEffect(message, tick) {
        shown = null
        withFrameNanos {}
        shown = message
    }
    Box(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        val text =
            when (val now = shown) {
                null -> {
                    return@Box
                }

                is SectionMessage.Instance -> {
                    now.text
                }

                is SectionMessage.NotReached -> {
                    stringResource(R.string.section_edit_not_reached)
                }

                SectionMessage.FieldsToReview -> {
                    firstLabel?.let { stringResource(R.string.section_edit_errors_named, it) }
                        ?: stringResource(R.string.section_edit_errors)
                }
            }
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
        ) {
            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.ic_info), contentDescription = null, modifier = Modifier.size(20.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun LayoutItem(field: FieldShown) {
    when (field.type) {
        "heading" -> {
            Text(field.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        }

        "divider" -> {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        else -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    painterResource(R.drawable.ic_info),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp).padding(top = 2.dp),
                )
                Text(
                    field.helpText ?: field.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ReadOnlyItem(
    field: FieldShown,
    reason: ReadOnlyReason,
) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(field.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val value =
            if (reason == ReadOnlyReason.Hidden) {
                stringResource(R.string.section_edit_hidden)
            } else {
                field.value ?: stringResource(R.string.contact_not_recorded)
            }
        Text(value, style = MaterialTheme.typography.bodyLarge)
        val why =
            when (reason) {
                ReadOnlyReason.Hidden -> null
                ReadOnlyReason.NotHere -> stringResource(R.string.section_edit_not_here)
                ReadOnlyReason.OnTheWeb -> stringResource(R.string.section_edit_on_the_web)
            }
        why?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** The field's name as an input's label, with "(required)" when it is. */
@Composable
private fun nameOf(field: FieldShown): String =
    if (field.isRequired) stringResource(R.string.section_edit_required, field.label) else field.label

/** What a check says, in words. */
@Composable
private fun checkText(message: CheckMessage): String =
    when (message) {
        CheckMessage.Required -> {
            stringResource(R.string.section_edit_check_required)
        }

        CheckMessage.NotANumber -> {
            stringResource(R.string.section_edit_check_number)
        }

        is CheckMessage.OutOfRange -> {
            val min = message.min?.let(::plain)
            val max = message.max?.let(::plain)
            when {
                min != null && max != null -> stringResource(R.string.section_edit_check_between, min, max)
                min != null -> stringResource(R.string.section_edit_check_at_least, min)
                else -> stringResource(R.string.section_edit_check_at_most, max.orEmpty())
            }
        }

        CheckMessage.BadDuration -> {
            stringResource(R.string.section_edit_check_duration)
        }

        CheckMessage.NotAnEmail -> {
            stringResource(R.string.section_edit_check_email)
        }

        CheckMessage.NotAWebAddress -> {
            stringResource(R.string.section_edit_check_url)
        }

        is CheckMessage.FileTooLarge -> {
            stringResource(R.string.section_edit_check_file_size, Formatter.formatShortFileSize(LocalContext.current, message.max))
        }

        CheckMessage.FileKindRefused -> {
            stringResource(R.string.section_edit_check_file_kind)
        }

        CheckMessage.Unreadable -> {
            stringResource(R.string.section_edit_file_unreadable)
        }

        is CheckMessage.TooManyRows -> {
            pluralStringResource(R.plurals.section_edit_check_too_many_rows, message.max, message.max)
        }

        is CheckMessage.TooFewRows -> {
            pluralStringResource(R.plurals.section_edit_check_too_few_rows, message.min, message.min)
        }

        is CheckMessage.Instance -> {
            message.text
        }
    }

private fun plain(number: Double): String = BigDecimal(number.toString()).stripTrailingZeros().toPlainString()

/** A message under a field, announced as an error. */
@Composable
private fun ErrorLine(message: CheckMessage?) {
    if (message == null) return
    val text = checkText(message)
    Text(
        text,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.semantics { error(text) },
    )
}

/** The help written for a field, under its input. */
@Composable
private fun HelpText(field: FieldShown) {
    field.helpText?.takeIf { it.isNotBlank() }?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A group's name above its choices. */
@Composable
private fun GroupName(
    field: FieldShown,
    modifier: Modifier = Modifier,
) {
    Text(
        nameOf(field),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun FieldInput(
    field: FieldShown,
    path: FieldPath,
    draft: FieldDraft,
    inputs: Inputs,
) {
    when (draft) {
        is FieldDraft.Text -> {
            TextInput(field, path, draft.text, inputs)
        }

        is FieldDraft.Labelled -> {
            LabelledInput(field, path, draft, inputs)
        }

        is FieldDraft.Number -> {
            NumberInput(field, path, draft, inputs)
        }

        is FieldDraft.Duration -> {
            DurationInput(field, path, draft, inputs)
        }

        is FieldDraft.YesNo -> {
            YesNoInput(field, path, draft, inputs)
        }

        is FieldDraft.Choice -> {
            if (field.type ==
                "radio"
            ) {
                RadioInput(field, path, draft, inputs)
            } else {
                SelectInput(field, path, draft, inputs)
            }
        }

        is FieldDraft.Choices -> {
            ChoicesInput(field, path, draft, inputs)
        }

        is FieldDraft.Address -> {
            AddressInput(field, path, draft, inputs)
        }

        is FieldDraft.Date -> {
            DateInput(field, path, draft, inputs)
        }

        is FieldDraft.Relation -> {
            RelationInput(field, path, draft, inputs)
        }

        is FieldDraft.File -> {
            FileInput(field, draft, inputs)
        }

        is FieldDraft.Rows -> {
            RowsInput(field, draft, inputs)
        }
    }
}

private fun keyboardOf(type: String): KeyboardType =
    when (type) {
        "email" -> KeyboardType.Email
        "phone" -> KeyboardType.Phone
        "url" -> KeyboardType.Uri
        else -> KeyboardType.Text
    }

@Composable
private fun TextInput(
    field: FieldShown,
    path: FieldPath,
    text: String,
    inputs: Inputs,
    label: String = nameOf(field),
) {
    val error = inputs.error(path)
    val said = error?.let { checkText(it) }
    val multiLine = field.type == "textarea"
    OutlinedTextField(
        value = text,
        onValueChange = { inputs.actions.onText(path, it) },
        label = { Text(label) },
        supportingText = supportingOf(field, error),
        isError = error != null,
        singleLine = !multiLine,
        minLines = if (multiLine) 3 else 1,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardOf(field.type)),
        modifier = Modifier.fillMaxWidth().focusRequester(inputs.focus(path)).semantics { said?.let { error(it) } },
    )
}

/** The help text, or the field's error in its place. */
private fun supportingOf(
    field: FieldShown,
    error: CheckMessage?,
    hint: String? = null,
): (@Composable () -> Unit)? {
    val help = field.helpText?.takeIf { it.isNotBlank() } ?: hint
    if (error == null && help == null) return null
    return {
        if (error != null) {
            val text = checkText(error)
            Text(text, modifier = Modifier.semantics { error(text) })
        } else if (help != null) {
            Text(help)
        }
    }
}

@Composable
private fun LabelledInput(
    field: FieldShown,
    path: FieldPath,
    draft: FieldDraft.Labelled,
    inputs: Inputs,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextInput(field, path, draft.text, inputs)
        LabelChoice(field, path, draft.labelId, draft.wording, inputs)
    }
}

/** The label beside an email, a phone or an address, and the wording of the open one. */
@Composable
private fun LabelChoice(
    field: FieldShown,
    path: FieldPath,
    labelId: Long?,
    wording: String,
    inputs: Inputs,
) {
    val items = field.offer?.items.orEmpty()
    if (items.isEmpty()) return
    val labelName = stringResource(R.string.section_edit_field_error, field.label, stringResource(R.string.section_edit_label))
    Dropdown(
        label = labelName,
        selected = items.firstOrNull { it.id == labelId }?.label,
        options =
            listOf<Pair<Long?, String>>(null to stringResource(R.string.section_edit_no_choice)) +
                items.filter { it.isActive || it.id == labelId }.map { it.id to it.label },
        onPick = { inputs.actions.onLabel(path, it) },
    )
    if (items.firstOrNull { it.id == labelId }?.takesWording == true) {
        val wordingName =
            stringResource(R.string.section_edit_field_error, field.label, stringResource(R.string.section_edit_label_wording))
        OutlinedTextField(
            value = wording,
            onValueChange = { inputs.actions.onWording(path, it) },
            label = { Text(stringResource(R.string.section_edit_label_wording)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = wordingName },
        )
    }
}

@Composable
private fun NumberInput(
    field: FieldShown,
    path: FieldPath,
    draft: FieldDraft.Number,
    inputs: Inputs,
) {
    val min = field.offer?.min?.let(::plain)
    val max = field.offer?.max?.let(::plain)
    val bounds =
        when {
            min != null && max != null -> stringResource(R.string.section_edit_bounds, min, max)
            min != null -> stringResource(R.string.section_edit_at_least, min)
            max != null -> stringResource(R.string.section_edit_at_most, max)
            else -> null
        }
    val error = inputs.error(path)
    val said = error?.let { checkText(it) }
    OutlinedTextField(
        value = draft.text,
        onValueChange = { inputs.actions.onText(path, it) },
        label = { Text(nameOf(field)) },
        supportingText = supportingOf(field, error, bounds),
        isError = error != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().focusRequester(inputs.focus(path)).semantics { said?.let { error(it) } },
    )
}

@Composable
private fun DurationInput(
    field: FieldShown,
    path: FieldPath,
    draft: FieldDraft.Duration,
    inputs: Inputs,
) {
    val said = inputs.error(path)?.let { checkText(it) }
    val hoursName = stringResource(R.string.section_edit_field_error, field.label, stringResource(R.string.section_edit_hours))
    val minutesName = stringResource(R.string.section_edit_field_error, field.label, stringResource(R.string.section_edit_minutes))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GroupName(field)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = draft.hours,
                onValueChange = { inputs.actions.onDuration(path, it, draft.minutes) },
                label = { Text(stringResource(R.string.section_edit_hours)) },
                isError = inputs.error(path) != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier =
                    Modifier.weight(1f).focusRequester(inputs.focus(path)).semantics {
                        contentDescription = hoursName
                        said?.let { error(it) }
                    },
            )
            OutlinedTextField(
                value = draft.minutes,
                onValueChange = { inputs.actions.onDuration(path, draft.hours, it) },
                label = { Text(stringResource(R.string.section_edit_minutes)) },
                isError = inputs.error(path) != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).semantics { contentDescription = minutesName },
            )
        }
        HelpText(field)
        ErrorLine(inputs.error(path))
    }
}

@Composable
private fun YesNoInput(
    field: FieldShown,
    path: FieldPath,
    draft: FieldDraft.YesNo,
    inputs: Inputs,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupName(field, Modifier.fieldFocus(inputs.focus(path)))
        val clear = stringResource(R.string.section_edit_clear_field, field.label)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(true to R.string.section_edit_yes, false to R.string.section_edit_no).forEachIndexed { index, (answer, label) ->
                val selected = draft.answer == answer
                // Tapping the answer picked takes it back: the field is then not answered.
                SegmentedButton(
                    selected = selected,
                    onClick = { inputs.actions.onYesNo(path, if (selected) null else answer) },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                    // Said as what a second tap does: clear the answer.
                    modifier =
                        Modifier.heightIn(min = 48.dp).semantics {
                            if (selected) {
                                onClick(label = clear) {
                                    inputs.actions.onYesNo(path, null)
                                    true
                                }
                            }
                        },
                ) { Text(stringResource(label)) }
            }
        }
        HelpText(field)
        ErrorLine(inputs.error(path))
    }
}

@Composable
private fun SelectInput(
    field: FieldShown,
    path: FieldPath,
    draft: FieldDraft.Choice,
    inputs: Inputs,
) {
    val items = field.offer?.items.orEmpty()
    val none = stringResource(R.string.section_edit_no_choice)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Dropdown(
            label = nameOf(field),
            selected = items.firstOrNull { it.id == draft.itemId }?.let { optionLabel(it) },
            options =
                listOfNotNull<Pair<Long?, String>>((null to none).takeUnless { field.isRequired }) +
                    shownItems(items, listOfNotNull(draft.itemId)),
            onPick = { inputs.actions.onPick(path, it) },
            isError = inputs.error(path) != null,
            focus = inputs.focus(path),
        )
        HelpText(field)
        ErrorLine(inputs.error(path))
    }
}

/** The active items, and those no longer offered the contact still holds, marked. */
@Composable
private fun shownItems(
    items: List<OfferedItem>,
    held: List<Long>,
): List<Pair<Long?, String>> = items.filter { it.isActive || it.id in held }.map { it.id to optionLabel(it) }

@Composable
private fun optionLabel(item: OfferedItem): String =
    if (item.isActive) item.label else stringResource(R.string.section_edit_no_longer_offered, item.label)

@Composable
private fun RadioInput(
    field: FieldShown,
    path: FieldPath,
    draft: FieldDraft.Choice,
    inputs: Inputs,
) {
    val items = field.offer?.items.orEmpty()
    val none = stringResource(R.string.section_edit_no_choice)
    val options =
        listOfNotNull<Pair<Long?, String>>((null to none).takeUnless { field.isRequired }) + shownItems(items, listOfNotNull(draft.itemId))
    Column {
        GroupName(field, Modifier.fieldFocus(inputs.focus(path)))
        Column(Modifier.selectableGroup()) {
            options.forEach { (id, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = draft.itemId == id, role = Role.RadioButton, onClick = { inputs.actions.onPick(path, id) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = draft.itemId == id, onClick = null)
                    Text(label, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
        HelpText(field)
        ErrorLine(inputs.error(path))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoicesInput(
    field: FieldShown,
    path: FieldPath,
    draft: FieldDraft.Choices,
    inputs: Inputs,
) {
    val items =
        field.offer
            ?.items
            .orEmpty()
            .filter { it.isActive || it.id in draft.itemIds }
    var typing by rememberSaveable(path) { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupName(field, Modifier.fieldFocus(inputs.focus(path)))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { item ->
                FilterChip(
                    selected = item.id in draft.itemIds,
                    onClick = { inputs.actions.onToggle(path, item.id) },
                    label = { Text(optionLabel(item)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
            draft.newChoices.forEach { wording ->
                val remove = stringResource(R.string.section_edit_remove_new_choice, wording)
                val shownName = stringResource(R.string.section_edit_new_choice, wording)
                InputChip(
                    selected = true,
                    onClick = { inputs.actions.onRemoveNewChoice(path, wording) },
                    label = { Text(stringResource(R.string.section_edit_new_choice, wording)) },
                    trailingIcon = {
                        Icon(
                            painterResource(R.drawable.ic_close),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    // A button that removes the wording, not a ticked chip.
                    modifier =
                        Modifier.heightIn(min = 48.dp).clearAndSetSemantics {
                            contentDescription = shownName
                            role = Role.Button
                            onClick(label = remove) {
                                inputs.actions.onRemoveNewChoice(path, wording)
                                true
                            }
                        },
                )
            }
        }
        if (field.offer?.takesNewChoices == true) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = typing,
                    onValueChange = { typing = it },
                    label = { Text(stringResource(R.string.section_edit_add_choice)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        inputs.actions.onAddNewChoice(path, typing)
                        typing = ""
                    },
                    enabled = typing.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.section_edit_add)) }
            }
        }
        HelpText(field)
        ErrorLine(inputs.error(path))
    }
}

@Composable
private fun AddressInput(
    field: FieldShown,
    path: FieldPath,
    draft: FieldDraft.Address,
    inputs: Inputs,
) {
    val names =
        mapOf(
            "street" to R.string.section_edit_street,
            "extended" to R.string.section_edit_extended,
            "po_box" to R.string.section_edit_po_box,
            "city" to R.string.section_edit_city,
            "region" to R.string.section_edit_region,
            "postal_code" to R.string.section_edit_postal_code,
        )
    val error = inputs.error(path)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupName(field)
        LabelChoice(field, path, draft.labelId, draft.wording, inputs)
        val said = error?.let { checkText(it) }
        addressParts.forEachIndexed { index, part ->
            val partName = stringResource(R.string.section_edit_field_error, field.label, stringResource(names.getValue(part)))
            OutlinedTextField(
                value = draft.parts[part].orEmpty(),
                onValueChange = { inputs.actions.onAddressPart(path, part, it) },
                label = { Text(stringResource(names.getValue(part))) },
                singleLine = true,
                isError = error != null,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(if (index == 0) Modifier.focusRequester(inputs.focus(path)) else Modifier)
                        .semantics {
                            contentDescription = partName
                            if (index == 0) said?.let { error(it) }
                        },
            )
        }
        val country =
            draft.countryName.ifBlank { null }
                ?: draft.countryCode.ifBlank { null }?.let { code ->
                    java.util.Locale
                        .Builder()
                        .setRegion(
                            code,
                        ).build()
                        .getDisplayCountry(LocalLocale.current.platformLocale)
                        .ifBlank { code }
                }
        PickerRow(
            label = stringResource(R.string.section_edit_country),
            value = country ?: stringResource(R.string.contact_not_recorded),
            onClick = { inputs.actions.onOpenCountries(path) },
            description = stringResource(R.string.section_edit_field_error, field.label, stringResource(R.string.section_edit_country)),
        )
        HelpText(field)
        ErrorLine(error)
    }
}

@Composable
private fun DateInput(
    field: FieldShown,
    path: FieldPath,
    draft: FieldDraft.Date,
    inputs: Inputs,
) {
    var pickingDate by rememberSaveable(path) { mutableStateOf(false) }
    var pickingTime by rememberSaveable(path) { mutableStateOf(false) }
    val date = runCatching { LocalDate.parse(draft.date) }.getOrNull()
    val locale = LocalLocale.current.platformLocale
    val shown =
        date?.let {
            if (draft.yearUnknown) {
                it.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMMM"), locale))
            } else {
                it.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale))
            }
        }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PickerRow(
                label = nameOf(field),
                value = shown ?: stringResource(R.string.contact_not_recorded),
                onClick = { pickingDate = true },
                description = stringResource(R.string.section_edit_pick_date, nameOf(field)),
                modifier = Modifier.weight(1f).then(Modifier.fieldFocus(inputs.focus(path))),
                error = inputs.error(path)?.let { checkText(it) },
            )
            if (date != null) {
                IconButton(onClick = { inputs.actions.onDate(path, null) }) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.section_edit_clear_field, field.label),
                    )
                }
            }
        }
        if (field.type == "recurring_date" || field.offer?.yearMayBeUnknown == true) {
            CheckRow(stringResource(R.string.section_edit_year_unknown), draft.yearUnknown) { inputs.actions.onYearUnknown(path, it) }
        }
        if (field.offer?.takesReminder == true && path.row == null) {
            ReminderBox(path, draft, inputs, onPickTime = { pickingTime = true })
        }
        HelpText(field)
        ErrorLine(inputs.error(path))
    }
    if (pickingDate) DatePick(date, onDate = { inputs.actions.onDate(path, it) }, onDone = { pickingDate = false })
    if (pickingTime) {
        val time = runCatching { LocalTime.parse(draft.reminder.time) }.getOrDefault(LocalTime.of(9, 0))
        TimePick(time, onTime = { inputs.actions.onReminderTime(path, it) }, onDone = { pickingTime = false })
    }
}

/** The web's "Remind me about this date" box: a switch, how often, and at what time. */
@Composable
private fun ReminderBox(
    path: FieldPath,
    draft: FieldDraft.Date,
    inputs: Inputs,
    onPickTime: () -> Unit,
) {
    val reminder = draft.reminder
    val stored =
        (
            inputs.state.draft
                ?.baseline
                ?.get(path.fieldId) as? FieldDraft.Date
        )?.reminder
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckRow(stringResource(R.string.section_edit_remind), reminder.on, switch = true) { inputs.actions.onReminderOn(path, it) }
        if (reminder.on) {
            val repeats = mutableListOf("once" to 1, "yearly" to 1, "yearly" to 2, "yearly" to 5, "yearly" to 10)
            if ((reminder.cadence to reminder.interval) !in repeats) repeats += reminder.cadence to reminder.interval
            val labels = repeats.map { (cadence, interval) -> repeatLabel(cadence, interval) }
            Dropdown(
                label = stringResource(R.string.section_edit_repeats),
                selected = repeatLabel(reminder.cadence, reminder.interval),
                options = repeats.indices.map { it.toLong() to labels[it] },
                onPick = { index -> index?.let { repeats[it.toInt()] }?.let { (c, i) -> inputs.actions.onRepeat(path, c, i) } },
            )
            PickerRow(
                label = stringResource(R.string.section_edit_at),
                value = reminder.time,
                onClick = onPickTime,
                description = stringResource(R.string.section_edit_pick_time),
            )
        } else if (stored?.on == true) {
            Text(
                stringResource(R.string.section_edit_reminder_removed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun repeatLabel(
    cadence: String,
    interval: Int,
): String =
    when {
        cadence != "yearly" -> stringResource(R.string.section_edit_only_once)
        interval <= 1 -> stringResource(R.string.section_edit_every_year)
        else -> pluralStringResource(R.plurals.section_edit_every_years, interval, interval)
    }

@Composable
private fun RelationInput(
    field: FieldShown,
    path: FieldPath,
    draft: FieldDraft.Relation,
    inputs: Inputs,
) {
    val record = draft.record
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GroupName(field, Modifier.fieldFocus(inputs.focus(path)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(record?.name ?: stringResource(R.string.contact_not_recorded), style = MaterialTheme.typography.bodyLarge)
                record?.let {
                    Text(
                        it.entityType ?: stringResource(R.string.contact_field_record_contact),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val change =
                stringResource(
                    if (record ==
                        null
                    ) {
                        R.string.section_edit_choose_field
                    } else {
                        R.string.section_edit_change_field
                    },
                    field.label,
                )
            TextButton(
                onClick = { inputs.actions.onOpenRecords(path) },
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = change },
            ) { Text(stringResource(if (record == null) R.string.section_edit_choose else R.string.section_edit_change)) }
            if (record != null) {
                val clear = stringResource(R.string.section_edit_clear_field, field.label)
                TextButton(
                    onClick = { inputs.actions.onClearRelation(path) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = clear },
                ) { Text(stringResource(R.string.section_edit_clear)) }
            }
        }
        HelpText(field)
        ErrorLine(inputs.error(path))
    }
}

@Composable
private fun FileInput(
    field: FieldShown,
    draft: FieldDraft.File,
    inputs: Inputs,
) {
    val path = FieldPath(field.id)
    val context = LocalContext.current
    val offer = field.offer
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GroupName(field, Modifier.fieldFocus(inputs.focus(path)))
        val picked = draft.picked
        val kept = draft.kept
        when {
            picked != null -> {
                Text(picked.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.contact_field_file_line, picked.mediaType, Formatter.formatShortFileSize(context, picked.size)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(stringResource(R.string.section_edit_file_new), style = MaterialTheme.typography.bodySmall)
            }

            kept != null -> {
                Text(kept.name, style = MaterialTheme.typography.bodyLarge)
            }

            else -> {
                val stored =
                    (
                        inputs.state.draft
                            ?.baseline
                            ?.get(field.id) as? FieldDraft.File
                    )?.kept
                if (stored != null) {
                    Text(stored.name, style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.section_edit_file_goes), style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(stringResource(R.string.contact_not_recorded), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (offer?.uploadsAvailable == false) {
            Text(
                stringResource(R.string.section_edit_uploads_off),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row {
            if (offer?.uploadsAvailable != false) {
                val empty = kept == null && picked == null
                val replace =
                    stringResource(if (empty) R.string.section_edit_choose_field else R.string.section_edit_replace_field, field.label)
                TextButton(
                    onClick = { inputs.actions.onPickFile(field) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = replace },
                ) {
                    Text(
                        stringResource(
                            if (kept == null &&
                                picked == null
                            ) {
                                R.string.section_edit_choose
                            } else {
                                R.string.section_edit_replace
                            },
                        ),
                    )
                }
            }
            if (kept != null || picked != null) {
                val remove = stringResource(R.string.section_edit_remove_field, field.label)
                TextButton(
                    onClick = { inputs.actions.onRemoveFile(field.id) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = remove },
                ) { Text(stringResource(R.string.section_edit_remove)) }
            } else if ((
                    inputs.state.draft
                        ?.baseline
                        ?.get(field.id) as? FieldDraft.File
                )?.kept != null
            ) {
                val keep = stringResource(R.string.section_edit_keep_field, field.label)
                TextButton(
                    onClick = { inputs.actions.onKeepFile(field.id) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = keep },
                ) { Text(stringResource(R.string.section_edit_keep_file)) }
            }
        }
        HelpText(field)
        ErrorLine(inputs.error(path))
    }
}

@Composable
private fun RowsInput(
    field: FieldShown,
    draft: FieldDraft.Rows,
    inputs: Inputs,
) {
    val children = rowFields(field)
    val max = field.offer?.maxRows
    val full = max != null && draft.rows.size >= max
    val removed = inputs.state.rowRemoved?.takeIf { it.fieldId == field.id }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GroupName(field, Modifier.fieldFocus(inputs.focus(FieldPath(field.id))))
        draft.rows.forEachIndexed { index, row ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.section_edit_row, index + 1, field.label),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f).semantics { heading() },
                        )
                        val remove = stringResource(R.string.section_edit_remove_row, index + 1)
                        TextButton(
                            onClick = { inputs.actions.onRemoveRow(field.id, index) },
                            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = remove },
                        ) { Text(stringResource(R.string.section_edit_remove)) }
                    }
                    children.forEach { child ->
                        val value = row.values[child.id]
                        if (value == null) {
                            if (!child.holdsValue) LayoutItem(child)
                        } else {
                            FieldInput(child, FieldPath(field.id, index, child.id), value, inputs)
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = { inputs.actions.onAddRow(field.id) },
            enabled = !full,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.section_edit_add_row), modifier = Modifier.padding(start = 8.dp))
        }
        if (full) {
            Text(
                stringResource(R.string.section_edit_rows_full),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Always there, so the change is read out; empty until a row is removed.
        Text(
            removed?.let { stringResource(R.string.section_edit_row_removed, it.row) }.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        HelpText(field)
        ErrorLine(inputs.error(FieldPath(field.id)))
    }
}

// Shared pieces

/** A drop-down of [options] by id; [onPick] gets the id chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dropdown(
    label: String,
    selected: String?,
    options: List<Pair<Long?, String>>,
    onPick: (Long?) -> Unit,
    isError: Boolean = false,
    focus: FocusRequester? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected ?: stringResource(R.string.section_edit_no_choice),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            isError = isError,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            // Long choices wrap at large font sizes rather than being cut off.
            singleLine = false,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .then(focus?.let { Modifier.focusRequester(it) } ?: Modifier),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onPick(id)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}

/** A field that opens a picker: its label above its value, read as a button. */
@Composable
private fun PickerRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    /** The field's check message, said on the row itself. */
    error: String? = null,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline),
        modifier =
            modifier.fillMaxWidth().heightIn(min = 56.dp).semantics {
                role = Role.Button
                description?.let { contentDescription = "$it, $value" }
                error?.let { error(it) }
            },
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** A check box, or a switch, with its text, toggled as one. */
@Composable
private fun CheckRow(
    text: String,
    checked: Boolean,
    switch: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = if (switch) Role.Switch else Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (switch) {
            Text(text, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = null)
        } else {
            Checkbox(checked = checked, onCheckedChange = null)
            Text(text, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePick(
    date: LocalDate?,
    onDate: (LocalDate) -> Unit,
    onDone: () -> Unit,
) {
    val picker = rememberDatePickerState(initialSelectedDateMillis = date?.let { pickerMillis(it) })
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
    ) { DatePicker(state = picker) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePick(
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
        if (mode == TimePickerDisplayMode.Picker) TimePicker(state = picker) else TimeInput(state = picker)
    }
}

/** A searchable list in a dialog: the search field, then [content]. */
@Composable
private fun SearchDialog(
    title: String,
    query: String,
    onQuery: (String) -> Unit,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onClose) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).semantics { paneTitle = title },
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                OutlinedTextField(
                    value = query,
                    onValueChange = onQuery,
                    label = { Text(stringResource(R.string.section_edit_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(Modifier.weight(1f, fill = false)) { content() }
                TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.reminder_add_cancel))
                }
            }
        }
    }
}

@Composable
private fun CountryPicker(
    picker: Picker.Countries,
    actions: SectionEditActions,
) {
    SearchDialog(stringResource(R.string.section_edit_choose_country), picker.query, actions.onFilterCountries, actions.onClosePicker) {
        when {
            picker.failed -> {
                Column {
                    Text(stringResource(R.string.section_edit_list_failed))
                    TextButton(onClick = actions.onRetryCountries) { Text(stringResource(R.string.section_edit_try_again)) }
                }
            }

            picker.countries == null -> {
                val loading = stringResource(R.string.section_edit_loading)
                CircularProgressIndicator(Modifier.padding(16.dp).semantics { contentDescription = loading })
            }

            else -> {
                Column {
                    ResultCount(picker.shown.size)
                    LazyColumn {
                        item { ListRow(stringResource(R.string.section_edit_no_country)) { actions.onPickCountry(null) } }
                        items(picker.shown, key = { it.code }) { country -> ListRow(country.name) { actions.onPickCountry(country) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordPicker(
    picker: Picker.Records,
    actions: SectionEditActions,
) {
    SearchDialog(stringResource(R.string.section_edit_find_record), picker.query, actions.onSearchRecords, actions.onClosePicker) {
        // One status line is read out as the search goes, not the whole list.
        val status =
            when {
                picker.searching -> stringResource(R.string.search_searching)
                picker.failed -> stringResource(R.string.section_edit_list_failed)
                picker.query.trim().length < 2 -> ""
                picker.results.isEmpty() -> stringResource(R.string.section_edit_no_results)
                else -> pluralStringResource(R.plurals.section_edit_results, picker.results.size, picker.results.size)
            }
        Column {
            Text(status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (picker.searching) {
                CircularProgressIndicator(Modifier.padding(16.dp))
            } else {
                LazyColumn {
                    items(picker.results, key = { it.id }) { record ->
                        ListRow(record.name, record.entityType) { actions.onPickRecord(record) }
                    }
                }
            }
        }
    }
}

/** How many rows the list shows, read out as the filter changes. */
@Composable
private fun ResultCount(count: Int) {
    Text(
        pluralStringResource(R.plurals.section_edit_results, count, count),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun ListRow(
    text: String,
    detail: String? = null,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { role = Role.Button }) {
        Column(Modifier.padding(vertical = 12.dp, horizontal = 4.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

// Previews: a section holding every kind of input.

private fun previewField(
    id: String,
    label: String,
    type: String,
    value: kotlinx.serialization.json.JsonElement? = null,
    offer: FieldOffer? = FieldOffer(),
    required: Boolean = false,
) = FieldShown(
    id = id,
    label = label,
    type = type,
    isRequired = required,
    input = value?.let { FieldInput(it) },
    offer = offer,
)

private val previewSection =
    PageSection(
        id = "31",
        title = "Work",
        fields =
            listOf(
                previewField("1", "Job title", "text", JsonPrimitive("Statistical analysis"), required = true),
                FieldShown(id = "2", label = "", type = "help", holdsValue = false, helpText = "What Chandler does all day."),
                previewField("3", "Years there", "number", JsonPrimitive(9), FieldOffer(min = 0.0, max = 60.0)),
                previewField("4", "Commute", "duration", JsonPrimitive(45)),
                previewField("5", "Remote", "boolean", JsonPrimitive(false)),
                previewField(
                    "6",
                    "Department",
                    "select",
                    JsonPrimitive(2),
                    FieldOffer(items = listOf(OfferedItem(1, "Finance"), OfferedItem(2, "Data"))),
                ),
                previewField(
                    "7",
                    "Skills",
                    "multiselect",
                    kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive(1))),
                    FieldOffer(items = listOf(OfferedItem(1, "Jokes"), OfferedItem(2, "Foosball")), takesNewChoices = true),
                ),
                previewField(
                    "8",
                    "Office",
                    "address",
                    buildJsonObject {
                        put("street", "Central Perk")
                        put("city", "New York")
                        put("country", "US")
                    },
                    FieldOffer(items = listOf(OfferedItem(1, "Work"))),
                ),
                previewField(
                    "9",
                    "Started",
                    "recurring_date",
                    JsonPrimitive("1994-09-22"),
                    FieldOffer(takesReminder = true, yearMayBeUnknown = true),
                ),
                FieldShown(id = "10", label = "Salary", type = "number", isHidden = true),
            ),
    )

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SectionEditPreview() {
    MonicaTheme {
        SectionEditScreen(SectionEditUiState(loading = false, draft = sectionDraft(previewSection)), SectionEditActions())
    }
}

@Preview(name = "Refused, light")
@Preview(name = "Refused, dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SectionEditRefusedPreview() {
    MonicaTheme {
        SectionEditScreen(
            SectionEditUiState(
                loading = false,
                draft = sectionDraft(previewSection),
                errors = mapOf(FieldPath("1") to CheckMessage.Required, FieldPath("3") to CheckMessage.OutOfRange(0.0, 60.0)),
                message = SectionMessage.FieldsToReview,
            ),
            SectionEditActions(),
        )
    }
}

@Preview(name = "Offline save, light")
@Composable
private fun SectionEditNotReachedPreview() {
    MonicaTheme {
        SectionEditScreen(
            SectionEditUiState(
                loading = false,
                draft = sectionDraft(previewSection),
                message = SectionMessage.NotReached(AuthError.Unreachable),
            ),
            SectionEditActions(),
        )
    }
}

@Preview(name = "Discard, light")
@Preview(name = "Discard, dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SectionEditDiscardPreview() {
    MonicaTheme {
        SectionEditScreen(
            SectionEditUiState(loading = false, draft = sectionDraft(previewSection), askDiscard = true),
            SectionEditActions(),
        )
    }
}

@Preview(name = "Country picker")
@Composable
private fun SectionEditCountriesPreview() {
    MonicaTheme {
        SectionEditScreen(
            SectionEditUiState(
                loading = false,
                draft = sectionDraft(previewSection),
                picker =
                    Picker.Countries(
                        FieldPath("8"),
                        countries = listOf(Country("CA", "Canada"), Country("FR", "France"), Country("US", "United States")),
                    ),
            ),
            SectionEditActions(),
        )
    }
}
