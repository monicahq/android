/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import android.content.ActivityNotFoundException
import android.content.res.Configuration
import android.icu.text.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.ui.StaleNotice
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.ui.theme.colours
import com.monicahq.android.vault.FaceCircle
import com.monicahq.android.vault.faceShown
import java.util.Date

/** Connects [ContactEditScreen] to its view model and to the phone's photo picker and camera. */
@Composable
fun ContactEditRoute(
    vaultId: String,
    contactId: String,
    /** Something changed: the contact's screen reads it again. */
    onEdited: () -> Unit,
    onClosed: () -> Unit,
    /** The contact was deleted, with their name. */
    onDeleted: (String) -> Unit,
    viewModel: ContactEditViewModel =
        viewModel(key = "contact-edit-$vaultId-$contactId", factory = ContactEditViewModel.factory(vaultId, contactId)),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> viewModel.photoPicked(uri?.toString()) }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> viewModel.photoTaken(ok) }
    LaunchedEffect(uiState.edited) { if (uiState.edited) onEdited() }
    LaunchedEffect(uiState.closed) { if (uiState.closed) onClosed() }
    LaunchedEffect(uiState.deleted) { uiState.deleted?.let(onDeleted) }
    BackHandler(enabled = !uiState.closed, onBack = viewModel::back)
    ContactEditScreen(
        uiState = uiState,
        actions =
            ContactEditActions(
                onBack = viewModel::back,
                onTryAgain = viewModel::tryAgain,
                onEdit = viewModel::edit,
                onSave = viewModel::save,
                onDiscard = viewModel::discard,
                onDismissDialog = viewModel::dismissDialog,
                onChoosePhoto = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onTakePhoto = {
                    try {
                        take.launch(viewModel.cameraUri().toUri())
                    } catch (_: ActivityNotFoundException) {
                        viewModel.noCameraApp()
                    }
                },
                onRemovePhoto = viewModel::askRemovePhoto,
                onConfirmRemovePhoto = viewModel::confirmRemovePhoto,
                onChooseTemplate = viewModel::chooseTemplate,
                onCancelTemplate = viewModel::cancelTemplate,
                onChangeTemplate = viewModel::changeTemplate,
                onToggleConsequences = viewModel::toggleConsequences,
                onMakePartial = viewModel::askPartial,
                onConfirmPartial = viewModel::confirmPartial,
                onDelete = viewModel::askDelete,
                onConfirmDelete = viewModel::confirmDelete,
                onDoneShown = viewModel::doneShown,
            ),
    )
}

/** Everything the edit screen can ask for. */
data class ContactEditActions(
    val onBack: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onEdit: (NameField, String) -> Unit = { _, _ -> },
    val onSave: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onDismissDialog: () -> Unit = {},
    val onChoosePhoto: () -> Unit = {},
    val onTakePhoto: () -> Unit = {},
    val onRemovePhoto: () -> Unit = {},
    val onConfirmRemovePhoto: () -> Unit = {},
    val onChooseTemplate: (String, String) -> Unit = { _, _ -> },
    val onCancelTemplate: () -> Unit = {},
    val onChangeTemplate: () -> Unit = {},
    val onToggleConsequences: () -> Unit = {},
    val onMakePartial: () -> Unit = {},
    val onConfirmPartial: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onDoneShown: () -> Unit = {},
)

/**
 * The web's edit page of a contact (specs/014-contact-edit/contracts/screen.md): the photo, the name,
 * the template, keeping them partial, and deleting them, each section on its own. Stateless.
 */
