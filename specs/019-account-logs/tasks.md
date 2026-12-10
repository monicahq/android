---

description: "Task list for the account Logs screen"
---

# Tasks: Account Logs

**Input**: Design documents from `specs/019-account-logs/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/api.md,
contracts/screen.md, quickstart.md

**Tests**: the constitution requires them (Principle III). They cover every repository call, every
view model state and event, and every pure function. In each phase, the tests come before the code
they cover. There are no UI tests (Principle IV). No Monica change is needed (contracts/api.md).

**Organization**: by user story, in the spec's order:
- US1: see the account's activity (P1)
- US2: check the emails sent (P1)
- US3: read offline (P2)

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: US1 to US3

---

## Phase 1: Setup

- [X] T001 [P] Add the English strings of contracts/screen.md ("New strings") to app/src/main/res/values/strings.xml, keys `logs_*` and `emails_sent_*`. Use the web's wording exactly (`../monica/lang/en.json`), with `%1$s` for `:time` and the address. Add the app-only strings (loading, loading more, the two "Connect to the internet…" lines, "Loading the email", "You need a connection to read this email."). Reuse the app's existing expanded/collapsed and retry strings if they exist.
- [X] T002 [P] Add the French of every T001 string to app/src/main/res/values-fr/strings.xml. Take the web's ones from `../monica/lang/fr_FR.json` and the app-only ones from contracts/screen.md. Keep the narrow no-break space in "À :" (`StringResourcesParityTest` must pass).

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: the types, the offline table and the repository both screens use.

**⚠️ CRITICAL**: no user story can start before this phase is done.

- [X] T003 [P] Write the failing tests app/src/test/java/com/monicahq/android/account/AccountLogsTest.kt for the parsing and paging of AccountLogs.kt:
  - a log page parses into `LogEntry` rows (data-model.md `LogEntry.id`, `LogEntry.author`, `LogEntry.action`, `LogEntry.description`, `LogEntry.ipAddress`, `LogEntry.createdAt`): a row missing a required field is dropped; a null address stays null; seconds become milliseconds; an unknown action is kept as is;
  - an email page parses into `EmailSent` rows (data-model.md `EmailSent.id`, `EmailSent.subject`, `EmailSent.emailAddress`, `EmailSent.status`, `EmailSent.sentAt`): the four statuses map, an unknown status gives null, a null or blank subject gives null, a null `sent_at` gives null;
  - an email answer parses into `EmailCopy` (data-model.md `EmailCopy.body`), null body allowed;
  - next page (data-model.md "Paged lists"): page + 1 while loaded < total and the last page was not empty; null otherwise;
  - appending drops rows whose id is already loaded, keeps the order, never loses a row.
- [X] T004 Create app/src/main/java/com/monicahq/android/account/AccountLogs.kt (pure, `@Serializable` where kept): `LogEntry`, `EmailSent`, `DeliveryStatus` (with its stored value), `EmailCopy`, `LogPage`, `EmailPage`, `AccountPart` (`Activity`, `LatestEmails`, `Emails`, `Email(id)` with their stored ids from data-model.md "Offline parts"), the private API answer classes of contracts/api.md, the parse functions and the paging helpers (`withNext`, `append`). Make T003 pass.
- [X] T005 Add the offline part in app/src/main/java/com/monicahq/android/offline/:
  - OfflineDatabase.kt: `AccountPartEntity` (table `account_parts`, columns of data-model.md "Offline parts") and `AccountPartDao` (`byLocalId`, `upsert`); version 6 with `AutoMigration(from = 5, to = 6)`; update the class KDoc;
  - OfflineCopy.kt: the `AccountCopy` interface (`one(part): Cached<…>?`, `replace(owner, part, content, now)`) and `val account: AccountCopy` on `OfflineCopy`;
  - RoomOfflineCopy.kt: the implementation, like `contacts` (JSON content, unreadable content is no copy, `planOne`, `write(owner)` dropping another owner's write).
  Build once so app/schemas/com.monicahq.android.offline.OfflineDatabase/6.json is generated, and commit it.
- [X] T006 [P] Add the account parts to app/src/test/java/com/monicahq/android/offline/FakeOfflineCopy.kt (in memory, a write for another owner dropped, erase clears them).
- [X] T007 [P] Extend app/src/androidTest/java/com/monicahq/android/offline/OfflineDatabaseTest.kt: an account part written and read back, replaced, a write for another owner dropped, the part erased with the copy, and the 5 → 6 migration keeping the existing tables.
- [X] T008 [P] Add to app/src/test/java/com/monicahq/android/FakeMonica.kt: `GET /api/v1/logs`, `GET /api/v1/emails-sent` (honouring `page` and `per_page`, `meta.total`) and `GET /api/v1/emails-sent/{id}` (with `body`). Configurable rows, a failure mode (500 / no answer), 401, and inserting a new row between two pages (to test duplicates).
- [X] T009 Write the failing tests app/src/test/java/com/monicahq/android/account/AccountLogsRepositoryTest.kt, against `FakeMonica` and `FakeOfflineCopy`:
  - activity: first page, next page appended without duplicates when a row was inserted meanwhile, end of list, failure, session ended (`Discarded`), the part kept after each page and read back by `cached`;
  - latest emails: `per_page=5`, total kept, part `latest_emails`;
  - all emails: pages of 25, part `emails`;
  - one email: online answer kept as `email:{id}`; failure falls back to the kept copy; no copy returns the failure;
  - a sign-out between the call and the answer: nothing is written.
- [X] T010 Create app/src/main/java/com/monicahq/android/account/AccountLogsRepository.kt, like `ContactTimelineRepository` (client taken from `SessionManager` at each call, `owner()` taken before the call, injected clock): `cachedActivity`, `activity(page = 1)`, `moreActivity(loaded)`, `cachedLatestEmails`, `latestEmails()`, `cachedEmails`, `emails()`, `moreEmails(loaded)`, `email(id)` returning `ApiResult<Cached<EmailCopy>>` (`syncedAt` tells a fresh answer from a kept copy). Use contracts/api.md for paths and page sizes (research.md R2). Make T009 pass.
- [X] T011 Wire `AccountLogsRepository` in app/src/main/java/com/monicahq/android/MonicaApplication.kt and app/src/test/java/com/monicahq/android/TestGraph.kt.

**Checkpoint**: the data layer is complete and tested.

---

## Phase 3: User Story 1 - See what happened on my account (Priority: P1) 🎯 MVP

**Goal**: the drawer's Logs entry opens the Logs screen with the Activity section, paged on scroll.

**Independent Test**: open the drawer, tap Logs, compare with `https://monica.test/settings/account/logs`, scroll to the first entry (quickstart.md steps 1–3).

