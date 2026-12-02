package com.monicahq.android.vault

import android.content.res.Configuration
import android.icu.text.DateFormat
import android.icu.text.RelativeDateTimeFormatter
import android.icu.text.RelativeDateTimeFormatter.AbsoluteUnit
import android.icu.text.RelativeDateTimeFormatter.Direction
import android.icu.text.RelativeDateTimeFormatter.RelativeUnit
import android.icu.util.TimeZone
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.contact.Avatar
import com.monicahq.android.ui.StaleNotice
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.ui.theme.colours
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Date

/** Connects [VaultScreen] to its view model. */
@Composable
fun VaultRoute(
    vaultId: String,
    accountInitials: String?,
    onAccountClick: () -> Unit,
    onOpenVault: (String) -> Unit,
    onAllVaults: () -> Unit,
    onBack: () -> Unit,
    viewModel: VaultViewModel = viewModel(key = vaultId, factory = VaultViewModel.factory(vaultId)),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    VaultScreen(
        uiState = uiState,
        accountInitials = accountInitials,
        actions =
            VaultActions(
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
                onToggle = viewModel::toggle,
                onRefresh = viewModel::refresh,
                onRefreshErrorShown = viewModel::refreshErrorShown,
                onTryAgain = viewModel::tryAgain,
                onTryAgainSection = viewModel::tryAgainSection,
                onBack = onBack,
            ),
    )
}

/** Everything the dashboard can ask for. */
data class VaultActions(
    val onAccountClick: () -> Unit = {},
    val onOpenSwitcher: () -> Unit = {},
    val onCloseSwitcher: () -> Unit = {},
    val onOpenVault: (String) -> Unit = {},
    val onAllVaults: () -> Unit = {},
    val onToggle: (SectionKind) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRefreshErrorShown: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onTryAgainSection: (SectionKind) -> Unit = {},
    val onBack: () -> Unit = {},
)

