# Implementation Plan: Contact Template Pages, Every Field Drawn by Type

**Branch**: `2026-12-04-contact-template-pages` | **Date**: 2026-12-04 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/011-contact-template-pages/spec.md`

## Summary

The contact screen's template tabs (built in 009) draw every field as a label over plain text. This
feature draws each field by its type, as the design's Android frame shows. That means links with
action icons, label pills, chips, Yes/No, address with maps, relation rows, file tiles, picture
thumbnails with a full-screen viewer, repeater cards, and heading, help and divider fields. Empty
fields keep "Not recorded".

The pages answer lacks part of the data, so the work has two parts:

1. **Monica** (`../monica`, its own branch and pull request, first). New keys on each field of
   `GET /vaults/{v}/contacts/{c}/pages`: `stores_value`, `help_text`, `choices`, `address_lines`,
   `reminder`, `record`, and the file's `mime_type`, `size` and `content`. Layout fields are now
   listed in place. A new `GET …/contacts/{c}/files/{f}/content` route serves files. The MCP tool's
   description and the API documentation are updated. The MCP tool mirrors the endpoint, so it needs
   no code.
2. **Android**. Parse the new keys into `FieldShown` with defaults (no migration). Widen
   `FieldDisplay` and its pure `fieldDisplay()`, plus a few tested helpers. Fetch pictures in memory
   with a second `AvatarRepository`. Download a tapped file into an erasable cache folder and hand it
   to an app through a new `FileProvider`. Rewrite the field drawing in `ContactPageScreen.kt`.

On an instance without the Monica changes, every field draws as today (FR-003).

## Technical Context

**Language/Version**: Kotlin (AGP 9 built-in), JDK 21 · Monica: PHP 8.4, Laravel

**Primary Dependencies**: Jetpack Compose + Material 3 (`FlowRow` for chips, `Dialog` for the viewer), Lifecycle ViewModel + `SavedStateHandle`, kotlinx.serialization, OkHttp via `ApiClient`, `androidx.core` `FileProvider` (already a dependency through `core-ktx`). **No new library.** · Monica: Laravel, Sanctum, laravel/mcp (existing).

**Storage**: the existing encrypted `contact_parts` row `pages`, as widened JSON (no schema change, R5). Pictures in memory only. Opened files in `cacheDir/opened-files/`, erased with the copy (R8). · Monica: no migration.

**Testing**: JVM unit tests with `FakeMonica` (MockWebServer), `FakeOfflineCopy`, `TestGraph`, `kotlinx-coroutines-test`. Kover ≥ 80 %. No UI tests. · Monica: PHPUnit feature tests per its `rules/testing.md`.

**Target Platform**: Android, minSdk 28, targetSdk 37 · Monica server

**Project Type**: mobile app (single `app` module) + its server API

**Performance Goals**: a template page draws from the copy at once (as in 009). Pictures are fetched only for the page shown, at most 30 kept in memory. The pages answer stays one request, with no query per field on the server (eager loads).

**Constraints**: the app formats no value. 60 requests a minute: one picture request per picture shown, none for files until tapped. Only http and https links are launched. Reading changes nothing on the instance.

**Scale/Scope**: Monica has 1 resource changed, 1 controller and 1 route added, 1 MCP description, 1 docs file and 2 test files. Android has about 6 files changed in `contact/`, plus `ApiClient`, `RoomOfflineCopy`, `MonicaApplication` and the manifest, 1 new class, 1 xml, about 15 strings in 2 languages, and 4 test files changed plus 1 new.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Status |
|---|---|---|
| Product context | Reads the web's `x-field-value` for how each type reads (badge, chips, Yes/No, thumbnail, relation link, alarm mark). The missing data is added to the Monica API **first** (contract §1–2), with MCP and docs, and never parsed from wording (R1). Same words as the web | ✅ |
| I. Simple | No library: Coil rejected for pictures (R7), DownloadManager rejected for files (R8). One sealed `FieldDisplay` and one pure function, no renderer per type class. `AvatarRepository` gains a parameter instead of a copy. No DB migration (R5). Monica: the new controller copies the group content one | ✅ |
| II. Official practices | `ContactViewModel` keeps one `StateFlow<ContactUiState>`, with new events as functions and the opened picture in `SavedStateHandle`. Stateless composables. Intents are launched from the screen with a one-shot state for files. `FileProvider` follows platform guidance. Dispatchers injected in `ContactFiles`. No `!!` | ✅ |
| III. Unit tested | `ContactPageRulesTest` covers every `FieldDisplay` branch and fallback, `linkUri` (schemes, encoding, refusal), `mapUri`, `fileExtension`, `rowCard`, `contactToOpen` and `picturesOf`. `ContactRepositoryTest` covers parsing each new key, the hidden field and a 009 copy decoding. `ContactViewModelTest` covers picture fetch, open, close and restore, and file saved, offline, failed and no app. `ContactFilesTest` and `AvatarRepositoryTest` cover their classes. Monica feature tests per contract | ✅ |
| IV. Thin UI, no UI tests | The screen switches on `FieldDisplay` only. Previews in light, dark and French cover a page holding every type, an old instance's page (plain text), the full-screen picture, offline placeholders and the largest font. Checked by hand with [quickstart.md](quickstart.md) | ✅ |
| V. Native only | Compose, platform intents and `FileProvider`. No WebView: files open in the phone's own apps | ✅ |
| VI. Multilingual | "Yes", "No" and "Not recorded" come from the web's `fr_FR.json`. New accessibility and message strings exist in English and French (R10). The reminder sentence comes from the instance. Sizes use `Formatter.formatShortFileSize` | ✅ |
| VII. Accessible | Each field is merged into one item (name, pill, value, reminder), except where a part acts on its own. Links, relations, files and thumbnails are buttons with action labels. Heading fields are headings. The bell has a label and icons are decorative. Targets are ≥ 48 dp (36 dp icons inside 48 dp rows). The pill shortens with an ellipsis but is read whole. Chips wrap, and repeater columns become one at large font. The viewer is closable by button and back. `accessibility-reviewer` and Scanner run before the PR | ✅ |
| VIII. Readable offline | Values come from the copy as in 009. Pictures are memory only and opened files are cached under the copy's erasure (`RoomOfflineCopy.erase()`, session end and 30 days), so erasure stays in one place. Offline, a picture shows a placeholder and a file says "Not available offline". No exception used | ✅ |

No violation, so Complexity Tracking stays empty.

**Post-design re-check**: unchanged. Shared things touched:

- `AvatarRepository` gains `maxEntries` (default unchanged);
- `ApiClient` gains `getBytes`;
- `RoomOfflineCopy.erase()` also erases `ContactFiles`;
- the manifest gains a non-exported `FileProvider`.

The Monica pages answer gains keys and now lists layout fields. The 009 app version would draw those
as "Not recorded" fields, so the Android release reads `stores_value` in the same change (R2,
compatibility note).

## Project Structure

### Documentation (this feature)

```text
specs/011-contact-template-pages/
├── plan.md               # This file
├── research.md           # Phase 0: R1–R10
├── data-model.md         # Phase 1: server sources, app types, pure functions, state
├── quickstart.md         # Phase 1: automated and by-hand checks, both repositories
├── contracts/
│   ├── monica-api.md     # pages answer additions, content route, MCP, docs
│   └── android.md        # requests, intents, FileProvider, navigation, copy
└── tasks.md              # Phase 2 (/speckit-tasks)
```

### Source Code

**Monica** (`../monica`):

```text
app/Http/Resources/ContactPagesResource.php            # new keys, layout fields, eager loads
app/Http/Controllers/Api/ContactFileContentController.php   # new
routes/api.php                                         # contacts.files.content.show
app/Mcp/Tools/GetContactPages.php                      # description only
resources/docs/api/06-contacts.php                     # attributes, example, new endpoint entry
tests/Feature/Controllers/Api/ContactPagesControllerTest.php        # additions
tests/Feature/Controllers/Api/ContactFileContentControllerTest.php  # new
```

**Android**: `A` = `app/src/main/java/com/monicahq/android`, `T` = `app/src/test/java/com/monicahq/android`, `R` = `app/src/main/res`.

```text
A/contact/ContactPage.kt          # FieldShown widened, LinkedRecord, RecordKind, FieldFile
A/contact/ContactPageRules.kt     # FieldDisplay widened, fieldDisplay, linkUri, mapUri, fileExtension, rowCard, contactToOpen, picturesOf
A/contact/ContactRepository.kt    # FieldObject/FileObject/RecordObject parse the new keys
A/contact/ContactViewModel.kt     # pictures, openedPicture, openingFile, fileToOpen, events
A/contact/ContactPageScreen.kt    # one composable per FieldDisplay, picture viewer, previews
A/contact/ContactScreen.kt        # launches link/file intents, viewer dialog wiring
A/contact/ContactFiles.kt         # new: download to cache, erase
A/contact/AvatarRepository.kt     # maxEntries parameter
A/network/ApiClient.kt            # getBytes(url)
A/offline/RoomOfflineCopy.kt      # erase() also erases ContactFiles
A/MonicaApplication.kt            # pictures repository, contactFiles
app/src/main/AndroidManifest.xml  # FileProvider
R/xml/file_paths.xml              # new
R/values/strings.xml, R/values-fr/strings.xml

