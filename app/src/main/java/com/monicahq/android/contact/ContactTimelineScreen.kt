/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.ui.StaleNotice
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.vault.DatePrecision
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull

/** Connects [ContactTimelineScreen] to its view model. */
@Composable
fun ContactTimelineRoute(
    vaultId: String,
    contactId: String,
    contactName: String,
    onBack: () -> Unit,
    viewModel: ContactTimelineViewModel =
        viewModel(key = "timeline-$vaultId-$contactId", factory = ContactTimelineViewModel.factory(vaultId, contactId, contactName)),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ContactTimelineScreen(
        uiState = uiState,
        actions =
            TimelineActions(
                onBack = onBack,
                onOpenSheet = viewModel::openSheet,
                onCloseSheet = viewModel::closeSheet,
                onChoosePeriod = viewModel::choosePeriod,
                onChooseType = viewModel::chooseType,
                onClearFilters = viewModel::clearFilters,
                onVisibleUntil = viewModel::visibleUntil,
                onTryAgainLoadMore = viewModel::tryAgainLoadMore,
                onTryAgain = viewModel::tryAgain,
                onRefresh = viewModel::refresh,
                onRefreshErrorShown = viewModel::refreshErrorShown,
                onFilterMessageShown = viewModel::filterMessageShown,
            ),
    )
}

/** Everything the timeline screen can ask for. */
data class TimelineActions(
    val onBack: () -> Unit = {},
    val onOpenSheet: (FilterSheet) -> Unit = {},
    val onCloseSheet: () -> Unit = {},
    val onChoosePeriod: (String?) -> Unit = {},
    val onChooseType: (String?) -> Unit = {},
    val onClearFilters: () -> Unit = {},
    val onVisibleUntil: (Int) -> Unit = {},
    val onTryAgainLoadMore: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRefreshErrorShown: () -> Unit = {},
    val onFilterMessageShown: () -> Unit = {},
)

/**
 * A contact's whole timeline (specs/015-contact-timeline/contracts/screen.md): the filters, how many
 * life events match, then the sections, "Upcoming" and each year, loaded page by page. Stateless.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactTimelineScreen(
    uiState: ContactTimelineUiState,
    actions: TimelineActions,
    modifier: Modifier = Modifier,
    /** The time the "not up to date" notice counts from; previews fix it. */
    now: () -> Long = System::currentTimeMillis,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val refreshFailed = stringResource(R.string.timeline_refresh_failed)
    LaunchedEffect(uiState.refreshError) {
        if (uiState.refreshError != null) {
            snackbarHostState.showSnackbar(refreshFailed, withDismissAction = true, duration = SnackbarDuration.Long)
            actions.onRefreshErrorShown()
        }
    }
    val needsConnection = stringResource(R.string.timeline_filter_needs_connection)
    LaunchedEffect(uiState.filterNeedsConnection) {
        if (uiState.filterNeedsConnection) {
            snackbarHostState.showSnackbar(needsConnection, withDismissAction = true, duration = SnackbarDuration.Long)
            actions.onFilterMessageShown()
        }
    }
    val title = stringResource(R.string.timeline_title)
    Scaffold(
        modifier = modifier.fillMaxSize().semantics { paneTitle = title },
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { TimelineTopBar(uiState.contactName, actions.onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val content = Modifier.padding(padding).fillMaxSize()
        if (uiState.list == TimelineListState.ContactNotFound) {
            NotFound(actions.onBack, content)
        } else {
            Timeline(uiState, actions, now(), content)
        }
    }
    when (uiState.openSheet) {
        FilterSheet.Period -> PeriodSheet(uiState, actions)
        FilterSheet.EventType -> TypeSheet(uiState, actions)
        null -> Unit
    }
}

@Composable
private fun TimelineTopBar(
    name: String,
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
            Column(Modifier.weight(1f).padding(horizontal = 4.dp).semantics(mergeDescendants = true) { heading() }) {
                Text(
                    text = stringResource(R.string.timeline_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Timeline(
    uiState: ContactTimelineUiState,
    actions: TimelineActions,
    now: Long,
    modifier: Modifier = Modifier,
) {
    val refreshLabel = stringResource(R.string.vaults_refresh)
    val refresh = CustomAccessibilityAction(refreshLabel) { actions.onRefresh().let { true } }
    val listState = rememberLazyListState()
    val sections = uiState.sections
    // Which life event each list item is, so the view model hears how far the person scrolled.
    val rowIndex =
        remember(sections) { sections.flatMap { it.events }.withIndex().associate { (index, event) -> eventKey(event.id) to index } }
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
            staleSince = uiState.staleSince,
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
                item(key = "filters") { Filters(uiState, actions, refresh) }
                when (val list = uiState.list) {
                    TimelineListState.Loading -> item(key = "loading") { Loading() }
                    is TimelineListState.Failed -> item(key = "failed") { Failed(list.error, actions.onTryAgain) }
                    TimelineListState.ContactNotFound -> Unit
                    is TimelineListState.Loaded -> rows(uiState, actions)
                }
            }
        }
    }
}

private fun eventKey(id: String) = "event:$id"

private fun LazyListScope.rows(
    uiState: ContactTimelineUiState,
    actions: TimelineActions,
) {
    when (uiState.empty) {
        TimelineEmpty.NothingYet -> {
            item(key = "empty") {
                Centred(
                    stringResource(R.string.timeline_empty_title, uiState.contactName),
                    stringResource(R.string.timeline_empty_body, uiState.contactName),
                )
            }
        }

        TimelineEmpty.NothingMatches -> {
            item(key = "nothing") {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Centred(stringResource(R.string.timeline_nothing_matches), stringResource(R.string.timeline_nothing_matches_body))
                    TextButton(onClick = actions.onClearFilters, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.timeline_clear_filters))
                    }
                }
            }
        }

        null -> {
            uiState.sections.forEach { section ->
                val key =
                    when (val heading = section.heading) {
                        SectionHeading.Upcoming -> "heading:upcoming"
                        is SectionHeading.Year -> "heading:${heading.year}"
                    }
                item(key = key) { SectionHeader(section) }
                items(section.events, key = { eventKey(it.id) }) { LifeEventRow(it) }
            }
            item(key = "more") { LoadMore(uiState, actions.onTryAgainLoadMore) }
        }
    }
}

