/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.welcome

import android.app.Activity
import android.content.res.Configuration
import android.security.KeyChain
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.instance.instanceHost
import com.monicahq.android.instance.normalizeInstanceUrl
import com.monicahq.android.ui.theme.MonicaTheme
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Connects [InstanceSheet] to its [InstanceSheetViewModel], and the certificate row to Android's chooser. */
@Composable
fun InstanceSheetRoute(
    state: InstanceSheetState,
    viewModel: InstanceSheetViewModel,
) {
    val activity = LocalActivity.current
    InstanceSheet(
        state = state,
        onDraftChange = viewModel::onDraftChange,
        onReset = viewModel::resetDraft,
        onDismiss = viewModel::dismiss,
        onSave = viewModel::save,
        onConfirmSwitch = viewModel::confirmSwitch,
        onCancelSwitch = viewModel::cancelSwitch,
        onChooseCertificate = {
            if (activity != null) chooseCertificate(activity, state.draft, viewModel::onCertificateChosen)
        },
        onRemoveCertificate = viewModel::removeCertificate,
    )
}

/**
 * Shows the system's certificate chooser for the instance at [draft], which also lets the person
 * install one. The system answers on another thread, so the result is handed back on the main one.
 */
private fun chooseCertificate(
    activity: Activity,
    draft: String,
    onChosen: (String?) -> Unit,
) {
    val address = normalizeInstanceUrl(draft, allowHttp = true)?.toHttpUrlOrNull()
    KeyChain.choosePrivateKeyAlias(
        activity,
        { alias -> activity.runOnUiThread { onChosen(alias) } },
        arrayOf("RSA", "EC"),
        null,
        address?.host,
        address?.port ?: -1,
        null,
    )
}