@Composable
fun ContactEditScreen(
    uiState: ContactEditUiState,
    actions: ContactEditActions,
    modifier: Modifier = Modifier,
    now: () -> Long = System::currentTimeMillis,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val name = uiState.header?.name.orEmpty()
    val doneText =
        when (uiState.done) {
            EditDone.Partial -> stringResource(R.string.edit_partial_done, name)
            EditDone.Template -> stringResource(R.string.edit_template_changed)
            null -> null
        }
    LaunchedEffect(uiState.done) {
        if (doneText != null) {
            snackbarHostState.showSnackbar(doneText, withDismissAction = true)
            actions.onDoneShown()
        }
    }
    val title = stringResource(R.string.edit_title)
    Scaffold(
        modifier = modifier.fillMaxSize().semantics { paneTitle = title },
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { EditTopBar(title, actions.onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val content = Modifier.padding(padding).fillMaxSize()
        when (val contact = uiState.contact) {
            EditContactState.Loading -> {
                val loading = stringResource(R.string.contact_loading)
                Box(content, contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.semantics { contentDescription = loading })
                }
            }

            EditContactState.NotFound -> {
                ScreenMessage(stringResource(R.string.contact_not_found), stringResource(R.string.contact_go_back), actions.onBack, content)
            }

            is EditContactState.Failed -> {
                ScreenMessage(
                    stringResource(contact.error.message),
                    stringResource(R.string.contact_try_again),
                    actions.onTryAgain,
                    content,
                )
            }

            is EditContactState.Ready -> {
                Column(
                    modifier = content.imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        stringResource(R.string.edit_description, contact.header.name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    StaleNotice(uiState.staleSince, now = now())
                    PhotoCard(uiState, contact.header, actions)
                    NameCard(uiState.name, uiState.offline, contact.header.otherNameWays, actions)
                    TemplateCard(uiState.template, contact.header, actions)
                    if (uiState.partialShown) PartialCard(uiState, contact.header.name, actions)
                    DeletionCard(uiState, actions)
                }
            }
        }
    }
    EditDialogs(uiState, actions)
}

@Composable
private fun EditTopBar(
    title: String,
    onBack: () -> Unit,
) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.contact_back),
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() },
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** A section: a bordered card with its heading. */
@Composable
private fun Section(
    title: String,
    content: @Composable () -> Unit,
) {
    Card {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

@Composable
private fun BodyText(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/**
 * What a section says: the work under way, else what came of it, in the error colour when it is
 * one. Always composed, so TalkBack announces each change of its content.
 */
@Composable
private fun SaidLine(
    text: String?,
    isError: Boolean = true,
    progress: String? = null,
) {
    Box(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        if (progress != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp).clearAndSetSemantics {}, strokeWidth = 2.dp)
                Text(progress, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        } else if (text != null) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun messageText(message: EditMessage?): String? =
    when (message) {
        is EditMessage.Refused -> message.text
        is EditMessage.Failed -> stringResource(message.error.message)
        null -> null
    }

@Composable
private fun SecondaryButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    /** Why it is inactive, or the work it waits for: read with it. */
    reason: String? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
        modifier = Modifier.heightIn(min = 48.dp).reason(enabled, reason),
    ) { Text(label) }
}

/** An inactive button says why, as the web's `aria-describedby` (contracts/screen.md, "Semantics"). */
private fun Modifier.reason(
    enabled: Boolean,
    reason: String?,
): Modifier = if (!enabled && reason != null) semantics { stateDescription = reason } else this

/** A line of a list, its bullet drawn and not read. */
@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "•",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier
                    .clearAndSetSemantics {
                    },
        )
        BodyText(text)
    }
}

// Photo (US3)