@Composable
private fun SectionHeader(section: TimelineSection) {
    val label =
        when (val heading = section.heading) {
            SectionHeading.Upcoming -> stringResource(R.string.timeline_upcoming)
            is SectionHeading.Year -> heading.year.toString()
        }
    TimelineHeading(label, section.count)
}

// Filters

@Composable
private fun Filters(
    uiState: ContactTimelineUiState,
    actions: TimelineActions,
    refresh: CustomAccessibilityAction,
) {
    val filter = uiState.filter
    val typeGroups = (uiState.types as? TypesState.Loaded)?.groups
    Column(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterButton(
                label = stringResource(R.string.timeline_chip, stringResource(R.string.timeline_period), periodLabel(filter.slice)),
                set = filter.slice != null,
                onClick = { actions.onOpenSheet(FilterSheet.Period) },
            )
            val typeLabel =
                when {
                    filter.typeId == null -> stringResource(R.string.timeline_all_event_types)

                    // The chosen type is always named, even before (or without) the list of types.
                    else -> typeGroups?.let { typeName(it, filter.typeId) } ?: stringResource(R.string.timeline_filtered)
                }
            FilterButton(
                label = stringResource(R.string.timeline_chip, stringResource(R.string.timeline_event_type), typeLabel),
                set = filter.typeId != null,
                onClick = { actions.onOpenSheet(FilterSheet.EventType) },
                // The types come from the instance: until they do, there is nothing to choose from.
                enabled = typeGroups != null,
            )
            if (filter.isSet) {
                TextButton(onClick = actions.onClearFilters, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.timeline_clear_filters))
                }
            }
        }
        val list = uiState.list
        // The same line stays while a filter reloads, so its new count is announced (polite live region).
        if (list is TimelineListState.Loaded || list == TimelineListState.Loading) {
            val total = (list as? TimelineListState.Loaded)?.timeline?.total
            Text(
                text =
                    stringResource(
                        R.string.timeline_choice,
                        periodLabel(filter.slice),
                        if (total == null) {
                            stringResource(R.string.timeline_loading)
                        } else {
                            pluralStringResource(R.plurals.contact_timeline_entries, total, total)
                        },
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // The pull's alternative is offered here too.
                modifier =
                    Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                        customActions = listOf(refresh)
                    },
            )
        }
    }
}

/**
 * A filter: a button opening its sheet, its value in its label. A filter set carries a check mark, not
 * colour alone; read as a button, since it opens a sheet rather than toggling.
 */
