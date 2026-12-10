/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.knowledge

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.contact.Avatar
import com.monicahq.android.ui.StaleNotice
import com.monicahq.android.ui.relativeTime
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.vault.TopBarButton
import com.monicahq.android.vault.Vault
import com.monicahq.android.vault.VaultColour
import com.monicahq.android.vault.VaultNavigationBar
import com.monicahq.android.vault.VaultSwitcherState
import com.monicahq.android.vault.VaultTab
import com.monicahq.android.vault.VaultTopBar
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What the Knowledge screen can ask for; every action is a plain function of the screen's parent. */
data class KnowledgeActions(
    val onAccountClick: () -> Unit = {},
    val onOpenSwitcher: () -> Unit = {},
    val onCloseSwitcher: () -> Unit = {},
    val onOpenVault: (String) -> Unit = {},
    val onAllVaults: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onDashboard: () -> Unit = {},
    val onPeople: () -> Unit = {},
    /** A note, by its id and the title it is listed under. */
    val onNote: (String, String) -> Unit = { _, _ -> },
    val onRefresh: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onRefreshErrorShown: () -> Unit = {},
)

/** Connects [KnowledgeScreen] to its view model. */
@Composable
fun KnowledgeRoute(
    vaultId: String,
    accountInitials: String?,
    accountPhoto: Avatar? = null,
    onAccountClick: () -> Unit,
    onOpenVault: (String) -> Unit,
    onAllVaults: () -> Unit,
    onSearch: () -> Unit,
    onDashboard: () -> Unit,
    onPeople: () -> Unit,
    onNote: (String, String) -> Unit,
    viewModel: KnowledgeViewModel = viewModel(key = "knowledge-$vaultId", factory = KnowledgeViewModel.factory(vaultId)),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back from a note: a note found deleted there leaves the list.
    LifecycleResumeEffect(viewModel) {
        viewModel.shown()
        onPauseOrDispose {}
    }
    KnowledgeScreen(
        uiState = uiState,
        accountInitials = accountInitials,
        accountPhoto = accountPhoto,
        actions =
            KnowledgeActions(
                onAccountClick = onAccountClick,
                onOpenSwitcher = viewModel::openSwitcher,
                onCloseSwitcher = viewModel::closeSwitcher,
                onOpenVault = { id ->
                    viewModel.closeSwitcher()
                    if (id != vaultId) onOpenVault(id)
                },
                onAllVaults = {
                    viewModel.closeSwitcher()
                    onAllVaults()
                },
                onSearch = onSearch,
                onDashboard = onDashboard,
                onPeople = onPeople,
                onNote = onNote,
                onRefresh = viewModel::refresh,
                onTryAgain = viewModel::tryAgain,
                onRefreshErrorShown = viewModel::refreshErrorShown,
            ),
    )
}

