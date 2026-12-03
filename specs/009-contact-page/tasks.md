---
description: "Tasks for the contact page"
---

# Tasks: Contact Page

**Input**: Design documents from `specs/009-contact-page/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/contact-page.md, quickstart.md

**Tests**: Required by the constitution (III, IV). Every story has JVM unit tests written before or
with its code, against `FakeMonica`, `FakeOfflineCopy` and `TestGraph`. There are no UI tests. Only the
database migration runs on a device.

**Organization**: one phase per user story, in priority order: US1 and US2 (P1), then US3 and US5 (P2),
then US4 (P3). Offline storage is foundational, because every part writes to it. US5 covers what is
offline-specific across the screen.

`A` = `app/src/main/java/com/monicahq/android`, `T` = `app/src/test/java/com/monicahq/android`,
`D` = `app/src/androidTest/java/com/monicahq/android`, `R` = `app/src/main/res`. "Web" means the Monica
repository checked out at `../monica`.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: the user story the task belongs to (US1–US5)

---

## Phase 1: Setup

**Purpose**: the screen's strings, in both languages, so every later task can use them.

- [X] T001 Add the contact page strings of research R11 to `R/values/strings.xml` and `R/values-fr/strings.xml`, prefixed `contact_`. Take the English and French from web `lang/en.json` and `lang/fr_FR.json` where the web has the text (Overview, Relationships, Reminders, Immediate family, Parents, Children, Current partner, Groups, Timeline, All, Overdue, Today, Upcoming, Nothing overdue, Nothing today, Nothing coming up, "No reminders about %1$s yet", Last in touch, never, none waiting, Template, Not recorded, the empty-page line, Left, Once, Weekly, Monthly, Yearly, You, Partial contact, Archived, Edit, Add, Add to a group, Life event, See the whole timeline, I remembered, I forgot). Add new strings in both languages for Back, Call, Message, Email, More options, Hidden, Favourite, the no-app message, "This contact can't be found. It may have been deleted." and Go back. Make these `<plurals>`: `contact_age` (":count year old"), `contact_awaiting_answer`, `contact_timeline_entries` ("1 entry / 2 entries") and the cadence intervals ("Every %d weeks"…). `StringResourcesParityTest` must pass.

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: the part types, the encrypted table, the repository and view model plumbing, and the
route. No story can start before this phase is done.

- [X] T002 [P] Create `A/contact/ContactPage.kt` with `ContactPart` (with `stored`) and the `@Serializable sealed interface ContactPartContent` (`part`, `withoutPhotos()`). Add every part type with the fields and nullability of data-model.md: `ContactHeader`, `ContactPages`/`TemplatePage`/`PageSection`/`FieldShown`/`FieldRow`, `ContactReminders`/`ReminderDate`/`Cadence`, `ContactRelationships`/`Link`/`LinkedPerson`, `ContactGroups`/`Membership`, `ContactTimeline`/`LifeEventShown`. Note in particular: `FieldShown.type` is a `String`, not an enum (research R3). `FieldShown.reach` is set only for phone and email. `ContactHeader.avatarUrl` is cleared by `withoutPhotos()`. Reuse `vault.AttentionCategory` and `vault.DatePrecision`.
- [X] T003 [P] In `A/offline/OfflineDatabase.kt`, add `ContactPartEntity` (table `contact_parts`, the five synchronisation columns plus `vault_id`, `contact_id`, `part`, `content`, indexes on `server_id` (unique), `vault_id` and `contact_id`) and `ContactPartDao` (`byLocalId`, `upsert`, `deleteForContact`, `deleteForVault`, `deleteForVaultsOtherThan`; the deletes only touch `sync_state = 'synced'` rows), as in data-model.md ("Offline table"). Bump to version 5 with `AutoMigration(from = 4, to = 5)` and update the KDoc. Build once, so Room exports `app/schemas/com.monicahq.android.offline.OfflineDatabase/5.json`, and commit that file.
- [X] T004 In `A/offline/OfflineCopy.kt`, add `ContactCopy` (`one`, `replace`, `remove`, as in contracts/contact-page.md "Offline copy") and `val contacts: ContactCopy` on `OfflineCopy`. In `A/offline/RoomOfflineCopy.kt`, implement it the way `sections` is implemented: the key is `"{vaultId}:{contactId}:{part.stored}"`, the content is `ContactPartContent` JSON through `withoutPhotos()`, a write for an owner that is no longer current is dropped, and an unreadable row reads as null. Also make the existing vault removal (`remove`) and `replaceAll` delete `contact_parts` with `deleteForVault` / `deleteForVaultsOtherThan`. Depends on T002 and T003.
- [ ] T005 [P] Extend `D/offline/OfflineDatabaseTest.kt`: migrate 4 → 5 using the exported schemas. Check that `contact_parts` exists and is empty, and that the rows of the other tables survive. Check that `deleteForVault` and `deleteForVaultsOtherThan` remove a vault's contact parts and leave others. Check that `deleteForContact` removes only that contact's rows. Run with `./gradlew connectedDebugAndroidTest` when a device is available. Depends on T003.
- [X] T006 [P] In `T/offline/FakeOfflineCopy.kt`, add an in-memory `contacts: ContactCopy` that keeps `Cached` values per `(vaultId, contactId, part)`, honours the owner rule, applies `withoutPhotos()`, removes rows with their vault, and records writes for assertions. Depends on T002 and T004.
- [X] T007 [P] In `T/FakeMonica.kt`, add per-contact fixtures (`contacts[vaultId][contactId]`) with a builder. Answer the eight requests of contracts/contact-page.md: the contact; `/pages`; reminder occurrences and reminders; paged relationships and paged `/relationship-types`; groups; life events with `contact`, `slice=past` and `per_page`. Use the field names of the web resources (`ContactResource`, `ContactPagesResource`, `GroupMembershipResource`). Add switches: 404 for an unknown contact, 404 on groups (groups switched off), and a failure per path (503/429/offline). Record each request. Depends on nothing.
- [X] T008 Create `A/contact/ContactRepository.kt` with `cachedPart(vaultId, contactId, part)` and `part(vaultId, contactId, part): ApiResult<ContactPartContent>`, following `VaultDashboardRepository`. Take the client from `SessionManager` at each call and capture the owner before it. Write to `offlineCopy.contacts` on success. On a 404 for `ContactPart.Contact`, call `contacts.remove`. Use private `@Serializable` answer types with `ignoreUnknownKeys`. Leave each part's parsing as a `TODO` branch that answers `ApiResult.Failed(AuthError.ServerError)` until its story fills it. In `A/MonicaApplication.kt` add `contactRepository`, and in `T/TestGraph.kt` expose it. Depends on T004.
- [X] T009 Create `A/contact/ContactViewModel.kt` with `ContactUiState`, `HeaderState`, `PartState` and `staleSince` (data-model.md "UI state"). The view model takes `vaultId`, `contactId`, `ContactRepository`, `AvatarRepository` and a `SavedStateHandle`, with a `factory(vaultId, contactId)` using `createSavedStateHandle()`. It loads every part in parallel, each showing its copy first, then the answer, following the transitions of data-model.md ("Transitions per part"). Add `retry(part)` and `tryAgain()`. Depends on T008.
- [X] T010 [P] Write `T/contact/ContactViewModelTest.kt`, the shared part. Each part goes Loading → Loaded with the answer. A copy shows first and is replaced. A failure with a copy keeps it and sets `staleSince` to its `syncedAt`. A failure without a copy gives `Failed`, and `retry(part)` loads that part alone. `ContactUiState.staleSince` is the oldest stale part. A 404 on the contact gives `HeaderState.NotFound` and removes the kept parts. A 404 on groups gives `Unavailable`. A session ended changes nothing. Use stub parts from `FakeMonica` (T007). Depends on T009.
- [X] T011 Add `ContactDestination(vaultId, contactId)` to `A/SignedInApp.kt` and a `composable<ContactDestination>` showing `ContactRoute` (an empty `ContactScreen` stub for now in `A/contact/ContactScreen.kt`). Wire back to `popBackStack()` with `ifOnTop`. Wire the bottom bar's Dashboard and People as in research R7. Depends on T009.

**Checkpoint**: the screen opens empty from a destination, and every part loads, caches and fails through the shared plumbing.

---

## Phase 3: User Story 1 - Open a contact and see who they are (Priority: P1) 🎯 MVP

**Goal**: tapping a person in People or Search opens their screen. It shows the top bar, the header
(face, star, name, age and template, badges), the facts card, and the inactive write controls.

**Independent Test**: spec US1. Chandler, favourite, on "Basic contact": tapping his row shows his
name, the star, "58 years old · Basic contact", and Last in touch, Reminders and Template.

### Tests for User Story 1

- [X] T012 [P] [US1] Write `T/contact/ContactRepositoryTest.kt`, Contact part. Parse each field of data-model.md `ContactHeader`: `ContactHeader.colour` through `faceColour(avatar_colour)`; `ContactHeader.avatarUrl` set only when `avatar` is non-null and built from the instance address; `ContactHeader.age` null when absent; `ContactHeader.lastInTouchAt` in milliseconds or null. The copy is written with no avatar address. A 404 answers `NotFound` and removes the contact's rows. Malformed JSON answers `Failed`.
- [X] T013 [P] [US1] Extend `T/contact/ContactViewModelTest.kt` for US1. The header is `Loaded` from the copy, then from the answer. The photo is fetched through `AvatarRepository` when `avatarUrl` is set, and kept in `ContactUiState.avatar`. `tryAgain()` after a whole-screen failure loads everything again.

### Implementation for User Story 1

- [X] T014 [US1] Fill the `ContactPart.Contact` branch of `A/contact/ContactRepository.kt` (contracts/contact-page.md, request 1). Make T012 pass.
- [X] T015 [US1] In `A/contact/ContactViewModel.kt`, fetch the header photo with `PhotoFetcher` when `ContactHeader.avatarUrl` is set. Make T013 pass.
- [X] T016 [US1] Build `A/contact/ContactScreen.kt`, following the design's Android frame (research R10):
  - `ContactRoute` (collects state; owns `startActivity` later) and a stateless `ContactScreen`;
  - a top bar with back ("Back"), the name, and an inactive Edit and More options (research R9);
  - `StaleNotice` when `staleSince` is set;
  - a header with `FaceCircle` (photo or initials on `faceColour`), a star badge with the "Favourite" label when favourite, the name as a heading, a "%age · %template" line (template alone without an age), and You / Partial contact / Archived badges;
  - a facts card with Last in touch (`relativeTime`, or "never"), Reminders (an empty placeholder until US2) and Template;
  - whole-screen Loading, Failed with Try again, and NotFound with Go back;
  - the vault bottom bar with People current;
  - previews in light, dark and French: loading, loaded favourite, no age, Me, partial, archived, stale, failed, not found.
- [X] T017 [US1] Make People rows clickable in `A/contact/PeopleScreen.kt` (`onContact(id)`, one click target per row, with a 48 dp minimum and the row's existing merged semantics). Thread it through `PeopleRoute`. Make Search results clickable in `A/search/SearchScreen.kt` (`onContact(vaultId, id)`, using `PersonFound.vaultId`). Update the "open nothing" KDoc comments in both files. In `A/SignedInApp.kt`, push `ContactDestination` from both.

**Checkpoint**: US1 works alone. Rows open the contact, and the header and facts show online and from the copy.

---

## Phase 4: User Story 2 - Read the Overview (Priority: P1)

**Goal**: the Overview tab shows Reminders with chips, Immediate family, Groups and Timeline, each
loading on its own, with the web's empty lines and inactive write buttons.

**Independent Test**: spec US2. With one overdue date, one today date and two upcoming dates, two
parents, two children, a partner, three groups and five life events: all four blocks show, and tapping
Overdue leaves the overdue date only.

### Tests for User Story 2

- [X] T018 [P] [US2] Write `T/contact/ContactPageRulesTest.kt`, Overview part.
  - `remindersShown` and `reminderCounts` for each `ReminderFilter`: All = overdue + today + upcoming, ordered overdue → today → upcoming, earliest first. `awaitingAnswer` = overdue + today.
  - Cadence wording keys for once, weekly, monthly and yearly, with intervals 1 and 3.
  - `immediateFamily` (research R4): a parent when the contact is `contact_b` of a parentage link; a child when it is `contact_a`; a current romantic partner; an ended partner left out; a type with no behaviour left out; a partial person kept, with `LinkedPerson.isPartial`; the instance's order kept.
  - `timelineYears`: newest year first, events in order, the count per year.
  - `membershipSpan`: since a date, between two dates, until a date, none.
- [X] T019 [P] [US2] Extend `T/contact/ContactRepositoryTest.kt`.
  - Reminders: the two requests and their query (`per_page=100`). Only unanswered, uncancelled overdue, today and upcoming dates are kept. `ReminderDate.cadence` is joined from `/reminders` by reminder id, and null when missing. The part fails if either request fails.
  - Relationships: every page of `/relationships` and `/relationship-types` is read. `Link.behaviour` comes from `system_behavior`. `Link.contactIsA` and `Link.other` are worked out from which side the contact is on. `ContactRelationships.total` comes from `meta.total`.
  - Groups: memberships are parsed as in data-model.md `Membership`. A 404 answers `NotFound`.
  - Timeline: the query `contact`, `slice=past` and `per_page=5`. `LifeEventShown.participants` leaves out the contact. `ContactTimeline.total` comes from `meta.total`.
  - Each part is written to the copy.
- [X] T020 [P] [US2] Extend `T/contact/ContactViewModelTest.kt`. `selectReminderFilter` updates the state and is saved in the `SavedStateHandle`, and a view model created from a handle restores it. A family member who is a contact gives an open action, and a partial one does not. Groups `Unavailable` hides the block.

### Implementation for User Story 2

- [X] T021 [US2] Create `A/contact/ContactPageRules.kt` with `ReminderFilter`, `remindersShown`, `reminderCounts`, `awaitingAnswer`, `immediateFamily`/`ImmediateFamily`, `relationshipGroups`, `timelineYears`/`TimelineYear` and `membershipSpan`/`MembershipSpan` (data-model.md "Pure functions"). Make T018 pass.
- [X] T022 [US2] Fill the Reminders, Relationships, Groups and Timeline branches of `A/contact/ContactRepository.kt` (contracts/contact-page.md, requests 3–8). Make T019 pass.
- [X] T023 [US2] Add `selectReminderFilter` and the saved filter to `A/contact/ContactViewModel.kt`. Make T020 pass.
- [X] T024 [US2] Create `A/contact/ContactOverviewScreen.kt` with the four blocks, as bordered cards with a round tinted icon and a heading:
  - Reminders: `FilterChip`s with counts and selected state; rows with the title, the date in the phone's locale with "· yesterday" (`relativeTime`), the cadence line and an "Overdue" word badge; an inactive Add, and an inactive I remembered / I forgot on overdue rows;
  - Immediate family: group labels with counts; rows with face and name, clickable to `onContact(id)` only when not partial; an inactive Add;
  - Groups: name, span, a "Left" badge, an inactive Add to a group;
  - Timeline: year headers with plural counts; rows with icon, title, date, place, note and "With …"; an inactive "See the whole timeline" when `total` exceeds the rows shown; an inactive Life event;
  - per block: a loading line, an error with Try again (`retry(part)`), and the web's empty lines.

  Show it under the Overview tab in `A/contact/ContactScreen.kt`. Fill the Reminders fact with `awaitingAnswer` ("none waiting" / plural). Add previews: full, empty blocks, a part failed, groups unavailable.
- [X] T025 [US2] In `A/SignedInApp.kt`, a family row of the vault pushes another `ContactDestination` (research R7).

**Checkpoint**: US1 and US2 together give the web's Overview on the phone.

---

## Phase 5: User Story 3 - Read the template's pages (Priority: P2)

**Goal**: the tabs list the contact's own template pages between Overview and Relationships, and each
page shows its sections and fields as the instance writes them. The Relationships tab lists every link.

**Independent Test**: spec US3. Two contacts on two templates each show their own tabs and sections.
Phone rows, an address and a date read as on the web. A sensitive field says Hidden.

### Tests for User Story 3

- [X] T026 [P] [US3] Extend `T/contact/ContactPageRulesTest.kt`.
  - `tabs`: Overview, then pages in order with `filledCount`, then Relationships with its total; a count of 0 shows none; with no pages yet, Overview and Relationships only.
  - `filledCount`: a value, a file and a non-empty repeater each count once; an empty field does not.
  - `selectedTab`: a saved page that no longer exists falls back to Overview.
  - `fieldDisplay`: `Text` keeps line breaks; `File` for `FieldShown.fileName`; `Rows` for `FieldShown.rows`; `Hidden` for `FieldShown.isHidden`; `NotRecorded`; an unknown `FieldShown.type` with a value is `Text`.
  - `relationshipGroups`: grouped by type name, in first-appearance order.
- [X] T027 [P] [US3] Extend `T/contact/ContactRepositoryTest.kt`, Pages part. Pages, sections and fields keep the instance's order. `FieldShown.type` keeps an unknown type as is. `FieldShown.reach` comes from `input.value` for phone and email only. `FieldShown.fileName` comes from `file.name`. Repeater rows contain their sub-fields. A hidden field has a null value. A page, section or field missing its id or label is skipped. The copy is written.
- [X] T028 [P] [US3] Extend `T/contact/ContactViewModelTest.kt`. `selectTab` updates `selectedTab` and saves it. A restored handle selects the saved tab. A new Pages answer without the selected page falls back to Overview. `ContactUiState.tabs` follows the Pages and Relationships parts.

### Implementation for User Story 3

- [X] T029 [US3] Add `ContactTab`, `tabs`, `filledCount`, `selectedTab` and `fieldDisplay`/`FieldDisplay` to `A/contact/ContactPageRules.kt`. Make T026 pass.
- [X] T030 [US3] Fill the Pages branch of `A/contact/ContactRepository.kt` (contracts/contact-page.md, request 2). Make T027 pass.
- [X] T031 [US3] Add `selectTab`, the saved tab, and the `tabs` property to `A/contact/ContactViewModel.kt`. Make T028 pass.
- [X] T032 [US3] In `A/contact/ContactScreen.kt`, add the tab row: `PrimaryScrollableTabRow` as a `stickyHeader` of the screen's `LazyColumn`, with label plus count, announced with position and selected state.
- [X] T033 [US3] Create `A/contact/ContactPageScreen.kt`:
  - a template page: sections as cards headed by their title, with a neutral icon; field rows with the label, then the value (`Text`, `File` name, `Rows` drawn as sub-cards, "Hidden" with a lock icon and text, "Not recorded"); the web's empty-page line when there are no sections; loading and error with `retry(Pages)`;
  - the Relationships tab: groups by type name; rows with face, name and role, clickable for non-partial people;
  - previews: every display kind, a long address, an unknown type, an empty page, the Relationships tab.

**Checkpoint**: any template renders, whatever pages, sections or field types it holds.

---

## Phase 6: User Story 5 - Read a contact offline (Priority: P2)

**Goal**: everything opened online reads offline with the "not up to date" notice. A part never
loaded shows its own error. Everything is erased at the end of the session.

**Independent Test**: spec US5. Open Chandler online, go offline, relaunch: his header, Overview and the
tabs loaded before all show, with the notice.

- [X] T034 [P] [US5] Extend `T/contact/ContactViewModelTest.kt`, offline part, with `FakeMonica` offline.
  - Every part kept shows with `staleSince`, and the screen's `staleSince` is the oldest.
  - A contact never opened gives a whole-screen Failed with Try again.
  - A Pages part never kept, while the header is kept, gives the tab's own error, and the rest stays.
  - Back online, `tryAgain()` replaces the copies.
- [X] T035 [P] [US5] Extend `T/auth/SessionOfflineCopyTest.kt` (or the existing session-end test). After sign-out, instance switch, refused renewal and 30 days without contact, `offlineCopy.contacts.one(...)` is null for a part written before.
- [X] T036 [US5] Fix whatever T034 and T035 reveal in `A/contact/ContactViewModel.kt` and `A/offline/RoomOfflineCopy.kt`. Check that `StaleNotice` shows the oldest date in `A/contact/ContactScreen.kt`, and add an "offline, never opened" preview.

**Checkpoint**: Principle VIII holds for the contact screen.

---

## Phase 7: User Story 4 - Reach the contact in one tap (Priority: P3)

**Goal**: Call, Message and Email hand the first phone or email to the phone's own app. They are absent
when the contact has none, and a message says so when no app can do it.

**Independent Test**: spec US4. A contact with a phone and no email shows Call and Message, and Call
opens the dialer with the number filled in.

- [X] T037 [P] [US4] Extend `T/contact/ContactPageRulesTest.kt`.
  - `reachableBy` returns the first visible `FieldShown.reach` of type phone and of type email, depth first, rows included. A hidden field is skipped.
  - `quickActions`: Call and Message with a phone; Email with an email; none without either.
  - `actionUri`: `tel:`, `smsto:` and `mailto:`, with spaces and `+` encoded.
- [X] T038 [P] [US4] Extend `T/contact/ContactViewModelTest.kt`. `quickActions` follows the Pages part. `noAppFor(action)` sets `ContactMessage.NoAppFor`, and `messageShown()` clears it.
- [X] T039 [US4] Add `Reach`, `reachableBy`, `QuickAction`, `quickActions` and `actionUri` to `A/contact/ContactPageRules.kt`, and `quickActions`, `noAppFor` and `messageShown` to `A/contact/ContactViewModel.kt`. Make T037 and T038 pass.
- [X] T040 [US4] In `A/contact/ContactScreen.kt`, add the quick actions row under the header (Call, Message, Email, plus an inactive Life event), as the design's 4-column grid of round buttons with labels and 48 dp targets. In `ContactRoute`, start `ACTION_DIAL` / `ACTION_SENDTO` with `actionUri`, catch `ActivityNotFoundException` → `noAppFor`, and show the message in a snackbar. Add previews with and without actions.

**Checkpoint**: every story works on its own and together.

---

## Phase 8: Polish & cross-cutting concerns

- [X] T041 [P] Run the `accessibility-reviewer` agent on the changed screens (`A/contact/Contact*Screen.kt`, `PeopleScreen.kt`, `SearchScreen.kt`) and fix what it finds. Check headings, tab and chip states, the star label, word badges, disabled controls, 48 dp targets and the largest font size.
- [X] T042 [P] Update `docs/architecture.md`: `ContactDestination` under Navigation, `contact_parts` and `ContactCopy` under Offline copy, and the rule that template values are shown as the instance writes them.
- [X] T043 [P] Update `docs/FEATURES.md` with the `feature-documentator` skill: the contact page, template tabs, the Overview blocks, quick actions, and offline reading of a contact.
- [X] T044 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`, and `./gradlew connectedDebugAndroidTest` when a device is available. Fix everything until it is green with coverage ≥ 80 %.
- [ ] T045 Check by hand with `specs/009-contact-page/quickstart.md` (steps 1–8) on an emulator, including TalkBack and Accessibility Scanner in light and dark mode. Note how TalkBack was checked, for the pull request.