### Tests for User Story 1

- [X] T012 [P] [US1] Write the failing tests app/src/test/java/com/monicahq/android/account/LogsViewModelTest.kt for the activity part:
  - `Loading` then `Loaded` from the instance;
  - empty account → `Loaded` with no entry (the empty state);
  - failure with no copy → `Failed`, `retry()` loads again;
  - `loadMore()`: `loadingMore` then appended; a failure sets `loadMoreError` and keeps the list; a second call while loading does nothing; nothing happens at the end of the list;
  - `refresh()`: page 1 again replaces the loaded pages; `refreshing` goes back to false;
  - the session ending gives no state change (`Discarded`).
- [X] T013 [P] [US1] Add to app/src/test/java/com/monicahq/android/account/SettingsMenuTest.kt: `SettingsEntry.Logs` is built.

### Implementation for User Story 1

- [X] T014 [US1] Add `LogsUiState` and `ListState` to app/src/main/java/com/monicahq/android/account/AccountLogs.kt as data-model.md "UI state" describes (`staleSince`, `moreNeedsConnection`, `showBrowseAll` as computed properties).
- [X] T015 [US1] Create app/src/main/java/com/monicahq/android/account/LogsViewModel.kt (one `StateFlow<LogsUiState>`, injected dispatcher and clock): load the activity on start, `retry`, `loadMore`, `refresh`. Make T012 pass.
- [X] T016 [US1] Create app/src/main/java/com/monicahq/android/account/LogsScreen.kt: the route (view model, `collectAsStateWithLifecycle`) and the stateless `LogsScreen`. Follow contracts/screen.md "Logs screen" items 1–4: top bar opening the drawer, Activity heading and description, activity rows (author, action in monospace, description, relative · exact moment from research.md R6, address or "No address, so this was the application itself"), empty state, error with Retry, end-of-list states, pull to refresh, loading more triggered when the last row comes into view. Accessibility from contracts/screen.md "Accessibility" (row merged as one element, headings, live region). Previews: loading, loaded, empty, failed, loading more, load-more error; light and dark.
- [X] T017 [US1] Set `built = true` on `SettingsEntry.Logs` in app/src/main/java/com/monicahq/android/account/SettingsMenu.kt. In app/src/main/java/com/monicahq/android/SignedInApp.kt, add `LogsDestination`, drawer navigation (`launchSingleTop`) and Logs as current entry. Wire the view model factory in app/src/main/java/com/monicahq/android/MonicaApplication.kt.

