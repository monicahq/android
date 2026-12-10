/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.search

import android.content.res.Configuration
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.ui.relativeTime
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.ui.theme.colours
import com.monicahq.android.vault.FaceCircle
import com.monicahq.android.vault.VaultColour
import com.monicahq.android.vault.faceShown
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull

/** Connects [SearchScreen] to its view model. */
@Composable
fun SearchRoute(
    vaultId: String,
    onBack: () -> Unit,
    onContact: (vaultId: String, contactId: String) -> Unit,
    viewModel: SearchViewModel = viewModel(key = "search-$vaultId", factory = SearchViewModel.factory(vaultId)),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SearchScreen(
        uiState = uiState,
        actions =
            SearchActions(
                onBack = onBack,
                onContact = onContact,
                onType = viewModel::type,
                onSubmit = viewModel::submit,
                onScope = viewModel::chooseScope,
                onTryAgain = viewModel::tryAgain,
                onVisibleUntil = viewModel::visibleUntil,
                onTryAgainLoadMore = viewModel::tryAgainLoadMore,
            ),
    )
}

/** Everything the search screen can ask for. */
data class SearchActions(
    val onBack: () -> Unit = {},
    val onContact: (vaultId: String, contactId: String) -> Unit = { _, _ -> },
    val onType: (String) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onScope: (SearchScope) -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onVisibleUntil: (Int) -> Unit = {},
    val onTryAgainLoadMore: () -> Unit = {},
)

/**
 * A vault's search, as the web's Search page, people only: the field, where to search, then what
 * was found, with where the words were found. A row opens the person's page. Stateless.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    actions: SearchActions,
    now: () -> Long = System::currentTimeMillis,
) {
    val listState = rememberLazyListState()
    val onVisibleUntil by rememberUpdatedState(actions.onVisibleUntil)
    LaunchedEffect(listState) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index
        }.filterNotNull()
            .distinctUntilChanged()
            .collect { onVisibleUntil(it) }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.search_title), modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(
                            painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.search_back),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val found = (uiState.results as? ResultsState.Found)?.results
        // The field, the scope and the state line stay above the list, never scrolled away: a live
        // region that is not composed announces nothing.
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            SearchField(uiState.query, actions)
            ScopeChoice(uiState.scope, actions.onScope)
            StateLine(uiState, actions.onTryAgain, now)
            if (found != null) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 16.dp),
                ) {
                    items(found.people, key = { it.id }) { person ->
                        PersonRow(person, uiState.words, showVault = uiState.scope == SearchScope.Account, onClick = {
                            actions.onContact(person.vaultId, person.id)
                        })
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    item(key = "more") { LoadMore(uiState.loadingMore, uiState.loadMoreError, actions.onTryAgainLoadMore) }
                }
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    actions: SearchActions,
) {
    val focus = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    // The keyboard comes up on opening, as the web's Search page focuses its field (FR-002).
    LaunchedEffect(Unit) { if (query.isEmpty()) focusRequester.requestFocus() }
    OutlinedTextField(
        value = query,
        onValueChange = actions.onType,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).focusRequester(focusRequester),
        label = { Text(stringResource(R.string.search_label)) },
        placeholder = { Text(stringResource(R.string.search_placeholder)) },
        supportingText = { Text(stringResource(R.string.search_help)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon =
            if (query.isEmpty()) {
                null
            } else {
                {
                    IconButton(
                        onClick = {
                            actions.onType("")
                            // The button goes away with the text: focus returns to the field.
                            focusRequester.requestFocus()
                        },
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.search_clear),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
        singleLine = true,
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions =
            KeyboardActions(
                onSearch = {
                    actions.onSubmit()
                    focus.clearFocus()
                },
            ),
        colors =
            OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.background,
                focusedContainerColor = MaterialTheme.colorScheme.background,
            ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScopeChoice(
    scope: SearchScope,
    onScope: (SearchScope) -> Unit,
) {
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.search_scope_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val options = listOf(SearchScope.Vault to R.string.search_scope_vault, SearchScope.Account to R.string.search_scope_account)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (option, label) ->
                SegmentedButton(
                    selected = scope == option,
                    onClick = { onScope(option) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    // Borders and the chosen fill measured against the page, as the field's border.
                    colors =
                        SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.onSurface,
                            activeContentColor = MaterialTheme.colorScheme.background,
                            activeBorderColor = MaterialTheme.colorScheme.onSurface,
                            inactiveContainerColor = MaterialTheme.colorScheme.background,
                            inactiveContentColor = MaterialTheme.colorScheme.onSurface,
                            inactiveBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(label)) }
            }
        }
    }
}

/** The count line, or what the screen has to say instead of results; each announced when it changes. */
@Composable
private fun StateLine(
    uiState: SearchUiState,
    onTryAgain: () -> Unit,
    now: () -> Long,
) {
    Box(Modifier.fillMaxWidth()) {
        when (val results = uiState.results) {
            ResultsState.Idle -> {
                Message(stringResource(R.string.search_idle_title), stringResource(R.string.search_idle_body))
            }

            ResultsState.TooShort -> {
                Message(null, stringResource(R.string.search_too_short))
            }

            ResultsState.Searching -> {
                val label = stringResource(R.string.search_searching)
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.semantics { contentDescription = label })
                }
            }

            is ResultsState.Found -> {
                Found(results.results, uiState, now)
            }

            ResultsState.NeedsConnection -> {
                Message(null, stringResource(R.string.search_needs_connection), onTryAgain)
            }

            ResultsState.Unavailable -> {
                Message(
                    stringResource(R.string.search_unavailable_title),
                    stringResource(R.string.search_unavailable_body),
                    onTryAgain,
                )
            }

            is ResultsState.Failed -> {
                Message(null, stringResource(results.error.message), onTryAgain)
            }
        }
    }
}