/**
 * A vault's dashboard, as in the design "Android · Vault sections (v2)": the account and the vault
 * switcher on top, the four sections of the web as cards that fold, and the vault's navigation at
 * the bottom. Search, "see all", the rows and the other tabs lead to screens that do not exist yet:
 * they are shown disabled (specs/006-vault-detail/research.md, R9). Stateless.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    uiState: VaultUiState,
    accountInitials: String?,
    actions: VaultActions,
    modifier: Modifier = Modifier,
    /** The time relative times are counted from; previews fix it. */
    now: () -> Long = System::currentTimeMillis,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val refreshFailed = stringResource(R.string.vaults_refresh_failed)
    LaunchedEffect(uiState.refreshError) {
        if (uiState.refreshError != null) {
            snackbarHostState.showSnackbar(refreshFailed, withDismissAction = true, duration = SnackbarDuration.Long)
            actions.onRefreshErrorShown()
        }
    }
    val vault = (uiState.vault as? VaultState.Loaded)?.vault
    // Until the vault is known, the screen is still named for TalkBack.
    val name = vault?.name ?: stringResource(R.string.vault_title)
    Scaffold(
        modifier = modifier.fillMaxSize().semantics { paneTitle = name },
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { DashboardTopBar(uiState, vault, accountInitials, actions) },
        bottomBar = { VaultNavigationBar() },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val content = Modifier.padding(padding).fillMaxSize()
        when (val state = uiState.vault) {
            VaultState.Loading -> {
                val loading = stringResource(R.string.vault_loading)
                Box(content, contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.semantics { contentDescription = loading })
                }
            }

            VaultState.NotFound -> {
                Message(stringResource(R.string.vault_not_found), stringResource(R.string.vault_back_to_list), actions.onBack, content)
            }

            is VaultState.Failed -> {
                Message(stringResource(state.error.message), stringResource(R.string.vaults_try_again), actions.onTryAgain, content)
            }

            is VaultState.Loaded -> {
                Sections(uiState, actions, now(), content)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sections(
    uiState: VaultUiState,
    actions: VaultActions,
    now: Long,
    modifier: Modifier = Modifier,
) {
    val refreshLabel = stringResource(R.string.vaults_refresh)
    val refresh = CustomAccessibilityAction(refreshLabel) { actions.onRefresh().let { true } }
    Column(modifier) {
        // Outside the list: visible and announced even when the list is scrolled.
        StaleNotice(
            staleSince = uiState.staleSince,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp),
            now = now,
        )
        PullToRefreshBox(isRefreshing = uiState.refreshing, onRefresh = actions.onRefresh, modifier = Modifier.weight(1f)) {
            LazyColumn(
                // The pull gesture has an alternative in TalkBack's and Switch Access's actions.
                modifier = Modifier.fillMaxSize().semantics { customActions = listOf(refresh) },
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Recently viewed on an instance that cannot order by last view is left out.
                val shown = SectionKind.entries.filter { uiState.sections[it] != SectionState.Unavailable }
                items(shown, key = { it.stored }) { kind ->
                    SectionCardView(
                        kind = kind,
                        state = uiState.sections.getValue(kind),
                        folded = kind in uiState.folded,
                        avatars = uiState.avatars,
                        now = now,
                        onToggle = { actions.onToggle(kind) },
                        onTryAgain = { actions.onTryAgainSection(kind) },
                        refresh = refresh,
                    )
                }
            }
        }
    }
}

// Top bar and vault switcher

@Composable
private fun DashboardTopBar(
    uiState: VaultUiState,
    vault: Vault?,
    accountInitials: String?,
    actions: VaultActions,
) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        // A row, not fixed paddings: the account pill grows with the font and never covers the switcher.
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccountButton(accountInitials, actions.onAccountClick)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (vault != null) VaultSwitcher(uiState, vault, actions)
            }
            IconButton(onClick = {}, enabled = false) {
                Icon(
                    painterResource(R.drawable.ic_search),
                    contentDescription = stringResource(R.string.dashboard_search),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** The current vault's square and name; opens the menu of every vault. */
@Composable
private fun VaultSwitcher(
    uiState: VaultUiState,
    vault: Vault,
    actions: VaultActions,
) {
    val label = stringResource(R.string.dashboard_switch_vault, vault.name)
    val state = stringResource(if (uiState.switcherOpen) R.string.dashboard_expanded else R.string.dashboard_collapsed)
    val chevron by animateFloatAsState(if (uiState.switcherOpen) 180f else 0f, label = "chevron")
    Box {
        Row(
            modifier =
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(
                        if (uiState.switcherOpen) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background,
                    ).clickable(role = Role.DropdownList, onClick = actions.onOpenSwitcher)
                    .padding(start = 6.dp, end = 10.dp)
                    .clearAndSetSemantics {
                        contentDescription = label
                        stateDescription = state
                        // The vault's name is the screen's title.
                        heading()
                    },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VaultSquare(vault, Modifier.size(28.dp))
            Text(
                text = vault.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
                painterResource(R.drawable.ic_chevron_down),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(16.dp).rotate(chevron),
            )
        }
        DropdownMenu(
            expanded = uiState.switcherOpen,
            onDismissRequest = actions.onCloseSwitcher,
            shape = RoundedCornerShape(12.dp),
            containerColor = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.sizeIn(minWidth = 280.dp),
        ) {
            Text(
                text = stringResource(R.string.dashboard_your_vaults).uppercase(LocalConfiguration.current.locales[0]),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp).semantics { heading() },
            )
            uiState.vaults.forEach { item ->
                VaultMenuItem(item, current = item.id == vault.id, onClick = { actions.onOpenVault(item.id) })
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropdownMenuItem(
                text = { Text(stringResource(R.string.dashboard_all_vaults), style = MaterialTheme.typography.bodyLarge) },
                onClick = actions.onAllVaults,
                leadingIcon = { Icon(painterResource(R.drawable.ic_vault), contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    Icon(
                        painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                modifier = Modifier.heightIn(min = 52.dp),
            )
        }
    }
}

@Composable
private fun VaultMenuItem(
    vault: Vault,
    current: Boolean,
    onClick: () -> Unit,
) {
    val contacts =
        if (vault.contactCount == 0) {
            stringResource(R.string.vault_no_contacts)
        } else {
            pluralStringResource(R.plurals.vault_contacts, vault.contactCount, vault.contactCount)
        }
    val details =
        if (vault.isDefault) {
            contacts + stringResource(R.string.dashboard_vault_details_separator) + stringResource(R.string.vault_default)
        } else {
            contacts
        }
    DropdownMenuItem(
        text = {
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(vault.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        onClick = onClick,
        leadingIcon = { VaultSquare(vault, Modifier.size(36.dp)) },
        trailingIcon =
            if (current) {
                { Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp)) }
            } else {
                null
            },
        modifier =
            Modifier
                .heightIn(min = 56.dp)
                .background(if (current) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background)
                .semantics { selected = current },
    )
}

// Sections

/** The colour of each section's round icon: carries no meaning, the title says what it is (research R12). */
private fun SectionKind.colour(): VaultColour =
    when (this) {
        SectionKind.Timeline -> VaultColour.Blue
        SectionKind.Attention -> VaultColour.Amber
        SectionKind.Favourites -> VaultColour.Violet
        SectionKind.Recent -> VaultColour.Teal
    }

private fun SectionKind.icon(): Int =
    when (this) {
        SectionKind.Timeline -> R.drawable.ic_timeline
        SectionKind.Attention -> R.drawable.ic_reminder
        SectionKind.Favourites -> R.drawable.ic_star
        SectionKind.Recent -> R.drawable.ic_clock
    }

@Composable
private fun SectionCardView(
    kind: SectionKind,
    state: SectionState,
    folded: Boolean,
    avatars: Map<String, Avatar>,
    now: Long,
    onToggle: () -> Unit,
    onTryAgain: () -> Unit,
    refresh: CustomAccessibilityAction,
) {
    val card = (state as? SectionState.Loaded)?.let { sectionCard(it.content) }
    val title = stringResource(sectionTitle(kind))
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            SectionHeader(kind, title, card?.total, folded, onToggle, refresh)
            AnimatedVisibility(visible = !folded) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    when (state) {
                        SectionState.Loading -> SectionLoading(title)
                        is SectionState.Failed -> SectionFailed(state.error, onTryAgain)
                        is SectionState.Loaded -> SectionRows(card ?: sectionCard(state.content), avatars, now)
                        SectionState.Unavailable -> Unit
                    }
                }
            }
        }
    }
}

/** The card's header: a heading read with its count, a button that folds and unfolds the card. */
@Composable
private fun SectionHeader(
    kind: SectionKind,
    title: String,
    total: Int?,
    folded: Boolean,
    onToggle: () -> Unit,
    refresh: CustomAccessibilityAction,
) {
    val spoken = if (total == null) title else stringResource(R.string.dashboard_section_heading, title, total)
    val state = stringResource(if (folded) R.string.dashboard_collapsed else R.string.dashboard_expanded)
    val chevron by animateFloatAsState(if (folded) 0f else 180f, label = "chevron")
    val colours = kind.colour().colours()
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onToggle)
                .padding(start = 14.dp, end = 8.dp)
                .clearAndSetSemantics {
                    contentDescription = spoken
                    stateDescription = state
                    heading()
                    role = Role.Button
                    if (folded) {
                        expand {
                            onToggle()
                            true
                        }
                    } else {
                        collapse {
                            onToggle()
                            true
                        }
                    }
                    customActions = listOf(refresh)
                },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(colours.tint), contentAlignment = Alignment.Center) {
            Icon(painterResource(kind.icon()), contentDescription = null, tint = colours.initial, modifier = Modifier.size(16.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (total != null) {
            Text(total.toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.ic_chevron_down),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp).rotate(chevron),
            )
        }
    }
}

