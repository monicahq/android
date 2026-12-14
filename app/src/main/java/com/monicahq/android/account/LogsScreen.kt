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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.ui.StaleNotice
import com.monicahq.android.ui.relativeTime
import com.monicahq.android.ui.theme.MonicaTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Connects [LogsScreen] to its view model. */
@Composable
fun LogsRoute(
    onOpenMenu: () -> Unit,
    onBrowseAll: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    viewModel: LogsViewModel = viewModel(factory = LogsViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LogsScreen(
        uiState = uiState,
        bottomBar = bottomBar,
        actions =
            LogsActions(
                onOpenMenu = onOpenMenu,
                onBrowseAll = onBrowseAll,
                onTryAgain = viewModel::tryAgain,
                onRefresh = viewModel::refresh,
                onRefreshErrorShown = viewModel::refreshErrorShown,
                onVisibleUntil = viewModel::visibleUntil,
                onTryAgainLoadMore = viewModel::tryAgainLoadMore,
                onToggleEmail = viewModel::toggleEmail,
                onRetryEmail = viewModel::retryEmail,
            ),
    )
}

/** Everything the Logs screen can ask for. */
data class LogsActions(
    val onOpenMenu: () -> Unit = {},
    val onBrowseAll: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRefreshErrorShown: () -> Unit = {},
    val onVisibleUntil: (Int) -> Unit = {},
    val onTryAgainLoadMore: () -> Unit = {},
    val onToggleEmail: (String) -> Unit = {},
    val onRetryEmail: (String) -> Unit = {},
)

/**
 * The account's logs (specs/019-account-logs/contracts/screen.md): what happened on the account,
 * newest first, loaded while scrolling, then the latest emails sent, each opened in place. Stateless.
 */
@Composable
fun LogsScreen(
    uiState: LogsUiState,
    actions: LogsActions,
    modifier: Modifier = Modifier,
    /** The time relative moments count from; previews fix it. */
    now: () -> Long = System::currentTimeMillis,
    bottomBar: @Composable () -> Unit = {},
) {
    val title = stringResource(R.string.settings_logs)
    LogsScaffold(
        title = title,
        refreshError = uiState.refreshError,
        refreshFailed = stringResource(R.string.logs_refresh_failed),
        onRefreshErrorShown = actions.onRefreshErrorShown,
        topBar = { LogsTopBar(title, R.drawable.ic_menu, stringResource(R.string.settings_open_menu), actions.onOpenMenu) },
        modifier = modifier,
        bottomBar = bottomBar,
    ) { content ->
        val listState = rememberLazyListState()
        val entries = (uiState.activity as? ListState.Loaded)?.page?.items.orEmpty()
        ReportScroll(
            listState,
            remember(entries) {
                entries
                    .mapIndexed {
                        index,
                        entry,
                        ->
                        logKey(entry.id) to index
                    }.toMap()
            },
            actions.onVisibleUntil,
        )
        RefreshableList(
            staleSince = uiState.staleSince,
            refreshing = uiState.refreshing,
            onRefresh = actions.onRefresh,
            listState = listState,
            now = now(),
            modifier = content,
        ) {
            // Emails first: five rows at most, so they never sit behind a list that keeps loading (research R9).
            item(key = "emails-heading") {
                SectionTitle(stringResource(R.string.emails_sent_title), stringResource(R.string.emails_sent_description))
            }
            emails(
                list = uiState.emails,
                openEmails = uiState.openEmails,
                now = now(),
                onToggle = actions.onToggleEmail,
                onRetry = actions.onRetryEmail,
                onTryAgain = actions.onTryAgain,
            )
            if (uiState.showBrowseAll) {
                item(key = "browse-all") {
                    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                        TextButton(onClick = actions.onBrowseAll, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.emails_sent_browse_all))
                        }
                    }
                }
            }
            item(key = "activity-heading") {
                SectionTitle(stringResource(R.string.logs_activity), stringResource(R.string.logs_activity_description))
            }
            activity(uiState, actions, now())
        }
    }
}

private fun logKey(id: String) = "log:$id"

private fun LazyListScope.activity(
    uiState: LogsUiState,
    actions: LogsActions,
    now: Long,
) {
    when (val list = uiState.activity) {
        ListState.Loading -> {
            item(key = "activity-loading") { LogsLoading(stringResource(R.string.logs_loading)) }
        }

        is ListState.Failed -> {
            item(key = "activity-failed") { LogsFailed(list.error, actions.onTryAgain) }
        }

        is ListState.Loaded -> {
            if (list.page.items.isEmpty()) {
                item(key = "activity-empty") {
                    EmptyState(stringResource(R.string.logs_activity_empty_title), stringResource(R.string.logs_activity_empty_body))
                }
            } else {
                items(list.page.items, key = { logKey(it.id) }) { LogRow(it, now) }
                item(key = "activity-more") {
                    LoadMoreRow(
                        moreNeedsConnection = uiState.moreNeedsConnection,
                        needsConnection = stringResource(R.string.logs_more_needs_connection),
                        error = uiState.loadMoreError,
                        failed = stringResource(R.string.logs_load_more_failed),
                        loading = uiState.loadingMore,
                        onTryAgain = actions.onTryAgainLoadMore,
                    )
                }
            }
        }
    }
}

