/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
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
import com.monicahq.android.ui.agoText
import com.monicahq.android.ui.relativeFormatter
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
    /** The person's photo on the account button, once fetched (specs/017). */
    accountPhoto: Avatar? = null,
    onAccountClick: () -> Unit,
    onOpenVault: (String) -> Unit,
    onAllVaults: () -> Unit,
    onPeople: () -> Unit,
    onKnowledge: () -> Unit,
    onSearch: () -> Unit,
    onContact: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: VaultViewModel = viewModel(key = vaultId, factory = VaultViewModel.factory(vaultId)),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    VaultScreen(
        uiState = uiState,
        accountInitials = accountInitials,
        accountPhoto = accountPhoto,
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
                onPeople = onPeople,
                onKnowledge = onKnowledge,
                onSearch = onSearch,
                onContact = onContact,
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
    val onPeople: () -> Unit = {},
    val onKnowledge: () -> Unit = {},
    val onSearch: () -> Unit = {},
    /** A contact of Favourite people or Recently viewed, by its id. */
    val onContact: (String) -> Unit = {},
    val onBack: () -> Unit = {},
)

/**
 * A vault's dashboard, as in the design "Android · Vault sections (v2)": the account and the vault
 * switcher on top, the four sections of the web as cards that fold, and the vault's navigation at
 * the bottom. Favourite people and Recently viewed rows open the contact
 * (specs/013-vault-home-contact-links). "See all", the other rows and the tabs other than People lead
 * to screens that do not exist yet: they are shown disabled (specs/006-vault-detail/research.md, R9).
 * Stateless.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    uiState: VaultUiState,
    accountInitials: String?,
    /** The person's photo on the account button, once fetched (specs/017). */
    accountPhoto: Avatar? = null,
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
        topBar = {
            VaultTopBar(
                switcher =
                    VaultSwitcherState(
                        vault = vault,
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
            VaultNavigationBar(
                VaultTab.Dashboard,
                onDashboard = {},
                onPeople = actions.onPeople,
                onKnowledge = actions.onKnowledge,
            )
        },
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
                        actions = actions,
                        refresh = refresh,
                    )
                }
            }
        }
    }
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
    actions: VaultActions,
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
            SectionHeader(kind, title, card?.total, folded, { actions.onToggle(kind) }, refresh)
            AnimatedVisibility(visible = !folded) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    when (state) {
                        SectionState.Loading -> SectionLoading(title)
                        is SectionState.Failed -> SectionFailed(state.error) { actions.onTryAgainSection(kind) }
                        is SectionState.Loaded -> SectionRows(card ?: sectionCard(state.content), avatars, now, actions.onContact)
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
    onContact: (String) -> Unit,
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
            is PersonRow -> PersonRowView(row, avatars, now, onClick = { onContact(row.id) })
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

/**
 * One row: what leads, a title, a line under it and what trails. Read as one item, and as a button
 * when [onClick] opens something: the whole row is the target.
 */
@Composable
private fun Row(
    leading: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    trailing: String?,
    trailingStrong: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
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
    onClick: () -> Unit,
) {
    val viewed = person.viewedAt?.let { viewedText(viewedWhen(it, now, ZoneId.systemDefault())) }
    Row(
        leading = { FaceCircle(personFace(person, avatars), size = 32.dp) },
        title = person.name,
        subtitle = null,
        trailing = viewed,
        onClick = onClick,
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