@Composable
private fun SectionLoading(title: String) {
    val label = stringResource(R.string.dashboard_section_loading, title)
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp).semantics { contentDescription = label }, strokeWidth = 2.dp)
    }
}

@Composable
private fun SectionFailed(
    error: AuthError,
    onTryAgain: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(error.message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        OutlinedButton(
            onClick = onTryAgain,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.vaults_try_again))
        }
    }
}

@Composable
private fun SectionRows(
    card: SectionCard,
    avatars: Map<String, Avatar>,
    now: Long,
) {
    if (card.rows.isEmpty()) {
        Text(
            text = stringResource(card.empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 16.dp),
        )
        return
    }
    card.rows.forEach { row ->
        when (row) {
            is TimelineEntry -> TimelineRow(row, now)
            is AttentionDate -> AttentionRow(row, now)
            is PersonRow -> PersonRowView(row, avatars, now)
        }
    }
    card.seeAll?.let { seeAll ->
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        // Leads to a screen that does not exist yet: shown, disabled (FR-017).
        TextButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(seeAll))
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                modifier = Modifier.padding(start = 6.dp).size(14.dp),
            )
        }
    }
}

/** One row: what leads, a title, a line under it and what trails. Read as one item, with no action yet. */
@Composable
private fun Row(
    leading: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    trailing: String?,
    trailingStrong: Boolean = false,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Decorative: the row's name speaks for it.
        Box(Modifier.clearAndSetSemantics {}) { leading() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (trailingStrong) FontWeight.SemiBold else null,
                color = if (trailingStrong) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                // At the largest fonts the title keeps most of the width.
                modifier = Modifier.widthIn(max = 120.dp),
            )
        }
    }
}

