/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.knowledge

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.ui.StaleNotice
import com.monicahq.android.ui.relativeTime
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.vault.VaultNavigationBar
import com.monicahq.android.vault.VaultTab

/** What the note screen can ask for. */
data class NoteActions(
    val onBack: () -> Unit = {},
    val onDashboard: () -> Unit = {},
    val onPeople: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onRefreshErrorShown: () -> Unit = {},
)

/** Connects [NoteScreen] to its view model. */
@Composable
fun NoteRoute(
    vaultId: String,
    noteId: String,
    title: String,
    onBack: () -> Unit,
    onDashboard: () -> Unit,
    onPeople: () -> Unit,
    viewModel: NoteViewModel = viewModel(key = "note-$vaultId-$noteId", factory = NoteViewModel.factory(vaultId, noteId, title)),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    NoteScreen(
        uiState = uiState,
        actions =
            NoteActions(
                onBack = onBack,
                onDashboard = onDashboard,
                onPeople = onPeople,
                onRefresh = viewModel::refresh,
                onTryAgain = viewModel::tryAgain,
                onRefreshErrorShown = viewModel::refreshErrorShown,
            ),
    )
}

/** One note, its Markdown drawn natively (specs/020-knowledge-folders-notes/contracts/screen.md). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteScreen(
    uiState: NoteUiState,
    actions: NoteActions,
    modifier: Modifier = Modifier,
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
    Scaffold(
        modifier = modifier.fillMaxSize().semantics { paneTitle = uiState.title },
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            // No title here: the note's title heads the content, where it can wrap.
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.note_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            VaultNavigationBar(VaultTab.Knowledge, onDashboard = actions.onDashboard, onPeople = actions.onPeople, onKnowledge = {})
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Note(uiState, actions, now(), Modifier.padding(padding).fillMaxSize())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Note(
    uiState: NoteUiState,
    actions: NoteActions,
    now: Long,
    modifier: Modifier = Modifier,
) {
    val refresh = CustomAccessibilityAction(stringResource(R.string.vaults_refresh)) { actions.onRefresh().let { true } }
    val loaded = uiState.note as? NoteState.Loaded
    Column(modifier) {
        StaleNotice(
            staleSince = loaded?.staleSince,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp),
            now = now,
        )
        PullToRefreshBox(isRefreshing = uiState.refreshing, onRefresh = actions.onRefresh, modifier = Modifier.weight(1f)) {
            // The note's words can be selected and copied.
            SelectionContainer {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().semantics { customActions = listOf(refresh) },
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "title") { Title(uiState.title, loaded?.note, now, refresh) }
                    when (val state = uiState.note) {
                        NoteState.Loading -> {
                            item(key = "loading") { KnowledgeLoading(stringResource(R.string.note_loading)) }
                        }

                        is NoteState.Failed -> {
                            item(key = "failed") { KnowledgeFailed(state.error, actions.onTryAgain) }
                        }

                        NoteState.NotFound -> {
                            item(key = "not-found") {
                                KnowledgeMessage(
                                    stringResource(R.string.note_not_found),
                                    stringResource(R.string.note_go_back),
                                    actions.onBack,
                                )
                            }
                        }

                        is NoteState.Loaded -> {
                            if (state.blocks.isEmpty()) {
                                item(key = "empty") { Body(AnnotatedString(stringResource(R.string.note_empty)), muted = true) }
                            } else {
                                blocks(state.blocks)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Title(
    title: String,
    note: KnowledgeNote?,
    now: Long,
    refresh: CustomAccessibilityAction,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier =
                Modifier.semantics {
                    heading()
                    customActions = listOf(refresh)
                },
        )
        if (note != null) {
            val kind = stringResource(R.string.knowledge_note)
            val edited = note.editedAt?.let { stringResource(R.string.knowledge_edited, relativeTime(it, now)) }
            val parts = listOfNotNull(kind, note.folderName, edited)
            val line =
                when (parts.size) {
                    3 -> stringResource(R.string.knowledge_three_parts, parts[0], parts[1], parts[2])
                    2 -> stringResource(R.string.knowledge_two_parts, parts[0], parts[1])
                    else -> kind
                }
            val exact = note.editedAt?.let { exactMoment(it) }
            Text(
                text = line,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { contentDescription = listOfNotNull(line, exact).joinToString(", ") },
            )
        }
    }
}

private fun LazyListScope.blocks(blocks: List<NoteBlock>) {
    itemsIndexed(blocks, key = { index, _ -> "block:$index" }) { index, block ->
        when (block) {
            is NoteBlock.Heading -> Heading(block)
            is NoteBlock.Paragraph -> Quoted(block.quoteDepth) { Body(styled(block.text)) }
            is NoteBlock.ListItem -> Quoted(block.quoteDepth) { ListItem(block) }
            is NoteBlock.Code -> Quoted(block.quoteDepth) { CodeBlock(block.text) }
            is NoteBlock.Rule -> Quoted(block.quoteDepth) { HorizontalDivider(Modifier.padding(vertical = 8.dp).clearAndSetSemantics {}) }
            is NoteBlock.TableRow -> TableRow(block, header = headerBefore(blocks, index))
        }
    }
}

/** The header row of the table [index] belongs to, so each cell can be read with its column's name. */
private fun headerBefore(
    blocks: List<NoteBlock>,
    index: Int,
): NoteBlock.TableRow? {
    for (i in index downTo 0) {
        val row = blocks[i] as? NoteBlock.TableRow ?: return null
        if (row.isHeader) return row
    }
    return null
}

