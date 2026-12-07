# Implementation Plan: Edit and Delete a Contact

**Branch**: `2026-12-07-contact-edit` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/014-contact-edit/spec.md`

## Summary

The contact screen's Edit button opens a new full screen, "Edit contact", with the web's five sections
in its order: Photo, Change the name, Template, Keep as a partial contact, Delete contact. One
`ContactEditViewModel` holds one `StateFlow<ContactEditUiState>` with a state per section, so each
section loads, saves and fails on its own. Every write goes through existing endpoints of the Monica
API (no new endpoint): `PUT …/name`, `POST`/`DELETE …/avatar`, `PUT …/partial`,
`GET …/template-preview`, `PUT …/template`, `DELETE …/contacts/{contact}`, plus `GET /templates` and
`GET /templates/{t}/versions` for the choices. `ApiClient` gains `DELETE` and a multipart `POST`. The
contact screen reloads when the edit screen reports a change; a deletion opens the vault's People list
with the web's message. Delivery follows the spec's priorities: name and deletion (P1), then photo and
partial (P2), then template (P3).

## Technical Context

**Language/Version**: Kotlin (built into AGP 9), JDK 21

**Primary Dependencies**: Jetpack Compose, Material 3, Navigation Compose (type-safe routes),
kotlinx.serialization, OkHttp (its `MultipartBody` for the photo); Activity Result APIs
(`PickVisualMedia`, `TakePicture`) from `androidx.activity`, already a dependency. Nothing added.

**Storage**: the encrypted offline copy (Room + SQLCipher): the contact's header gains its name parts
and template version; a deleted contact's parts are removed. Template lists and previews are not kept
(write preparation, Principle VIII exception for writes). A photo taken with the camera is written to
the cache folder already erased with the copy, and deleted once sent or abandoned.

**Testing**: JUnit + `kotlinx-coroutines-test`; repository tests against `FakeMonica` (MockWebServer);
view model tests with the fake instance; pure functions tested directly. No UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: edit screen usable at once from what the contact screen already holds; the
template section fills when its lists answer; a 5 MB photo sent in one request (SC-005)

**Constraints**: sixty requests a minute shared with the web: opening the screen costs the contact,
the templates (one page per 25), and one versions list per active contact template, a few requests for
a usual account (research R6). WCAG 2.2 AA. English and French.

**Scale/Scope**: one new screen with five sections and four dialogs, ~45 new strings, six new write
calls, two new read calls

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Status |
|---|---|---|
| Product context | Same page, order, words and rules as the web's edit page; only existing API endpoints; the instance decides refusals (Me, archived, quota, uploads off) and the app shows its words | Pass |
| I. Simplicity | One screen, one view model; writes added to `ContactRepository`; one small `TemplateRepository` for an account-level data type; no library. Photo reading behind a two-function `PhotoSource` so the view model stays JVM-testable (R4) | Pass |
| II. Android practices | UDF with one `StateFlow`; stateless `ContactEditScreen`; navigation result through the previous entry's `SavedStateHandle` (documented pattern); Photo Picker and `TakePicture` contracts; dispatchers injected as elsewhere | Pass |
| III. Unit tested | Tests for every new repository call (success, 404, 422, offline), every section state and event of the view model, the pure functions (name diff, photo checks, template choices, preview groups) | Pass |
| IV. No UI tests | None; previews of every section state in light and dark; hand check | Pass |
| V. Native | Compose, platform pickers | Pass |
| VI. Multilingual | All texts in `values` and `values-fr`, from the web's `lang/en.json` and `lang/fr_FR.json`; two texts the web lacks are written in both | Pass |
| VII. Accessible | Labels on fields, errors tied to fields and announced, dialogs, inactive buttons read with their reason, headings per section, 48 dp targets, no colour-only danger; `accessibility-reviewer`, Scanner and TalkBack before the PR | Pass |
| VIII. Offline | The edit screen opens from the contact's copy offline; every write needs the instance and says so offline, keeping what was typed; template lists and preview are named as the write exception in the spec's Assumptions; a deleted contact's copy is removed | Pass |

Post-design re-check: all pass. No Complexity Tracking entry.

## Project Structure

### Documentation (this feature)

```text
specs/014-contact-edit/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── api.md            # the instance's endpoints used, and how each answer maps
│   └── screen.md         # route, navigation results, sections, dialogs, semantics
└── tasks.md              # /speckit-tasks
```

### Source Code (repository root)

```text
app/src/main/java/com/monicahq/android/
├── SignedInApp.kt                   # ContactEditDestination; edit → contact result; deletion → People
├── network/ApiClient.kt             # + delete(), + postFile() (multipart)
├── contact/
│   ├── ContactPage.kt               # ContactHeader + name: ContactName?, structureVersionId, otherNameWays
│   ├── ContactRepository.kt         # + updateName, delete, putPhoto, removePhoto, setPartial,
│   │                                #   previewTemplate, changeTemplate; maps the new attributes
│   ├── TemplateRepository.kt        # new: active contact templates and their published versions
│   ├── ContactEdit.kt               # new: UI state, ContactName diff, photo checks, template choices,
│   │                                #   preview groups (pure, tested)
│   ├── ContactEditViewModel.kt      # new
│   ├── ContactEditScreen.kt         # new: route + stateless screen + dialogs + previews
│   ├── PhotoSource.kt               # new: reads a picked/taken photo (type, size, bytes); camera file
│   ├── AvatarRepository.kt          # + forget(url) after a photo changes
│   ├── ContactViewModel.kt          # + edited(): reload header and pages
│   ├── ContactScreen.kt             # Edit button active → onEdit
│   └── PeopleViewModel.kt           # + deleted contact message, shown once
├── MonicaApplication.kt             # wires TemplateRepository, PhotoSource
app/src/main/res/values/strings.xml, values-fr/strings.xml
app/src/main/res/xml/file_paths.xml  # camera file under the folder already erased with the copy
app/src/test/java/com/monicahq/android/
├── FakeMonica.kt                    # + name, delete, avatar, partial, templates, versions, preview, template
├── network/ApiClientTest.kt         # delete and multipart
├── contact/ContactRepositoryTest.kt, TemplateRepositoryTest.kt, ContactEditTest.kt,
│   ContactEditViewModelTest.kt, ContactViewModelTest.kt, PeopleViewModelTest.kt, AvatarRepositoryTest.kt
docs/FEATURES.md
```

**Structure Decision**: single `app` module, `contact` package, following the reminder sheet
(`AddReminder.kt` + `AddReminderSheet.kt`) and favourite (spec 012) patterns.

## Delivery order

1. Foundation: `ApiClient.delete`, `ContactHeader.name`, destination and Edit button, the screen shell.
2. P1: name (US1) and deletion (US2): a mergeable increment on its own.
3. P2: photo (US3), partial (US4).
4. P3: template (US5).

## Complexity Tracking

No violation to justify.
