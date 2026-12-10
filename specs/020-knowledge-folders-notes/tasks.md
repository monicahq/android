---

description: "Task list for the vault's Knowledge folders and notes"
---

# Tasks: Knowledge folders and notes

**Input**: Design documents from `specs/020-knowledge-folders-notes/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/api.md,
contracts/screen.md, quickstart.md

**Tests**: the constitution requires them (Principle III). They cover every repository call, every
view model state and event, and every pure function. In each phase, the tests come before the code
they cover. There are no UI tests (Principle IV). No Monica change is needed (contracts/api.md).

**Organization**: by user story, in the spec's order:
- US1: browse the folders and notes of a vault (P1)
- US2: read a note (P2)
- US3: read Knowledge offline (P3)

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: US1 to US3

---

## Phase 1: Setup

- [X] T001 Add commonmark-java to gradle/libs.versions.toml (`commonmark = "0.32.0"`; libraries `commonmark`, `commonmark-ext-gfm-tables`, `commonmark-ext-gfm-strikethrough`, `commonmark-ext-task-list-items`, `commonmark-ext-autolink`, group `org.commonmark`) and as `implementation` in app/build.gradle.kts (research.md R2). Check with `./gradlew assembleDebug lintDebug` that it builds and that Lint reports no `NewApi` for minSdk 28; if the autolink extension brings a dependency Lint refuses, drop that extension and note it in research.md R2.
- [X] T002 [P] Add the English strings and plurals of contracts/screen.md to app/src/main/res/values/strings.xml, keys `knowledge_*` and `note_*`: web wording exactly (`../monica/lang/en.json`), `%1$s` for `:when`, `%d` in plurals (`knowledge_folders`, `knowledge_notes`, `knowledge_lists`, `knowledge_folder_count`), `knowledge_summary` = "%1$s, %2$s, %3$s"; the app-only strings (Not in the app yet, Loading Knowledge, Back to Knowledge, This note is empty., This note no longer exists., Done, Not done). Reuse the existing `dashboard_tab_knowledge`, Try again and Go back strings.
- [X] T003 [P] Add the French of every T002 string to app/src/main/res/values-fr/strings.xml: web ones from `../monica/lang/fr_FR.json` (keep its typographic apostrophes), app-only ones from contracts/screen.md. `StringResourcesParityTest` must pass.

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: the types, the offline table, the fake instance and the repository's contents call.

**⚠️ CRITICAL**: no user story can start before this phase is done.

- [X] T004 [P] Write app/src/test/java/com/monicahq/android/knowledge/KnowledgeJson.kt: JSON builders for the three answers of contracts/api.md (folders with notes and lists, notes with `created_at` / `updated_at`, one note with `body`), used by the tests and `FakeMonica`.
- [X] T005 Write the failing tests app/src/test/java/com/monicahq/android/knowledge/KnowledgeTest.kt for the pure part of Knowledge.kt:
  - folders parse (data-model.md `KnowledgeFolder.id`, `KnowledgeFolder.name`, `KnowledgeFolder.position`, `KnowledgeFolder.notes`, `KnowledgeFolder.lists`): a folder without id or with a blank name is dropped; a ref without id is dropped; unknown keys ignored; the answer's order kept;
  - notes parse (data-model.md `NoteSummary.id`, `NoteSummary.title`, `NoteSummary.folderId`, `NoteSummary.createdAt`, `NoteSummary.updatedAt`): seconds become milliseconds; null `updated_at` stays null;
  - one note parses (data-model.md `KnowledgeNote.editedAt`, `KnowledgeNote.body`): `editedAt` is `updated_at ?: created_at`; null body stays null;
  - `joinContents` (data-model.md "Joined for the screen"): each note gets the date of the note of the same id, `updated_at ?: created_at`; a note the folders name but the notes list does not has no date; a note in no folder is dropped; an empty folder has no document;
  - order (research.md R4): notes and lists together by title, case and accents ignored ("éclair" with "Eclair"), "Trip 2" before "Trip 10", equal titles note first then by id; folders keep the answer's order;
  - counts: folders, notes and lists of the vault; documents per folder;
  - `KnowledgeContents` and `KnowledgeNote` round-trip through their JSON for the copy.
- [X] T006 Create app/src/main/java/com/monicahq/android/knowledge/Knowledge.kt (pure, `@Serializable` where kept): `KnowledgeContents`, `FolderContents`, `Document` (`Note`, `ListDoc`), `KnowledgeNote`, the private API answer classes, the parse functions, `joinContents(folders, notes, collator)` and the title comparator (`java.text.Collator` at `PRIMARY`, digit runs compared as numbers). Make T005 pass.
- [X] T007 Add the offline part in app/src/main/java/com/monicahq/android/offline/:
  - OfflineDatabase.kt: `KnowledgePartEntity` (table `knowledge_parts`, columns of data-model.md "Offline copy", `vault_id` indexed) and `KnowledgePartDao` (`byLocalId`, `upsert`, `deleteNotesOtherThan(vaultId, noteIds)`, `deleteNote(vaultId, noteId)`, `deleteForVault`, `deleteForVaultsOtherThan`); version 7 with `AutoMigration(from = 6, to = 7)`; update the class KDoc;
  - OfflineCopy.kt: the `KnowledgeCopy` interface of data-model.md and `val knowledge: KnowledgeCopy` on `OfflineCopy`;
  - RoomOfflineCopy.kt: the implementation like `contacts` (JSON content, unreadable content is no copy, another owner's write dropped); `replaceContents` also deletes note parts not in the contents; `removeNote` also drops the note from the contents part; `VaultCopy.replaceAll` and `remove` delete knowledge parts with the other tables.
  Build once so app/schemas/com.monicahq.android.offline.OfflineDatabase/7.json is generated, and commit it.
- [X] T008 [P] Add the knowledge parts to app/src/test/java/com/monicahq/android/offline/FakeOfflineCopy.kt (in memory, same pruning rules as T007, another owner's write dropped, erase clears them).
- [X] T009 [P] Extend app/src/androidTest/java/com/monicahq/android/offline/OfflineDatabaseTest.kt: contents and a note written and read back, a new contents part pruning a note no longer in it, `removeNote`, a vault removed taking its parts, another owner's write dropped, erasure, and the 6 → 7 migration keeping the existing tables.
- [X] T010 [P] Add to app/src/test/java/com/monicahq/android/FakeMonica.kt the three routes of contracts/api.md, with research.md R11's default vault (three folders, one empty; a note using every formatting; an empty note; a long note; two lists) and switches: no folder, a note answering 404, folders or notes answering 404 / 500 / no answer, 401.
- [X] T011 Write the failing tests app/src/test/java/com/monicahq/android/knowledge/KnowledgeRepositoryTest.kt for the contents, against `FakeMonica` and `FakeOfflineCopy`:
  - `contents(vaultId)`: both calls made, joined, kept, read back by `cachedContents`;
  - one of the two failing (500, no answer): the failure is returned and the copy left as it was;
  - 404 on the vault: handled as `PeopleRepository` does for a vault that is gone;
  - session ended (`Discarded`); a sign-out between the call and the answer writes nothing;
  - a new answer prunes the note parts of notes no longer listed.
- [X] T012 Create app/src/main/java/com/monicahq/android/knowledge/KnowledgeRepository.kt like `ContactTimelineRepository` (client from `SessionManager` at each call, `owner()` taken before the call, injected clock, the two calls in parallel in one `coroutineScope`): `cachedContents(vaultId)`, `contents(vaultId)`. Make T011 pass.
- [X] T013 Wire `KnowledgeRepository` in app/src/main/java/com/monicahq/android/MonicaApplication.kt and app/src/test/java/com/monicahq/android/TestGraph.kt.

**Checkpoint**: the contents data layer is complete and tested.

---

## Phase 3: User Story 1 - Browse the folders and notes of a vault (Priority: P1) 🎯 MVP

**Goal**: Knowledge in the navigation bar opens the vault's contents: summary, folders in order with
their counts, notes and lists together by title, empty states, pull to refresh.

**Independent Test**: open a vault holding Knowledge on the web, tap Knowledge, compare folders,
order, documents and counts with the web's Contents (quickstart.md 1, 2, 4, 7).

### Tests for User Story 1

- [X] T014 [US1] Write the failing tests app/src/test/java/com/monicahq/android/knowledge/KnowledgeViewModelTest.kt (data-model.md `KnowledgeUiState`, `ContentsState`):
  - `Loading` first, then `Loaded(contents, staleSince = null)` from the instance;
  - a vault with no folder: `Loaded` with no folder (the empty state); folders all empty: shown;
  - no copy and a failure: `Failed(error)`; `tryAgain()` loads again and succeeds;
  - `refresh()`: `refreshing` true then false, the new answer shown, never back to `Loading`; a refusal with content shown sets `refreshError` and keeps the content; the error is cleared once said;
  - `vault` and `vaults` for the top bar from the vault copy; `openSwitcher()` / `closeSwitcher()`;
  - `shown()` reads the copy again (a note removed meanwhile is gone from the list).

### Implementation for User Story 1

- [X] T015 [US1] Create app/src/main/java/com/monicahq/android/knowledge/KnowledgeViewModel.kt: `KnowledgeUiState`, `ContentsState`, one `StateFlow`, events of research.md R8, `factory(vaultId)` as `PeopleViewModel.factory`, clock and dispatcher injected. Make T014 pass.
- [X] T016 [US1] Update app/src/main/java/com/monicahq/android/vault/VaultChrome.kt: `VaultTab.Knowledge`; `VaultNavigationBar(current, onDashboard, onPeople, onKnowledge)` with Knowledge drawn as a `Place`; Things and Add contact stay disabled; update the KDoc.
- [X] T017 [US1] Create app/src/main/java/com/monicahq/android/knowledge/KnowledgeScreen.kt: `KnowledgeRoute` (view model keyed `knowledge-$vaultId`, calls `shown()` on resume) and the stateless `KnowledgeScreen` of contracts/screen.md "Knowledge screen": `VaultTopBar` with switcher, `StaleNotice`, heading and summary, folder headings and counts, note rows (one element, Edited with exact moment in the state description), list rows (dimmed, not clickable, "Not in the app yet"), empty folder, empty Knowledge, loading, failed with Try again, refresh error snackbar, `PullToRefreshBox` with a TalkBack Refresh action, `VaultNavigationBar(Knowledge)`. Use `RelativeTime` for "Edited". Previews of every state in light and dark (loaded, empty folder, empty Knowledge, loading, failed, stale).
- [X] T018 [US1] Pass `onKnowledge` through app/src/main/java/com/monicahq/android/vault/VaultScreen.kt, app/src/main/java/com/monicahq/android/contact/PeopleScreen.kt and app/src/main/java/com/monicahq/android/contact/ContactScreen.kt (their actions and previews).
- [X] T019 [US1] Add `KnowledgeDestination(vaultId)` to app/src/main/java/com/monicahq/android/SignedInApp.kt and the navigation of contracts/screen.md "Navigation": from the dashboard (push), from People (pop People, push Knowledge), from a contact's page (`showVault`, push), from Knowledge to Dashboard (pop to the vault) and to People (pop Knowledge, push People), the switcher opening another vault's dashboard then its Knowledge; every tap guarded by `ifOnTop`.

**Checkpoint**: Knowledge browses like the web's Contents; notes are not openable yet.

---

## Phase 4: User Story 2 - Read a note (Priority: P2)

**Goal**: a tapped note opens its own screen with its title, folder, date and Markdown drawn natively,
web links opening in the browser, and a not-found path.

**Independent Test**: write a note with every formatting on the web, open it in the app, compare,
tap its links (quickstart.md 3, 5).

### Tests for User Story 2

- [X] T020 [P] [US2] Write the failing tests app/src/test/java/com/monicahq/android/knowledge/NoteBlocksTest.kt for `noteBlocks` (data-model.md "Note blocks", research.md R3):
  - headings 1 to 6 with their level (`NoteBlock.Heading.level`); paragraphs; soft break → space, hard break → new line;
  - spans (data-model.md `Span.start`, `Span.end`, `Span.style`): bold, italic, inline code, strikethrough, nested emphasis, offsets within the text;
  - links: `https`, `HTTP` (case) and an autolinked bare address kept as `Style.Link`; `javascript:`, `file:`, `mailto:`, relative and app schemes keep their text and lose the link;
  - an image becomes its alt text with no address;
  - lists: bullets, numbers from their start (`Marker.Number`), nested `depth`, task items done and not done (`Marker.Task.done`), the box text removed;
  - quotes with `quoteDepth`, nested; a list inside a quote;
  - fenced and indented code kept line by line; `HtmlBlock` becomes `Code` with its source; inline HTML stays as literal text;
  - thematic break → `Rule`; a table → `TableRow`s, header marked, cells with spans;
  - blank or null body → no block; a 50,000-character note parses (no exception, blocks returned).
- [X] T021 [P] [US2] Extend app/src/test/java/com/monicahq/android/knowledge/KnowledgeRepositoryTest.kt for `note(vaultId, noteId)`: answer kept and read back by `cachedNote`; 404 removes the note's part and the note from the contents part and returns `NotFound`; failure returns the failure and leaves the copy; session ended; a sign-out meanwhile writes nothing.
- [X] T022 [US2] Write the failing tests app/src/test/java/com/monicahq/android/knowledge/NoteViewModelTest.kt (data-model.md `NoteUiState`, `NoteState`): `title` is the row's title at once then the note's; `Loading` then `Loaded(note, blocks, null)`; an empty body gives `Loaded` with no block; 404 → `NotFound`; failure with no copy → `Failed`, `tryAgain()` succeeds; `refresh()` keeps the content, refusal sets `refreshError`; blocks computed on the injected dispatcher.

### Implementation for User Story 2

- [X] T023 [US2] Create app/src/main/java/com/monicahq/android/knowledge/NoteBlocks.kt: `NoteBlock`, `Marker`, `NoteText`, `Span`, `Style` and `noteBlocks(markdown)` with a commonmark `Parser` built once with the four extensions of T001, walking the tree as research.md R3 says (parser only, never the HTML renderer). Make T020 pass.
- [X] T024 [US2] Add `cachedNote(vaultId, noteId)` and `note(vaultId, noteId)` to app/src/main/java/com/monicahq/android/knowledge/KnowledgeRepository.kt. Make T021 pass.
- [X] T025 [US2] Create app/src/main/java/com/monicahq/android/knowledge/NoteViewModel.kt: `NoteUiState`, `NoteState`, events of research.md R8, `noteBlocks` run on the injected default dispatcher, `factory(vaultId, noteId, title)`. Make T022 pass.
- [X] T026 [US2] Create app/src/main/java/com/monicahq/android/knowledge/NoteScreen.kt: `NoteRoute` and the stateless `NoteScreen` of contracts/screen.md "Note screen": top bar with Back, `StaleNotice`, title heading and "Note · folder · Edited", one `LazyColumn` item per block inside a `SelectionContainer` (heading semantics on headings; `NoteText` → `AnnotatedString` with `SpanStyle`s and `LinkAnnotation.Url` for links, underlined in `primary`; list indent and markers; task box icon decorative with "Done" / "Not done" for TalkBack; quote border; code with horizontal scroll; rule hidden from TalkBack; table rows merged as "header: cell"), empty note, loading, failed with Try again, not found with Go back (announced), refresh, `VaultNavigationBar(Knowledge)`. Previews in light and dark: every block, empty, loading, failed, not found, stale.
- [X] T027 [US2] Add `NoteDestination(vaultId, noteId, title)` to app/src/main/java/com/monicahq/android/SignedInApp.kt: pushed from a note row, Back and Go back pop it, Dashboard and People from the note leave it as from Knowledge.

**Checkpoint**: notes read as on the web; a deleted note says so and leaves the list.

---

## Phase 5: User Story 3 - Read Knowledge offline (Priority: P3)

**Goal**: the copy of the contents and of every note read shows at once, with the notice, offline.

**Independent Test**: open Knowledge and two notes online, go offline, reopen them; tap a note never
opened (quickstart.md 6, 10).

### Tests for User Story 3

- [X] T028 [P] [US3] Extend app/src/test/java/com/monicahq/android/knowledge/KnowledgeViewModelTest.kt: a copy shows at once as `Loaded(copy, staleSince = syncedAt)` before the answer, then `staleSince = null` when the instance answers; offline with a copy: stays `Loaded` with `staleSince`; offline without copy: `Failed` with the connection error; the copy of another vault is never shown.
- [X] T029 [P] [US3] Extend app/src/test/java/com/monicahq/android/knowledge/NoteViewModelTest.kt: a note read before shows from the copy with `staleSince` offline; a note never read gives `Failed` with the connection error and Try again; online, a changed note replaces the copy.
- [X] T030 [P] [US3] Extend app/src/test/java/com/monicahq/android/auth/SessionOfflineCopyTest.kt (or the test that checks erasure at session end): knowledge parts are gone after sign-out, instance switch and session ended.

### Implementation for User Story 3

- [X] T031 [US3] Make T028 to T030 pass in KnowledgeViewModel.kt and NoteViewModel.kt (copy first, then the answer; failure with a copy keeps it and sets `staleSince`), adjusting app/src/main/java/com/monicahq/android/offline/RoomOfflineCopy.kt only if erasure misses the new table.

**Checkpoint**: all three stories work and are tested.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T032 Run the `accessibility-reviewer` agent on the changed files under app/src/main and fix what it finds (contracts/screen.md "Accessibility": headings, merged rows, dimmed list contrast, link contrast in both themes, task states in words, live regions).
- [X] T033 [P] Add the feature to docs/FEATURES.md (follow the `feature-documentator` skill).
- [X] T034 [P] Update docs/architecture.md: the `knowledge/` package, the `offline/` lines (`knowledge_parts`, version 7) and commonmark-java among the libraries; README.md too if it lists libraries.
- [X] T035 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`, then `./gradlew connectedDebugAndroidTest` on an emulator (database changed). Fix every failure.
- [ ] T036 Walk through quickstart.md by hand on the emulator against `monica.test`, in English and French, with TalkBack, the largest font and Accessibility Scanner.

