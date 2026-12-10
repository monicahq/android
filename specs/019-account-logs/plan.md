# Implementation Plan: Account Logs

**Branch**: `2026-12-10-account-logs` | **Date**: 2026-12-10 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/019-account-logs/spec.md`

## Summary

The drawer's **Logs** entry opens a new screen, the Android version of the web's
`settings/account/logs` page:
- **Activity**: the account log, newest first, 25 entries a page, the next page loading when the end
  of the list comes into view.
- **Emails sent**: the 5 latest emails with their delivery status; tapping one shows its copy;
  "Browse all emails" opens a second screen, **Emails sent**, with every email, paged the same way.

The API already has everything (`GET /logs`, `GET /emails-sent`, `GET /emails-sent/{id}`): no Monica
change. A new `AccountLogsRepository` reads them and keeps an offline copy in a new Room table
`account_parts` (version 6). Two view models drive two stateless screens; the email row and its
opening rules are shared.

## Technical Context

**Language/Version**: Kotlin (built into AGP 9), JDK 21

**Primary Dependencies**: Jetpack Compose, Material 3 (`LazyColumn`, `PullToRefreshBox`, `ListItem`,
`AssistChip`/`Surface` for the status, `TextButton`), Navigation Compose, kotlinx.serialization, Room
(existing), `AnnotatedString.fromHtml` (Compose UI text), `android.text.format.DateUtils`,
`java.time`. Nothing added.

**Storage**: offline copy only, in the existing encrypted Room database (`account_parts`, version 6,
`AutoMigration(5, 6)`, schema exported to `app/schemas/6.json`). Erased with the rest of the copy.

**Testing**: JUnit + `kotlinx-coroutines-test`. Repository against `FakeMonica` (MockWebServer) and
`FakeOfflineCopy`; view models with fakes; pure parsing and paging rules tested directly;
`OfflineDatabaseTest` (device) for the migration and the new part. No UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: the screen shows the kept copy at once; opening Logs costs 2 parallel requests;
each further page 1 request; an email's copy 1 request, then served from memory while the screen
lives.

**Constraints**: 60 requests a minute shared with the web; WCAG 2.2 AA; English and French; read only.

**Scale/Scope**: 2 destinations, 1 shared row, ~25 strings (19 from the web's translations), 1 table.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Status |
|---|---|---|
| Product context | Same sections, rows, statuses, empty states and words as the web (French from `lang/fr_FR.json`). Only the public API is used, and it is complete. Differences named in the spec: no "See the request" link (no integration screen yet), paging on scroll instead of a button, exact moment always visible instead of on hover. | Pass |
| I. Simplicity | One repository, one pure file, two view models (two screens). The shared email row and opening rules have two consumers. One table following `contact_parts`. No library, no module. | Pass |
| II. Android practices | UDF with one `StateFlow` per screen; stateless `LogsScreen` / `EmailsSentScreen`; clock and dispatchers injected; strings in resources; no `!!`. | Pass |
| III. Unit tested | `AccountLogsTest` (parsing, dropped rows, statuses, next page, dedupe, email opening rules); `AccountLogsRepositoryTest` (each call: 200, empty, failure, session ended; parts kept and read back; owner change drops the write); `LogsViewModelTest` and `EmailsSentViewModelTest` (Loading, Loaded online, copy then answer, offline copy, Failed, empty, load more success / failure / offline, refresh, email open / close / offline / failure / late answer dropped); `SettingsMenuTest`. | Pass |
| IV. No UI tests | None. Previews of every state, light and dark; checked by hand (quickstart). | Pass |
| V. Native | Compose text from HTML, no WebView. | Pass |
| VI. Multilingual | Every text in `values` and `values-fr`, reusing the web's translations; parity test. Relative and exact times formatted by the platform for the phone's locale. | Pass |
| VII. Accessible | Headings, activity rows merged as one element, email rows as buttons with expanded state, status as a word, live announcements, 48 dp, wrapping at the largest font, contrast of the status colours in both themes. `accessibility-reviewer`, Scanner and TalkBack before the PR. | Pass |
| VIII. Offline | Both screens show their kept copy with `StaleNotice` and its date; opened email copies are kept; loading more and unread emails say a connection is needed. The table is in the encrypted, per-account, non-backed-up database erased in one place. | Pass |

Post-design re-check: all pass. No Complexity Tracking entry.

## Project Structure

### Documentation (this feature)

```text
specs/019-account-logs/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── api.md        # the three endpoints as used, no Monica change
│   └── screen.md     # layout, rows, states, navigation, accessibility, strings
└── tasks.md          # /speckit-tasks
```

### Source Code

```text
app/src/main/java/com/monicahq/android/
├── account/
│   ├── AccountLogs.kt            # new, pure: LogEntry, EmailSent, DeliveryStatus, EmailCopy, LogPage,
│   │                             #   EmailPage, AccountPart, parsing, paging, EmailCopyState rules,
│   │                             #   LogsUiState, EmailsSentUiState
│   ├── AccountLogsRepository.kt  # new: cached/firstPage/nextPage for activity, latest and all emails;
│   │                             #   email(id) online then kept copy
│   ├── LogsViewModel.kt          # new
│   ├── LogsScreen.kt             # new: route + stateless screen + shared EmailRow + previews
│   ├── EmailsSentViewModel.kt    # new
│   ├── EmailsSentScreen.kt       # new: route + stateless screen + previews
│   └── SettingsMenu.kt           # Logs built = true
├── offline/
│   ├── OfflineCopy.kt            # AccountCopy interface, OfflineCopy.account
│   ├── OfflineDatabase.kt        # AccountPartEntity, AccountPartDao, version 6, AutoMigration(5, 6)
│   └── RoomOfflineCopy.kt        # AccountCopy implementation
├── SignedInApp.kt                # LogsDestination, EmailsSentDestination, drawer navigation, current entry
└── MonicaApplication.kt          # repository and view model factory wiring
app/schemas/com.monicahq.android.offline.OfflineDatabase/6.json   # generated
app/src/main/res/values/strings.xml, values-fr/strings.xml
app/src/test/java/com/monicahq/android/
├── FakeMonica.kt                 # /logs, /emails-sent, /emails-sent/{id}, paging and failures
├── offline/FakeOfflineCopy.kt    # account parts
└── account/AccountLogsTest.kt, AccountLogsRepositoryTest.kt, LogsViewModelTest.kt,
    EmailsSentViewModelTest.kt, SettingsMenuTest.kt
app/src/androidTest/java/com/monicahq/android/offline/OfflineDatabaseTest.kt   # account part, 5 → 6
docs/FEATURES.md, docs/architecture.md (account/ and offline/ lines)
```

**Structure Decision**: one `app` module, `account` package, following 017 and 018 (pure file + view
model + screen); the offline part follows `contact_parts`.

## Delivery order

1. **Foundation**: `AccountLogs.kt` (types, parsing, paging), `account_parts` table and `AccountCopy`,
   `AccountLogsRepository`, `FakeMonica` and `FakeOfflineCopy`, strings.
2. **US1 (Activity)**: `LogsViewModel` activity part, `LogsScreen` activity section, destination and
   drawer entry enabled, previews.
3. **US2 (Emails)**: latest emails section, shared `EmailRow` and opening rules, `EmailsSentViewModel`
   and screen, "Browse all emails".
4. **US3 (Offline)**: copy shown first, stale notice, load-more and email offline states (built along
   with US1/US2, verified here with its own tests).
5. Polish: accessibility review, FEATURES.md, architecture.md, quickstart by hand.

## Complexity Tracking

No violation to justify.