@Composable
private fun PhotoCard(
    uiState: ContactEditUiState,
    header: ContactHeader,
    actions: ContactEditActions,
) {
    val photo = uiState.photo
    val idle = photo.working == PhotoWork.None && !uiState.offline
    val progress =
        when (photo.working) {
            PhotoWork.Uploading -> stringResource(R.string.edit_photo_uploading)
            PhotoWork.Removing -> stringResource(R.string.edit_photo_removing)
            PhotoWork.None -> null
        }
    val reason = progress ?: stringResource(R.string.edit_offline_section).takeIf { uiState.offline }
    Section(stringResource(R.string.edit_photo_title)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // Decorative: the screen says whose face it is.
            Box(Modifier.clearAndSetSemantics {}) {
                FaceCircle(
                    face = faceShown(header.name, photo.avatar),
                    size = 72.dp,
                    colours = faceColour(header.avatarColour).colours(),
                    initialsSize = 24.sp,
                )
            }
            BodyText(stringResource(R.string.edit_photo_description, header.name), Modifier.weight(1f))
        }
        if (uiState.offline) BodyText(stringResource(R.string.edit_offline_section))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(stringResource(R.string.edit_photo_choose), actions.onChoosePhoto, enabled = idle, reason = reason)
            SecondaryButton(stringResource(R.string.edit_photo_take), actions.onTakePhoto, enabled = idle, reason = reason)
            if (header.avatarUrl != null) {
                SecondaryButton(stringResource(R.string.edit_photo_remove), actions.onRemovePhoto, enabled = idle, reason = reason)
            }
        }
        val message = photo.message
        val text =
            when (message) {
                PhotoMessage.TooBig -> stringResource(R.string.edit_photo_too_big)
                PhotoMessage.WrongType -> stringResource(R.string.edit_photo_wrong_type)
                PhotoMessage.NoCameraApp -> stringResource(R.string.edit_photo_no_camera)
                PhotoMessage.UploadsOff -> stringResource(R.string.edit_photo_uploads_off)
                PhotoMessage.Saved -> stringResource(R.string.edit_photo_saved)
                PhotoMessage.Removed -> stringResource(R.string.edit_photo_removed)
                is PhotoMessage.Refused -> message.text
                is PhotoMessage.Failed -> stringResource(message.error.message)
                null -> null
            }
        SaidLine(text, isError = message != PhotoMessage.Saved && message != PhotoMessage.Removed, progress = progress)
    }
}

// Name (US1)

private val NAME_LABELS =
    mapOf(
        NameField.Prefix to R.string.edit_name_prefix,
        NameField.FirstName to R.string.edit_name_first,
        NameField.MiddleName to R.string.edit_name_middle,
        NameField.LastName to R.string.edit_name_last,
        NameField.Suffix to R.string.edit_name_suffix,
        NameField.Nickname to R.string.edit_name_nickname,
        NameField.MaidenName to R.string.edit_name_maiden,
    )

@Composable
private fun NameCard(
    name: NameSection,
    offline: Boolean,
    otherWays: Boolean,
    actions: ContactEditActions,
) {
    val focus = remember { NameField.entries.associateWith { FocusRequester() } }
    // After a refused save, the first field in error takes focus.
    LaunchedEffect(name.fieldErrors) {
        val first = NameField.entries.firstOrNull { it in name.fieldErrors } ?: return@LaunchedEffect
        withFrameNanos {}
        runCatching { focus.getValue(first).requestFocus() }
    }
    Section(stringResource(R.string.edit_name_title)) {
        if (name.needsConnection) {
            BodyText(stringResource(R.string.edit_offline_section))
            return@Section
        }
        NameField.entries.forEach { field ->
            val error = name.fieldErrors[field]
            OutlinedTextField(
                value = name.fields[field],
                onValueChange = { actions.onEdit(field, it) },
                label = { Text(stringResource(NAME_LABELS.getValue(field))) },
                singleLine = true,
                enabled = !name.saving,
                isError = error != null,
                supportingText =
                    when {
                        error != null -> {
                            { Text(error) }
                        }

                        field == NameField.Nickname -> {
                            { Text(stringResource(R.string.edit_name_nickname_help)) }
                        }

                        else -> {
                            null
                        }
                    },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, keyboardType = KeyboardType.Text),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(focus.getValue(field)),
            )
        }
        if (otherWays) BodyText(stringResource(R.string.edit_name_other_ways))
        if (offline) BodyText(stringResource(R.string.edit_offline_section))
        val saving = stringResource(R.string.edit_saving).takeIf { name.saving }
        SaidLine(messageText(name.message), progress = saving)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = actions.onSave,
                enabled = !name.saving,
                modifier = Modifier.heightIn(min = 48.dp).reason(!name.saving, saving),
            ) {
                Text(stringResource(R.string.edit_name_save))
            }
            TextButton(onClick = actions.onBack, enabled = !name.saving, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.edit_name_cancel))
            }
        }
    }
}