/** One thing that happened on the account, read by TalkBack as one item. */
@Composable
private fun LogRow(
    entry: LogEntry,
    now: Long,
) {
    val refresh = LocalRefreshAction.current
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { customActions = refresh }
                .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.author,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = entry.action,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
        Text(
            text = entry.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = moment(entry.createdAt, now),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = entry.ipAddress ?: stringResource(R.string.logs_no_address),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = if (entry.ipAddress != null) FontFamily.Monospace else null,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** "3 hours ago · 10 Dec 2026, 12:04": how long ago, and exactly when, in the phone's zone and language. */
@Composable
internal fun moment(
    at: Long,
    now: Long,
): String {
    val locale = LocalConfiguration.current.locales[0]
    val exact =
        remember(at, locale) {
            DateTimeFormatter
                .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(locale)
                .format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))
        }
    return stringResource(R.string.logs_moment, relativeTime(at, now), exact)
}

// Shared with the Emails sent screen.

/** The emails of a list, each opened in place, or the list's loading, error or empty state. */
internal fun LazyListScope.emails(
    list: ListState<EmailSent>,
    openEmails: Map<String, EmailCopyState>,
    now: Long,
    onToggle: (String) -> Unit,
    onRetry: (String) -> Unit,
    onTryAgain: () -> Unit,
) {
    when (list) {
        ListState.Loading -> {
            item(key = "emails-loading") { LogsLoading(stringResource(R.string.logs_loading)) }
        }

        is ListState.Failed -> {
            item(key = "emails-failed") { LogsFailed(list.error, onTryAgain) }
        }

        is ListState.Loaded -> {
            if (list.page.items.isEmpty()) {
                item(key = "emails-empty") {
                    EmptyState(stringResource(R.string.emails_sent_empty_title), stringResource(R.string.emails_sent_empty_body))
                }
            } else {
                items(list.page.items, key = { emailKey(it.id) }) { email ->
                    EmailRow(email, openEmails[email.id], now, onToggle = { onToggle(email.id) }, onRetry = { onRetry(email.id) })
                }
            }
        }
    }
}

internal fun emailKey(id: String) = "email:$id"

/** One email sent: a button opening the copy that was sent under it, or closing it. */
@Composable
internal fun EmailRow(
    email: EmailSent,
    open: EmailCopyState?,
    now: Long,
    onToggle: () -> Unit,
    onRetry: () -> Unit,
) {
    val expanded = open != null
    val state = stringResource(if (expanded) R.string.emails_sent_expanded else R.string.emails_sent_collapsed)
    val refresh = LocalRefreshAction.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = onToggle)
                    .semantics(mergeDescendants = true) {
                        stateDescription = state
                        customActions = refresh
                        if (expanded) collapse { onToggle().let { true } } else expand { onToggle().let { true } }
                    }.padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                painterResource(R.drawable.ic_email),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp).size(20.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                email.subject?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = stringResource(R.string.emails_sent_to, email.emailAddress),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    email.status?.let { StatusLabel(it) }
                    email.sentAt?.let {
                        Text(
                            text = stringResource(R.string.emails_sent_sent, moment(it, now)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }
                }
            }
            Icon(
                painterResource(R.drawable.ic_chevron_down),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                // Turned, not animated: nothing moves when animations are off.
                modifier = Modifier.padding(top = 2.dp).size(16.dp).rotate(if (expanded) 180f else 0f),
            )
        }
        if (open != null) EmailCopyPanel(open, onRetry)
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Where an email got to, in words; a refused email is also in the error colour. */
@Composable
private fun StatusLabel(status: DeliveryStatus) {
    val (label, failed) =
        when (status) {
            DeliveryStatus.Delivered -> R.string.emails_sent_delivered to false
            DeliveryStatus.Sent -> R.string.emails_sent_on_its_way to false
            DeliveryStatus.Bounced -> R.string.emails_sent_bounced to true
            DeliveryStatus.Complained -> R.string.emails_sent_complained to true
        }
    val colour = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, colour),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = colour,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** The copy of an opened email, or why it is not there. */
