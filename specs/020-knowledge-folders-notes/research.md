# Research: Knowledge folders and notes

Decisions taken while planning `specs/020-knowledge-folders-notes`. Each names what was chosen, why,
and what was set aside. The iOS app made the same feature first (monicahq/ios#34, its
`specs/020-knowledge-folders-notes/research.md`); where Android follows it, it says so.

## R1. What the API offers

- `GET /api/v1/vaults/{vault}/knowledge/folders` answers every folder of the vault, whole (no pages),
  in the vault's order. Each folder carries `name`, `position`, `note_count`, `list_count`, and the
  `id` and `title` of its notes and lists, in no promised order.
- `GET /api/v1/vaults/{vault}/knowledge/notes` answers every note of the vault, whole, by title,
  without its text: `title`, `folder {id, name}`, `created_at`, `updated_at` (seconds, `updated_at`
  may be null).
- `GET /api/v1/vaults/{vault}/knowledge/notes/{note}` answers one note with `body` (its Markdown
  exactly as written, or null) and `headings`.
- A vault or a note of another account answers 404. **No Monica change** is needed.

**Decision** (as iOS): the Knowledge screen asks the folders and the notes **at the same time**
(`async` in one `coroutineScope`, as `ContactTimelineRepository.firstPage`) and joins them. The folders
give the structure, the order, the empty folders and the lists; the notes give each note's "Edited
:when" (`updated_at ?: created_at`, as the web). A note the folders name but the notes list does not
(deleted between the two answers) is shown without a date. A note in the notes list but in no folder
of the answer is dropped. Both must answer, or the load fails.

**Alternatives**: the folders alone (no date, which the web shows on every row); the notes alone (no
empty folders, no lists, no folder order); reading every note (one request per note, against the
shared limit of 60 a minute).

## R2. Markdown: commonmark-java, the parser the web's library follows

Android has no Markdown parser (neither the SDK nor Compose). The web draws notes with League
CommonMark and its GitHub Flavored Markdown extension (`app/Helpers/KnowledgeMarkdown.php`): tables,
strikethrough, task lists, autolinks.

**Decision**: add **commonmark-java 0.32.0** (`org.commonmark:commonmark`) with four of its own
extensions: `commonmark-ext-gfm-tables`, `commonmark-ext-gfm-strikethrough`,
`commonmark-ext-task-list-items` and `commonmark-ext-autolink`. It implements the same CommonMark
specification and the same GFM extensions as the web's parser, so a note has the same structure on
both. Pure Java, no Android dependency, no transitive dependency but `autolink` (a small URL finder),
so the conversion is a plain JVM function tested in `src/test`. Only the parser is used, never its HTML
renderer. Justified in the plan's Complexity Tracking.

**Alternatives**: a hand-written parser (CommonMark is a long specification: nested lists, lazy
continuation, emphasis rules; ours would disagree with the web on real notes and need far more tests
than the feature); a Compose Markdown library (draws its own composables we cannot make accessible as
the constitution asks, and usually brings an image loader); `AnnotatedString.fromHtml` after rendering
HTML (needs an HTML renderer, loses block structure and headings semantics); a WebView (refused by
Principle V).

## R3. From the tree to blocks the screen draws

**Decision**: a pure function `noteBlocks(markdown: String): List<NoteBlock>` in `NoteBlocks.kt` walks
the parsed tree once and returns flat blocks, each drawn as one item of a `LazyColumn`:

```text
NoteBlock: Heading(level, text) | Paragraph(text) | ListItem(depth, marker, text)
         | Quote(depth, blocks-as-text) | Code(text) | Rule | TableRow(cells, isHeader)
Marker:    Bullet | Number(n) | Task(done)
NoteText:  text: String + spans: List<Span(start, end, style)>
Style:     Bold | Italic | Code | Strikethrough | Link(url)
```

- `NoteText` is the app's own small type rather than Compose's `AnnotatedString`, so the function and
  its tests stay plain Kotlin; the screen turns it into an `AnnotatedString` with `SpanStyle`s and
  `LinkAnnotation.Url`.