/**
 * The sheet where a person chooses the address of their Monica instance. The address is checked
 * before it is saved, and leaving the instance the person is signed in to asks first. Stateless:
 * everything comes from [state], every action goes back through the callbacks.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InstanceSheet(
    state: InstanceSheetState,
    onDraftChange: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onConfirmSwitch: () -> Unit,
    onCancelSwitch: () -> Unit,
    onChooseCertificate: () -> Unit,
    onRemoveCertificate: () -> Unit,
) {
    val fieldFocus = remember { FocusRequester() }
    val certificateFocus = remember { FocusRequester() }
    // A certificate problem is about the certificate, not the address: it is shown and focused there.
    val certificateError = state.error?.takeIf { it.isClientCertificate && state.showCertificate }
    // Moves focus to the field, so the error is read and the address can be corrected at once.
    LaunchedEffect(state.error, state.failedAttempts) {
        if (state.error != null) {
            // The sheet's window must be attached and laid out before the field can take focus.
            withFrameNanos {}
            (if (certificateError != null) certificateFocus else fieldFocus).requestFocus()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // The card colour sets the sheet apart from the page, which matters in dark theme.
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        val title = stringResource(R.string.instance_sheet_title)
        val errorMessage = state.error?.takeIf { it != certificateError }?.let { stringResource(it.message) }
        // Scrolls so that nothing is cut with the largest font or the keyboard open.
        Column(
            modifier =
                Modifier
                    .semantics { paneTitle = title }
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.instance_sheet_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = state.draft,
                onValueChange = onDraftChange,
                label = { Text(stringResource(R.string.instance_sheet_address)) },
                placeholder = { Text(stringResource(R.string.instance_sheet_placeholder)) },
                isError = errorMessage != null,
                readOnly = state.isChecking,
                // Not a live region: focus moves to the field, whose error semantics read it.
                supportingText = errorMessage?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                        autoCorrectEnabled = false,
                    ),
                keyboardActions = KeyboardActions(onDone = { onSave() }),
                shape = RoundedCornerShape(6.dp),
                // The design's hairline border is too faint for a control (3:1 needed). The focused
                // label is text (4.5:1 needed), which the dark theme's blue primary is not on a card.
                colors =
                    OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        focusedLabelColor = MaterialTheme.colorScheme.onBackground,
                    ),
                // Screen readers read this message instead of Material's generic "Invalid input".
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(fieldFocus)
                        .semantics { if (errorMessage != null) error(errorMessage) },
            )
            if (state.showCertificate) {
                CertificateChoiceRow(state, certificateError, certificateFocus, onChooseCertificate, onRemoveCertificate)
            }
            if (state.isChecking) {
                Row(
                    modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(R.string.instance_sheet_checking, instanceHost(state.draft)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            // Wraps onto two lines when the labels do not fit side by side (large font, long
            // translation). Buttons are 48 dp high rather than the design's 40 dp: touch targets.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                val textColors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)
                TextButton(onClick = onReset, enabled = !state.isChecking, colors = textColors, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.instance_sheet_reset))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss, colors = textColors, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.instance_sheet_cancel))
                    }
                    Button(onClick = onSave, enabled = !state.isChecking, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.instance_sheet_save))
                    }
                }
            }
        }
    }
    state.switchFrom?.let { current ->
        AlertDialog(
            onDismissRequest = onCancelSwitch,
            title = { Text(stringResource(R.string.instance_switch_title), modifier = Modifier.semantics { heading() }) },
            text = { Text(stringResource(R.string.instance_switch_message, current)) },
            confirmButton = {
                TextButton(onClick = onConfirmSwitch, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.instance_switch_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelSwitch, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.instance_sheet_cancel))
                }
            },
        )
    }
}

/** The optional client certificate of a self-hosted instance (specs/025): its name, and what can be done with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CertificateChoiceRow(
    state: InstanceSheetState,
    error: AuthError?,
    focus: FocusRequester,
    onChoose: () -> Unit,
    onRemove: () -> Unit,
) {
    val none = stringResource(R.string.instance_certificate_none)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // One line for a screen reader: "Client certificate, None" or the certificate's name.
        // A polite live region, so choosing or removing a certificate is announced wherever focus is.
        Column(modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(
                text = stringResource(R.string.instance_certificate_label),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = state.certificateAlias ?: none,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            val colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)
            TextButton(
                onClick = onChoose,
                enabled = !state.isChecking,
                colors = colors,
                modifier = Modifier.heightIn(min = 48.dp).focusRequester(focus),
            ) {
                Text(
                    stringResource(
                        if (state.certificateAlias ==
                            null
                        ) {
                            R.string.instance_certificate_choose
                        } else {
                            R.string.instance_certificate_choose_other
                        },
                    ),
                )
            }
            // Always there, disabled when nothing is chosen: removing never makes the focused button vanish.
            TextButton(
                onClick = onRemove,
                enabled = state.certificateAlias != null && !state.isChecking,
                colors = colors,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.instance_certificate_remove))
            }
        }
        if (error != null) {
            val message = stringResource(error.message)
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { error(message) },
            )
        }
        Text(
            text = stringResource(R.string.instance_certificate_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InstanceSheetPreview(state: InstanceSheetState) {
    MonicaTheme {
        InstanceSheet(
            state = state,
            onDraftChange = {},
            onReset = {},
            onDismiss = {},
            onSave = {},
            onConfirmSwitch = {},
            onCancelSwitch = {},
            onChooseCertificate = {},
            onRemoveCertificate = {},
        )
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InstanceSheetDraftPreview() {
    InstanceSheetPreview(InstanceSheetState(draft = "https://monica.example.com"))
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InstanceSheetCheckingPreview() {
    InstanceSheetPreview(InstanceSheetState(draft = "https://monica.example.com", isChecking = true))
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InstanceSheetErrorPreview() {
    InstanceSheetPreview(InstanceSheetState(draft = "http://monica.example.com", error = AuthError.HttpsRequired, failedAttempts = 1))
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InstanceSheetSwitchPreview() {
    InstanceSheetPreview(InstanceSheetState(draft = "https://monica.example.com", switchFrom = "my.monicahq.com"))
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InstanceSheetCertificateNonePreview() {
    InstanceSheetPreview(InstanceSheetState(draft = "https://monica.example.com", showCertificate = true))
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InstanceSheetCertificateChosenPreview() {
    InstanceSheetPreview(InstanceSheetState(draft = "https://monica.example.com", showCertificate = true, certificateAlias = "work-laptop"))
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InstanceSheetCertificateRequiredPreview() {
    InstanceSheetPreview(
        InstanceSheetState(
            draft = "https://monica.example.com",
            showCertificate = true,
            error = AuthError.CertificateRequired,
            failedAttempts = 1,
        ),
    )
}

@Preview(name = "Large font", fontScale = 2f)
@Composable
private fun InstanceSheetCertificateLargeFontPreview() {
    InstanceSheetPreview(InstanceSheetState(draft = "https://monica.example.com", showCertificate = true, certificateAlias = "work-laptop"))
}