@Composable
private fun EmailCopyPanel(
    open: EmailCopyState,
    onRetry: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (open) {
            EmailCopyState.Loading -> {
                LogsLoading(stringResource(R.string.emails_sent_loading_email), padding = 8.dp)
            }

            is EmailCopyState.Shown -> {
                Text(
                    text = stringResource(R.string.emails_sent_links_removed),
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                open.body?.let { body ->
                    // The instance removed every link; none is made clickable here (research R5).
                    val text = remember(body) { AnnotatedString.fromHtml(body) }
                    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            EmailCopyState.NeedsConnection -> {
                Text(
                    text = stringResource(R.string.emails_sent_email_needs_connection),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            is EmailCopyState.Failed -> {
                Text(
                    text = stringResource(open.error.message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TryAgain(onRetry)
            }
        }
    }
}

/** A screen of the logs: its top bar, its snackbar for a failed refresh, and its content. */
@Composable
internal fun LogsScaffold(
    title: String,
    refreshError: AuthError?,
    refreshFailed: String,
    onRefreshErrorShown: () -> Unit,
    topBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(refreshError) {
        if (refreshError != null) {
            snackbarHostState.showSnackbar(refreshFailed, withDismissAction = true, duration = SnackbarDuration.Long)
            onRefreshErrorShown()
        }
    }
    Scaffold(
        modifier = modifier.fillMaxSize().semantics { paneTitle = title },
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = topBar,
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        content(Modifier.padding(padding).fillMaxSize())
    }
}

@Composable
internal fun LogsTopBar(
    title: String,
    icon: Int,
    iconLabel: String,
    onIcon: () -> Unit,
) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onIcon) {
                Icon(painterResource(icon), contentDescription = iconLabel, modifier = Modifier.size(20.dp))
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

/** The not-up-to-date notice above a list that can be pulled down, or refreshed from TalkBack's actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RefreshableList(
    staleSince: Long?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    listState: LazyListState,
    now: Long,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    val refreshLabel = stringResource(R.string.logs_refresh)
    val refresh = CustomAccessibilityAction(refreshLabel) { onRefresh().let { true } }
    Column(modifier) {
        // Outside the list: visible and announced even when the list is scrolled.
        StaleNotice(
            staleSince = staleSince,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp),
            now = now,
        )
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.weight(1f)) {
            // The pull gesture has an alternative in TalkBack's and Switch Access's actions, on the list
            // and on every row TalkBack focuses (it never focuses a list whose rows can be focused).
            CompositionLocalProvider(LocalRefreshAction provides listOf(refresh)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().semantics { customActions = listOf(refresh) },
                    contentPadding = PaddingValues(bottom = 24.dp),
                    content = content,
                )
            }
        }
    }
}

/** The Refresh action of the list around, for each row TalkBack focuses. */
private val LocalRefreshAction = staticCompositionLocalOf<List<CustomAccessibilityAction>> { emptyList() }

/** Tells [onVisibleUntil] the index of the last row of [rowIndex] on screen, as the person scrolls. */
@Composable
internal fun ReportScroll(
    listState: LazyListState,
    rowIndex: Map<String, Int>,
    onVisibleUntil: (Int) -> Unit,
) {
    val report by rememberUpdatedState(onVisibleUntil)
    LaunchedEffect(listState, rowIndex) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo
                .lastOrNull { it.key in rowIndex }
                ?.key
        }.filterNotNull()
            .distinctUntilChanged()
            .collect { key -> rowIndex[key]?.let(report) }
    }
}

@Composable
internal fun SectionTitle(
    /** Null when the top bar already says it: the description shows alone. */
    title: String?,
    description: String?,
) {
    val refresh = LocalRefreshAction.current
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics { customActions = refresh }
                .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        title?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
        }
        description?.let {
            Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The end of a list: loading the next page, its failure, or that the rest needs a connection. */
@Composable
internal fun LoadMoreRow(
    moreNeedsConnection: Boolean,
    needsConnection: String,
    error: AuthError?,
    failed: String,
    loading: Boolean,
    onTryAgain: () -> Unit,
) {
    // One lasting live region whose content changes: TalkBack announces a change, not a node that appears.
    Box(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        LoadMoreContent(moreNeedsConnection, needsConnection, error, failed, loading, onTryAgain)
    }
}

@Composable
private fun LoadMoreContent(
    moreNeedsConnection: Boolean,
    needsConnection: String,
    error: AuthError?,
    failed: String,
    loading: Boolean,
    onTryAgain: () -> Unit,
) {
    when {
        moreNeedsConnection -> {
            Text(
                text = needsConnection,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
        }

        error != null -> {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = failed,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                TryAgain(onTryAgain)
            }
        }

        loading -> {
            LogsLoading(stringResource(R.string.logs_loading_more), padding = 16.dp)
        }
    }
}

@Composable
internal fun LogsLoading(
    label: String,
    padding: androidx.compose.ui.unit.Dp = 32.dp,
) {
    Box(Modifier.fillMaxWidth().padding(padding), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            Modifier.semantics {
                contentDescription = label
                liveRegion = LiveRegionMode.Polite
            },
        )
    }
}

@Composable
internal fun LogsFailed(
    error: AuthError,
    onTryAgain: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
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
internal fun EmptyState(
    title: String,
    body: String,
) {
    val refresh = LocalRefreshAction.current
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 24.dp)
                .semantics(mergeDescendants = true) { customActions = refresh },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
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
private fun TryAgain(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text(stringResource(R.string.logs_try_again))
    }
}

// Previews

internal const val LOGS_PREVIEW_NOW = 1_796_256_000_000L

internal val previewEmails =
    listOf(
        EmailSent("42", "A sign-in from a new place", "michael@dundermifflin.com", DeliveryStatus.Delivered, LOGS_PREVIEW_NOW - 3_600_000),
        EmailSent("41", "Your sign-in link", "dwight@dundermifflin.com", DeliveryStatus.Bounced, LOGS_PREVIEW_NOW - 86_400_000),
        EmailSent("40", "Your password was changed", "michael@dundermifflin.com", DeliveryStatus.Sent, LOGS_PREVIEW_NOW - 172_800_000),
        EmailSent("39", null, "michael@dundermifflin.com", DeliveryStatus.Complained, null),
    )

private val previewEntries =
    listOf(
        LogEntry(
            "12",
            "Michael Scott",
            "api_key_created",
            "Created the API key called Dundie awards bot",
            "192.168.1.24",
            LOGS_PREVIEW_NOW - 600_000,
        ),
        LogEntry(
            "11",
            "Michael Scott",
            "vault_created",
            "Created the vault called Scranton",
            "2001:0db8:85a3:0000:0000:8a2e:0370:7334",
            LOGS_PREVIEW_NOW - 7_200_000,
        ),
        LogEntry("10", "The system", "account_created", "Created the account", null, LOGS_PREVIEW_NOW - 864_000_000),
    )

private val previewLoaded =
    LogsUiState(
        activity = ListState.Loaded(Page(previewEntries, total = 40, nextPage = 2)),
        emails = ListState.Loaded(Page(previewEmails, total = 12, nextPage = 2)),
        loadingMore = true,
        openEmails =
            mapOf(
                "42" to
                    EmailCopyState.Shown(
                        "<p>Somebody just signed in to your account from a device we have not seen before.</p><p>If it was you, there is nothing to do.</p>",
                    ),
            ),
    )

@Composable
private fun Preview(state: LogsUiState) {
    MonicaTheme { LogsScreen(uiState = state, actions = LogsActions(), now = { LOGS_PREVIEW_NOW }) }
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LogsLoadedPreview() = Preview(previewLoaded)

@Preview(name = "French", showSystemUi = true, locale = "fr")
@Composable
private fun LogsFrenchPreview() = Preview(previewLoaded)

@Preview(name = "Loading", showSystemUi = true)
@Composable
private fun LogsLoadingPreview() = Preview(LogsUiState())

@Preview(name = "Empty", showSystemUi = true)
@Preview(name = "Empty, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LogsEmptyPreview() =
    Preview(LogsUiState(activity = ListState.Loaded(Page(emptyList(), 0, null)), emails = ListState.Loaded(Page(emptyList(), 0, null))))

@Preview(name = "Failed", showSystemUi = true)
@Preview(name = "Failed, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LogsFailedPreview() =
    Preview(
        LogsUiState(
            activity = ListState.Failed(AuthError.Unreachable),
            emails = ListState.Failed(AuthError.Unreachable),
        ),
    )

@Preview(name = "Opening, failing, load more failed", showSystemUi = true)
@Preview(name = "Opening, failing, load more failed, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LogsEmailStatesPreview() =
    Preview(
        previewLoaded.copy(
            loadingMore = false,
            loadMoreError = AuthError.ServerError,
            openEmails = mapOf("42" to EmailCopyState.Loading, "41" to EmailCopyState.Failed(AuthError.ServerError)),
        ),
    )

@Preview(name = "Offline", showSystemUi = true)
@Preview(name = "Offline, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LogsOfflinePreview() =
    Preview(
        LogsUiState(
            activity = ListState.Loaded(Page(previewEntries, total = 40, nextPage = 2), staleSince = LOGS_PREVIEW_NOW - 10_800_000),
            emails = ListState.Loaded(Page(previewEmails, total = 12, nextPage = 2), staleSince = LOGS_PREVIEW_NOW - 10_800_000),
            openEmails = mapOf("41" to EmailCopyState.NeedsConnection),
        ),
    )
