/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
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
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.ui.StaleNotice
import com.monicahq.android.ui.agoText
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.ui.theme.colours
import com.monicahq.android.vault.FaceCircle
import com.monicahq.android.vault.TopBarButton
import com.monicahq.android.vault.Vault
import com.monicahq.android.vault.VaultColour
import com.monicahq.android.vault.VaultNavigationBar
import com.monicahq.android.vault.VaultSwitcherState
import com.monicahq.android.vault.VaultTab
import com.monicahq.android.vault.VaultTopBar
import com.monicahq.android.vault.faceShown
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import java.time.ZoneId

/** Connects [PeopleScreen] to its view model. */
@Composable
fun PeopleRoute(
    vaultId: String,
    accountInitials: String?,
    /** The person's photo on the account button, once fetched (specs/017). */
    accountPhoto: Avatar? = null,
    onAccountClick: () -> Unit,
    onOpenVault: (String) -> Unit,
    onAllVaults: () -> Unit,
    onDashboard: () -> Unit,
    onKnowledge: () -> Unit,
    onContact: (String) -> Unit,
    deletedName: String? = null,
    viewModel: PeopleViewModel = viewModel(key = "people-$vaultId", factory = PeopleViewModel.factory(vaultId, deletedName)),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    PeopleScreen(
        uiState = uiState,
        accountInitials = accountInitials,
        accountPhoto = accountPhoto,
        actions =
            PeopleActions(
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
                onDashboard = onDashboard,
                onKnowledge = onKnowledge,
                onContact = onContact,
                onSearch = viewModel::search,
                onFilter = viewModel::selectFilter,
                onVisibleUntil = viewModel::visibleUntil,
                onTryAgainLoadMore = viewModel::tryAgainLoadMore,
                onRefresh = viewModel::refresh,
                onRefreshErrorShown = viewModel::refreshErrorShown,
                onTryAgain = viewModel::tryAgain,
                onDeletedShown = viewModel::deletedShown,
            ),
    )
}

/** Everything the People screen can ask for. */
data class PeopleActions(
    val onAccountClick: () -> Unit = {},
    val onOpenSwitcher: () -> Unit = {},
    val onCloseSwitcher: () -> Unit = {},
    val onOpenVault: (String) -> Unit = {},
    val onAllVaults: () -> Unit = {},
    val onDashboard: () -> Unit = {},
    val onKnowledge: () -> Unit = {},
    val onContact: (String) -> Unit = {},
    val onSearch: (String) -> Unit = {},
    val onFilter: (PeopleFilter) -> Unit = {},
    val onVisibleUntil: (Int) -> Unit = {},
    val onTryAgainLoadMore: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRefreshErrorShown: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onDeletedShown: () -> Unit = {},
)

