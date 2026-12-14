# Implementation Plan: Photos of related people in the relationships of a contact

**Branch**: `2026-12-14-relationship-photos` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/029-relationship-photos/spec.md`

## Summary

The relationships answer of the Monica API names each linked person but gives no photo and no
avatar colour, so the app can only draw initials. Plan: (1) in Monica, add `avatar_colour` and
`avatar` (`{id, url}` or null, same shape as `ContactResource`) to `contact_a` and `contact_b` of
`RelationshipResource`, eager-load the avatar to avoid one query per person, document and test it;
(2) in Android, read the two fields into `LinkedPerson`, build the photo address the same way the
contact header does, fetch photos with the existing `PhotoFetcher` for the relationships on screen,
pass the photo to `PersonLine`, and strip the address from the offline copy; (3) record the iOS work
as a separate follow-up. No new endpoint, library, module or permission.

## Technical Context

**Language/Version**: Kotlin (JDK 21) for Android; PHP / Laravel for Monica (`../monica`)

**Primary Dependencies**: none new. Android: Jetpack Compose, kotlinx.serialization, the existing
`AvatarRepository` / `PhotoFetcher`. Monica: Laravel resources, the `ApiDocsFields` docs helpers.

**Storage**: none added. The offline copy (Room, encrypted) keeps the part without photo address.

**Testing**: Android JVM unit tests (`ContactRepositoryTest`, `ContactViewModelTest`, `ContactPageTest`
for `withoutPhotos`); Monica feature tests in `tests/Feature/Controllers/Api/ContactRelationshipControllerTest.php`.
No UI tests (constitution IV); previews and a check by hand.

**Target Platform**: Android minSdk 28; Monica API `/api/v1`

**Project Type**: mobile app + server API change (+ iOS follow-up in `../ios`)

**Performance Goals**: names and roles appear before any photo; one photo request per distinct
person per screen; no extra query per relationship on the server.

**Constraints**: backwards compatible API (only additions); photos never persisted on the phone;
screen reader output unchanged.

**Scale/Scope**: a contact has a handful to a few dozen relationships; 1 server resource, 1 data
model, 1 repository mapper, 1 view model, 1 composable.

## Constitution Check

| Principle | Status |
| --- | --- |
| Product context: API first, no workaround | Pass. The missing field is added to the Monica API first (step 1). |
| I Simplicity | Pass. Reuses `PhotoFetcher`, `FaceCircle`, `faceShown`; no new abstraction. |
| II Official practices | Pass. State stays in `ContactUiState`; `PersonLine` stays stateless and receives the photo. |
| III Unit tested | Pass. Repository mapping, `withoutPhotos`, view model fetching are tested with fakes. |
| IV No UI tests | Pass. Previews of with / without photo; check by hand. |
| V Native only | Pass. |
| VI Multilingual | Pass. No new text (the photo has no description). |
| VII Accessible | Pass. The photo is decorative, the row keeps its `clearAndSetSemantics` description; reviewed by `accessibility-reviewer`. |
| VIII Readable offline | Pass. Names, roles and colours stay readable offline; photo address dropped from the copy, like other photos. |

Re-checked after design: no violation, nothing to justify in Complexity Tracking.

## Project Structure

### Documentation (this feature)

```text
specs/029-relationship-photos/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── relationship-person.md
└── tasks.md             # /speckit-tasks, not created here
```

### Source Code

```text
# Monica (../monica)  -- step 1, ships first
app/Http/Resources/RelationshipResource.php                   # add avatar_colour + avatar to both people
app/Http/Controllers/Api/ContactRelationshipController.php    # eager-load contactA.avatar, contactB.avatar (index, show, create, update)
resources/docs/api/23-relationships.php                       # describe the fields, update the example
tests/Feature/Controllers/Api/ContactRelationshipControllerTest.php

# Android (this repo)  -- step 2
app/src/main/java/com/monicahq/android/contact/ContactPage.kt         # LinkedPerson: avatarColour, avatarUrl; ContactRelationships.withoutPhotos
app/src/main/java/com/monicahq/android/contact/ContactRepository.kt   # PersonObject: avatar_colour, avatar; toLink builds the address
app/src/main/java/com/monicahq/android/contact/ContactViewModel.kt    # fetch the photos of the relationships; state map
app/src/main/java/com/monicahq/android/contact/ContactScreen.kt       # PersonLine takes the photo
app/src/main/java/com/monicahq/android/contact/ContactPageScreen.kt   # Relationships tab passes photos
app/src/main/java/com/monicahq/android/contact/ContactOverviewScreen.kt # family block passes photos
app/src/test/java/com/monicahq/android/contact/                       # repository, page, view model tests
docs/FEATURES.md                                                      # feature-documentator

# iOS (../ios)  -- step 3, separate branch and spec, not built here
Monica/Data/ContactPage/ContactPageResource.swift, ContactPage.swift
Monica/ContactPage/RelationshipsView.swift, ContactOverviewView.swift
```

**Structure Decision**: touch the existing files above; no new module, package or file in `src/main`.

## Complexity Tracking

No violation to justify.