- A link keeps its address only when the scheme is `http` or `https` (case ignored); otherwise it keeps
  its text and loses the address (FR-006). Autolinked addresses follow the same rule.
- An image becomes its description (alt text); its address is dropped, so nothing is ever loaded.
- `HtmlBlock` becomes a `Code` block holding its source, and `HtmlInline` stays as its literal text:
  raw HTML is read as written, never drawn (FR-005, as iOS).
- A task item (`TaskListItemMarker`) becomes `Marker.Task(done)`; a nested list raises `depth`.
- A table becomes one `TableRow` per row, the header row marked.
- Soft breaks become spaces and hard breaks new lines; a quote's paragraphs are kept as blocks with a
  `quote` depth.
- A blank or null body gives no block: the screen shows "This note is empty."

The note view model runs it on the injected default dispatcher, so a 50,000-character note never
blocks the main thread (SC-004); the blocks are kept in the `UiState` and survive rotation with the
view model.

## R4. Order within a folder

**Decision** (as iOS and the web's `LocaleCollation::sortKey`): notes and lists together, ordered by
title in the phone's locale, ignoring case and accents (`java.text.Collator` at `PRIMARY` strength),
numbers compared by value ("Trip 2" before "Trip 10": digit runs are compared as numbers before the
collator compares the rest). Equal titles keep notes first, then id, so the order is stable. A pure
function `documents(folder, dates, collator)` in `Knowledge.kt`. Folders keep the instance's order.

**Alternatives**: the answer's order of `notes[]` and `lists[]` (not promised); notes then lists
(differs from the web); `android.icu.text.Collator` with numeric collation (not available in JVM unit
tests).

## R5. Counts and summary

The summary ("2 folders, 3 notes, 1 list") and each folder's count ("3 notes and lists") are counted
from the answer, with plural resources. A folder holding nothing shows no count and "Nothing in this
folder yet."; a vault with no folder shows "Nothing in Knowledge yet" and the web's explanation; a
vault whose folders are all empty shows them (as iOS).

## R6. The offline copy: one table of JSON parts, version 7

Android keeps instance data as JSON parts read and written whole (`vault_sections`, `people_lists`,
`contact_parts`, `account_parts`). The copy is read only (Principle VIII): nothing yet needs folders
or notes as records.

**Decision**: a new table `knowledge_parts` (Room version 7, `AutoMigration(6, 7)`), with the five
synchronisation columns plus `vault_id`, `note_id` (null for the contents) and `content` (JSON):

- `{vaultId}:contents`: the joined `KnowledgeContents` (folders, their documents, dates);
- `{vaultId}:note:{noteId}`: one `KnowledgeNote` read whole (title, folder, dates, body), kept once
  opened. Its blocks are not kept: they are recomputed from the body.

Rules: a new contents part deletes the note parts whose note is not in it (a note deleted or gone with
its folder); a note answering 404 deletes its part; a vault removed from the vault list deletes its
parts, in `RoomOfflineCopy` beside the other tables. Erasure stays `OfflineCopy.erase()`. Note texts
are kept without a count limit: the person's own writing, a few hundred kilobytes at most for a large
vault, and exactly what they reopen offline.

**Alternatives**: records per folder and per note as iOS did (iOS prepares for offline writing, which
the Android constitution keeps out of scope; Principle I); not keeping note texts (a note read before
would not open offline, which the spec requires).

## R7. Navigation

- `VaultTab` gains `Knowledge`; `VaultNavigationBar` takes `onKnowledge` and draws Knowledge as a
  `Place` instead of `Disabled`. Things and Add contact stay disabled.
- New routes `KnowledgeDestination(vaultId)` and `NoteDestination(vaultId, noteId, title)`; the title
  of the row tapped shows at once while the note loads.
- Places sit above the vault's dashboard, as People does: from the dashboard, Knowledge is pushed; from
  People, People is popped then Knowledge pushed (and back); from Knowledge, Dashboard pops to the
  vault and People replaces Knowledge. From a contact's page, `showVault` then Knowledge, as its People.
  A tap is ignored when the entry is not on top (`ifOnTop`), as everywhere.
- The note screen has a top app bar with Back and the vault's navigation bar with Knowledge current,
  as a contact's page shows People current. Choosing Dashboard or People there leaves the note the same
  way as from Knowledge.
- The vault switcher on Knowledge opens the other vault's dashboard then its Knowledge, as People.
- A note that answers 404 says so with **Go back**; Knowledge reloads its copy when shown again, so the
  note is gone from the list (the repository deleted it from the contents part).

## R8. View models and states

- `KnowledgeViewModel(vaultId, repository, vaults, clock, dispatcher)` exposes `KnowledgeUiState`:
  `vault`, `vaults`, `switcherOpen`, `contents: ContentsState` (`Loading`, `Loaded(contents,
  staleSince)`, `Failed(error)`), `refreshing`, `refreshError`. Events: `refresh()`, `tryAgain()`,
  `openSwitcher()`, `closeSwitcher()`, `shown()` (reads the copy again when coming back from a note).
- `NoteViewModel(vaultId, noteId, title, repository, dispatcher)` exposes `NoteUiState`: `title`,
  `note: NoteState` (`Loading`, `Loaded(note, blocks, staleSince)`, `Failed(error)`, `NotFound`),
  `refreshing`, `refreshError`. Events: `refresh()`, `tryAgain()`.
- Both show the copy at once, then the answer; a failure with a copy shown sets `staleSince` (offline)
  or `refreshError` (the instance's message), never replaces what is shown (FR-009).
- A late answer for another vault or after a sign-out is dropped by the repository's owner check, as
  the other repositories.

## R9. Accessibility

- Knowledge: the title "Knowledge" is a heading; each folder name is a heading followed by its count.
  A note row is a button read as one element: "Dundies speech, Note, Edited 2 days ago", the exact
  moment in its state description (as the logs). A list row is not clickable, dimmed, and read as one
  element ending with "Not in the app yet", which is also written: never told by dimming alone.
- Note: the title is a heading; each heading block is a heading (`semantics { heading() }`), so
  TalkBack's headings navigation moves between them; a task item says "Done" or "Not done" before its
  text, its box icon decorative; a link is underlined and coloured with a contrast of 4.5:1 in both
  themes; the text is selectable (`SelectionContainer`); a code block scrolls sideways and keeps its
  lines; a table row is read as one element, "header: value" per cell.
- Loading, failures, the stale notice and "This note no longer exists." are announced (live regions),
  as on the other screens. Touch targets at least 48 dp; text wraps at 200%; no animation beyond the
  pull-to-refresh indicator, which follows the system setting.

## R10. Wording

From the web's `lang/en.json` and `lang/fr_FR.json`: "Knowledge" ("Connaissances", already in the
app), "Note", "List" ("Liste"), "Edited :when" ("Modifié :when"), ":count note or list|:count notes
and lists", ":count folder|:count folders", ":count note|:count notes", ":count list|:count lists",
"Nothing in this folder yet.", "Nothing in Knowledge yet" and its explanation. The app's own (same
words as iOS): "This note is empty." ("Cette note est vide."), "Not in the app yet" ("Pas encore dans
l'app"), "This note no longer exists." ("Cette note n'existe plus."), "Done" / "Not done" ("Terminé" /
"Pas terminé"), "Go back" (existing). Exact strings and their keys: `contracts/screen.md`.

## R11. The fake instance and tests

`FakeMonica` answers the three routes: three folders ("Home", "Travel", "Health"), one empty; notes
covering every block of R3 (headings 1 to 3, emphasis, nested lists, tasks done and not done, a quote,
code, a table, a rule, raw HTML, an image, an `https` and a `javascript:` link), an empty note, a long
note, two lists; and switches for a vault with no folder, a note deleted (404), 500 and offline.
`FakeOfflineCopy` gains the knowledge parts.
