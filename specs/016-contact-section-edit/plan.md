# Implementation Plan: Edit a Section of a Contact's Page

**Branch**: `2026-12-07-contact-section-edit` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/016-contact-section-edit/spec.md`

## Summary

Each section of a contact's template tab gets a pencil in its header. It opens a full-screen dialog
destination (`ContactSectionEditDestination`) with its own `SectionEditViewModel`, filled at once from
the pages already kept on the phone: each field becomes a typed draft (text, number, duration, yes/no,
choice, choices, labelled, address, date with reminder, relation, file, rows) drawn with Material 3
inputs and the platform's pickers. Save sends only changed fields to the existing
`PUT …/contacts/{contact}/sections/{section}` (multipart `POST` + `_method=PUT` when a file is in),
maps refusals to fields, and reports the edit so the contact screen re-reads the contact
(`ContactViewModel.edited()` of 014). Monica first gains, in the pages answer, what each field
**offers** (items, labels, bounds, file kinds, relation target, row bounds) and a date's reminder
settings (Story 0); on an instance without it, the fields needing it stay read only.

## Technical Context

**Language/Version**: Kotlin (built into AGP 9), JDK 21; Monica side PHP 8.4 / Laravel (its own rules)

**Primary Dependencies**: Jetpack Compose, Material 3 (`DatePicker`, `TimePicker`,
`ExposedDropdownMenuBox`, `FilterChip`, `SegmentedButton`), Navigation Compose (`dialog<>` with
type-safe route), kotlinx.serialization, OkHttp `MultipartBody`, Activity Result
(`PickVisualMedia`, `OpenDocument`). Nothing added.

**Storage**: the encrypted offline copy keeps the pages as JSON; `FieldShown` gains `isRequired`,
`input`, `offer`, `reminderInput` with defaults (no Room migration). Drafts are kept only in the
destination's `SavedStateHandle`; countries and search results are not kept (write preparation and
server search exceptions of Principle VIII).

**Testing**: JUnit + `kotlinx-coroutines-test`; repository tests against `FakeMonica`
(MockWebServer); view model tests with fakes and `SavedStateHandle()`; pure functions tested directly.
No UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module) + an API change in the Monica repository

**Performance Goals**: the editor shows its fields at once (no request to open); one request per save;
pickers (countries, search) answer in one request each

**Constraints**: sixty requests a minute shared with the web; files read in memory up to the
instance's maximum size (`max_file_size`) before sending; WCAG 2.2 AA; English and French

**Scale/Scope**: one new destination, ~12 input kinds, 5 dialogs, ~60 strings, 1 write call, 2 read
calls (countries, search by group), 4 new attributes read from the pages answer

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Status |
|---|---|---|
| Product context | Same concept and words as the web's "Edit" / "Save this section"; only the public API; the missing "what a field offers" is added to Monica first (Story 0); the instance stays the judge of every value (its 422 shown as is) | Pass |
| I. Simplicity | One view model, one pure file (`SectionEdit.kt`) for drafts, changes, checks, error mapping, form flattening; reuses `ContactRepository`, `SearchRepository`, `PhotoSource`, the 014 result pattern; no library, no new abstraction | Pass |
| II. Android practices | UDF with one `StateFlow`; stateless `SectionEditScreen`; navigation `dialog` destination with `SavedStateHandle`; platform pickers; injected dispatchers | Pass |
| III. Unit tested | Tests for parsing, every `FieldDraft` kind's baseline/changes, `checkDraft`, `errorsByField`, `formParts`, every view model state and event, `saveSection` (JSON, multipart, 200/404/422/offline), `findForField` | Pass |
| IV. No UI tests | None; previews of the editor per state and per input kind, light and dark; hand check (quickstart) | Pass |
| V. Native | Compose and platform pickers only | Pass |
| VI. Multilingual | All texts in `values` and `values-fr`, from Monica's `lang/en.json` / `lang/fr_FR.json` where present | Pass |
| VII. Accessible | Labelled inputs, errors announced and focused, groups, segmented buttons as radios, row names, 48 dp, largest font; `accessibility-reviewer`, Scanner, TalkBack before the PR | Pass |
| VIII. Offline | Editing is a write: pencils inactive on a copy, said in words; nothing queued; a failed save keeps the draft; the saved answer refreshes the copy through `edited()` | Pass |

Post-design re-check: all pass. No Complexity Tracking entry.

## Project Structure

### Documentation (this feature)

```text
specs/016-contact-section-edit/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── monica-api.md     # Story 0 (new attributes) and the calls used
│   └── screen.md         # pencil, route, editor layout, a11y, strings
└── tasks.md              # /speckit-tasks
```

### Source Code

```text
../monica/                                    # Story 0, own branch and PR
├── app/Http/Resources/ContactPagesResource.php   # + offer, reminder_input per field
├── app/Mcp/…                                     # contact pages tool description
├── resources/docs/api/06-contacts.php            # new attributes
└── tests/Feature/Api/ContactPages*Test.php