/** The vault's Knowledge, as the web's Contents (specs/020-knowledge-folders-notes/contracts/screen.md). */
@Composable
fun KnowledgeScreen(
    uiState: KnowledgeUiState,
    actions: KnowledgeActions,
    modifier: Modifier = Modifier,
    accountInitials: String? = null,
    accountPhoto: Avatar? = null,
    now: () -> Long = System::currentTimeMillis,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val refreshError = uiState.refreshError?.let { stringResource(it.message) }
    LaunchedEffect(refreshError) {
        if (refreshError != null) {
            snackbarHostState.showSnackbar(refreshError)
            actions.onRefreshErrorShown()
        }
    }
    val title = stringResource(R.string.knowledge_title)
    Scaffold(
        modifier = modifier.fillMaxSize().semantics { paneTitle = title },
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            VaultTopBar(
                switcher =
                    VaultSwitcherState(
                        vault = uiState.vault,
                        open = uiState.switcherOpen,
                        vaults = uiState.vaults,
                        onOpen = actions.onOpenSwitcher,
                        onClose = actions.onCloseSwitcher,
                        onOpenVault = actions.onOpenVault,
                        onAllVaults = actions.onAllVaults,
                    ),
                accountInitials = accountInitials,
                accountPhoto = accountPhoto,
                onAccountClick = actions.onAccountClick,
                trailing = TopBarButton(R.drawable.ic_search, R.string.dashboard_search, actions.onSearch),
            )
        },
        bottomBar = {
            VaultNavigationBar(VaultTab.Knowledge, onDashboard = actions.onDashboard, onPeople = actions.onPeople, onKnowledge = {})
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val content = Modifier.padding(padding).fillMaxSize()
        if (uiState.contents == ContentsState.VaultNotFound) {
            KnowledgeMessage(
                stringResource(R.string.vault_not_found),
                stringResource(R.string.vault_back_to_list),
                actions.onAllVaults,
                content,
            )
        } else {
            Contents(uiState, actions, now(), content)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Contents(
    uiState: KnowledgeUiState,
    actions: KnowledgeActions,
    now: Long,
    modifier: Modifier = Modifier,
) {
    val refresh = CustomAccessibilityAction(stringResource(R.string.vaults_refresh)) { actions.onRefresh().let { true } }
    Column(modifier) {
        // Outside the list: visible and announced even when the list is scrolled.
        StaleNotice(
            staleSince = (uiState.contents as? ContentsState.Loaded)?.staleSince,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp),
            now = now,
        )
        PullToRefreshBox(isRefreshing = uiState.refreshing, onRefresh = actions.onRefresh, modifier = Modifier.weight(1f)) {
            LazyColumn(
                // The pull gesture has an alternative in TalkBack's and Switch Access's actions.
                modifier = Modifier.fillMaxSize().semantics { customActions = listOf(refresh) },
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                val contents = (uiState.contents as? ContentsState.Loaded)?.contents
                item(key = "header") { Header(contents, refresh) }
                when (val state = uiState.contents) {
                    ContentsState.Loading -> item(key = "loading") { KnowledgeLoading(stringResource(R.string.knowledge_loading)) }
                    is ContentsState.Failed -> item(key = "failed") { KnowledgeFailed(state.error, actions.onTryAgain) }
                    ContentsState.VaultNotFound -> Unit
                    is ContentsState.Loaded -> folders(state.contents, actions, now)
                }
            }
        }
    }
}

private fun LazyListScope.folders(
    contents: KnowledgeContents,
    actions: KnowledgeActions,
    now: Long,
) {
    if (contents.folders.isEmpty()) {
        item(key = "empty") { Empty() }
        return
    }
    contents.folders.forEach { folder ->
        item(key = "folder:${folder.id}") { FolderHeader(folder) }
        if (folder.documents.isEmpty()) {
            item(key = "folder-empty:${folder.id}") {
                Text(
                    text = stringResource(R.string.knowledge_folder_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        folder.documents.forEach { document ->
            item(key = "document:${folder.id}:${document::class.simpleName}:${document.id}") {
                when (document) {
                    is Document.Note -> NoteRow(document, now) { actions.onNote(document.id, document.title) }
                    is Document.ListDoc -> ListRow(document)
                }
            }
        }
    }
}

@Composable
private fun Header(
    contents: KnowledgeContents?,
    refresh: CustomAccessibilityAction,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.knowledge_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            // TalkBack does not focus the list itself: the pull's alternative is offered here too.
            modifier =
                Modifier.semantics {
                    heading()
                    customActions = listOf(refresh)
                },
        )
        if (contents != null && contents.folders.isNotEmpty()) {
            Text(
                text =
                    stringResource(
                        R.string.knowledge_summary,
                        pluralStringResource(R.plurals.knowledge_folders, contents.folders.size, contents.folders.size),
                        pluralStringResource(R.plurals.knowledge_notes, contents.noteCount, contents.noteCount),
                        pluralStringResource(R.plurals.knowledge_lists, contents.listCount, contents.listCount),
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { customActions = listOf(refresh) },
            )
        }
    }
}

/** The folder's name, a heading, with how much it holds. */
@Composable
private fun FolderHeader(folder: FolderContents) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp)
                .semantics(mergeDescendants = true) { heading() },
    ) {
        HorizontalDivider(Modifier.padding(bottom = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = folder.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (folder.documents.isNotEmpty()) {
            Text(
                text = pluralStringResource(R.plurals.knowledge_folder_count, folder.documents.size, folder.documents.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A note: opens it. Read as one element, the exact moment it was edited included. */
@Composable
private fun NoteRow(
    note: Document.Note,
    now: Long,
    onClick: () -> Unit,
) {
    val kind = stringResource(R.string.knowledge_note)
    val edited = note.editedAt?.let { stringResource(R.string.knowledge_edited, relativeTime(it, now)) }
    val supporting = edited?.let { stringResource(R.string.knowledge_two_parts, kind, it) } ?: kind
    val spoken = "${note.title}, $supporting"
    val exact = note.editedAt?.let { exactMoment(it) }
    DocumentRow(
        icon = R.drawable.ic_file,
        title = note.title,
        supporting = supporting,
        dimmed = false,
        modifier =
            Modifier
                .clickable(onClick = onClick)
                .clearAndSetSemantics {
                    contentDescription = spoken
                    // The exact moment, as on the logs.
                    if (exact != null) stateDescription = exact
                    role = Role.Button
                    onClick { onClick().let { true } }
                },
    )
}

/** A list: not in the app yet, which is written, not only shown by its dimmer look. */
@Composable
private fun ListRow(list: Document.ListDoc) {
    val supporting =
        stringResource(R.string.knowledge_two_parts, stringResource(R.string.knowledge_list), stringResource(R.string.knowledge_not_in_app))
    DocumentRow(
        icon = R.drawable.ic_list,
        title = list.title,
        supporting = supporting,
        dimmed = true,
        modifier = Modifier.clearAndSetSemantics { contentDescription = "${list.title}, $supporting" },
    )
}

@Composable
private fun DocumentRow(
    icon: Int,
    title: String,
    supporting: String,
    dimmed: Boolean,
    modifier: Modifier = Modifier,
) {
    // Dimmed with the secondary text colour, never with transparency: the text keeps its contrast.
    val titleColour = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = titleColour)
            Text(text = supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Empty() {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 48.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.knowledge_empty_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.knowledge_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** "10 Dec 2026, 12:04", in the phone's zone and language: what TalkBack adds to "Edited 2 days ago". */
@Composable
internal fun exactMoment(at: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(at, locale) {
        DateTimeFormatter
            .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale)
            .format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))
    }
}

// Shared with the note screen.

@Composable
internal fun KnowledgeLoading(label: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            Modifier.semantics {
                contentDescription = label
                liveRegion = LiveRegionMode.Polite
            },
        )
    }
}

@Composable
internal fun KnowledgeFailed(
    error: AuthError,
    onTryAgain: () -> Unit,
) {
    KnowledgeMessage(stringResource(error.message), stringResource(R.string.knowledge_try_again), onTryAgain, Modifier.fillMaxWidth())
}

@Composable
internal fun KnowledgeMessage(
    text: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        OutlinedButton(
            onClick = onAction,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(action)
        }
    }
}

// Previews

internal const val KNOWLEDGE_PREVIEW_NOW = 1_796_256_000_000L
private const val DAY = 86_400_000L

private val previewVault = Vault("v1", "Personal", null, VaultColour.Blue, isDefault = true, contactCount = 25)

private val previewContents =
    KnowledgeContents(
        listOf(
            FolderContents(
                "f1",
                "Home",
                listOf(
                    Document.ListDoc("l1", "Books we have read"),
                    Document.Note("n1", "Paint colours in the kitchen, and the shop that mixes them", KNOWLEDGE_PREVIEW_NOW - 2 * DAY),
                    Document.Note("n2", "Wifi", null),
                ),
            ),
            FolderContents("f2", "Travel", listOf(Document.Note("n3", "Japan in April", KNOWLEDGE_PREVIEW_NOW - 3_600_000))),
            FolderContents("f3", "Health", emptyList()),
        ),
    )

@Composable
private fun Preview(state: KnowledgeUiState) {
    MonicaTheme { KnowledgeScreen(uiState = state, actions = KnowledgeActions(), accountInitials = "MS", now = { KNOWLEDGE_PREVIEW_NOW }) }
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun KnowledgeLoadedPreview() = Preview(KnowledgeUiState(vault = previewVault, contents = ContentsState.Loaded(previewContents)))

@Preview(name = "French", showSystemUi = true, locale = "fr")
@Composable
private fun KnowledgeFrenchPreview() = Preview(KnowledgeUiState(vault = previewVault, contents = ContentsState.Loaded(previewContents)))

@Preview(name = "Offline", showSystemUi = true)
@Preview(name = "Offline, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun KnowledgeOfflinePreview() =
    Preview(
        KnowledgeUiState(
            vault = previewVault,
            contents =
                ContentsState.Loaded(
                    previewContents,
                    staleSince =
                        KNOWLEDGE_PREVIEW_NOW - 3 * DAY,
                ),
        ),
    )

@Preview(name = "Empty", showSystemUi = true)
@Preview(name = "Empty, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun KnowledgeEmptyPreview() =
    Preview(KnowledgeUiState(vault = previewVault, contents = ContentsState.Loaded(KnowledgeContents(emptyList()))))

@Preview(name = "Loading", showSystemUi = true)
@Composable
private fun KnowledgeLoadingPreview() = Preview(KnowledgeUiState(vault = previewVault))

@Preview(name = "Failed", showSystemUi = true)
@Preview(name = "Failed, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun KnowledgeFailedPreview() =
    Preview(KnowledgeUiState(vault = previewVault, contents = ContentsState.Failed(AuthError.Unreachable)))