@Composable
private fun TimelineRow(
    entry: TimelineEntry,
    now: Long,
) {
    val today = today(now)
    val with =
        entry.participants
            .takeIf { it.isNotEmpty() }
            ?.let { stringResource(R.string.dashboard_with, it.joinToString(stringResource(R.string.dashboard_list_separator))) }
    val ago = timelineAgo(LocalDate.parse(entry.happenedOn), entry.precision, today)?.let { agoText(it) }
    Row(
        leading = { RoundIcon(R.drawable.ic_life_event, SectionKind.Timeline.colour()) },
        title = entry.name,
        subtitle = with,
        trailing = ago,
    )
}

@Composable
private fun AttentionRow(
    date: AttentionDate,
    now: Long,
) {
    val subject = date.subject
    val whenText =
        when (val due = attentionWhen(LocalDate.parse(date.date), date.category, today(now))) {
            AttentionWhen.Overdue -> stringResource(R.string.dashboard_overdue)
            AttentionWhen.Today -> stringResource(R.string.dashboard_today)
            is AttentionWhen.InDays -> relativeFormatter().format(due.count.toDouble(), Direction.NEXT, RelativeUnit.DAYS)
        }
    Row(
        leading = {
            when (subject?.type) {
                SubjectType.Contact -> FaceCircle(faceShown(subject.name, null), size = 32.dp)
                null -> FaceCircle(FaceShown.Person, size = 32.dp)
                else -> RoundIcon(R.drawable.ic_group, SectionKind.Attention.colour())
            }
        },
        title = date.name,
        subtitle = subject?.name ?: stringResource(R.string.dashboard_deleted_contact),
        trailing = whenText,
        // Overdue is said in words; the weight only accompanies them.
        trailingStrong = date.category == AttentionCategory.Overdue,
    )
}

@Composable
private fun PersonRowView(
    person: PersonRow,
    avatars: Map<String, Avatar>,
    now: Long,
) {
    val viewed = person.viewedAt?.let { viewedText(viewedWhen(it, now, ZoneId.systemDefault())) }
    Row(
        leading = { FaceCircle(personFace(person, avatars), size = 32.dp) },
        title = person.name,
        subtitle = null,
        trailing = viewed,
    )
}

/** A decorative icon on a tinted circle. */
@Composable
private fun RoundIcon(
    icon: Int,
    colour: VaultColour,
) {
    val colours = colour.colours()
    Box(Modifier.size(32.dp).clip(CircleShape).background(colours.tint), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, tint = colours.initial, modifier = Modifier.size(15.dp))
    }
}

// Wording: ICU in the screen's language, never written by hand.

@Composable
private fun relativeFormatter(): RelativeDateTimeFormatter = RelativeDateTimeFormatter.getInstance(LocalConfiguration.current.locales[0])

