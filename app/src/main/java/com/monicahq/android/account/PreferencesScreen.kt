/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.ui.StaleNotice
import com.monicahq.android.ui.theme.MonicaTheme
import java.time.ZonedDateTime

/** Connects [PreferencesScreen] to its view model. */
@Composable
fun PreferencesRoute(
    onOpenMenu: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    viewModel: PreferencesViewModel = viewModel(factory = PreferencesViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    PreferencesScreen(
        uiState = uiState,
        bottomBar = bottomBar,
        actions =
            PreferencesActions(
                onOpenMenu = onOpenMenu,
                onTryAgain = viewModel::tryAgain,
                onOpenSheet = viewModel::openSheet,
                onCloseSheet = viewModel::closeSheet,
                onChoose = viewModel::choose,
                onVaultList = viewModel::setVaultList,
                onQuery = viewModel::queryChanged,
                onClearQuery = viewModel::clearQuery,
                onPickZone = viewModel::pickZone,
                onUseDevice = viewModel::useDevice,
                onOpenHelp = viewModel::openHelp,
                onCloseHelp = viewModel::closeHelp,
                onMessageShown = viewModel::messageShown,
            ),
    )
}

/** Everything Preferences can ask for. */
data class PreferencesActions(
    val onOpenMenu: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onOpenSheet: (PreferenceSheet) -> Unit = {},
    val onCloseSheet: () -> Unit = {},
    val onChoose: (PreferencesChange) -> Unit = {},
    val onVaultList: (Boolean) -> Unit = {},
    val onQuery: (String) -> Unit = {},
    val onClearQuery: () -> Unit = {},
    val onPickZone: (TimeZoneEntry) -> Unit = {},
    val onUseDevice: () -> Unit = {},
    val onOpenHelp: (PreferenceHelp) -> Unit = {},
    val onCloseHelp: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
)

/**
 * The person's preferences (specs/018-account-preferences/contracts/screen.md): language and
 * formats, the list of vaults and the time zone, as on the web. Stateless.
 */
@Composable
fun PreferencesScreen(
    uiState: PreferencesUiState,
    actions: PreferencesActions,
    modifier: Modifier = Modifier,
    bottomBar: @Composable () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val message = (uiState as? PreferencesUiState.Ready)?.message
    val messageText =
        when (message) {
            PreferencesMessage.PreferencesSaved -> {
                stringResource(R.string.preferences_saved) + "\n" + stringResource(R.string.preferences_saved_detail)
            }

            PreferencesMessage.TimezoneSaved -> {
                stringResource(R.string.preferences_time_zone_saved) + "\n" + stringResource(R.string.preferences_time_zone_saved_detail)
            }

            PreferencesMessage.VaultListShown -> {
                stringResource(R.string.preferences_vault_list_shown)
            }

            PreferencesMessage.VaultListHidden -> {
                stringResource(R.string.preferences_vault_list_hidden)
            }

            null -> {
                null
            }
        }
    LaunchedEffect(message) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText, withDismissAction = true)
            actions.onMessageShown()
        }
    }
    val title = stringResource(R.string.settings_preferences)
    Scaffold(
        modifier = modifier.fillMaxSize().semantics { paneTitle = title },
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { PreferencesTopBar(title, actions.onOpenMenu) },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val content = Modifier.padding(padding).fillMaxSize()
        when (uiState) {
            PreferencesUiState.Loading -> {
                val loading = stringResource(R.string.preferences_loading)
                Box(content, contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        Modifier.semantics {
                            contentDescription = loading
                            liveRegion = LiveRegionMode.Polite
                        },
                    )
                }
            }

            is PreferencesUiState.Failed -> {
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
                    OutlinedButton(onClick = actions.onTryAgain, border = strongBorder(), modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.profile_try_again))
                    }
                }
            }

            is PreferencesUiState.Ready -> {
                Column(content.verticalScroll(rememberScrollState())) {
                    StaleNotice(
                        uiState.staleSince,
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp),
                        now = uiState.now,
                    )
                    Column(
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(28.dp),
                    ) {
                        BodyText(stringResource(R.string.preferences_note))
                        FormatsSection(uiState, actions)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        VaultsSection(uiState, actions)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        TimeZoneSection(uiState, actions)
                    }
                }
                PreferenceSheets(uiState, actions)
                HelpDialog(uiState.help, actions.onCloseHelp)
            }
        }
    }
}