/**
 * The people of a vault, as in the design "Android · People": the vault's top bar, the title with
 * how many people are shown, the search, the filters, then the rows in the web's runs. Statistics,
 * sorting, a person's page and the other places of the vault are shown disabled until their screens
 * exist (specs/007-people-list/research.md, R12). Stateless.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(
    uiState: PeopleUiState,
    accountInitials: String?,
    /** The person's photo on the account button, once fetched (specs/017). */
    accountPhoto: Avatar? = null,
    actions: PeopleActions,
    modifier: Modifier = Modifier,
    /** The time "last spoke" is counted from; previews fix it. */
    now: () -> Long = System::currentTimeMillis,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val refreshFailed = stringResource(R.string.people_refresh_failed)
    LaunchedEffect(uiState.refreshError) {
        if (uiState.refreshError != null) {
            snackbarHostState.showSnackbar(refreshFailed, withDismissAction = true, duration = SnackbarDuration.Long)
            actions.onRefreshErrorShown()
        }
    }
    val deleted =
        uiState.deletedName?.let { stringResource(R.string.people_deleted, it) + " " + stringResource(R.string.people_deleted_description) }
    LaunchedEffect(uiState.deletedName) {
        if (deleted != null) {
            snackbarHostState.showSnackbar(deleted, withDismissAction = true, duration = SnackbarDuration.Long)
            actions.onDeletedShown()
        }
    }
    val title = stringResource(R.string.people_title)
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
                trailing = TopBarButton(R.drawable.ic_statistics, R.string.people_statistics),
            )
        },
        bottomBar = {
            VaultNavigationBar(
                VaultTab.People,
                onDashboard = actions.onDashboard,
                onPeople = {},
                onKnowledge = actions.onKnowledge,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val content = Modifier.padding(padding).fillMaxSize()
        if (uiState.list == ListState.VaultNotFound) {
            Message(stringResource(R.string.vault_not_found), stringResource(R.string.vault_back_to_list), actions.onAllVaults, content)
        } else {
            People(uiState, actions, now(), content)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun People(
    uiState: PeopleUiState,
    actions: PeopleActions,
    now: Long,
    modifier: Modifier = Modifier,
) {
    val refreshLabel = stringResource(R.string.vaults_refresh)
    val refresh = CustomAccessibilityAction(refreshLabel) { actions.onRefresh().let { true } }
    val listState = rememberLazyListState()
    val groups = uiState.groups
    // Which row each list item is, so the view model hears how far the person scrolled.
    val rowIndex = remember(groups) { groups.flatMap { it.rows }.withIndex().associate { (index, row) -> rowKey(row.id) to index } }
    val onVisibleUntil by rememberUpdatedState(actions.onVisibleUntil)
    LaunchedEffect(listState, rowIndex) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo
                .lastOrNull { it.key in rowIndex }
                ?.key
        }.filterNotNull()
            .distinctUntilChanged()
            .collect { key -> rowIndex[key]?.let(onVisibleUntil) }
    }
    Column(modifier) {
        // Outside the list: visible and announced even when the list is scrolled.
        StaleNotice(
            staleSince = (uiState.list as? ListState.Loaded)?.staleSince,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp),
            now = now,
        )
        PullToRefreshBox(isRefreshing = uiState.refreshing, onRefresh = actions.onRefresh, modifier = Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                // The pull gesture has an alternative in TalkBack's and Switch Access's actions.
                modifier = Modifier.fillMaxSize().semantics { customActions = listOf(refresh) },
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item(key = "controls") { Controls(uiState, actions, refresh) }
                when (val list = uiState.list) {
                    ListState.Loading -> {
                        item(key = "loading") { Loading() }
                    }

                    ListState.SearchNeedsConnection -> {
                        item(
                            key = "offline",
                        ) { Centred(stringResource(R.string.people_search_offline), null) }
                    }

                    is ListState.Failed -> {
                        item(key = "failed") { Failed(list.error, actions.onTryAgain) }
                    }

                    ListState.VaultNotFound -> {
                        Unit
                    }

                    is ListState.Loaded -> {
                        rows(uiState, actions, now, refresh)
                    }
                }
            }
        }
    }
}

private fun rowKey(id: String) = "row:$id"

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.rows(
    uiState: PeopleUiState,
    actions: PeopleActions,
    now: Long,
    refresh: CustomAccessibilityAction,
) {
    when (uiState.empty) {
        EmptyState.NobodyYet -> {
            item(key = "empty") { Centred(stringResource(R.string.people_empty_title), stringResource(R.string.people_empty_body)) }
        }

        EmptyState.NothingMatches -> {
            item(key = "nothing") {
                Centred(stringResource(R.string.people_nothing_matches), stringResource(R.string.people_nothing_matches_body))
            }
        }

        null -> {
            uiState.groups.forEach { group ->
                group.header?.let { header ->
                    stickyHeader(key = "header:${header::class.simpleName}") { GroupHeaderView(header, refresh) }
                }
                items(group.rows, key = { rowKey(it.id) }) { row -> PersonRowView(row, uiState.avatars, now, actions.onContact) }
            }
            item(key = "more") { LoadMore(uiState.loadingMore, uiState.loadMoreError, actions.onTryAgainLoadMore) }
        }
    }
}

// Title, search, filters and sort