@Composable
private fun Found(
    results: SearchResults,
    uiState: SearchUiState,
    now: () -> Long,
) {
    val offlineSince = results.offlineSince
    Column(Modifier.fillMaxWidth()) {
        if (offlineSince != null) {
            Row(
                modifier =
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics(mergeDescendants = true) {
                        liveRegion = LiveRegionMode.Polite
                    },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_offline),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp).size(16.dp),
                )
                Text(
                    text = stringResource(R.string.search_offline_notice, relativeTime(offlineSince, now())),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        when {
            results.people.isEmpty() && offlineSince != null -> {
                Message(null, stringResource(R.string.search_offline_nothing, uiState.searched))
            }

            results.people.isEmpty() -> {
                val hint =
                    if (uiState.scope ==
                        SearchScope.Account
                    ) {
                        R.string.search_nothing_hint_account
                    } else {
                        R.string.search_nothing_hint_vault
                    }
                Message(stringResource(R.string.search_nothing_title, uiState.searched), stringResource(hint))
            }

            else -> {
                val plural = if (uiState.scope == SearchScope.Account) R.plurals.search_count_account else R.plurals.search_count_vault
                Text(
                    text = pluralStringResource(plural, results.total, results.total, uiState.searched),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

/** A title and a line, centred, with Try again when the search can be asked again. */
@Composable
private fun Message(
    title: String?,
    body: String,
    onTryAgain: (() -> Unit)? = null,
) {
    Column(
        modifier =
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp).semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (onTryAgain != null) TryAgain(onTryAgain)
    }
}

@Composable
private fun TryAgain(onTryAgain: () -> Unit) {
    OutlinedButton(onClick = onTryAgain, modifier = Modifier.padding(top = 6.dp).heightIn(min = 48.dp)) {
        Text(stringResource(R.string.search_try_again))
    }
}

/** One person found, read by TalkBack as one item: a button opening their page, in their own vault. */
@Composable
private fun PersonRow(
    person: PersonFound,
    words: List<String>,
    showVault: Boolean,
    onClick: () -> Unit,
) {
    val archived = stringResource(R.string.search_archived)
    val separator = stringResource(R.string.dashboard_vault_details_separator)
    val pause = stringResource(R.string.search_spoken_separator)
    val where =
        when {
            person.matched != null -> listOfNotNull(person.matched.label, person.matched.excerpt)
            person.details.isNotEmpty() -> person.details
            else -> emptyList()
        }
    val description =
        (listOfNotNull(person.name, archived.takeIf { person.archived }, person.vaultName.takeIf { showVault }) + where)
            .joinToString(pause)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .clearAndSetSemantics {
                    contentDescription = description
                    role = Role.Button
                }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FaceCircle(face = faceShown(person.name, null), size = 40.dp, initialsSize = 13.sp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = highlighted(person.name, words),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (person.archived) Badge(archived)
                if (showVault) Badge(person.vaultName)
            }
            val matched = person.matched
            when {
                matched != null -> {
                    Text(
                        text =
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(matched.label) }
                                if (matched.excerpt != null) {
                                    append(separator)
                                    append(highlighted(matched.excerpt, words))
                                }
                            },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                person.details.isNotEmpty() -> {
                    Text(
                        text = highlighted(person.details.joinToString(separator), words),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * [text] with the parts holding [words] bold and underlined on the amber tint, like the web's
 * marks; the underline keeps them visible where the tint is faint (FR-012).
 */
@Composable
private fun highlighted(
    text: String,
    words: List<String>,
): AnnotatedString {
    val amber = VaultColour.Amber.colours()
    val style =
        SpanStyle(
            fontWeight = FontWeight.Bold,
            textDecoration = TextDecoration.Underline,
            color = amber.initial,
            background = amber.tint,
        )
    val ranges = highlights(text, words)
    return buildAnnotatedString {
        append(text)
        ranges.forEach { addStyle(style, it.first, it.last + 1) }
    }
}

@Composable
private fun Badge(text: String) {
    Text(
        text = text,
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
            Message(null, stringResource(R.string.search_load_more_failed), onTryAgain)
        }

        loading -> {
            val label = stringResource(R.string.search_loading_more)
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.semantics { contentDescription = label })
            }
        }
    }
}

// Previews

private const val PREVIEW_NOW = 1_800_000_000_000L

private val previewPeople =
    listOf(
        PersonFound("dwight", "Dwight Schrute", "work", "Work", matched = Matched("Employer", "Schrute Farms")),
        PersonFound("mose", "Mose Schrute", "work", "Work", archived = true, matched = Matched("Cousin of", null)),
        PersonFound("farmer", "Farmer Jo", "work", "Work"),
    )

private val previewFound =
    SearchUiState(
        query = "farms",
        searched = "farms",
        words = listOf("farms"),
        results = ResultsState.Found(SearchResults(previewPeople, total = 3, nextPage = null)),
    )

@Composable
private fun Preview(state: SearchUiState) {
    MonicaTheme { SearchScreen(uiState = state, actions = SearchActions(), now = { PREVIEW_NOW }) }
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchScreenFoundPreview() = Preview(previewFound)

@Preview(name = "French", showSystemUi = true, locale = "fr")
@Composable
private fun SearchScreenFrenchPreview() = Preview(previewFound)

@Preview(name = "Idle", showSystemUi = true)
@Preview(name = "Idle, French", showSystemUi = true, locale = "fr")
@Composable
private fun SearchScreenIdlePreview() = Preview(SearchUiState())

@Preview(name = "Too short", showSystemUi = true)
@Composable
private fun SearchScreenTooShortPreview() = Preview(SearchUiState(query = "d", results = ResultsState.TooShort))

@Preview(name = "Searching", showSystemUi = true)
@Composable
private fun SearchScreenSearchingPreview() = Preview(SearchUiState(query = "farms", results = ResultsState.Searching))

@Preview(name = "Every vault", showSystemUi = true)
@Preview(name = "Every vault, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchScreenEveryVaultPreview() =
    Preview(
        SearchUiState(
            query = "zoe",
            searched = "zoe",
            words = listOf("zoe"),
            scope = SearchScope.Account,
            results =
                ResultsState.Found(
                    SearchResults(listOf(PersonFound("zoe", "Zoé Martin", "family", "Family")), total = 1, nextPage = null),
                ),
        ),
    )

@Preview(name = "Nothing matches", showSystemUi = true)
@Composable
private fun SearchScreenNothingPreview() =
    Preview(
        SearchUiState(
            query = "zzzz",
            searched = "zzzz",
            results = ResultsState.Found(SearchResults(emptyList(), 0, null)),
        ),
    )

@Preview(name = "Nothing matches, every vault", showSystemUi = true)
@Composable
private fun SearchScreenNothingEveryVaultPreview() =
    Preview(
        SearchUiState(
            query = "zzzz",
            searched = "zzzz",
            scope = SearchScope.Account,
            results = ResultsState.Found(SearchResults(emptyList(), 0, null)),
        ),
    )

@Preview(name = "Offline", showSystemUi = true)
@Preview(name = "Offline, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchScreenOfflinePreview() =
    Preview(
        SearchUiState(
            query = "pam",
            searched = "pam",
            words = listOf("pam"),
            results =
                ResultsState.Found(
                    SearchResults(
                        listOf(PersonFound("pam", "Pam Beesly", "work", "Work", details = listOf("pam@dundermifflin.com"))),
                        total = 1,
                        nextPage = null,
                        offlineSince = PREVIEW_NOW - 3 * 60 * 60 * 1000,
                    ),
                ),
        ),
    )

@Preview(name = "Offline, nothing", showSystemUi = true)
@Composable
private fun SearchScreenOfflineNothingPreview() =
    Preview(
        SearchUiState(
            query = "farms",
            searched = "farms",
            results = ResultsState.Found(SearchResults(emptyList(), 0, null, offlineSince = PREVIEW_NOW - 60 * 60 * 1000)),
        ),
    )

@Preview(name = "Needs a connection", showSystemUi = true)
@Composable
private fun SearchScreenNeedsConnectionPreview() = Preview(SearchUiState(query = "pam", results = ResultsState.NeedsConnection))

@Preview(name = "Unavailable", showSystemUi = true)
@Preview(name = "Unavailable, French", showSystemUi = true, locale = "fr")
@Composable
private fun SearchScreenUnavailablePreview() = Preview(SearchUiState(query = "pam", results = ResultsState.Unavailable))

@Preview(name = "Failed", showSystemUi = true)
@Composable
private fun SearchScreenFailedPreview() = Preview(SearchUiState(query = "pam", results = ResultsState.Failed(AuthError.ServerError)))

@Preview(name = "Loading more", showSystemUi = true)
@Composable
private fun SearchScreenLoadingMorePreview() = Preview(previewFound.copy(loadingMore = true))

@Preview(name = "Load more failed", showSystemUi = true)
@Composable
private fun SearchScreenLoadMoreFailedPreview() = Preview(previewFound.copy(loadMoreError = AuthError.Unreachable))
