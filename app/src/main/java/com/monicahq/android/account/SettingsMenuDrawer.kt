/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monicahq.android.R
import com.monicahq.android.contact.Avatar
import com.monicahq.android.instance.instanceHost
import com.monicahq.android.ui.StaleNotice
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.vault.FaceCircle
import com.monicahq.android.vault.FaceShown

/** What the menu does when a row is chosen. */
class SettingsMenuActions(
    val onEntry: (SettingsEntry) -> Unit = {},
    val onInstanceSettings: () -> Unit = {},
    val onSignOut: () -> Unit = {},
)

/**
 * The settings menu, drawn in a modal drawer (specs/017-settings-menu-profile, contracts/screen.md):
 * who is signed in, every settings screen of the web app in its group, the instance settings and
 * Sign out. Stateless. [drawerState] gives the drawer its predictive Back.
 */
@Composable
fun SettingsMenuSheet(
    uiState: AccountUiState,
    drawerState: DrawerState,
    actions: SettingsMenuActions,
) {
    ModalDrawerSheet(drawerState = drawerState, drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SettingsMenuContent(uiState, actions)
    }
}

/** The menu's content, apart so it can be previewed without a drawer. */
@Composable
internal fun SettingsMenuContent(
    uiState: AccountUiState,
    actions: SettingsMenuActions,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.settings_menu_title)
    // Scrolls so that nothing is cut with the largest font.
    Column(
        modifier =
            modifier
                .semantics { paneTitle = title }
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
    ) {
        Header(uiState)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            settingsMenu().forEach { (group, entries) ->
                Text(
                    // Capitals only drawn: some voices spell a word stored in capitals.
                    text = stringResource(group.caption).uppercase(LocalConfiguration.current.locales[0]),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp).semantics { heading() },
                )
                entries.forEach { entry ->
                    if (entry.built) {
                        MenuItem(
                            label = stringResource(entry.label),
                            icon = entry.icon,
                            selected = uiState.current == entry,
                            onClick = { actions.onEntry(entry) },
                        )
                    } else {
                        ComingSoonItem(entry)
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            MenuItem(
                stringResource(R.string.welcome_instance_settings),
                R.drawable.ic_instance,
                selected = false,
                actions.onInstanceSettings,
            )
            MenuItem(stringResource(R.string.account_sign_out), R.drawable.ic_sign_out, selected = false, actions.onSignOut)
        }
    }
}

@Composable
private fun Header(uiState: AccountUiState) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            // One node for TalkBack: the name, then the address, which wraps rather than being cut.
            modifier = Modifier.semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Decorative: the name follows, and the initials would only be spelled out.
            Box(Modifier.clearAndSetSemantics {}) {
                FaceCircle(personFace(uiState.photo, uiState.initials), size = 48.dp, initialsSize = 16.sp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(uiState.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = uiState.email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (uiState.instanceUrl.isNotEmpty()) {
                    // Which instance, as the account sheet said: people may use several.
                    Text(
                        text = stringResource(R.string.account_connected, instanceHost(uiState.instanceUrl)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        StaleNotice(uiState.staleSince)
    }
}

@Composable
private fun MenuItem(
    label: String,
    icon: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    NavigationDrawerItem(
        label = { Text(label) },
        selected = selected,
        onClick = onClick,
        icon = { Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp)) },
        modifier = Modifier.heightIn(min = 48.dp),
        colors =
            NavigationDrawerItemDefaults.colors(
                unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                unselectedIconColor = MaterialTheme.colorScheme.onSurface,
            ),
    )
}

/**
 * An entry whose screen the app does not have yet: same place and size as the others, not clickable,
 * said in words and announced as disabled (research R2). No fading: the text keeps 4.5:1.
 */
@Composable
private fun ComingSoonItem(entry: SettingsEntry) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(NavigationDrawerItemDefaults.ItemPadding)
                .padding(PaddingValues(start = 16.dp, end = 24.dp))
                .semantics(mergeDescendants = true) { disabled() },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(entry.icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(entry.label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.settings_coming_soon),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The person's face: their photo, else their initials, else a person shape. */
internal fun personFace(
    photo: Avatar?,
    initials: String?,
): FaceShown =
    when {
        photo != null -> FaceShown.Photo(photo, initials)
        initials != null -> FaceShown.Initials(initials)
        else -> FaceShown.Person
    }

/** Signing out asks first: the person would have to log in again. */
@Composable
fun SignOutDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sign_out_title), modifier = Modifier.semantics { heading() }) },
        text = { Text(stringResource(R.string.sign_out_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.account_sign_out))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.sign_out_cancel))
            }
        },
    )
}

private val PREVIEW_NOW = 1_800_000_000_000L

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsMenuPreview() {
    MonicaTheme {
        SettingsMenuSheet(
            uiState =
                AccountUiState(
                    name = "Regis Freyd",
                    initials = "RF",
                    email = "regis@example.com",
                    instanceUrl = "https://app.monicahq.com",
                    current = SettingsEntry.Profile,
                ),
            drawerState = rememberDrawerState(DrawerValue.Open),
            actions = SettingsMenuActions(),
        )
    }
}

@Preview(name = "Long name, offline", fontScale = 2f)
@Composable
private fun SettingsMenuLongPreview() {
    MonicaTheme {
        SettingsMenuSheet(
            uiState =
                AccountUiState(
                    name = "Maria Aurelia de los Santos Fernández-Oliveira",
                    initials = "MF",
                    email = "maria.aurelia.de.los.santos@a-rather-long-domain.example.com",
                    staleSince = PREVIEW_NOW - 3_600_000,
                ),
            drawerState = rememberDrawerState(DrawerValue.Open),
            actions = SettingsMenuActions(),
        )
    }
}