T/contact/ContactPageRulesTest.kt, ContactRepositoryTest.kt, ContactViewModelTest.kt, AvatarRepositoryTest.kt
T/contact/ContactFilesTest.kt     # new
T/FakeMonica.kt                   # pages answer with every type, content route
T/TestGraph.kt                    # pictures, contactFiles
```

**Structure Decision**: Android stays in the `contact` package, beside the code built in 009. It
reuses `FaceCircle`/`faceColour` for relation faces, `PhotoFetcher` for pictures, and `actionUri`'s
encoding for links. Monica follows its `api-writer` layout: one controller per extra action, with
routes and tests beside their neighbours.

## Order of work

1. Monica: pages answer additions → content route → MCP description → docs → tests → Monica PR.
2. Android P1 (stories 1–2): parsing, `fieldDisplay`, text/paragraph/Yes-No/chips/reminder, links,
   pills, address. Usable against an updated instance, and still correct against an old one.
3. Android P2 (stories 3–4): relations, pictures and viewer, files and `FileProvider`.
4. Android P3 (story 5): repeater cards and layout fields.

## Documentation to update

- `docs/FEATURES.md` (feature-documentator skill): fields drawn by type, opening files and
  photos, calling and directions from a field.
- `docs/architecture.md`: `opened-files/` under the offline copy's erasure, and the `FileProvider`.
- Monica: its features list and changelog as its definition of done asks.

## Complexity Tracking

No violation.