**Checkpoint**: Logs is reachable and shows the whole activity online.

---

## Phase 4: User Story 2 - Check the emails Monica sent me (Priority: P1)

**Goal**: the Emails sent section on Logs, emails opened in place, and the Emails sent screen.

**Independent Test**: request a sign-in link on the web, see it on top with its status, open its copy, tap "Browse all emails" and scroll the whole list (quickstart.md steps 4–5).

### Tests for User Story 2

- [X] T018 [P] [US2] Add to app/src/test/java/com/monicahq/android/account/AccountLogsTest.kt the email opening rules (research.md R8) on `Map<String, EmailCopyState>`: closed → `Loading`; `Loading` or open → closed; an answer for a closed email is dropped; answer → `Shown(body)`; failure with no copy → `Failed`; `showBrowseAll` only when total > 5.
- [X] T019 [P] [US2] Add to app/src/test/java/com/monicahq/android/account/LogsViewModelTest.kt: the latest emails load alongside the activity and fail on their own (the activity stays); `toggleEmail(id)` opens and shows the copy, closes on second tap, a failure shows the error and `retryEmail(id)` asks again; an email kept open across `refresh()`.
- [X] T020 [P] [US2] Write the failing tests app/src/test/java/com/monicahq/android/account/EmailsSentViewModelTest.kt: `Loading`, `Loaded`, empty, `Failed` and retry, `loadMore` (success, failure, end), `refresh`, `toggleEmail` (open, close, failure, late answer dropped).

### Implementation for User Story 2

- [X] T021 [US2] Add `EmailCopyState` (`Loading`, `Shown(body)`, `NeedsConnection`, `Failed(error)`), the pure opening functions and `EmailsSentUiState` to app/src/main/java/com/monicahq/android/account/AccountLogs.kt. Make T018 pass.
- [X] T022 [US2] Extend app/src/main/java/com/monicahq/android/account/LogsViewModel.kt: load the latest emails in parallel with the activity, `toggleEmail`, `retryEmail`, `browseAll` exposure. Make T019 pass.
- [X] T023 [US2] Create app/src/main/java/com/monicahq/android/account/EmailsSentViewModel.kt (same shape as `LogsViewModel`, list of all emails). Make T020 pass.
- [X] T024 [US2] Add to app/src/main/java/com/monicahq/android/account/LogsScreen.kt the internal `EmailRow` of contracts/screen.md "Email row" (button role, expanded state, status word with its tone, "To: %s", "Sent %s", the note and the copy via `AnnotatedString.fromHtml` with no link listener, research.md R5), and the Emails sent section items 5–7 with "Browse all emails". Previews: emails loaded, empty, one email open, opening, failed; light and dark.
- [X] T025 [US2] Create app/src/main/java/com/monicahq/android/account/EmailsSentScreen.kt: route and stateless screen of contracts/screen.md "Emails sent screen" (back arrow "Back to the logs", description, `EmailRow`s, end-of-list states, empty state, pull to refresh). Previews of each state, light and dark.
- [X] T026 [US2] In app/src/main/java/com/monicahq/android/SignedInApp.kt, add `EmailsSentDestination`, navigate to it from "Browse all emails", keep Logs as current entry on it. Wire the view model in app/src/main/java/com/monicahq/android/MonicaApplication.kt.

**Checkpoint**: both screens work online, as on the web.

---

