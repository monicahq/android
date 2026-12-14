/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import android.content.res.Configuration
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.SignedInUser
import com.monicahq.android.ui.StaleNotice
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.vault.FaceCircle

/** Connects [ProfileScreen] to its view model and to the phone's photo picker. */
@Composable
fun ProfileRoute(
    onOpenMenu: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    viewModel: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> viewModel.photoPicked(uri?.toString()) }
    ProfileScreen(
        uiState = uiState,
        bottomBar = bottomBar,
        actions =
            ProfileActions(
                onOpenMenu = onOpenMenu,
                onTryAgain = viewModel::tryAgain,
                onChoosePhoto = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemovePhoto = viewModel::askRemovePhoto,
                onConfirmRemovePhoto = viewModel::confirmRemovePhoto,
                onNameChanged = viewModel::nameChanged,
                onSaveName = viewModel::saveName,
                onEmailChanged = viewModel::emailChanged,
                onSaveEmail = viewModel::saveEmail,
                onPasswordChanged = viewModel::passwordChanged,
                onTogglePassword = viewModel::togglePasswordVisible,
                onConfirmEmail = viewModel::confirmEmail,
                onDeleteAccount = viewModel::askDeleteAccount,
                onConfirmDelete = viewModel::confirmDeleteAccount,
                onDismissDialog = viewModel::dismissDialog,
                onMessageShown = viewModel::messageShown,
            ),
    )
}

/** Everything Profile can ask for. */
data class ProfileActions(
    val onOpenMenu: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onChoosePhoto: () -> Unit = {},
    val onRemovePhoto: () -> Unit = {},
    val onConfirmRemovePhoto: () -> Unit = {},
    val onNameChanged: (NameKey, String) -> Unit = { _, _ -> },
    val onSaveName: () -> Unit = {},
    val onEmailChanged: (String) -> Unit = {},
    val onSaveEmail: () -> Unit = {},
    val onPasswordChanged: (String) -> Unit = {},
    val onTogglePassword: () -> Unit = {},
    val onConfirmEmail: () -> Unit = {},
    val onDeleteAccount: () -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onDismissDialog: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
)

/**
 * The person's profile (specs/017-settings-menu-profile/contracts/screen.md): their photo, their
 * names, their email address and the deletion of their account, as on the web. Stateless.
 */
@Composable
fun ProfileScreen(
    uiState: ProfileUiState,
    actions: ProfileActions,
    modifier: Modifier = Modifier,
    now: () -> Long = System::currentTimeMillis,
    bottomBar: @Composable () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val message = (uiState as? ProfileUiState.Ready)?.message
    val messageText =
        when (message) {
            ProfileMessage.NameSaved -> stringResource(R.string.profile_name_saved)
            ProfileMessage.PhotoSaved -> stringResource(R.string.profile_photo_saved)
            ProfileMessage.PhotoRemoved -> stringResource(R.string.profile_photo_removed)
            ProfileMessage.EmailSaved -> stringResource(R.string.profile_email_saved)
            null -> null
        }
    LaunchedEffect(message) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText, withDismissAction = true)
            actions.onMessageShown()
        }
    }
    val title = stringResource(R.string.profile_title)
    Scaffold(
        modifier = modifier.fillMaxSize().semantics { paneTitle = title },
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { ProfileTopBar(title, actions.onOpenMenu) },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val content = Modifier.padding(padding).fillMaxSize()
        when (uiState) {
            ProfileUiState.Loading -> {
                val loading = stringResource(R.string.profile_loading)
                Box(content, contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.semantics { contentDescription = loading })
                }
            }

            is ProfileUiState.Failed -> {
                Column(
                    modifier = content.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        stringResource(uiState.error.message),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    SecondaryButton(stringResource(R.string.profile_try_again), actions.onTryAgain)
                }
            }

            is ProfileUiState.Ready -> {
                Column(content.imePadding().verticalScroll(rememberScrollState())) {
                    StaleNotice(
                        uiState.staleSince,
                        contentPadding =
                            androidx.compose.foundation.layout
                                .PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp),
                        now = now(),
                    )
                    Column(
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(32.dp),
                    ) {
                        PhotoSection(uiState, actions)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DetailsSection(uiState, actions)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        EmailSection(uiState, actions)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DeleteSection(uiState, actions)
                    }
                }
                ProfileDialogs(uiState, actions)
            }
        }
    }
}

