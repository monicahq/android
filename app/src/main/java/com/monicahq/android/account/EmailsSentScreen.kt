/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import android.content.res.Configuration
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.ui.theme.MonicaTheme

/** Connects [EmailsSentScreen] to its view model. */
@Composable
fun EmailsSentRoute(
    onBack: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    viewModel: EmailsSentViewModel = viewModel(factory = EmailsSentViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    EmailsSentScreen(
        uiState = uiState,
        bottomBar = bottomBar,
        actions =
            EmailsSentActions(
                onBack = onBack,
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

/** Everything the Emails sent screen can ask for. */
data class EmailsSentActions(
    val onBack: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRefreshErrorShown: () -> Unit = {},
    val onVisibleUntil: (Int) -> Unit = {},
    val onTryAgainLoadMore: () -> Unit = {},
    val onToggleEmail: (String) -> Unit = {},
    val onRetryEmail: (String) -> Unit = {},
)

/**
 * Every email sent on behalf of the account (specs/019-account-logs/contracts/screen.md), most
 * recently sent first, loaded while scrolling, each opened in place as on Logs. Stateless.
 */
@Composable
fun EmailsSentScreen(
    uiState: EmailsSentUiState,
    actions: EmailsSentActions,
    modifier: Modifier = Modifier,
    now: () -> Long = System::currentTimeMillis,
    bottomBar: @Composable () -> Unit = {},
) {
    val title = stringResource(R.string.emails_sent_title)
    LogsScaffold(
        title = title,
        refreshError = uiState.refreshError,
        refreshFailed = stringResource(R.string.logs_refresh_failed),
        onRefreshErrorShown = actions.onRefreshErrorShown,
        topBar = { LogsTopBar(title, R.drawable.ic_arrow_back, stringResource(R.string.emails_sent_back), actions.onBack) },
        modifier = modifier,
        bottomBar = bottomBar,
    ) { content ->
        val listState = rememberLazyListState()
        val emails = (uiState.list as? ListState.Loaded)?.page?.items.orEmpty()
        ReportScroll(
            listState,
            remember(emails) {
                emails
                    .mapIndexed {
                        index,
                        email,
                        ->
                        emailKey(email.id) to index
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
            item(key = "description") { SectionTitle(null, stringResource(R.string.emails_sent_page_description)) }
            emails(
                list = uiState.list,
                openEmails = uiState.openEmails,
                now = now(),
                onToggle = actions.onToggleEmail,
                onRetry = actions.onRetryEmail,
                onTryAgain = actions.onTryAgain,
            )
            if (emails.isNotEmpty()) {
                item(key = "more") {
                    LoadMoreRow(
                        moreNeedsConnection = uiState.moreNeedsConnection,
                        needsConnection = stringResource(R.string.emails_sent_more_needs_connection),
                        error = uiState.loadMoreError,
                        failed = stringResource(R.string.emails_sent_load_more_failed),
                        loading = uiState.loadingMore,
                        onTryAgain = actions.onTryAgainLoadMore,
                    )
                }
            }
        }
    }
}

@Composable
private fun Preview(state: EmailsSentUiState) {
    MonicaTheme { EmailsSentScreen(uiState = state, actions = EmailsSentActions(), now = { LOGS_PREVIEW_NOW }) }
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "French", showSystemUi = true, locale = "fr")
@Composable
private fun EmailsSentLoadedPreview() =
    Preview(
        EmailsSentUiState(
            list = ListState.Loaded(Page(previewEmails, total = 30, nextPage = 2)),
            loadingMore = true,
            openEmails = mapOf("41" to EmailCopyState.Shown("<p>Here is your sign-in link.</p>")),
        ),
    )

@Preview(name = "Loading", showSystemUi = true)
@Composable
private fun EmailsSentLoadingPreview() = Preview(EmailsSentUiState())

@Preview(name = "Empty", showSystemUi = true)
@Preview(name = "Empty, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EmailsSentEmptyPreview() = Preview(EmailsSentUiState(list = ListState.Loaded(Page(emptyList(), 0, null))))

@Preview(name = "Failed", showSystemUi = true)
@Preview(name = "Failed, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EmailsSentFailedPreview() = Preview(EmailsSentUiState(list = ListState.Failed(AuthError.Unreachable)))

@Preview(name = "Offline", showSystemUi = true)
@Preview(name = "Offline, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EmailsSentOfflinePreview() =
    Preview(
        EmailsSentUiState(
            list = ListState.Loaded(Page(previewEmails, total = 30, nextPage = 2), staleSince = LOGS_PREVIEW_NOW - 10_800_000),
            openEmails = mapOf("42" to EmailCopyState.NeedsConnection),
        ),
    )

@Preview(name = "Load more failed", showSystemUi = true)
@Composable
private fun EmailsSentLoadMoreFailedPreview() =
    Preview(
        EmailsSentUiState(list = ListState.Loaded(Page(previewEmails, total = 30, nextPage = 2)), loadMoreError = AuthError.ServerError),
    )
