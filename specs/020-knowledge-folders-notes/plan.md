# Implementation Plan: Knowledge folders and notes

**Branch**: `2026-12-10-knowledge-folders-notes` | **Date**: 2026-12-10 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/020-knowledge-folders-notes/spec.md`

## Summary

**Knowledge** becomes a working place of the vault's navigation bar (dashboard, People, contact page)
and opens a new screen, the Android version of the web's Knowledge **Contents**: the summary, every
folder in order with its count, and its notes and lists together by title. A note opens a second
screen that draws its Markdown natively (headings, emphasis, lists, tasks, quotes, code, rules,
tables, web links). Lists are shown dimmed, not openable yet. Both screens read offline.

Same feature as iOS (monicahq/ios#34): same wording, same limits. The API already has everything
(`GET /knowledge/folders`, `GET /knowledge/notes`, `GET /knowledge/notes/{note}`): no Monica change.
A `KnowledgeRepository` joins the two listings and reads notes, and keeps an offline copy in a new
Room table `knowledge_parts` (version 7). The Markdown is parsed by **commonmark-java** (the
CommonMark + GFM parser the web's library also implements) into flat blocks by a pure function.

## Technical Context

**Language/Version**: Kotlin (built into AGP 9), JDK 21

**Primary Dependencies**: Jetpack Compose, Material 3 (`LazyColumn`, `PullToRefreshBox`, `ListItem`,
`TopAppBar`, `HorizontalDivider`, `SelectionContainer`, `LinkAnnotation.Url`), Navigation Compose,
kotlinx.serialization, Room (existing), `java.text.Collator`. **New**: `org.commonmark:commonmark`
0.32.0 with `commonmark-ext-gfm-tables`, `commonmark-ext-gfm-strikethrough`,
`commonmark-ext-task-list-items`, `commonmark-ext-autolink` (research R2).

**Storage**: offline copy only, in the existing encrypted Room database (`knowledge_parts`, version 7,
`AutoMigration(6, 7)`, schema exported to `app/schemas/.../7.json`). Erased with the rest of the copy.

**Testing**: JUnit + `kotlinx-coroutines-test`. Repository against `FakeMonica` (MockWebServer) and
`FakeOfflineCopy`; view models with fakes; `joinContents`, ordering and `noteBlocks` tested directly;
`OfflineDatabaseTest` (device) for the migration and the new table. No UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: copy shown at once; Knowledge costs 2 parallel requests, a note 1; a
50,000-character note parsed off the main thread (default dispatcher) and drawn lazily, block by block.

**Constraints**: 60 requests a minute shared with the web; WCAG 2.2 AA; English and French; read only;
nothing loaded from a note but the person's tap on a web link.

**Scale/Scope**: 2 destinations, 1 navigation bar change, ~20 strings (13 from the web), 1 table,
1 library.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Status |
|---|---|---|
| Product context | Same screens, order, counts, empty states and words as the web's Contents and note page (French from `lang/fr_FR.json`). Only the public API, complete. Differences named in the spec: lists shown as "List" (no item count in the API), no headings in Contents, no write action, no Markdown menu. | Pass |
| I. Simplicity | One repository, two pure files, two view models (two screens), one table following `contact_parts`. One library, justified below. No module, no abstraction without two consumers. | Pass (see Complexity Tracking) |
| II. Android practices | UDF with one `StateFlow` per screen; stateless `KnowledgeScreen` / `NoteScreen`; clock and dispatchers injected; parsing on the injected default dispatcher; strings in resources; no `!!`. | Pass |
| III. Unit tested | `KnowledgeTest` (parsing, join, order, counts), `NoteBlocksTest` (each block and span, raw HTML, images, links allowed and refused, tasks, tables, nesting, empty), `KnowledgeRepositoryTest` (each call: 200, empty, 404, failure, session ended; copy kept, notes pruned, owner change drops the write), `KnowledgeViewModelTest` and `NoteViewModelTest` (every state and event, offline, late answer). | Pass |
| IV. No UI tests | None. Previews of every state, light and dark; checked by hand (quickstart). | Pass |
| V. Native | Markdown drawn with Compose text; no WebView. commonmark-java is a plain Java parser. | Pass |
| VI. Multilingual | Every text in `values` and `values-fr`, web translations reused, plurals as plural resources; parity test. Dates relative and formatted for the locale. | Pass |
| VII. Accessible | Headings (screen, folders, note headings), rows merged, list rows and tasks told in words, live announcements, 48 dp, wrapping at 200%, link and dimmed contrast. `accessibility-reviewer`, Scanner and TalkBack before the PR. | Pass |
| VIII. Offline | Both screens show their copy with `StaleNotice`; notes read are kept; a note never read says a connection is needed. The table is in the encrypted, per-account, non-backed-up database erased in one place; vault removal prunes it. | Pass |

Post-design re-check: all pass. One Complexity Tracking entry (the library).

## Project Structure

### Documentation (this feature)

```text
specs/020-knowledge-folders-notes/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── api.md        # the three endpoints as used, no Monica change
│   └── screen.md     # navigation, layout, rows, blocks, states, accessibility, strings
└── tasks.md          # /speckit-tasks
```

### Source Code

```text
app/src/main/java/com/monicahq/android/
├── knowledge/                      # new package
│   ├── Knowledge.kt                # pure: API parsing, KnowledgeContents, Document, joinContents,
│   │                               #   title order, counts, KnowledgeNote, JSON for the copy
│   ├── NoteBlocks.kt               # pure: NoteBlock, NoteText, Span, noteBlocks(markdown)
│   ├── KnowledgeRepository.kt      # cachedContents/contents, cachedNote/note, copy writes
│   ├── KnowledgeViewModel.kt       # KnowledgeUiState, ContentsState
│   ├── KnowledgeScreen.kt          # route + stateless screen + rows + previews
│   ├── NoteViewModel.kt            # NoteUiState, NoteState
│   └── NoteScreen.kt               # route + stateless screen + block composables + previews
├── vault/VaultChrome.kt            # VaultTab.Knowledge, onKnowledge, Knowledge as a Place
├── vault/VaultScreen.kt            # onKnowledge
├── contact/PeopleScreen.kt, ContactScreen.kt   # onKnowledge
├── offline/
│   ├── OfflineCopy.kt              # KnowledgeCopy, OfflineCopy.knowledge
│   ├── OfflineDatabase.kt          # KnowledgePartEntity, KnowledgePartDao, version 7, AutoMigration(6, 7)
│   └── RoomOfflineCopy.kt          # KnowledgeCopy; vault removal prunes knowledge parts
├── SignedInApp.kt                  # KnowledgeDestination, NoteDestination, navigation between places
└── MonicaApplication.kt            # repository wiring
app/schemas/com.monicahq.android.offline.OfflineDatabase/7.json   # generated
app/src/main/res/values/strings.xml, values-fr/strings.xml (+ plurals)
gradle/libs.versions.toml, app/build.gradle.kts               # commonmark
app/src/test/java/com/monicahq/android/
├── FakeMonica.kt                   # the three routes, cases and failures
├── offline/FakeOfflineCopy.kt      # knowledge parts
└── knowledge/KnowledgeJson.kt, KnowledgeTest.kt, NoteBlocksTest.kt, KnowledgeRepositoryTest.kt,
    KnowledgeViewModelTest.kt, NoteViewModelTest.kt