@Composable
private fun ProfileTopBar(
    title: String,
    onOpenMenu: () -> Unit,
) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onOpenMenu) {
                Icon(
                    painterResource(R.drawable.ic_menu),
                    contentDescription = stringResource(R.string.settings_open_menu),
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

/** A section: its heading, then its content. */
@Composable
private fun Section(
    title: String,
    titleIsDanger: Boolean = false,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = if (titleIsDanger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        content()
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
 * Why a section's actions are off, if they are: offline, an instance without the endpoints, or an
 * account without a password. Null when they can be used.
 */
@Composable
private fun offReason(
    uiState: ProfileUiState.Ready,
    needsPassword: Boolean,
): String? =
    when {
        !uiState.online -> stringResource(R.string.profile_offline)
        !uiState.features.available -> stringResource(R.string.profile_instance_too_old)
        needsPassword && uiState.needsWeb -> stringResource(R.string.profile_no_password)
        else -> null
    }

/** What a section says went wrong, in the error colour. Always composed, so TalkBack announces it. */
@Composable
private fun ErrorLine(text: String?) {
    Box(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive }) {
        if (text != null) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun SecondaryButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    reason: String? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
        modifier = Modifier.heightIn(min = 48.dp).reason(enabled, reason),
    ) { Text(label) }
}

/** An inactive button says why. */
private fun Modifier.reason(
    enabled: Boolean,
    reason: String?,
): Modifier = if (!enabled && reason != null) semantics { stateDescription = reason } else this

// Photo (US3)

@Composable
private fun PhotoSection(
    uiState: ProfileUiState.Ready,
    actions: ProfileActions,
) {
    val progress =
        when (uiState.photoWork) {
            PhotoWork.Uploading -> stringResource(R.string.profile_photo_sending)
            PhotoWork.Removing -> stringResource(R.string.profile_photo_removing)
            PhotoWork.None -> null
        }
    val off = offReason(uiState, needsPassword = false)
    val uploadsOff = stringResource(R.string.profile_uploads_off).takeIf { off == null && !uiState.features.uploads }
    Section(stringResource(R.string.profile_photo_title)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val described = stringResource(R.string.profile_photo_description)
            val face = personFace(uiState.photo, uiState.initials)
            Box(
                if (uiState.photo != null) {
                    Modifier.clearAndSetSemantics { contentDescription = described }
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            ) {
                FaceCircle(face, size = 72.dp, initialsSize = 24.sp)
            }
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    stringResource(R.string.profile_photo_choose),
                    actions.onChoosePhoto,
                    enabled = uiState.canChoosePhoto,
                    reason = progress ?: off ?: uploadsOff,
                )
                if (uiState.hasPhoto) {
                    TextButton(
                        onClick = actions.onRemovePhoto,
                        enabled = uiState.canRemovePhoto,
                        modifier = Modifier.heightIn(min = 48.dp).reason(uiState.canRemovePhoto, progress ?: off),
                    ) { Text(stringResource(R.string.profile_photo_remove)) }
                }
            }
        }
        Box(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            if (progress != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = progress })
                    Text(progress, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        BodyText(stringResource(R.string.profile_photo_help))
        if (off != null) BodyText(off)
        val message = uiState.photoMessage
        ErrorLine(
            when (message) {
                PhotoMessage.TooBig -> stringResource(R.string.profile_photo_too_big)
                PhotoMessage.WrongType -> stringResource(R.string.profile_photo_wrong_type)
                PhotoMessage.Unreadable -> stringResource(R.string.profile_photo_unreadable)
                PhotoMessage.UploadsOff -> stringResource(R.string.profile_uploads_off)
                is PhotoMessage.Refused -> message.message
                is PhotoMessage.Failed -> stringResource(message.error.message)
                null -> uploadsOff
            },
        )
    }
}

// Details (US2)

@Composable
private fun DetailsSection(
    uiState: ProfileUiState.Ready,
    actions: ProfileActions,
) {
    val focus = remember { NameKey.entries.associateWith { FocusRequester() } }
    // After a refused save, the first field at fault takes focus.
    LaunchedEffect(uiState.nameErrors) {
        val first = NameKey.entries.firstOrNull { it in uiState.nameErrors } ?: return@LaunchedEffect
        withFrameNanos {}
        runCatching { focus.getValue(first).requestFocus() }
    }
    val sending = uiState.nameWork == Work.Sending
    val off = stringResource(R.string.profile_offline).takeIf { !uiState.online }
    Section(stringResource(R.string.profile_details_title)) {
        NameKey.entries.forEach { key ->
            val error = uiState.nameErrors[key]
            OutlinedTextField(
                value = if (key == NameKey.First) uiState.firstName else uiState.lastName,
                onValueChange = { actions.onNameChanged(key, it) },
                label = { Text(stringResource(if (key == NameKey.First) R.string.profile_first_name else R.string.profile_last_name)) },
                singleLine = true,
                enabled = uiState.online && !sending,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = if (key == NameKey.First) ImeAction.Next else ImeAction.Done,
                    ),
                keyboardActions = KeyboardActions(onDone = { if (uiState.canSaveName) actions.onSaveName() }),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(focus.getValue(key))
                        .semantics { contentType = if (key == NameKey.First) ContentType.PersonFirstName else ContentType.PersonLastName },
            )
        }
        if (off != null) BodyText(off)
        ErrorLine(uiState.nameError ?: uiState.nameFailure?.let { stringResource(it.message) })
        Button(
            onClick = actions.onSaveName,
            enabled = uiState.canSaveName,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).reason(uiState.canSaveName, off),
        ) {
            // The label stays while sending, so the button keeps its name.
            if (sending) {
                CircularProgressIndicator(Modifier.padding(end = 8.dp).size(16.dp).clearAndSetSemantics {}, strokeWidth = 2.dp)
            }
            Text(stringResource(R.string.profile_save_changes))
        }
    }
}