---

## Dependencies & Execution Order

- **Setup (T001)** → **Foundational (T002–T011)** → stories.
- Inside Foundational: T002 and T003 → T004 → T006 and T008 → T009 → T010 and T011. T005 needs T003, and T007 is independent.
- **US1 (Phase 3)** needs Foundational only.
- **US2 (Phase 4)** needs Foundational. It shows inside the screen built in US1 (T016), so do it after US1.
- **US3 (Phase 5)** needs Foundational and T016. Its Relationships tab reuses the Relationships part from US2 (T022).
- **US5 (Phase 6)** checks every part, so do it after US1–US3.
- **US4 (Phase 7)** needs the Pages part (T030).
- **Polish** comes last.

```
T001 → T002‖T003 → T004 → (T005‖T006‖T007) → T008 → T009 → (T010‖T011)
     → US1 (T012‖T013 → T014 → T015 → T016 → T017)
     → US2 (T018‖T019‖T020 → T021 → T022 → T023 → T024 → T025)
     → US3 (T026‖T027‖T028 → T029 → T030 → T031 → T032 → T033)
     → US5 (T034‖T035 → T036)
     → US4 (T037‖T038 → T039 → T040)
     → T041‖T042‖T043 → T044 → T045
```

## Parallel examples

- **Foundational**: T002 (types) alongside T003 (table), then T005 (migration test), T006 (fake copy) and T007 (fake instance).
- **US1**: T012 (repository test) alongside T013 (view model test).
- **US2**: T018 (rules), T019 (repository) and T020 (view model) tests, all in different files.
- **US3**: T026, T027 and T028.
- **Polish**: T041, T042 and T043.

## Implementation Strategy

1. **MVP = Setup + Foundational + US1**: rows open the contact, and the header and facts read online
   and offline. This can ship alone.
2. **+ US2**: the Overview, which is the web's default tab, completes the P1 scope.
3. **+ US3**: the template tabs, the heart of "everything is a template".
4. **+ US5**: an offline check across all parts.
5. **+ US4**: quick actions.

Each step runs the definition-of-done commands before moving on. When the API gains `is_highlighted`,
section icons, colours and collapsed state, or family ages, a later change fills those fallbacks
(spec, Assumptions).