@Composable
private fun FilterButton(
    label: String,
    set: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    AssistChip(
        onClick = onClick,
        enabled = enabled,
        label = { Text(label) },
        leadingIcon =
            if (set) {
                { Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(16.dp)) }
            } else {
                null
            },
        trailingIcon = { ChevronDown() },
        colors =
            if (set) {
                AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            } else {
                AssistChipDefaults.assistChipColors()
            },
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

@Composable
private fun ChevronDown() {
    Icon(painterResource(R.drawable.ic_chevron_down), contentDescription = null, modifier = Modifier.size(14.dp))
}

@Composable
private fun periodLabel(slice: String?): String =
    when (slice) {
        null -> stringResource(R.string.timeline_all)
        UPCOMING -> stringResource(R.string.timeline_upcoming)
        PAST -> stringResource(R.string.timeline_past)
        else -> slice
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodSheet(
    uiState: ContactTimelineUiState,
    actions: TimelineActions,
) {
    val periods = uiState.periods
    ModalBottomSheet(onDismissRequest = actions.onCloseSheet) {
        LazyColumn(Modifier.selectableGroup(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { SheetTitle(stringResource(R.string.timeline_period)) }
            items(periods.main, key = { it.slice ?: "all" }) { choice ->
                ChoiceRow(
                    periodLabel(choice.slice),
                    choice.count,
                    uiState.filter.slice == choice.slice,
                ) { actions.onChoosePeriod(choice.slice) }
            }
            if (periods.years.isNotEmpty()) {
                item { SheetHeading(stringResource(R.string.timeline_years)) }
                items(periods.years, key = { it.slice ?: "all" }) { choice ->
                    ChoiceRow(
                        periodLabel(choice.slice),
                        choice.count,
                        uiState.filter.slice == choice.slice,
                    ) { actions.onChoosePeriod(choice.slice) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TypeSheet(
    uiState: ContactTimelineUiState,
    actions: TimelineActions,
) {
    val groups = (uiState.types as? TypesState.Loaded)?.groups.orEmpty()
    ModalBottomSheet(onDismissRequest = actions.onCloseSheet) {
        LazyColumn(Modifier.selectableGroup(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { SheetTitle(stringResource(R.string.timeline_event_type)) }
            item {
                ChoiceRow(
                    stringResource(R.string.timeline_all_event_types),
                    null,
                    uiState.filter.typeId == null,
                ) { actions.onChooseType(null) }
            }
            groups.forEach { group ->
                item { SheetHeading(group.category ?: stringResource(R.string.timeline_other_types)) }
                items(group.types, key = { it.id }) { type ->
                    ChoiceRow(type.name, null, uiState.filter.typeId == type.id) { actions.onChooseType(type.id) }
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
    )
}

@Composable
private fun SheetHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}

/** One choice: the whole row is the radio button, read with its name, its count and whether it is chosen. */
@Composable
private fun ChoiceRow(
    label: String,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val text =
        if (count ==
            null
        ) {
            label
        } else {
            stringResource(R.string.timeline_choice, label, pluralStringResource(R.plurals.contact_timeline_entries, count, count))
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

// States

@Composable
private fun LoadMore(
    uiState: ContactTimelineUiState,
    onTryAgain: () -> Unit,
) {
    when {
        uiState.moreNeedsConnection -> {
            Text(
                text = stringResource(R.string.timeline_more_needs_connection),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
        }

        uiState.loadMoreError != null -> {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.timeline_load_more_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                TryAgain(onTryAgain)
            }
        }

        uiState.loadingMore -> {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                Loading(stringResource(R.string.timeline_loading_more))
            }
        }
    }
}

@Composable
private fun Loading(label: String = stringResource(R.string.timeline_loading)) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.semantics { contentDescription = label })
    }
}

/** An empty state, centred under the filters. */
@Composable
private fun Centred(
    title: String,
    body: String,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 40.dp)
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
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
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
private fun NotFound(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.contact_not_found),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        OutlinedButton(
            onClick = onBack,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.contact_go_back))
        }
    }
}

// Previews

private const val PREVIEW_NOW = 1_796_169_600_000L // 2026-12-02

private val wholeTimelineSlices =
    listOf(
        TimelineSlice("upcoming", 1),
        TimelineSlice("past", 41),
        TimelineSlice("2026", 3),
        TimelineSlice("2025", 9),
    )

private val wholeTimelineSample =
    WholeTimeline(
        events =
            listOf(
                LifeEventShown(
                    "e1",
                    "Thanksgiving dinner",
                    "2026-12-24",
                    DatePrecision.Day,
                    "Monica's flat",
                    participants = listOf("Monica", "Ross"),
                ),
                LifeEventShown(
                    "e2",
                    "Trip to London",
                    "2026-11-28",
                    DatePrecision.Day,
                    "London",
                    "Rain all week.",
                    listOf("Phoebe", "Joey"),
                ),
                LifeEventShown("e3", "Cooking class", "2026-06-18", DatePrecision.Month),
                LifeEventShown("e4", "Moved to New York", "2025-06-01", DatePrecision.Year, participants = listOf("Rachel")),
            ),
        nextPage = 2,
        total = 42,
        slices = wholeTimelineSlices,
        today = "2026-12-02",
    )

private val wholeTimelineTypes =
    TypesState.Loaded(listOf(EventTypeGroup("Social", listOf(EventTypeChoice("meal", "Meal"), EventTypeChoice("trip", "Trip")))))

private val wholeTimelineLoaded =
    ContactTimelineUiState(
        contactName = "Chandler Bing",
        list = TimelineListState.Loaded(wholeTimelineSample),
        types = wholeTimelineTypes,
        loadingMore = true,
    )

@Composable
private fun Preview(state: ContactTimelineUiState) {
    MonicaTheme {
        ContactTimelineScreen(uiState = state, actions = TimelineActions(), now = { PREVIEW_NOW })
    }
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TimelineLoadedPreview() = Preview(wholeTimelineLoaded)

@Preview(name = "French", showSystemUi = true, locale = "fr")
@Composable
private fun TimelineFrenchPreview() = Preview(wholeTimelineLoaded)

@Preview(name = "Filtered", showSystemUi = true)
@Preview(name = "Filtered, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TimelineFilteredPreview() =
    Preview(
        wholeTimelineLoaded.copy(
            filter = TimelineFilter(slice = "2025", typeId = "trip"),
            list =
                TimelineListState.Loaded(
                    wholeTimelineSample.copy(events = listOf(wholeTimelineSample.events[3]), nextPage = null, total = 1),
                ),
            loadingMore = false,
        ),
    )

@Preview(name = "Offline", showSystemUi = true)
@Preview(name = "Offline, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TimelineOfflinePreview() =
    Preview(
        wholeTimelineLoaded.copy(
            list = TimelineListState.Loaded(wholeTimelineSample, staleSince = PREVIEW_NOW - 3 * 86_400_000L),
            types = TypesState.Unavailable,
            loadingMore = false,
        ),
    )

@Preview(name = "Empty", showSystemUi = true)
@Preview(name = "Empty, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TimelineEmptyPreview() =
    Preview(
        wholeTimelineLoaded.copy(
            list = TimelineListState.Loaded(wholeTimelineSample.copy(events = emptyList(), nextPage = null, total = 0)),
        ),
    )

@Preview(name = "Nothing matches", showSystemUi = true)
@Composable
private fun TimelineNothingMatchesPreview() =
    Preview(
        wholeTimelineLoaded.copy(
            filter = TimelineFilter(slice = "2019"),
            list = TimelineListState.Loaded(wholeTimelineSample.copy(events = emptyList(), nextPage = null, total = 0)),
        ),
    )

@Preview(name = "Loading", showSystemUi = true)
@Preview(name = "Loading, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TimelineLoadingPreview() = Preview(ContactTimelineUiState(contactName = "Chandler Bing"))

@Preview(name = "Failed", showSystemUi = true)
@Preview(name = "Failed, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TimelineFailedPreview() =
    Preview(ContactTimelineUiState(contactName = "Chandler Bing", list = TimelineListState.Failed(AuthError.Unreachable)))

@Preview(name = "Load more failed", showSystemUi = true)
@Composable
private fun TimelineLoadMoreFailedPreview() = Preview(wholeTimelineLoaded.copy(loadingMore = false, loadMoreError = AuthError.Unreachable))

@Preview(name = "Not found", showSystemUi = true)
@Composable
private fun TimelineNotFoundPreview() =
    Preview(ContactTimelineUiState(contactName = "Chandler Bing", list = TimelineListState.ContactNotFound))