@Composable
private fun Heading(block: NoteBlock.Heading) {
    val style =
        when (block.level) {
            1 -> MaterialTheme.typography.headlineSmall
            2 -> MaterialTheme.typography.titleLarge
            3 -> MaterialTheme.typography.titleMedium
            else -> MaterialTheme.typography.titleSmall
        }
    Text(
        text = styled(block.text),
        style = style,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
}

@Composable
private fun Body(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground,
        modifier = modifier,
    )
}

@Composable
private fun ListItem(block: NoteBlock.ListItem) {
    val task = block.marker as? Marker.Task
    val state = task?.let { stringResource(if (it.done) R.string.note_task_done else R.string.note_task_not_done) }
    val links = linkActions(listOf(block.text))
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = (block.depth * 20).dp)
                // A task is read with its state first: "Done, Book Chili's".
                // One element: "1. First coat", "Done, Book the painter". Its links stay reachable as actions.
                .semantics(mergeDescendants = block.marker != null) { if (links.isNotEmpty()) customActions = links },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.widthIn(min = 24.dp), contentAlignment = Alignment.TopEnd) {
            when (val marker = block.marker) {
                Marker.Bullet -> Body(AnnotatedString("•"), Modifier.clearAndSetSemantics {})
                is Marker.Number -> Body(AnnotatedString("${marker.value}."))
                is Marker.Task -> TaskBox(marker.done, checkNotNull(state))
                null -> Unit
            }
        }
        Body(styled(block.text), Modifier.weight(1f))
    }
}

/** The task's box, drawn: its state is said in words, never by the tick alone. */
@Composable
private fun TaskBox(
    done: Boolean,
    state: String,
) {
    Box(
        modifier =
            Modifier
                .padding(top = 3.dp)
                .size(18.dp)
                .border(1.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(3.dp))
                .semantics { contentDescription = state },
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(14.dp))
        }
    }
}

