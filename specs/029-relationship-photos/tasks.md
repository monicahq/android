# Tasks: Photos of related people in the relationships of a contact

**Input**: Design documents from `specs/029-relationship-photos/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/relationship-person.md, quickstart.md

**Tests**: JVM unit tests first, each written before the code it covers (Principle III). No UI tests (Principle IV). Monica tests are PHP feature tests.

**Organization**: the server change (US2) blocks the Android change (US1), so it comes first. US3 is checked in the same Android change. US4 (iOS) is a hand-off, not built here.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

No setup: no dependency, string or configuration. Work in the `../monica` repository for Phase 2, on its own dated branch and pull request (never on `main`).

## Phase 2: User Story 2 - The server tells apps who has a photo (P1, repo `../monica`)

**Goal**: `contact_a` and `contact_b` of every relationship answer carry `avatar_colour` and `avatar`.

**Independent Test**: `cd ../monica && php artisan test --filter=ContactRelationshipControllerTest`

- [X] T001 [US2] In `../monica/tests/Feature/Controllers/Api/ContactRelationshipControllerTest.php`, add failing tests per `contracts/relationship-person.md`: list and show return `avatar_colour` and `avatar.id` / `avatar.url` for a person with a photo and `avatar` null for one without; create and update answer the same fields; a partial person has `avatar` null; existing fields unchanged; the number of queries of the list does not grow with the number of relationships. Run them: they fail.
- [X] T002 [US2] In `../monica/app/Http/Resources/RelationshipResource.php`, add `avatar_colour` and `avatar` (`{id: file uuid, url: route('files.show', ...)}` or null, same shape as `ContactResource::avatarLocation`) to both `contact_a` and `contact_b`.
- [X] T003 [US2] In `../monica/app/Http/Controllers/Api/ContactRelationshipController.php`, eager-load `contactA.avatar` and `contactB.avatar` in `index` and in the private `relationship()` helper (used by show, create, update). Run T001's tests: they pass.
- [X] T004 [P] [US2] In `../monica/resources/docs/api/23-relationships.php`, describe `avatar_colour` and `avatar` for both people (reuse the wording of `06-contacts.php`) and show them in the example answer. Run the docs tests of the Monica repository (the ones that check `resources/docs/api` against the routes and resources).
- [X] T005 [US2] Run the whole Monica checks (`php artisan test`, then its formatter and static analysis as documented in its `CLAUDE.md`), open the Monica pull request and wait for it to be merged or deployed to the instance used for the Android check.

**Checkpoint**: the API gives the fields; Android can start.

## Phase 3: User Story 1 - See the photo of a related person (P1, this repo)

**Goal**: the Relationships tab and the Overview family block show the photo, initials otherwise.

**Independent Test**: `./gradlew testDebugUnitTest --tests '*ContactRepositoryTest' --tests '*ContactViewModelTest' --tests '*ContactPageTest'`, then the by-hand check of `quickstart.md`.

- [X] T006 [P] [US1] In `app/src/test/java/com/monicahq/android/contact/ContactRepositoryTest.kt` (and `ContactJson.kt` for the fixture), add failing tests: a relationship whose person has `avatar` gets `LinkedPerson.avatarUrl` built as `<instance>/api/v1/vaults/<vault>/contacts/<id>/avatar` and the given `avatar_colour`; `avatar` null or absent (older instance) gives `avatarUrl` null and no error; a partial person gets no `avatarUrl`.
- [X] T007 [P] [US3] In `app/src/test/java/com/monicahq/android/contact/ContactPageTest.kt`, add a failing test: `ContactRelationships.withoutPhotos()` sets `LinkedPerson.avatarUrl` to null for every link and keeps `LinkedPerson.avatarColour` (see `data-model.md`).
- [X] T008 [P] [US1] In `app/src/test/java/com/monicahq/android/contact/ContactViewModelTest.kt`, add failing tests with the fake photo repository: once the Relationships part is loaded, the photos of the people with an `avatarUrl` are fetched and land in `ContactUiState.pictures`; the same person on two links is fetched once; a failed fetch leaves the state without that photo and the other photos arrive; people without `avatarUrl` trigger no fetch; names and roles are in the state before any photo.
- [X] T009 [US1] In `app/src/main/java/com/monicahq/android/contact/ContactPage.kt`, add `avatarColour: String? = null` and `avatarUrl: String? = null` to `LinkedPerson` (`data-model.md` `LinkedPerson.avatarColour`, `LinkedPerson.avatarUrl`; defaults keep old copies decoding) and add `ContactRelationships.withoutPhotos()` clearing every `other.avatarUrl` (R7). T007 passes.
- [X] T010 [US1] In `app/src/main/java/com/monicahq/android/contact/ContactRepository.kt`, add `avatar_colour` and `avatar` (as `JsonElement?`, only null-ness matters, like `ContactAttributes`) to `PersonObject`, and fill `LinkedPerson.avatarColour` and `LinkedPerson.avatarUrl` in `toLink` using the existing `ApiClient.avatarUrl(vaultId)` (no photo address for a partial person). Pass the vault id to `toLink` as needed. T006 passes.
- [X] T011 [US1] In `app/src/main/java/com/monicahq/android/contact/ContactViewModel.kt`, after the Relationships part is loaded (fresh or from the copy), call the existing `pictures` `PhotoFetcher` with the `avatarUrl` of every linked person (the same place `fetchPictures()` runs for template pages). T008 passes.
- [X] T012 [US1] In `app/src/main/java/com/monicahq/android/contact/ContactScreen.kt`, give `PersonLine` an `avatar: Avatar?` parameter and draw `FaceCircle(faceShown(person.name, avatar), ...)` with the person's `avatarColour` (as `faceColour` already does for other rows). Keep the row's `clearAndSetSemantics` description unchanged: the photo adds no text.
- [X] T013 [US1] Pass the photo to `PersonLine` from `RelationshipsTab` in `app/src/main/java/com/monicahq/android/contact/ContactPageScreen.kt` and from `FamilyGroup` in `app/src/main/java/com/monicahq/android/contact/ContactOverviewScreen.kt`, looking it up in `ContactUiState.pictures` by `avatarUrl` (thread the map through the existing actions / context objects, as `FieldContext` does for pictures).
- [X] T014 [P] [US1] Update the previews (`ContactOverviewScreen.kt` preview data, Relationships tab previews) with one person with a photo, one with initials only, one partial, in light and dark.

**Checkpoint**: Lorraine's photo shows on Regis's page against a server with T002.

## Phase 4: User Story 3 - Photos stay private on the phone (P2, this repo)

**Goal**: no photo address or picture of a related person in the offline copy.

**Independent Test**: T007 plus the offline copy tests.

- [X] T015 [US3] Check that the offline copy path calls `withoutPhotos()` for the Relationships part (`app/src/main/java/com/monicahq/android/offline/RoomOfflineCopy.kt` and its tests under `app/src/test/java/com/monicahq/android/offline/`); add a test that a stored Relationships part, read back, has no `avatarUrl` and still has `avatarColour`, and fix the path if it does not.

## Phase 5: User Story 4 - The iOS app does the same (P3, repo `../ios`, hand-off only)

- [X] T016 [US4] Record the iOS work without building it: in `../ios`, create a spec (`ContactPageResource.swift`, `ContactPage.swift`, `RelationshipsView.swift`, `ContactOverviewView.swift`) that depends on the merged Monica change of T002, using this spec's User Story 1 and contract. Nothing in the Android pull request waits for it.

## Phase 6: Polish & cross-cutting

- [X] T017 Accessibility: run the `accessibility-reviewer` agent on the changed Android UI files, check the row with TalkBack (read as "name, role", no extra text), Accessibility Scanner, largest font size and dark mode; note the result for the pull request.
- [ ] T018 Run the `quickstart.md` by-hand scenarios on an emulator against the updated instance (photo, no photo, partial, network off).
- [X] T019 Add the feature to `docs/FEATURES.md` with the `feature-documentator` skill; update `docs/` only if something about how the app is built or used changed.
- [X] T020 Follow the `definition-of-done` skill: `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`, then commit on `2026-12-14-relationship-photos` (Conventional Commits, no mention of Claude or AI) and open the pull request with the `pull-requests` skill.

## Dependencies & Execution Order

- Phase 2 (Monica) blocks T018 and the real-instance check, but not Android code: T006 to T015 can be written against the fake instance in parallel with Phase 2.
- Within Android: T006, T007, T008 (tests, [P]) → T009 → T010 → T011 → T012 → T013 → T014; T015 after T009.
- T016 can start once T002 is merged. T017 to T020 last.

## Parallel Example

```text
T001 (Monica tests)  ||  T006 + T007 + T008 (Android tests)
T004 (Monica docs)   ||  T014 (previews)
```

## Implementation Strategy

MVP = Phase 2 + Phase 3 (+ T015): the photo is visible and private. Ship the Monica pull request first, then Android. iOS follows separately.
