---

description: "Task list for marking a contact as a favourite"
---

# Tasks: Mark a Contact as a Favourite

**Input**: Design documents from `specs/012-contact-favourite/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/favourite.md](contracts/favourite.md),
[quickstart.md](quickstart.md)

**Tests**: required by the constitution (Principle III): every ViewModel, repository and non-UI
change has JVM tests in `src/test`, written in the same change, with fakes. There are no UI tests
(Principle IV).

**Organization**: tasks are grouped by user story. Each story's tests come first and must fail
before their implementation.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: the user story the task belongs to (US1, US2, US3)

## Path Conventions

`A` = `app/src/main/java/com/monicahq/android`, `T` = `app/src/test/java/com/monicahq/android`,
`R` = `app/src/main/res`.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: the strings every story uses.

- [X] T001 [P] Add `contact_favourite_saving` ("Saving…"), keep `contact_favourite` ("Favourite")
  for the toggle's name (changed after the accessibility review, research.md R5), and add
  `contact_favourite_added` ("Marked as a favourite.") and
  `contact_favourite_removed` ("No longer a favourite.") to `R/values/strings.xml`, with their
  French translations from research.md R5 in `R/values-fr/strings.xml`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: the `PUT` request, the change signal and the repository write that every story uses.

**⚠️ CRITICAL**: no user story work can begin until this phase is complete.

### Tests for the foundation

- [X] T002 [P] In `T/network/ApiClientTest.kt`, test `put`: the request method is `PUT` with its JSON
  body and `Authorization`, a 401 renews once and repeats the `PUT`, and `get`/`post` keep their
  methods (research.md R7)
- [X] T003 [P] Add the endpoint `PUT /api/v1/vaults/{vault}/contacts/{contact}/favourite` to
  `T/FakeMonica.kt`. It records the request body, answers the contact document with `is_favourite`
  set to what was sent (200), and can be set to answer 404, 422 (`message`) or no connection
  (contracts/favourite.md, "Instance API")
- [X] T004 In `T/contact/ContactRepositoryTest.kt`, test `setFavourite`. Check:
  - the body is `{"favourite":true}` or `{"favourite":false}`;
  - on 200 it returns the parsed `ContactHeader`, replaces the `Contact` part of the offline copy,
    and says the vault changed on `ContactChanges`;
  - on 404 the contact's copy is removed;
  - on 422 and offline the copy is unchanged and nothing is said (contracts/favourite.md,
    "ContactRepository").

  Depends on T003.

### Implementation for the foundation

- [X] T005 [P] In `A/network/ApiClient.kt`, add `internal suspend fun <T> put(path, jsonBody,
  parse)`, the same as `post`. Make `request()` and `send()` take the HTTP method, and use
  `request.method(method, body)` instead of guessing `POST` from the body. Keep the existing
  behaviour of `get`, `getImage`, `getBytes` and `post` (research.md R7)
- [X] T006 [P] Create `A/contact/ContactChanges.kt`: a class with `val changes: SharedFlow<String>`
  (vault ids, no replay, a small buffer) and `fun changed(vaultId: String)` using `tryEmit`
  (data-model.md, `ContactChanges.changes` and `ContactChanges.changed`)
- [X] T007 In `A/contact/ContactRepository.kt`:
  - add a `changes: ContactChanges = ContactChanges()` constructor parameter;
  - add `suspend fun setFavourite(vaultId, contactId, favourite): ApiResult<ContactHeader>`, which
    sends the body through `client.put`, parses with the existing `ContactDocument → toHeader`
    mapping, on success replaces the copy and calls `changes.changed(vaultId)`, and on `NotFound`
    removes the copy (contracts/favourite.md; data-model.md `ContactHeader.isFavourite`).

  Depends on T005 and T006.
- [X] T008 In `A/MonicaApplication.kt`, create one `ContactChanges`, exposed as `val
  contactChanges`, and pass it to `ContactRepository`. Depends on T007.

**Checkpoint**: `./gradlew testDebugUnitTest` passes T002–T004. The app compiles, and nothing on
screen has changed yet.

---

## Phase 3: User Story 1 - Mark a contact as a favourite from their page (Priority: P1) 🎯 MVP

**Goal**: an outlined star on every non-favourite contact's face. A tap marks them as a favourite,
and People and the dashboard follow.

**Independent Test**: for a contact who is not a favourite, tap the outlined star: it becomes
filled, "Marked as a favourite." shows, and People's Favourites filter lists the contact
(quickstart.md, steps 1–3).

### Tests for User Story 1

- [X] T009 [P] [US1] In `T/contact/ContactViewModelTest.kt`, test `toggleFavourite()` on a
  non-favourite header. Check:
  - `savingFavourite` is true while the request runs and false after;
  - the header becomes the instance's answer with `isFavourite = true` and `staleSince = null`;
  - the message is `FavouriteAdded`;
  - a second call while saving sends nothing;
  - a call while the header is `Loading`, `Failed` or `NotFound` sends nothing (data-model.md,
    "Events and transitions"; `ContactUiState.savingFavourite`).
- [X] T010 [P] [US1] In `T/contact/PeopleViewModelTest.kt`, test that `ContactChanges.changed` with
  the list's own vault id reloads the first page and the counts without the refresh indicator, and
  that another vault's id does not reload
- [X] T011 [P] [US1] In `T/vault/VaultViewModelTest.kt`, test that `ContactChanges.changed` with the
  dashboard's own vault id reloads it quietly, and that another vault's id does not

### Implementation for User Story 1

- [X] T012 [US1] In `A/contact/ContactViewModel.kt`:
  - add `savingFavourite: Boolean = false` to `ContactUiState`;
  - add `FavouriteAdded`, `FavouriteRemoved`, `FavouriteFailed(error: AuthError)` and
    `FavouriteRefused(message: String)` to `ContactMessage`;
  - add `fun toggleFavourite()`, which calls `contacts.setFavourite(vaultId, contactId,
    !header.isFavourite)` and handles `Success` as in data-model.md, "Events and transitions".

  Depends on T007.
- [X] T013 [P] [US1] In `A/contact/PeopleViewModel.kt`, add `changes: ContactChanges =
  ContactChanges()`, and in `init` collect it and call `reload(pulled = false, withCounts = true)`
  for its own `vaultId`. Pass `app.contactChanges` in its factory (research.md R3)
- [X] T014 [P] [US1] In `A/vault/VaultViewModel.kt`, add `changes: ContactChanges =
  ContactChanges()`, and in `init` collect it and call `load(pulled = false)` for its own `vaultId`.
  Pass `app.contactChanges` in its factory (research.md R3)
- [X] T015 [US1] In `A/contact/ContactScreen.kt`, `Header`:
  - take `savingFavourite: Boolean` and `onToggleFavourite: () -> Unit`;
  - keep `clearAndSetSemantics {}` on the face only, and draw the star for every contact as an
    `IconToggleButton` at the face's bottom end with a 48 dp target. It is a 30 dp disc: outlined
    `ic_star_outline` on `background` with an `outlineVariant` border when off, and filled `ic_star`
    in `background` on the amber `initial` colour when on. While saving, it shows a 16 dp
    `CircularProgressIndicator`. Its name is the fixed `contact_favourite`; while saving it is
    disabled with the `stateDescription` `contact_favourite_saving` (research.md R5, R6);
  - drop ", Favourite" from the name heading's `contentDescription` (the string now names the star);
  - wire `viewModel::toggleFavourite` and `uiState.savingFavourite` through `ContactRoute`.

  Depends on T001 and T012.
- [X] T016 [US1] In `A/contact/ContactScreen.kt`, give the snackbar a text for each new message:
  `FavouriteAdded` → `contact_favourite_added`, `FavouriteRemoved` → `contact_favourite_removed`,
  `FavouriteFailed(e)` → `stringResource(e.message)`, and `FavouriteRefused(m)` → `m`
  (contracts/favourite.md, "UI")
- [X] T017 [US1] In `A/contact/ContactScreen.kt`, add previews of the header: not a favourite, a
  favourite, saving, with a photo, in light, dark, French and at a 200 % font scale

**Checkpoint**: User Story 1 works on its own (quickstart.md, steps 1–3).

---

## Phase 4: User Story 2 - Remove a contact from the favourites (Priority: P1)

**Goal**: the filled star unmarks the contact, using the same control.

**Independent Test**: on a favourite contact's page, tap the filled star: it becomes outlined, "No
longer a favourite." shows, and People's Favourites filter drops the contact (quickstart.md,
step 4).

### Tests for User Story 2

- [X] T018 [US2] In `T/contact/ContactViewModelTest.kt`, test `toggleFavourite()` on a favourite
  header. Check:
  - the request sends `favourite = false`;
  - the header becomes `isFavourite = false` and the message is `FavouriteRemoved`;
  - when the instance answers a different state than asked (the contact changed elsewhere), the
    header and the message follow the answer (spec, edge cases).

### Implementation for User Story 2

- [X] T019 [US2] In `A/contact/ContactViewModel.kt`, make sure the success message comes from the
  answer's `isFavourite`, not from the state asked for, so that T018 passes. Depends on T012.

**Checkpoint**: User Stories 1 and 2 both work (quickstart.md, steps 1–4).

---

## Phase 5: User Story 3 - Keep the true state when the instance cannot be reached (Priority: P2)

**Goal**: failures leave the star and the copy as they were, and say why. The star stays usable on
the offline copy.

**Independent Test**: in airplane mode, on a contact's offline copy, tap the star: it stays as it
was and the snackbar says the instance can't be reached. Back online, a tap changes it once
(quickstart.md, step 5).

### Tests for User Story 3

- [X] T020 [US3] In `T/contact/ContactViewModelTest.kt`, test the failures of `toggleFavourite()`.
  Check:
  - `Failed(Unreachable)` and `Failed(ServerError)` keep the header (including its `staleSince`)
    and give `FavouriteFailed(error)`;
  - `Invalid("…")` keeps the header and gives `FavouriteRefused("…")`;
  - `NotFound` sets `HeaderState.NotFound`;
  - `SessionEnded` and `Discarded` only clear `savingFavourite`;
  - a toggle on a stale header (offline copy) still sends the request and, on success, clears
    `staleSince` (data-model.md, "Events and transitions").

### Implementation for User Story 3

- [X] T021 [US3] In `A/contact/ContactViewModel.kt`, handle `Failed`, `Invalid`, `NotFound`,
  `SessionEnded` and `Discarded` in `toggleFavourite()` as in data-model.md, "Events and
  transitions" and research.md R4. Depends on T012.
- [X] T022 [US3] In `A/contact/ContactScreen.kt`, check that the star is drawn and tappable when the
  header is `Loaded` with a `staleSince`, and add a preview of the offline header

**Checkpoint**: all three stories work (quickstart.md, steps 1–6).

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T023 [P] Run the `accessibility-reviewer` agent on the change and fix what it reports. Check:
  the toggle's name, role and state; the 48 dp target; a contrast of at least 3:1 for both star
  states in light and dark; the state not given by colour alone; the heading no longer saying
  "Favourite"; and the snackbar being announced
- [X] T024 [P] Update `docs/FEATURES.md` with the `feature-documentator` skill: a contact can be
  marked or unmarked as a favourite from the star on their page
- [X] T025 Run the definition of done: `./gradlew spotlessApply lintDebug testDebugUnitTest
  koverVerifyDebug assembleDebug`, with Kover ≥ 80 % and `StringResourcesParityTest` passing
- [ ] T026 Check by hand on an emulator or device with [quickstart.md](quickstart.md) steps 1–8,
  including TalkBack, Accessibility Scanner, a keyboard or Switch Access, dark theme, 200 % font,
  French and rotation

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: none.
- **Foundational (Phase 2)**: T004 needs T003. T007 needs T005 and T006. T008 needs T007. Phase 2
  blocks every story.
- **US1 (Phase 3)**: needs Phase 2. T015 needs T001 and T012. T016 and T017 come after T015 (same
  file).
- **US2 (Phase 4)**: needs T012. It is the same toggle, so it is checked after US1.
- **US3 (Phase 5)**: needs T012. It is independent of US2.
- **Polish (Phase 6)**: needs every story wanted.

### Within Each Story

The tests are written first and fail. Then the view model, then the screen (`ContactScreen.kt`
tasks run in order, since they share one file).

### Parallel Opportunities

- T001, T002, T003, T005 and T006 touch different files.
- In US1: T009, T010 and T011 (tests), then T013 and T014 (People and dashboard), in parallel with
  T012.
- T023 and T024 in Polish.

### Parallel Example: User Story 1

```text
Tests together:   T009 ContactViewModelTest · T010 PeopleViewModelTest · T011 VaultViewModelTest
Then together:    T012 ContactViewModel · T013 PeopleViewModel · T014 VaultViewModel
Then in order:    T015 → T016 → T017 (ContactScreen.kt)
```

---

## Implementation Strategy

### MVP First (User Story 1)

1. Phase 1 and Phase 2: the strings, `PUT`, `ContactChanges` and `setFavourite`.
2. Phase 3: the star marks a contact, and People and the dashboard follow.
3. Stop and check with quickstart.md, steps 1–3.

### Incremental Delivery

1. US1, then US2 (unmarking, the same control, so ship them together in one pull request).
2. US3 hardens the failures. The spec makes it part of the same pull request, because a star that
   could lie offline is not shippable.
3. Polish: accessibility review, FEATURES.md, the definition of done, then the check by hand.