// Email address (US4)

@Composable
private fun EmailSection(
    uiState: ProfileUiState.Ready,
    actions: ProfileActions,
) {
    val off = offReason(uiState, needsPassword = true)
    val editable = uiState.online && uiState.features.available && uiState.features.hasPassword && uiState.emailWork == Work.Idle
    val error = uiState.emailError ?: uiState.emailFailure?.let { stringResource(it.message) }
    val focus = remember { FocusRequester() }
    // A refused address closes the password dialog: the field takes focus, so its error is read.
    LaunchedEffect(error) {
        if (error == null) return@LaunchedEffect
        withFrameNanos {}
        runCatching { focus.requestFocus() }
    }
    Section(stringResource(R.string.profile_email_title)) {
        OutlinedTextField(
            value = uiState.email,
            onValueChange = actions.onEmailChanged,
            label = { Text(stringResource(R.string.profile_email_title)) },
            singleLine = true,
            enabled = editable,
            isError = error != null,
            supportingText = { Text(error ?: stringResource(R.string.profile_email_help)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (uiState.canSaveEmail) actions.onSaveEmail() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentType = ContentType.EmailAddress },
        )
        if (!uiState.saved.emailVerified) BodyText(stringResource(R.string.profile_email_unverified))
        if (off != null) BodyText(off)
        Button(
            onClick = actions.onSaveEmail,
            enabled = uiState.canSaveEmail,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).reason(uiState.canSaveEmail, off),
        ) { Text(stringResource(R.string.profile_email_save)) }
    }
}

// Delete your account (US5)

@Composable
private fun DeleteSection(
    uiState: ProfileUiState.Ready,
    actions: ProfileActions,
) {
    val off = offReason(uiState, needsPassword = true)
    Section(stringResource(R.string.profile_delete_title), titleIsDanger = true) {
        BodyText(stringResource(R.string.profile_delete_text))
        if (off != null) BodyText(off)
        Button(
            onClick = actions.onDeleteAccount,
            enabled = uiState.canDeleteAccount,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            modifier = Modifier.heightIn(min = 48.dp).reason(uiState.canDeleteAccount, off),
        ) { Text(stringResource(R.string.profile_delete_title)) }
    }
}

// Dialogs

@Composable
private fun ProfileDialogs(
    uiState: ProfileUiState.Ready,
    actions: ProfileActions,
) {
    when (uiState.dialog) {
        ProfileDialog.None -> {}

        ProfileDialog.RemovePhoto -> {
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = { Text(stringResource(R.string.profile_photo_remove_title), modifier = Modifier.semantics { heading() }) },
                confirmButton = {
                    TextButton(onClick = actions.onConfirmRemovePhoto, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.profile_photo_remove), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = actions.onDismissDialog, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.profile_photo_keep))
                    }
                },
            )
        }

        ProfileDialog.EmailPassword -> {
            PasswordDialog(
                uiState = uiState,
                actions = actions,
                title = stringResource(R.string.profile_password_title),
                text = listOf(stringResource(R.string.profile_password_email_text)),
                confirm = stringResource(R.string.profile_email_save),
                onConfirm = actions.onConfirmEmail,
                destructive = false,
                busy = uiState.emailWork == Work.Sending,
            )
        }

        ProfileDialog.DeleteAccount -> {
            PasswordDialog(
                uiState = uiState,
                actions = actions,
                title = stringResource(R.string.profile_delete_dialog_title),
                text =
                    listOfNotNull(
                        stringResource(R.string.profile_delete_dialog_text),
                        stringResource(R.string.profile_delete_subscription).takeIf { uiState.features.hasSubscription },
                    ),
                confirm = stringResource(R.string.profile_delete_confirm),
                onConfirm = actions.onConfirmDelete,
                destructive = true,
                busy = uiState.deleting,
            )
        }
    }
}