@Composable
private fun Controls(
    uiState: PeopleUiState,
    actions: PeopleActions,
    refresh: CustomAccessibilityAction,
) {
    Column(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Title(uiState, refresh)
        SearchField(uiState.query, actions.onSearch)
        Filters(uiState, actions.onFilter)
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Sorting has no design yet: shown as in the design, disabled.
            TextButton(onClick = {}, enabled = false, contentPadding = PaddingValues(start = 0.dp, end = 8.dp)) {
                Text(stringResource(R.string.people_sorted_by_name), style = MaterialTheme.typography.labelLarge)
                Icon(
                    painterResource(R.drawable.ic_chevron_down),
                    contentDescription = null,
                    modifier = Modifier.padding(start = 6.dp).size(14.dp),
                )
            }
            Box(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.people_last_spoke),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // Each row says when they last spoke: this label is for the eyes only.
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

@Composable
private fun Title(
    uiState: PeopleUiState,
    refresh: CustomAccessibilityAction,
) {
    val total = (uiState.list as? ListState.Loaded)?.list?.total
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = stringResource(R.string.people_title),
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
        if (total != null) {
            Text(
                text = pluralStringResource(R.plurals.people_count, total, total),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // Said again when a search changes it.
                modifier =
                    Modifier.padding(bottom = 3.dp).semantics {
                        liveRegion = LiveRegionMode.Polite
                        customActions = listOf(refresh)
                    },
            )
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onSearch: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onSearch,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.people_search_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon =
            if (query.isEmpty()) {
                null
            } else {
                {
                    IconButton(onClick = { onSearch("") }) {
                        Icon(
                            painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.people_clear_search),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
        singleLine = true,
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        colors =
            OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.background,
                focusedContainerColor = MaterialTheme.colorScheme.background,
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
    )
}

@Composable
private fun Filters(
    uiState: PeopleUiState,
    onFilter: (PeopleFilter) -> Unit,
) {
    Row(
        // Scrolls sideways rather than cutting a chip at the largest font size.
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .semantics { isTraversalGroup = true },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PeopleFilter.entries.forEach { filter ->
            val count = uiState.counts.of(filter)?.takeIf { it > 0 }
            val name = stringResource(filter.label())
            val selected = filter == uiState.filter
            val spokenCount = count?.let { pluralStringResource(R.plurals.people_count, it, it) }
            FilterChip(
                selected = selected,
                onClick = { onFilter(filter) },
                label = {
                    Text(name, style = MaterialTheme.typography.labelLarge)
                    if (count != null) {
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(start = 6.dp).semantics { contentDescription = spokenCount.orEmpty() },
                        )
                    }
                },
                leadingIcon = { Icon(painterResource(filter.icon()), contentDescription = null, modifier = Modifier.size(16.dp)) },
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp),
                colors =
                    FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        labelColor = MaterialTheme.colorScheme.onBackground,
                        iconColor = MaterialTheme.colorScheme.onBackground,
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                border =
                    FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedBorderColor = MaterialTheme.colorScheme.primary,
                    ),
            )
        }
    }
}

private fun PeopleFilter.label(): Int =
    when (this) {
        PeopleFilter.Everybody -> R.string.people_filter_everybody
        PeopleFilter.Favourites -> R.string.people_filter_favourites
        PeopleFilter.Partial -> R.string.people_filter_partial
    }

private fun PeopleFilter.icon(): Int =
    when (this) {
        PeopleFilter.Everybody -> R.drawable.ic_people
        PeopleFilter.Favourites -> R.drawable.ic_star_outline
        PeopleFilter.Partial -> R.drawable.ic_profile
    }

// Rows

@Composable
private fun GroupHeaderView(
    header: GroupHeader,
    refresh: CustomAccessibilityAction,
) {
    val name =
        stringResource(
            when (header) {
                is GroupHeader.Favourites -> R.string.people_group_favourites
                is GroupHeader.Others -> R.string.people_group_others
            },
        )
    val description =
        stringResource(R.string.people_label_count, name, pluralStringResource(R.plurals.people_count, header.count, header.count))
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier =
                Modifier
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clearAndSetSemantics {
                        contentDescription = description
                        heading()
                        customActions = listOf(refresh)
                    },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = name.uppercase(LocalConfiguration.current.locales[0]),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = header.count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/**
 * One person, read as one item: a button opening their page, that says everything it shows.
 */
@Composable
private fun PersonRowView(
    row: PersonListed,
    avatars: Map<String, Avatar>,
    now: Long,
    onContact: (String) -> Unit,
) {
    val separator = stringResource(R.string.people_details_separator)
    val parts = listOfNotNull(stringResource(R.string.people_partial_contact).takeIf { row.isPartial }) + row.details
    val details = parts.joinToString(separator).takeIf { it.isNotEmpty() }
    val spoke =
        when (val last = lastSpoke(row, now, ZoneId.systemDefault())) {
            LastSpoke.Nobody -> null
            LastSpoke.NotYet -> stringResource(R.string.people_not_yet)
            is LastSpoke.When -> agoText(last.ago)
        }
    val description =
        listOfNotNull(
            row.name,
            stringResource(R.string.people_favourite).takeIf { row.isFavourite },
            stringResource(R.string.people_you).takeIf { row.isMe },
            // Commas, not the dot shown, which some voices read out.
            parts.joinToString(", ").takeIf { it.isNotEmpty() },
            spoke?.let { stringResource(R.string.people_last_spoke_description, it) },
        ).joinToString(", ")
    Column {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable(role = Role.Button) { onContact(row.id) }
                    .clearAndSetSemantics {
                        contentDescription = description
                        role = Role.Button
                    }.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FaceCircle(
                face = faceShown(row.name, row.avatarUrl?.let { avatars[it] }),
                size = 40.dp,
                colours = row.colour.colours(),
                initialsSize = 13.sp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (row.isFavourite) {
                        Icon(
                            painterResource(R.drawable.ic_star),
                            contentDescription = null,
                            tint = VaultColour.Amber.colours().initial,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (row.isMe) YouBadge()
                }
                if (details != null) {
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (spoke != null) {
                Text(
                    text = spoke,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(max = 120.dp),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun YouBadge() {
    Text(
        text = stringResource(R.string.people_you),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun LoadMore(
    loading: Boolean,
    error: AuthError?,
    onTryAgain: () -> Unit,
) {
    when {
        error != null -> {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.people_load_more_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                TryAgain(onTryAgain)
            }
        }

        loading -> {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { Loading() }
        }
    }
}

// States

@Composable
private fun Loading() {
    val label = stringResource(R.string.people_loading)
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.semantics { contentDescription = label })
    }
}

/** An empty state or a short message, centred under the controls. */
@Composable
private fun Centred(
    title: String,
    body: String?,
) {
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
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        if (body != null) {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Failed(
    error: AuthError,
    onTryAgain: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(error.message),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        TryAgain(onTryAgain)
    }
}

@Composable
private fun TryAgain(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text(stringResource(R.string.vaults_try_again))
    }
}

@Composable
private fun Message(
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

private const val PREVIEW_NOW = 1_796_169_600_000L // 2026-12-02
private const val DAY = 86_400_000L

private val previewVault = Vault("v1", "Personal", null, VaultColour.Blue, isDefault = true, contactCount = 25)

private val previewRows =
    listOf(
        PersonListed("c1", "Phoebe Buffay", colour = VaultColour.Plum, isFavourite = true, lastSpokeAt = PREVIEW_NOW - 4 * DAY),
        PersonListed("c2", "Rachel Green", colour = VaultColour.Blue, isFavourite = true, details = listOf("rachel@example.com")),
        PersonListed(
            "c3",
            "Chandler Bing",
            colour = VaultColour.Teal,
            details = listOf("chandler@example.com", "+1 212 555 0134 (Work)"),
            lastSpokeAt = PREVIEW_NOW - DAY,
        ),
        PersonListed("c4", "Gunther", colour = VaultColour.Slate, lastSpokeAt = PREVIEW_NOW - 15 * DAY),
        PersonListed("c5", "Regis Freyd", colour = VaultColour.Blue, isMe = true),
        PersonListed("c6", "Ursula Buffay", colour = VaultColour.Violet),
    )

private val previewLoaded =
    PeopleUiState(
        vault = previewVault,
        counts = PeopleCounts(everybody = 25, favourites = 2, partial = 3),
        list = ListState.Loaded(PeopleList(PeopleFilter.Everybody, previewRows, total = 25, nextPage = null)),
    )

@Composable
private fun Preview(state: PeopleUiState) {
    MonicaTheme {
        PeopleScreen(uiState = state, accountInitials = "RF", actions = PeopleActions(), now = { PREVIEW_NOW })
    }
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PeopleScreenLoadedPreview() = Preview(previewLoaded)

@Preview(name = "French", showSystemUi = true, locale = "fr")
@Composable
private fun PeopleScreenFrenchPreview() = Preview(previewLoaded)

@Preview(name = "Searching", showSystemUi = true)
@Composable
private fun PeopleScreenSearchingPreview() =
    Preview(
        previewLoaded.copy(
            query = "buffay",
            searchFavouritesTotal = 1,
            list = ListState.Loaded(PeopleList(PeopleFilter.Everybody, listOf(previewRows[0], previewRows[5]), total = 2, nextPage = null)),
        ),
    )

@Preview(name = "Partial contacts", showSystemUi = true)
@Preview(name = "Partial contacts, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PeopleScreenPartialPreview() =
    Preview(
        previewLoaded.copy(
            filter = PeopleFilter.Partial,
            list =
                ListState.Loaded(
                    PeopleList(
                        PeopleFilter.Partial,
                        listOf(
                            PersonListed("p1", "Charles Bing", colour = VaultColour.Slate, isPartial = true),
                            PersonListed("p2", "Mr. Heckles", colour = VaultColour.Teal, isPartial = true),
                        ),
                        total = 2,
                        nextPage = null,
                    ),
                ),
        ),
    )

@Preview(name = "Empty vault", showSystemUi = true)
@Composable
private fun PeopleScreenEmptyPreview() =
    Preview(
        PeopleUiState(
            vault = previewVault,
            counts = PeopleCounts(0, 0, 0),
            list = ListState.Loaded(PeopleList(PeopleFilter.Everybody, emptyList(), 0, null)),
        ),
    )

@Preview(name = "Nothing matches", showSystemUi = true)
@Preview(name = "Nothing matches, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PeopleScreenNothingMatchesPreview() =
    Preview(previewLoaded.copy(query = "zzz", list = ListState.Loaded(PeopleList(PeopleFilter.Everybody, emptyList(), 0, null))))

@Preview(name = "Offline", showSystemUi = true)
@Preview(name = "Offline, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PeopleScreenOfflinePreview() =
    Preview(
        previewLoaded.copy(
            list =
                ListState.Loaded(
                    PeopleList(PeopleFilter.Everybody, previewRows, total = 25, nextPage = 2),
                    staleSince = PREVIEW_NOW - 3 * 3_600_000L,
                ),
            loadMoreError = AuthError.Unreachable,
        ),
    )

@Preview(name = "Search offline", showSystemUi = true)
@Composable
private fun PeopleScreenSearchOfflinePreview() = Preview(previewLoaded.copy(query = "pam", list = ListState.SearchNeedsConnection))

@Preview(name = "Loading", showSystemUi = true)
@Composable
private fun PeopleScreenLoadingPreview() = Preview(PeopleUiState(vault = previewVault))

@Preview(name = "Failed", showSystemUi = true)
@Composable
private fun PeopleScreenFailedPreview() = Preview(PeopleUiState(vault = previewVault, list = ListState.Failed(AuthError.ServerError)))

@Preview(name = "Not found", showSystemUi = true)
@Composable
private fun PeopleScreenNotFoundPreview() = Preview(PeopleUiState(list = ListState.VaultNotFound))

@Preview(name = "Switcher open", showSystemUi = true)
@Composable
private fun PeopleScreenSwitcherPreview() =
    Preview(
        previewLoaded.copy(
            switcherOpen = true,
            vaults = listOf(previewVault, Vault("v2", "Family", null, VaultColour.Green, isDefault = false, contactCount = 12)),
        ),
    )