## Phase 5: User Story 3 - Read the logs offline (Priority: P2)

**Goal**: both screens show their kept copy with the not-up-to-date notice; more pages and unread emails say a connection is needed.

**Independent Test**: quickstart.md step 6, then step 9 (sign out erases).

### Tests for User Story 3

- [X] T027 [P] [US3] Add to app/src/test/java/com/monicahq/android/account/LogsViewModelTest.kt:
  - with a copy: shown at once with `staleSince`, then replaced by the instance's answer with `staleSince = null`;
  - copy and no connection: the copy stays with `staleSince`, `moreNeedsConnection` is true, `loadMore()` asks nothing;
  - `staleSince` is the older date when activity and emails come from copies of different ages;
  - an email kept before opens from its copy offline; one never opened gives `NeedsConnection`;
  - no copy and no connection: `Failed`.
- [X] T028 [P] [US3] Add the same cases to app/src/test/java/com/monicahq/android/account/EmailsSentViewModelTest.kt.
- [X] T029 [P] [US3] Add to app/src/test/java/com/monicahq/android/account/AccountLogsRepositoryTest.kt: after `FakeOfflineCopy.erase()` (session end), `cachedActivity`, `cachedLatestEmails`, `cachedEmails` and kept email copies are all null.

### Implementation for User Story 3

- [X] T030 [US3] Show the kept copies first and handle offline in app/src/main/java/com/monicahq/android/account/LogsViewModel.kt and app/src/main/java/com/monicahq/android/account/EmailsSentViewModel.kt (data-model.md "Transitions"). Make T027–T029 pass.
- [X] T031 [US3] In app/src/main/java/com/monicahq/android/account/LogsScreen.kt and app/src/main/java/com/monicahq/android/account/EmailsSentScreen.kt, show `StaleNotice(staleSince)`, the "Connect to the internet…" end-of-list line and the "You need a connection to read this email." state. Add offline previews, light and dark.

**Checkpoint**: every story works online and offline.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T032 Run the `accessibility-reviewer` agent on the changed files under app/src/main and fix what it finds (contracts/screen.md "Accessibility", status chip contrast in both themes).
- [X] T033 [P] Add the feature to docs/FEATURES.md (follow the `feature-documentator` skill).
- [X] T034 [P] Update docs/architecture.md: the `account/` lines (logs files) and the `offline/` lines (`account_parts`, version 6).
- [X] T035 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`, then `./gradlew connectedDebugAndroidTest` on an emulator (database changed). Fix every failure.
- [ ] T036 Walk through quickstart.md by hand on the emulator against `monica.test`, in English and French, with TalkBack, the largest font and Accessibility Scanner.

---

## Dependencies & Execution Order

### Phase dependencies

- **Setup (Phase 1)**: no dependency.
- **Foundational (Phase 2)**: after Setup. Blocks every story.
- **US1 (Phase 3)**: after Foundational.
- **US2 (Phase 4)**: after Foundational; T022, T024 and T026 extend US1's files, so after T015–T017.
- **US3 (Phase 5)**: after US1 and US2 (it changes both view models and screens).
- **Polish (Phase 6)**: after every story.

### Within Phase 2

T003 → T004 → T009 → T010 → T011; T005 → T006, T007; T008 before T009.

### Parallel opportunities

- T001 and T002.
- T003, T006, T007 and T008 (different files) once T004/T005 are in place where they depend on them.
- T012 and T013; T018, T019 and T020; T027, T028 and T029.
- T033 and T034.

### Parallel example: User Story 2

```text
Task: "T018 email opening rules in AccountLogsTest.kt"
Task: "T019 latest emails and toggleEmail in LogsViewModelTest.kt"
Task: "T020 EmailsSentViewModelTest.kt"
```

## Implementation Strategy

### MVP first (User Story 1)

1. Phases 1 and 2.
2. Phase 3: Logs opens from the drawer and shows the whole activity.
3. **Stop and check** against the web page (quickstart.md steps 1–3).

### Incremental delivery

1. US1 → the activity (MVP).
2. US2 → emails sent, the most useful part for support questions.
3. US3 → offline, required before the pull request (constitution VIII).
4. Polish, then one pull request for the feature.