---

## Dependencies & Execution Order

### Phase dependencies

- Setup (T001–T003) → Foundational (T004–T013) → US1 (T014–T019) → US2 (T020–T027) → US3
  (T028–T031) → Polish (T032–T036).
- US2 needs US1's screen to open a note from. Its pure part (T020, T023) needs only T001 and can start
  right after Setup.
- US3 tests the offline behaviour built into US1 and US2; it can start once T015 and T025 exist.

### Within Phase 2

T004 → T005 → T006; T006 → T007 → (T008, T009); T004 → T010; (T006, T008, T010) → T011 → T012 → T013.

### Parallel opportunities

- T002 and T003 alongside T001.
- T008, T009 and T010 once T007 / T004 are done.
- T020 (Markdown tests) and T023 (Markdown) alongside the whole of Phase 3: different files, no shared state.
- T028, T029, T030 together.
- T033 and T034 together.

### Parallel example: User Story 2

```text
T020 NoteBlocksTest.kt        ─┐
T021 KnowledgeRepositoryTest   ├─ in parallel
T022 NoteViewModelTest.kt     ─┘
then T023 → T024 → T025 → T026 → T027
```

## Implementation Strategy

### MVP first (User Story 1)

Setup, Foundational, then US1: Knowledge browses like the web's Contents, with offline reading of the
contents already working through the repository. Stop and check quickstart.md 1, 2, 4, 7.

### Incremental delivery

1. US1: the contents (MVP).
2. US2: notes open and read as on the web.
3. US3: offline proven by its tests for both screens.
4. Polish: accessibility review, docs, full checks, quickstart by hand. One pull request for the whole
   feature, as for the previous ones.