// Template (US5)

@Composable
private fun TemplateCard(
    section: TemplateSection,
    header: ContactHeader,
    actions: ContactEditActions,
) {
    if (section == TemplateSection.Hidden) return
    val title = stringResource(R.string.edit_template_title)
    Section(title) {
        BodyText(stringResource(R.string.edit_template_subtitle, header.name))
        when (section) {
            TemplateSection.Loading -> {
                BlockLoading(title)
            }

            is TemplateSection.Failed -> {
                BlockFailed(title, section.error, actions.onTryAgain)
            }

            is TemplateSection.Ready -> {
                TemplateChoices(section, header, actions)
            }

            TemplateSection.Hidden -> {}
        }
    }
}

@Composable
private fun TemplateChoices(
    section: TemplateSection.Ready,
    header: ContactHeader,
    actions: ContactEditActions,
) {
    val current = section.current
    val currentVersion = current?.versions?.firstOrNull { it.isCurrent }
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.edit_template_label, header.name),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val currentName = header.templateName ?: stringResource(R.string.edit_template_deleted)
        val versionText =
            currentVersion
                ?.takeIf { current.several }
                ?.let {
                    " · " +
                        stringResource(R.string.edit_template_version, it.number)
                }.orEmpty()
        Text(currentName + versionText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
    BodyText(stringResource(R.string.edit_template_consequences))
    TextButton(onClick = actions.onToggleConsequences, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(if (section.consequencesOpen) R.string.edit_template_show_less else R.string.edit_template_read_more))
    }
    if (section.consequencesOpen) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BodyText(stringResource(R.string.edit_template_lead, header.name))
            listOf(
                R.string.edit_template_consequence_move,
                R.string.edit_template_consequence_unused,
                R.string.edit_template_consequence_reminder,
                R.string.edit_template_consequence_name,
                R.string.edit_template_consequence_history,
            ).forEach { Bullet(stringResource(it)) }
        }
    }
    Column(Modifier.selectableGroup()) {
        section.choices.forEach { choice ->
            choice.versions.forEach { version ->
                val selected = section.chosen?.let { it.templateId == choice.id && it.versionId == version.id } ?: version.isCurrent
                TemplateRow(choice, version, selected, enabled = !section.changing) { actions.onChooseTemplate(choice.id, version.id) }
            }
        }
    }
    if (section.chosen != null) TemplatePreviewCard(section, header, actions)
    SaidLine(messageText(section.message))
}