@Composable
private fun agoText(ago: Ago): String {
    val formatter = relativeFormatter()
    return when (ago) {
        Ago.Today -> stringResource(R.string.dashboard_today)
        Ago.ThisMonth -> formatter.format(Direction.THIS, AbsoluteUnit.MONTH)
        Ago.ThisYear -> formatter.format(Direction.THIS, AbsoluteUnit.YEAR)
        is Ago.Days -> formatter.format(ago.count.toDouble(), Direction.LAST, RelativeUnit.DAYS)
        is Ago.Weeks -> formatter.format(ago.count.toDouble(), Direction.LAST, RelativeUnit.WEEKS)
        is Ago.Months -> formatter.format(ago.count.toDouble(), Direction.LAST, RelativeUnit.MONTHS)
        is Ago.Years -> formatter.format(ago.count.toDouble(), Direction.LAST, RelativeUnit.YEARS)
    }
}

@Composable
private fun viewedText(viewed: Viewed): String =
    when (viewed) {
        Viewed.Today -> {
            stringResource(R.string.dashboard_today)
        }

        Viewed.Yesterday -> {
            stringResource(R.string.dashboard_yesterday)
        }

        is Viewed.On -> {
            val format = DateFormat.getInstanceForSkeleton(if (viewed.withYear) "yMMMd" else "MMMd", LocalConfiguration.current.locales[0])
            format.timeZone = TimeZone.GMT_ZONE
            format.format(Date.from(viewed.date.atStartOfDay().toInstant(ZoneOffset.UTC)))
        }
    }

private fun today(now: Long): LocalDate =
    java.time.Instant
        .ofEpochMilli(now)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()

// Bottom bar

/** The vault's places, as in the design. Only the dashboard exists yet: the others are shown disabled. */
@Composable
private fun VaultNavigationBar() {
    NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
        val colours =
            NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.onSurface,
                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                indicatorColor = MaterialTheme.colorScheme.outlineVariant,
            )
        NavigationBarItem(
            selected = true,
            onClick = {},
            icon = { Icon(painterResource(R.drawable.ic_dashboard), contentDescription = null, modifier = Modifier.size(22.dp)) },
            label = { Text(stringResource(R.string.dashboard_tab_dashboard)) },
            colors = colours,
        )
        Tab(R.drawable.ic_people, R.string.dashboard_tab_people)
        NavigationBarItem(
            selected = false,
            onClick = {},
            enabled = false,
            icon = {
                Box(
                    Modifier
                        .size(width = 56.dp, height = 32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = DISABLED_ALPHA)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_plus),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
            label = { Text(stringResource(R.string.dashboard_tab_add)) },
            colors = colours,
        )
        Tab(R.drawable.ic_things, R.string.dashboard_tab_things)
        Tab(R.drawable.ic_knowledge, R.string.dashboard_tab_knowledge)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tab(
    icon: Int,
    label: Int,
) {
    NavigationBarItem(
        selected = false,
        onClick = {},
        enabled = false,
        icon = { Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp)) },
        label = { Text(stringResource(label)) },
    )
}

/** Material's opacity for disabled content. */
private const val DISABLED_ALPHA = 0.38f