app/src/androidTest/java/com/monicahq/android/offline/OfflineDatabaseTest.kt   # knowledge part, 6 → 7
docs/FEATURES.md, docs/architecture.md (knowledge/ and offline/ lines), README.md if it lists libraries
```

**Structure Decision**: one `app` module, a new `knowledge` package (pure file + view model + screen,
as `account`); the offline part follows `contact_parts`; navigation follows People.

## Delivery order

1. **Foundation**: commonmark dependency; `Knowledge.kt` (types, parsing, join, order, counts);
   `knowledge_parts` and `KnowledgeCopy`; `KnowledgeRepository` (contents); `FakeMonica`,
   `FakeOfflineCopy`; strings.
2. **US1 (Browse)**: `KnowledgeViewModel`, `KnowledgeScreen`, `VaultTab.Knowledge`, destinations and
   navigation from dashboard, People and contact page; previews.
3. **US2 (Read a note)**: `NoteBlocks.kt`; repository `note`; `NoteViewModel`; `NoteScreen`;
   navigation to and from a note; not-found path.
4. **US3 (Offline)**: copy first, stale notice, notes kept and pruned (built with US1/US2, proven here
   by its own tests); migration test.
5. **Polish**: accessibility review, FEATURES.md, architecture.md, quickstart by hand.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|---|---|---|
| New library: commonmark-java 0.32.0 + 4 of its GFM extensions (Principle I) | Notes are CommonMark + GFM (the web parses them with League CommonMark and its GFM extension). Drawing them like the web needs a conforming parser; commonmark-java implements the same specification and extensions, is pure Java with no Android or image dependency, and only its parser is used. | A hand-written parser would diverge from the web on real notes (nesting, lazy continuation, emphasis rules) and cost more code and tests than the feature; Compose Markdown libraries draw their own composables (accessibility out of our hands) and often bring image loading; HTML + `AnnotatedString.fromHtml` loses blocks and headings; a WebView is forbidden (Principle V). |