@Composable
private fun TemplateRow(
    choice: TemplateChoice,
    version: TemplateVersionChoice,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val hint =
        when {
            !choice.several -> null
            version.isLatest -> stringResource(R.string.edit_template_latest)
            else -> version.publishedAt?.let { monthText(it) }
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.padding(start = 8.dp)) {
            val label =
                if (choice.several) {
                    choice.name + " · " +
                        stringResource(
                            R.string.edit_template_version,
                            version.number,
                        )
                } else {
                    choice.name
                }
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun monthText(millis: Long): String =
    DateFormat.getInstanceForSkeleton("yMMMM", LocalConfiguration.current.locales[0]).format(Date(millis))

@Composable
private fun TemplatePreviewCard(
    section: TemplateSection.Ready,
    header: ContactHeader,
    actions: ContactEditActions,
) {
    val template = section.chosenTemplate ?: return
    val version = section.chosenVersion
    Card {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val question =
                if (template.several && version != null) {
                    stringResource(R.string.edit_template_switch_version, header.name, template.name, version.number)
                } else {
                    stringResource(R.string.edit_template_switch, header.name, template.name)
                }
            // Announced when it appears below the choice, without moving focus.
            Text(
                question,
                style = MaterialTheme.typography.titleSmall,
                modifier =
                    Modifier.semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
            )
            BodyText(stringResource(R.string.edit_template_sentence, header.name))
            when (val preview = section.preview) {
                PreviewState.None -> {}

                PreviewState.Loading -> {
                    BlockLoading(question)
                }

                is PreviewState.Refused -> {
                    SaidLine(preview.text)
                }

                is PreviewState.Failed -> {
                    SaidLine(stringResource(preview.error.message))
                }

                is PreviewState.Ready -> {
                    PreviewContent(preview)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val changing = stringResource(R.string.edit_saving).takeIf { section.changing }
                val waiting =
                    when (val preview = section.preview) {
                        PreviewState.Loading, PreviewState.None -> stringResource(R.string.dashboard_section_loading, question)
                        is PreviewState.Refused -> preview.text
                        is PreviewState.Failed -> stringResource(preview.error.message)
                        is PreviewState.Ready -> null
                    }
                val canChange = section.preview is PreviewState.Ready && !section.changing
                Button(
                    onClick = actions.onChangeTemplate,
                    enabled = canChange,
                    modifier = Modifier.heightIn(min = 48.dp).reason(canChange, changing ?: waiting),
                ) { Text(stringResource(R.string.edit_template_change)) }
                TextButton(onClick = actions.onCancelTemplate, enabled = !section.changing, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.edit_template_cancel))
                }
            }
            SaidLine(null, progress = stringResource(R.string.edit_saving).takeIf { section.changing })
        }
    }
}

@Composable
private fun PreviewContent(preview: PreviewState.Ready) {
    Text(stringResource(R.string.edit_template_no_loss), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    BodyText(stringResource(R.string.edit_template_no_loss_body))
    preview.groups.forEach { group ->
        val heading =
            when (group.kind) {
                PreviewGroupKind.SetAside -> R.string.edit_template_set_aside
                PreviewGroupKind.BroughtBack -> R.string.edit_template_brought_back
                PreviewGroupKind.RemindersStopped -> R.string.edit_template_reminders_stopped
                PreviewGroupKind.RemindersRestarted -> R.string.edit_template_reminders_restarted
            }
        Text(stringResource(heading), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
        if (group.kind == PreviewGroupKind.SetAside) BodyText(stringResource(R.string.edit_template_set_aside_note))
        group.fields.forEach { field ->
            val section =
                field.section
                    .takeIf { it.isNotEmpty() }
                    ?.let { " — $it" }
                    .orEmpty()
            Bullet("${field.label}$section " + pluralStringResource(R.plurals.edit_template_answers, field.count, field.count))
        }
        group.reminders.forEach { Bullet(it) }
    }
    if (preview.hiddenCount > 0) BodyText(pluralStringResource(R.plurals.edit_template_hidden, preview.hiddenCount, preview.hiddenCount))
    BodyText(stringResource(R.string.edit_template_switch_back))
}

// Partial (US4)

@Composable
private fun PartialCard(
    uiState: ContactEditUiState,
    name: String,
    actions: ContactEditActions,
) {
    val refusal = uiState.partialRefusal
    Section(stringResource(R.string.edit_partial_title, name)) {
        BodyText(stringResource(R.string.edit_partial_lead))
        listOf(R.string.edit_partial_line_list, R.string.edit_partial_line_stays, R.string.edit_partial_line_back).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp).size(16.dp),
                )
                BodyText(stringResource(line, name))
            }
        }
        refusal?.let { BodyText(refusalText(it, name)) }
        val working = stringResource(R.string.edit_saving).takeIf { uiState.partial.working }
        SecondaryButton(
            stringResource(R.string.edit_partial_make),
            actions.onMakePartial,
            enabled = refusal == null && !uiState.partial.working,
            reason = working ?: refusal?.let { refusalText(it, name) },
        )
        SaidLine(messageText(uiState.partial.message), progress = working)
    }
}