app/src/main/java/com/monicahq/android/
├── SignedInApp.kt                   # ContactSectionEditDestination as dialog<>; result CONTACT_EDITED
├── network/ApiClient.kt             # + postForm(path, parts: List<FormPart>) multipart with text and files
├── contact/
│   ├── ContactPage.kt               # FieldShown + isRequired, input, offer, reminderInput; FieldInput,
│   │                                #   FieldOffer, OfferedItem, RelationTarget, ReminderInput
│   ├── ContactRepository.kt         # parse the new attributes; + saveSection(vault, contact, section, changes),
│   │                                #   + countries()
│   ├── SectionEdit.kt               # new, pure: SectionDraft, FieldDraft, baseline, changes(), checkDraft,
│   │                                #   errorsByField, formParts, sectionIsEditable
│   ├── SectionEditViewModel.kt      # new
│   ├── SectionEditScreen.kt         # new: route + stateless screen + inputs + dialogs + previews
│   ├── PhotoSource.kt               # read(uri, limit) also gives the file's name; any kind
│   ├── ContactPageScreen.kt         # pencil in each section header
│   ├── ContactScreen.kt             # ContactActions.onEditSection; stale notice line
│   └── …
├── search/SearchRepository.kt       # + findForField(vaultId, text, group)
app/src/main/res/drawable/ic_edit.xml
app/src/main/res/values/strings.xml, values-fr/strings.xml
app/src/test/java/com/monicahq/android/
├── FakeMonica.kt                    # + pages with offers, section save, countries, search by group
├── network/ApiClientTest.kt         # postForm
├── contact/ContactRepositoryTest.kt, SectionEditTest.kt, SectionEditViewModelTest.kt
└── search/SearchRepositoryTest.kt
docs/FEATURES.md
```

**Structure Decision**: single `app` module, `contact` package, following 014 (`ContactEdit.kt` pure +
`ContactEditViewModel` + `ContactEditScreen`) and its navigation result. Countries are read by
`ContactRepository.countries()` (one call, one consumer: no new repository).

## Delivery order

1. **Monica, Story 0**: `offer` and `reminder_input` in the pages answer, MCP, docs, tests; merged
   first (the app degrades without it, FR-015).
2. **Foundation**: parsing the new attributes; `SectionEdit.kt` skeleton; route, pencil, empty editor,
   discard, save of no change.
3. **US1 (P1)**: text, textarea, number, duration, yes/no, select, radio, multiselect with new choices;
   `saveSection` JSON; checks and refusals. A mergeable increment.
4. **US2 (P1)**: labelled email/phone/url, address with countries, date and recurring date with reminder.
5. **US3 (P2)**: repeater rows.
6. **US4 (P3)**: relation search, file and image with multipart.

## Complexity Tracking

No violation to justify.