@Composable
private fun PreferencesTopBar(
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

/** A section's heading, with its help button when it has one, and a progress while it is saving. */
@Composable
private fun SectionHeading(
    title: String,
    sending: Boolean,
    help: PreferenceHelp? = null,
    helpLabel: String? = null,
    onHelp: (PreferenceHelp) -> Unit = {},
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (sending) {
            val saving = stringResource(R.string.preferences_sending)
            CircularProgressIndicator(Modifier.size(20.dp).semantics { contentDescription = saving }, strokeWidth = 2.dp)
        }
        if (help != null) {
            IconButton(onClick = { onHelp(help) }) {
                Icon(painterResource(R.drawable.ic_info), contentDescription = helpLabel, modifier = Modifier.size(20.dp))
            }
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

/** Why a section's controls are off, if they are: offline, or an instance without the endpoints. */
@Composable
private fun offReason(
    uiState: PreferencesUiState.Ready,
    needsEndpoints: Boolean,
): String? =
    when {
        !uiState.online -> stringResource(R.string.preferences_offline)
        needsEndpoints && !uiState.available -> stringResource(R.string.profile_instance_too_old)
        else -> null
    }

/** What a section says went wrong, in the error colour. Always composed, so TalkBack announces it. */
@Composable
private fun ErrorLine(
    error: PreferencesError?,
    section: PreferenceSection,
) {
    val text =
        when (error) {
            is PreferencesError.Refused -> error.message.takeIf { error.section == section }
            is PreferencesError.Failed -> stringResource(error.error.message).takeIf { error.section == section }
            null -> null
        }
    Box(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive }) {
        if (text != null) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
}

/** [text] marked as written in [language], so TalkBack reads it in that language's voice (WCAG 3.1.2). */
private fun spoken(
    text: String,
    language: String?,
): AnnotatedString =
    if (language == null) {
        AnnotatedString(text)
    } else {
        buildAnnotatedString { withStyle(SpanStyle(localeList = LocaleList(localeOf(language).toLanguageTag()))) { append(text) } }
    }

/** The theme's outline is too faint for a button's edge: the muted text colour keeps 3:1. */
@Composable
private fun strongBorder() = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant)

/** An inactive control says why. */
private fun Modifier.reason(
    enabled: Boolean,
    reason: String?,
): Modifier = if (!enabled && reason != null) semantics { stateDescription = reason } else this

/** One preference: a single element read as "title, value, description", which opens its choices. */
@Composable
private fun PreferenceRow(
    title: String,
    description: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    reason: String? = null,
    valueLanguage: String? = null,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) { if (!enabled && reason != null) stateDescription = reason }
                .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // The value on its own line: a long one never squeezes the title at the largest font.
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(
            spoken(value, valueLanguage),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        BodyText(description)
    }
}

// Language and formats (US2)

@Composable
private fun FormatsSection(
    uiState: PreferencesUiState.Ready,
    actions: PreferencesActions,
) {
    val off = offReason(uiState, needsEndpoints = true)
    val enabled = uiState.canChangeFormats
    val reason = off ?: stringResource(R.string.preferences_sending).takeIf { uiState.formatsWork == Work.Sending }
    Column {
        SectionHeading(stringResource(R.string.preferences_formats), sending = uiState.formatsWork == Work.Sending)
        PreferenceRow(
            stringResource(R.string.preferences_language),
            stringResource(R.string.preferences_language_description),
            uiState.language.label,
            enabled,
            { actions.onOpenSheet(PreferenceSheet.Language) },
            reason,
            valueLanguage = uiState.language.code,
        )
        PreferenceRow(
            stringResource(R.string.preferences_time_format),
            stringResource(R.string.preferences_time_format_description),
            stringResource(uiState.preferences.timeFormat.label),
            enabled,
            { actions.onOpenSheet(PreferenceSheet.TimeFormat) },
            reason,
        )
        PreferenceRow(
            stringResource(R.string.preferences_date_format),
            stringResource(R.string.preferences_date_format_description),
            (uiState.preferences.dateFormat?.label ?: R.string.preferences_follow_language).let { stringResource(it) } + " · " +
                uiState.dateValue,
            enabled,
            { actions.onOpenSheet(PreferenceSheet.DateFormat) },
            reason,
        )
        PreferenceRow(
            stringResource(R.string.preferences_number_format),
            stringResource(R.string.preferences_number_format_description),
            (uiState.preferences.numberFormat?.label ?: R.string.preferences_follow_language).let { stringResource(it) } + " · " +
                uiState.numberValue,
            enabled,
            { actions.onOpenSheet(PreferenceSheet.NumberFormat) },
            reason,
        )
        PreferenceRow(
            stringResource(R.string.preferences_links),
            stringResource(R.string.preferences_links_description),
            stringResource(
                if (uiState.preferences.usesReadableAddresses ==
                    false
                ) {
                    R.string.preferences_links_identifiers
                } else {
                    R.string.preferences_links_names
                },
            ),
            enabled,
            { actions.onOpenSheet(PreferenceSheet.Links) },
            reason,
        )
        val preview = uiState.preview
        Text(
            stringResource(R.string.preferences_preview, preview.time, preview.date, preview.language),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (off != null) BodyText(off, Modifier.padding(top = 8.dp))
        ErrorLine(uiState.error, PreferenceSection.Formats)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreferenceSheets(
    uiState: PreferencesUiState.Ready,
    actions: PreferencesActions,
) {
    when (uiState.sheet) {
        PreferenceSheet.None -> {
            Unit
        }

        PreferenceSheet.Language -> {
            OptionSheet(R.string.preferences_language_sheet, uiState.languageOptions, actions) {
                PreferencesChange.Locale(it)
            }
        }

        PreferenceSheet.TimeFormat -> {
            OptionSheet(
                R.string.preferences_time_format,
                uiState.timeOptions,
                actions,
            ) { PreferencesChange.Time(it) }
        }

        PreferenceSheet.DateFormat -> {
            OptionSheet(
                R.string.preferences_date_format,
                uiState.dateOptions,
                actions,
            ) { PreferencesChange.Date(it) }
        }

        PreferenceSheet.NumberFormat -> {
            OptionSheet(R.string.preferences_number_format, uiState.numberOptions, actions) {
                PreferencesChange.Number(it)
            }
        }

        PreferenceSheet.Links -> {
            OptionSheet(R.string.preferences_links, uiState.linkOptions, actions) { PreferencesChange.Links(it) }
        }
    }
}

/** The options of one preference, as radio buttons with their example; choosing one saves it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> OptionSheet(
    title: Int,
    options: List<PreferenceOption<T>>,
    actions: PreferencesActions,
    change: (T) -> PreferencesChange,
) {
    ModalBottomSheet(
        onDismissRequest = actions.onCloseSheet,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                stringResource(title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
            )
            Column(Modifier.selectableGroup()) {
                options.forEach { option ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .selectable(selected = option.selected, role = Role.RadioButton) { actions.onChoose(change(option.value)) }
                                .padding(horizontal = 24.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        RadioButton(selected = option.selected, onClick = null)
                        Column(Modifier.weight(1f)) {
                            Text(
                                spoken(option.text ?: stringResource(option.label), option.textLanguage),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (option.hint.isNotEmpty()) {
                                Text(
                                    option.hint,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// The list of vaults (US4)

@Composable
private fun VaultsSection(
    uiState: PreferencesUiState.Ready,
    actions: PreferencesActions,
) {
    val off = offReason(uiState, needsEndpoints = false)
    val shown = uiState.preferences.showsVaultList
    val enabled = uiState.canChangeVaultList
    Column {
        SectionHeading(
            stringResource(R.string.preferences_vaults),
            sending = uiState.vaultListWork == Work.Sending,
            help = PreferenceHelp.VaultList,
            helpLabel = stringResource(R.string.preferences_vault_list_help_label),
            onHelp = actions.onOpenHelp,
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = shown, enabled = enabled, role = Role.Switch, onValueChange = actions.onVaultList)
                    .semantics(mergeDescendants = true) {}
                    .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.preferences_vault_list),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                BodyText(stringResource(R.string.preferences_vault_list_description))
            }
            Switch(checked = shown, onCheckedChange = null, enabled = enabled)
        }
        if (off != null) BodyText(off)
        ErrorLine(uiState.error, PreferenceSection.VaultList)
    }
}

// The time zone (US3)

@Composable
private fun TimeZoneSection(
    uiState: PreferencesUiState.Ready,
    actions: PreferencesActions,
) {
    val searchOff = offReason(uiState, needsEndpoints = true)
    val sending = stringResource(R.string.preferences_sending).takeIf { uiState.timezoneWork == Work.Sending }
    val deviceOff = offReason(uiState, needsEndpoints = false) ?: sending
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(
            stringResource(R.string.preferences_time_zone),
            sending = uiState.timezoneWork == Work.Sending,
            help = PreferenceHelp.TimeZone,
            helpLabel = stringResource(R.string.preferences_time_zone_help_label),
            onHelp = actions.onOpenHelp,
        )
        Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.preferences_time_zone_current),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(uiState.timezone ?: "UTC", style = MaterialTheme.typography.bodyLarge, fontFamily = FontFamily.Monospace)
            BodyText(stringResource(R.string.preferences_time_zone_now, "UTC" + uiState.offset, uiState.clock))
        }
        val place = uiState.preferences.place
        val zone = uiState.timezone ?: "UTC"
        Text(
            if (place != null) {
                stringResource(R.string.preferences_time_zone_set_place, place, zone)
            } else {
                stringResource(R.string.preferences_time_zone_set, zone)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        val searchLabel = stringResource(R.string.preferences_time_zone_search)
        OutlinedTextField(
            value = uiState.query,
            onValueChange = actions.onQuery,
            enabled = uiState.canSearchZones,
            singleLine = true,
            label = { Text(searchLabel) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon =
                if (uiState.query.isNotEmpty()) {
                    {
                        IconButton(onClick = actions.onClearQuery) {
                            Icon(
                                painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.preferences_time_zone_clear),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                } else {
                    null
                },
            supportingText = { Text(searchOff ?: stringResource(R.string.preferences_time_zone_search_hint)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            // Disabled, the field would fade the line that says why: keep it readable.
            colors =
                OutlinedTextFieldDefaults.colors(
                    disabledSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            modifier = Modifier.fillMaxWidth(),
        )
        ZoneResults(uiState, actions)
        OutlinedButton(
            onClick = actions.onUseDevice,
            enabled = uiState.canUseDevice,
            border = strongBorder(),
            modifier = Modifier.heightIn(min = 48.dp).reason(uiState.canUseDevice, deviceOff),
        ) {
            Icon(painterResource(R.drawable.ic_place), contentDescription = null, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.preferences_use_device), modifier = Modifier.padding(start = 8.dp))
        }
        if (!uiState.online) BodyText(stringResource(R.string.preferences_offline))
        ErrorLine(uiState.error, PreferenceSection.TimeZone)
    }
}

/** The cities a search reaches, below the field; the count is said as it changes. */
@Composable
private fun ZoneResults(
    uiState: PreferencesUiState.Ready,
    actions: PreferencesActions,
) {
    val results = uiState.results
    val count =
        if (uiState.query.isBlank()) {
            ""
        } else if (results.isEmpty()) {
            stringResource(R.string.preferences_time_zone_no_result)
        } else {
            pluralStringResource(R.plurals.preferences_time_zone_results, results.size, results.size)
        }
    Box(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        if (count.isNotEmpty()) BodyText(count)
    }
    if (results.isEmpty()) return
    val selected = stringResource(R.string.preferences_selected)
    Column {
        results.forEach { zone ->
            val current = zone.timezone == uiState.timezone
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(enabled = uiState.canSearchZones, role = Role.Button) { actions.onPickZone(zone) }
                        .reason(uiState.canSearchZones, stringResource(R.string.preferences_sending))
                        .semantics(mergeDescendants = true) { if (current) stateDescription = selected }
                        .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(zone.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    BodyText(zone.timezone)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(uiState.clockOf(zone), style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                    BodyText(uiState.offsetOf(zone))
                }
                Box(Modifier.size(20.dp)) {
                    if (current) Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun HelpDialog(
    help: PreferenceHelp,
    onClose: () -> Unit,
) {
    val (title, text) =
        when (help) {
            PreferenceHelp.None -> return
            PreferenceHelp.TimeZone -> R.string.preferences_time_zone_help_title to R.string.preferences_time_zone_help
            PreferenceHelp.VaultList -> R.string.preferences_vault_list_help_title to R.string.preferences_vault_list_help
        }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title), modifier = Modifier.semantics { heading() }) },
        text = { Text(stringResource(text)) },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.preferences_close)) } },
    )
}

// Previews

private val previewNow = ZonedDateTime.parse("2026-12-07T13:05:00Z").toInstant().toEpochMilli()

private val previewReady =
    PreferencesUiState.Ready(
        preferences = AccountPreferences(locale = "en", usesReadableAddresses = true, place = "Paris, France"),
        timezone = "Europe/Paris",
        available = true,
        languages =
            listOf(
                Language("en", "English", "United States", DateFormat.MonthFirst, NumberFormat.CommaDot, isDefault = true),
                Language("fr_FR", "Français", "France", DateFormat.DayFirst, NumberFormat.SpaceComma),
            ),
        zones =
            listOf(
                TimeZoneEntry("Europe/Lisbon", "Lisbon", "Portugal"),
                TimeZoneEntry("Atlantic/Madeira", "Madeira", "Portugal"),
                TimeZoneEntry("Europe/Paris", "Paris", "France"),
            ),
        now = previewNow,
    )

@Preview(name = "Ready")
@Preview(name = "Ready, dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreferencesReadyPreview() {
    MonicaTheme { PreferencesScreen(previewReady, PreferencesActions()) }
}

@Preview(name = "Search")
@Composable
private fun PreferencesSearchPreview() {
    MonicaTheme { PreferencesScreen(previewReady.copy(query = "portugal"), PreferencesActions()) }
}

@Preview(name = "No result, refused")
@Composable
private fun PreferencesNoResultPreview() {
    MonicaTheme {
        PreferencesScreen(
            previewReady.copy(
                query = "zzz",
                error = PreferencesError.Refused(PreferenceSection.TimeZone, "That is not a time zone the application knows."),
            ),
            PreferencesActions(),
        )
    }
}

@Preview(name = "Offline copy")
@Preview(name = "Offline copy, dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreferencesOfflinePreview() {
    MonicaTheme { PreferencesScreen(previewReady.copy(staleSince = previewNow - 3_600_000, languages = emptyList()), PreferencesActions()) }
}

@Preview(name = "Older instance")
@Composable
private fun PreferencesOlderPreview() {
    MonicaTheme { PreferencesScreen(previewReady.copy(available = false, zones = emptyList()), PreferencesActions()) }
}

@Preview(name = "Date format sheet")
@Composable
private fun PreferencesSheetPreview() {
    MonicaTheme { PreferencesScreen(previewReady.copy(sheet = PreferenceSheet.DateFormat), PreferencesActions()) }
}

@Preview(name = "Help")
@Composable
private fun PreferencesHelpPreview() {
    MonicaTheme { PreferencesScreen(previewReady.copy(help = PreferenceHelp.TimeZone), PreferencesActions()) }
}

@Preview(name = "French, largest font", locale = "fr", fontScale = 2f)
@Composable
private fun PreferencesFrenchPreview() {
    MonicaTheme { PreferencesScreen(previewReady, PreferencesActions()) }
}