@Composable
private fun Message(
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

private val previewVault = Vault("1", "Personal", null, VaultColour.Blue, isDefault = true, contactCount = 25)

private val previewSections: Map<SectionKind, SectionState> =
    mapOf(
        SectionKind.Timeline to
            SectionState.Loaded(
                TimelineSection(
                    716,
                    listOf(
                        TimelineEntry("e1", "Trip to London", listOf("Phoebe Buffay", "Richard Burke"), "2026-11-28", DatePrecision.Day),
                        TimelineEntry("e2", "Cooking class", listOf("Gunther", "Joey Tribbiani"), "2026-11-18", DatePrecision.Day),
                        TimelineEntry("e3", "Moved to New York", listOf("Rachel Green"), "2026-06-01", DatePrecision.Month),
                    ),
                ),
            ),
        SectionKind.Attention to
            SectionState.Loaded(
                AttentionSection(
                    3,
                    listOf(
                        AttentionDate(
                            "o1",
                            "Call Joey about the audition",
                            Subject(SubjectType.Contact, "c1", "Joey Tribbiani"),
                            "2026-11-30",
                            AttentionCategory.Overdue,
                        ),
                        AttentionDate(
                            "o2",
                            "Rachel's birthday",
                            Subject(SubjectType.Contact, "c2", "Rachel Green"),
                            "2026-12-02",
                            AttentionCategory.Today,
                        ),
                        AttentionDate(
                            "o3",
                            "Book club",
                            Subject(SubjectType.Group, "g1", "Book club"),
                            "2026-12-07",
                            AttentionCategory.Upcoming,
                        ),
                    ),
                ),
            ),
        SectionKind.Favourites to
            SectionState.Loaded(
                FavouritesSection(
                    3,
                    listOf(PersonRow("c3", "Phoebe Buffay"), PersonRow("c2", "Rachel Green"), PersonRow("c4", "Judy Geller")),
                ),
            ),
        SectionKind.Recent to
            SectionState.Loaded(
                RecentSection(
                    5,
                    listOf(
                        PersonRow("c5", "Nora Bing", viewedAt = PREVIEW_NOW - 3_600_000),
                        PersonRow("c6", "Emma Geller Green", viewedAt = PREVIEW_NOW - 86_400_000),
                        PersonRow("c7", "Susan Bunch", viewedAt = PREVIEW_NOW - 5 * 86_400_000L),
                    ),
                ),
            ),
    )

@Composable
private fun Preview(state: VaultUiState) {
    MonicaTheme {
        VaultScreen(uiState = state, accountInitials = "RS", actions = VaultActions(), now = { PREVIEW_NOW })
    }
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun VaultScreenLoadedPreview() = Preview(VaultUiState(vault = VaultState.Loaded(previewVault), sections = previewSections))

@Preview(name = "French", showSystemUi = true, locale = "fr")
@Composable
private fun VaultScreenFrenchPreview() = Preview(VaultUiState(vault = VaultState.Loaded(previewVault), sections = previewSections))

@Preview(name = "Empty", showSystemUi = true)
@Preview(name = "Empty, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun VaultScreenEmptyPreview() =
    Preview(
        VaultUiState(
            vault = VaultState.Loaded(previewVault.copy(contactCount = 0)),
            sections =
                mapOf(
                    SectionKind.Timeline to SectionState.Loaded(TimelineSection(0, emptyList())),
                    SectionKind.Attention to SectionState.Loaded(AttentionSection(0, emptyList())),
                    SectionKind.Favourites to SectionState.Loaded(FavouritesSection(0, emptyList())),
                    SectionKind.Recent to SectionState.Loaded(RecentSection(0, emptyList())),
                ),
        ),
    )

@Preview(name = "Offline, one failed, folded, older instance", showSystemUi = true)
@Preview(name = "Offline, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun VaultScreenOfflinePreview() =
    Preview(
        VaultUiState(
            vault = VaultState.Loaded(previewVault, staleSince = PREVIEW_NOW - 3 * 3_600_000L),
            sections =
                previewSections +
                    mapOf(
                        SectionKind.Timeline to SectionState.Loading,
                        SectionKind.Attention to SectionState.Failed(AuthError.Unreachable),
                        SectionKind.Recent to SectionState.Unavailable,
                    ),
            folded = setOf(SectionKind.Favourites),
        ),
    )

@Preview(name = "Switcher open", showSystemUi = true)
@Preview(name = "Switcher open, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun VaultScreenSwitcherPreview() =
    Preview(
        VaultUiState(
            vault = VaultState.Loaded(previewVault),
            sections = previewSections,
            switcherOpen = true,
            vaults =
                listOf(
                    previewVault,
                    Vault("2", "Family", null, VaultColour.Green, isDefault = false, contactCount = 12),
                    Vault("3", "Work", null, VaultColour.Amber, isDefault = false, contactCount = 41),
                ),
        ),
    )

@Preview(name = "Loading", showSystemUi = true)
@Composable
private fun VaultScreenLoadingPreview() = Preview(VaultUiState())

@Preview(name = "Not found", showSystemUi = true)
@Composable
private fun VaultScreenNotFoundPreview() = Preview(VaultUiState(vault = VaultState.NotFound))