/** A block inside [depth] quotes: a bar at its start for each. */
@Composable
private fun Quoted(
    depth: Int,
    content: @Composable () -> Unit,
) {
    if (depth == 0) {
        content()
        return
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        repeat(depth) {
            Box(
                Modifier
                    .padding(end = 12.dp)
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant)
                    .clearAndSetSemantics {},
            )
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

/** Code keeps its lines, so it scrolls sideways rather than wrapping. */
@Composable
private fun CodeBlock(text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
            .horizontalScroll(rememberScrollState())
            // Reachable by keyboard, so long lines can be scrolled into view.
            .focusable()
            .padding(12.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.merge(TextStyle(fontFamily = FontFamily.Monospace)),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One row of a table, cells side by side; read as one element, each cell with its column's name. */
@Composable
private fun TableRow(
    row: NoteBlock.TableRow,
    header: NoteBlock.TableRow?,
) {
    val cells =
        row.cells.mapIndexed { i, cell ->
            val name =
                header
                    ?.cells
                    ?.getOrNull(i)
                    ?.text
                    ?.takeIf { !row.isHeader && it.isNotBlank() }
            if (name != null) stringResource(R.string.note_table_cell, name, cell.text) else cell.text
        }
    val spoken = cells.joinToString(", ")
    val links = linkActions(row.cells)
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                    contentDescription = spoken
                    // The plain description hides the cells' links: each stays reachable as an action.
                    if (links.isNotEmpty()) customActions = links
                },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            row.cells.forEach { cell ->
                Text(
                    text = styled(cell),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (row.isHeader) FontWeight.SemiBold else null,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        HorizontalDivider(Modifier.padding(top = 6.dp).clearAndSetSemantics {}, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Each web link of [texts] as an action named after its text, for rows read as one element. */
@Composable
private fun linkActions(texts: List<NoteText>): List<CustomAccessibilityAction> {
    val uriHandler = LocalUriHandler.current
    return texts.flatMap { text ->
        text.spans.mapNotNull { span ->
            val url = (span.style as? Style.Link)?.url ?: return@mapNotNull null
            CustomAccessibilityAction(text.text.substring(span.start, span.end)) { uriHandler.openUri(url).let { true } }
        }
    }
}

/** [NoteText] for Compose: its styles, and its web links underlined and opened in the browser. */
@Composable
private fun styled(text: NoteText): AnnotatedString {
    // The underline marks a link; the text colour keeps 4.5:1 in both themes, which primary does not in dark.
    val link = MaterialTheme.colorScheme.onBackground
    val code = MaterialTheme.colorScheme.surfaceVariant
    return remember(text, link, code) { annotated(text, link, code) }
}

private fun annotated(
    text: NoteText,
    link: Color,
    code: Color,
): AnnotatedString =
    buildAnnotatedString {
        append(text.text)
        text.spans.forEach { span ->
            when (val style = span.style) {
                Style.Bold -> {
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold), span.start, span.end)
                }

                Style.Italic -> {
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), span.start, span.end)
                }

                Style.Code -> {
                    addStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = code), span.start, span.end)
                }

                Style.Strikethrough -> {
                    addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), span.start, span.end)
                }

                is Style.Link -> {
                    addLink(
                        LinkAnnotation.Url(
                            style.url,
                            TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline)),
                        ),
                        span.start,
                        span.end,
                    )
                }
            }
        }
    }

// Previews

private val previewMarkdown =
    """
    # Paint colours
    The kitchen is **Sage green**, the hall *Chalk white*. Bought at [the shop](https://example.com), see also https://monica.test.

    ## To do
    - [x] Book the painter
    - [ ] Buy brushes
      - the wide ones
    1. First coat
    2. Second coat

    > Two coats are enough.

    ```
    Sage green 4022
    ```

    | Room | Colour |
    |---|---|
    | Kitchen | Sage |
    | Hall | White |

    ---
    <b>raw html</b> and ![a photo](https://example.com/p.jpg)
    """.trimIndent()

private val previewNote =
    KnowledgeNote("n1", "Paint colours in the kitchen", "Home", KNOWLEDGE_PREVIEW_NOW - 2 * 86_400_000L, previewMarkdown)

@Composable
private fun Preview(state: NoteUiState) {
    MonicaTheme { NoteScreen(uiState = state, actions = NoteActions(), now = { KNOWLEDGE_PREVIEW_NOW }) }
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoteLoadedPreview() = Preview(NoteUiState(previewNote.title, NoteState.Loaded(previewNote, noteBlocks(previewMarkdown))))

@Preview(name = "French", showSystemUi = true, locale = "fr")
@Composable
private fun NoteFrenchPreview() = Preview(NoteUiState(previewNote.title, NoteState.Loaded(previewNote, noteBlocks(previewMarkdown))))

@Preview(name = "Offline", showSystemUi = true)
@Preview(name = "Offline, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoteOfflinePreview() =
    Preview(
        NoteUiState(
            previewNote.title,
            NoteState.Loaded(
                previewNote,
                noteBlocks(previewMarkdown),
                staleSince =
                    KNOWLEDGE_PREVIEW_NOW - 3_600_000,
            ),
        ),
    )

@Preview(name = "Empty", showSystemUi = true)
@Composable
private fun NoteEmptyPreview() = Preview(NoteUiState("Wifi", NoteState.Loaded(previewNote.copy(title = "Wifi", body = null), emptyList())))

@Preview(name = "Loading", showSystemUi = true)
@Composable
private fun NoteLoadingPreview() = Preview(NoteUiState("Paint colours in the kitchen"))

@Preview(name = "Failed", showSystemUi = true)
@Preview(name = "Failed, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoteFailedPreview() = Preview(NoteUiState("Paint colours in the kitchen", NoteState.Failed(AuthError.Unreachable)))

@Preview(name = "Not found", showSystemUi = true)
@Preview(name = "Not found, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoteNotFoundPreview() = Preview(NoteUiState("Paint colours in the kitchen", NoteState.NotFound))