@Composable
private fun refusalText(
    refusal: Refusal,
    name: String,
): String =
    when (refusal) {
        Refusal.Me -> stringResource(R.string.edit_partial_refused_me)
        Refusal.Archived -> stringResource(R.string.edit_partial_refused_archived, name)
    }

// Deletion (US2)

@Composable
private fun DeletionCard(
    uiState: ContactEditUiState,
    actions: ContactEditActions,
) {
    val refused = uiState.deletionRefusal != null
    val deleting = stringResource(R.string.edit_saving).takeIf { uiState.deletion.deleting }
    val refusal = stringResource(R.string.edit_delete_refused_me).takeIf { refused }
    Section(stringResource(R.string.edit_delete_title)) {
        BodyText(stringResource(if (refused) R.string.edit_delete_refused_me else R.string.edit_delete_description))
        Button(
            onClick = actions.onDelete,
            enabled = !refused && !uiState.deletion.deleting,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            modifier = Modifier.heightIn(min = 48.dp).reason(!refused && deleting == null, deleting ?: refusal),
        ) { Text(stringResource(R.string.edit_delete_button)) }
        SaidLine(messageText(uiState.deletion.message), progress = deleting)
    }
}

// Dialogs

@Composable
private fun EditDialogs(
    uiState: ContactEditUiState,
    actions: ContactEditActions,
) {
    val name = uiState.header?.name.orEmpty()
    when (uiState.dialog) {
        EditDialog.None -> {}

        EditDialog.Discard -> {
            Dialog(
                title = stringResource(R.string.edit_discard_title),
                body = null,
                confirm = stringResource(R.string.edit_discard),
                dismiss = stringResource(R.string.edit_keep_editing),
                onConfirm = actions.onDiscard,
                onDismiss = actions.onDismissDialog,
            )
        }

        EditDialog.RemovePhoto -> {
            Dialog(
                title = stringResource(R.string.edit_photo_remove_title, name),
                body = stringResource(R.string.edit_photo_remove_body),
                confirm = stringResource(R.string.edit_photo_remove),
                onConfirm = actions.onConfirmRemovePhoto,
                onDismiss = actions.onDismissDialog,
            )
        }

        EditDialog.MakePartial -> {
            val body = stringResource(R.string.edit_partial_confirm_body, name)
            val unreached = stringResource(R.string.edit_partial_unreached, name)
            Dialog(
                title = stringResource(R.string.edit_partial_confirm_title, name),
                body = if (uiState.partial.noRelationship) "$body\n\n$unreached" else body,
                confirm = stringResource(R.string.edit_partial_make),
                onConfirm = actions.onConfirmPartial,
                onDismiss = actions.onDismissDialog,
            )
        }

        EditDialog.Delete -> {
            Dialog(
                title = stringResource(R.string.edit_delete_confirm_title, name),
                body = stringResource(R.string.edit_delete_confirm_body),
                confirm = stringResource(R.string.edit_delete_button),
                onConfirm = actions.onConfirmDelete,
                onDismiss = actions.onDismissDialog,
                destructive = true,
            )
        }
    }
}

@Composable
private fun Dialog(
    title: String,
    body: String?,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String = stringResource(R.string.edit_dialog_cancel),
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        // Long bodies scroll at the largest font size.
        text = body?.let { { Text(it, Modifier.verticalScroll(rememberScrollState())) } },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(confirm, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(dismiss) } },
    )
}

@Composable
private fun ScreenMessage(
    text: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        SecondaryButton(action, onAction)
    }
}

// Previews

private const val EDIT_PREVIEW_NOW = 1_796_256_000_000L

private val previewName = ContactName(firstName = "Chandler", lastName = "Bing", nickname = "Chan")

private val previewEditHeader =
    previewHeader.copy(nameParts = previewName, structureVersionId = "v2", avatarUrl = "https://example.com/avatar", otherNameWays = true)