/** Asks for the password before a guarded change. The password lives only while it is open. */
@Composable
private fun PasswordDialog(
    uiState: ProfileUiState.Ready,
    actions: ProfileActions,
    title: String,
    text: List<String>,
    confirm: String,
    onConfirm: () -> Unit,
    destructive: Boolean,
    busy: Boolean,
) {
    val focus = remember { FocusRequester() }
    val error = uiState.passwordError ?: uiState.passwordFailure?.let { stringResource(it.message) }
    // On opening, and again after a refusal: the field takes focus back, so its error is read.
    LaunchedEffect(error) {
        withFrameNanos {}
        runCatching { focus.requestFocus() }
    }
    AlertDialog(
        onDismissRequest = actions.onDismissDialog,
        title = { Text(title, modifier = Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                text.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                OutlinedTextField(
                    value = uiState.password,
                    onValueChange = actions.onPasswordChanged,
                    label = { Text(stringResource(R.string.profile_password_label)) },
                    singleLine = true,
                    enabled = !busy,
                    isError = error != null,
                    supportingText = { Text(error ?: stringResource(R.string.profile_password_help)) },
                    visualTransformation = if (uiState.passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (uiState.canConfirmPassword) onConfirm() }),
                    trailingIcon = {
                        IconToggleButton(checked = uiState.passwordVisible, onCheckedChange = { actions.onTogglePassword() }) {
                            Icon(
                                painterResource(if (uiState.passwordVisible) R.drawable.ic_eye_off else R.drawable.ic_eye),
                                contentDescription = stringResource(R.string.profile_password_show),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentType = ContentType.Password },
                )
                val checking = stringResource(R.string.profile_password_checking)
                Box(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    if (busy) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(Modifier.fillMaxWidth().clearAndSetSemantics {})
                            Text(checking, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = uiState.canConfirmPassword,
                colors =
                    if (destructive) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(confirm) }
        },
        dismissButton = {
            TextButton(onClick = actions.onDismissDialog, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.profile_cancel))
            }
        },
    )
}

// Previews

private const val PROFILE_PREVIEW_NOW = 1_796_256_000_000L

private val previewUser =
    SignedInUser(id = "7", name = "Regis Freyd", email = "regis@example.com", firstName = "Regis", lastName = "Freyd")

private val previewReady =
    ProfileUiState.Ready(
        initials = "RF",
        saved = previewUser,
        firstName = "Regis",
        lastName = "Freyd",
        email = "regis@example.com",
        features = ProfileFeatures(available = true, uploads = true, hasPassword = true, hasSubscription = false),
    )

@Preview(name = "Profile, light", showBackground = true)
@Preview(name = "Profile, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ProfilePreview() {
    MonicaTheme { ProfileScreen(previewReady, ProfileActions(), now = { PROFILE_PREVIEW_NOW }) }
}

@Preview(name = "Profile, offline copy, largest font", showBackground = true, fontScale = 2f)
@Composable
private fun ProfileOfflinePreview() {
    MonicaTheme {
        ProfileScreen(
            previewReady.copy(staleSince = PROFILE_PREVIEW_NOW - 3_600_000, saved = previewUser.copy(emailVerified = false)),
            ProfileActions(),
            now = { PROFILE_PREVIEW_NOW },
        )
    }
}

@Preview(name = "Profile, delete dialog", showBackground = true)
@Composable
private fun ProfileDeletePreview() {
    MonicaTheme {
        ProfileScreen(
            previewReady.copy(
                dialog = ProfileDialog.DeleteAccount,
                password = "secret",
                features = previewReady.features.copy(hasSubscription = true),
            ),
            ProfileActions(),
            now = { PROFILE_PREVIEW_NOW },
        )
    }
}