private val previewChoices =
    templateChoices(
        listOf(
            ContactTemplate(
                "t1",
                "Family",
                listOf(
                    PublishedVersion("v2", 2, EDIT_PREVIEW_NOW),
                    PublishedVersion(
                        "v1",
                        1,
                        EDIT_PREVIEW_NOW - 86_400_000L * 90,
                    ),
                ),
            ),
            ContactTemplate("t2", "Work", listOf(PublishedVersion("v5", 1, EDIT_PREVIEW_NOW))),
        ),
        currentVersionId = "v2",
    )

private val previewReady =
    ContactEditUiState(
        contact = EditContactState.Ready(previewEditHeader),
        name = NameSection(fields = previewName, baseline = previewName),
        template = TemplateSection.Ready(previewChoices),
    )

@Composable
private fun EditPreview(state: ContactEditUiState) {
    MonicaTheme { ContactEditScreen(state, ContactEditActions(), now = { EDIT_PREVIEW_NOW }) }
}

@Preview(name = "Ready, light", showBackground = true, heightDp = 2200)
@Preview(name = "Ready, dark", showBackground = true, heightDp = 2200, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ContactEditReadyPreview() = EditPreview(previewReady)

@Preview(name = "French", locale = "fr", showBackground = true, heightDp = 2200)
@Composable
private fun ContactEditFrenchPreview() = EditPreview(previewReady)

@Preview(name = "Saving and errors", showBackground = true, heightDp = 2200)
@Composable
private fun ContactEditErrorsPreview() =
    EditPreview(
        previewReady.copy(
            name =
                previewReady.name.copy(
                    fields = previewName.copy(lastName = ""),
                    fieldErrors = mapOf(NameField.FirstName to "The first name must not be greater than 255 characters."),
                ),
            photo = PhotoSection(working = PhotoWork.Uploading),
            deletion = DeletionSection(message = EditMessage.Failed(AuthError.Unreachable)),
        ),
    )

@Preview(name = "Template preview", showBackground = true, heightDp = 2600)
@Composable
private fun ContactEditTemplatePreview() =
    EditPreview(
        previewReady.copy(
            template =
                TemplateSection.Ready(
                    previewChoices,
                    chosen = TemplatePick("t2", "v5"),
                    consequencesOpen = true,
                    preview =
                        PreviewState.Ready(
                            previewGroups(
                                TemplatePreview(
                                    isChange = true,
                                    setAside = listOf(PreviewField("Birthday", "Important dates", 1)),
                                    remindersStopped = listOf("Birthday"),
                                ),
                            ),
                            hiddenCount = 2,
                        ),
                ),
        ),
    )

@Preview(name = "Offline, Me", showBackground = true, heightDp = 2200)
@Composable
private fun ContactEditOfflinePreview() =
    EditPreview(
        previewReady.copy(
            contact = EditContactState.Ready(previewEditHeader.copy(isMe = true), staleSince = EDIT_PREVIEW_NOW - 3_600_000L),
            template = TemplateSection.Failed(AuthError.Unreachable),
        ),
    )

@Preview(name = "Old copy, archived", showBackground = true, heightDp = 2200)
@Composable
private fun ContactEditOldCopyPreview() =
    EditPreview(
        ContactEditUiState(
            contact = EditContactState.Ready(previewHeader.copy(isArchived = true)),
            template = TemplateSection.Loading,
        ),
    )

@Preview(name = "Loading", showBackground = true)
@Composable
private fun ContactEditLoadingPreview() = EditPreview(ContactEditUiState())

@Preview(name = "Failed", showBackground = true)
@Composable
private fun ContactEditFailedPreview() = EditPreview(ContactEditUiState(contact = EditContactState.Failed(AuthError.Unavailable)))

@Preview(name = "Not found", showBackground = true)
@Composable
private fun ContactEditNotFoundPreview() = EditPreview(ContactEditUiState(contact = EditContactState.NotFound))

@Preview(name = "Delete dialog", showBackground = true)
@Composable
private fun ContactEditDeleteDialogPreview() = EditPreview(previewReady.copy(dialog = EditDialog.Delete))
