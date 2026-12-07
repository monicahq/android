# Implementation Plan: Mark a Contact as a Favourite

**Branch**: `2026-12-07-contact-favorite` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/012-contact-favourite/spec.md`

## Summary

The star on the contact's face, in the header of the contact screen, becomes a toggle shown for every
contact: outlined on a plain disc when the contact is not a favourite, filled amber when they are, as
on the web. A tap sends `PUT /api/v1/vaults/{vault}/contacts/{contact}/favourite` with the opposite
state. The endpoint already exists and answers the contact as it now reads. While it runs, the star
shows a small progress ring and ignores taps. On success, the header shows the instance's answer, the
offline copy of the header is replaced, a snackbar says "Marked as a favourite." or "No longer a
favourite.", and the People list and the vault dashboard reload quietly. On failure, the star keeps
its state and the snackbar gives the reason.

The changes:

- `ApiClient` gains `put`.
- `ContactRepository` gains `setFavourite`, which returns the new `ContactHeader` and keeps it on
  the phone.
- `ContactViewModel` gains `toggleFavourite()`, a `savingFavourite` flag and four `ContactMessage`
  cases.
- A small `ContactChanges` signal tells `PeopleViewModel` and `VaultViewModel` to reload.
- The `Header` composable turns the decorative star into an `IconToggleButton`.

## Technical Context

**Language/Version**: Kotlin (AGP 9 built-in), JDK 21

**Primary Dependencies**: Jetpack Compose + Material 3 from the existing BOM (`IconToggleButton`,
`CircularProgressIndicator`, `SnackbarHost`), Lifecycle ViewModel, kotlinx.coroutines/Flow,
kotlinx.serialization, and OkHttp through `ApiClient`. No new dependency.

**Storage**: no new table. The header part in the existing `contact_parts` offline copy is
replaced with the instance's answer once the change is accepted.

**Testing**: JUnit on the JVM with `kotlinx-coroutines-test`, `FakeMonica` (MockWebServer),
`FakeOfflineCopy` and `TestGraph`. Kover ≥ 80 %. No UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: one `PUT` per tap. Its answer is the whole contact, so the header needs no
second `GET`. The People list and the dashboard then reload once each, only if they are on the back
stack.

**Constraints**:

- Writes reach the instance first: nothing is changed on screen or in the copy before it accepts,
  and nothing is queued offline (Principle VIII, "an action that writes").
- The instance decides what is allowed (research R4).
- 60 requests per minute per user.

**Scale/Scope**: about 8 changed main files, 1 new small file (`ContactChanges.kt`) and 4 strings
in 2 languages.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Status |
|---|---|---|
| Product context | Same control as the web's `_favourite.blade.php`: a star on the portrait, the same labels and confirmations, the same endpoint. Public API only, and the endpoint exists | ✅ |
| I. Simple | No library and no new table. The answer of the `PUT` replaces the header directly (R2). One small signal class shared by two consumers (People and the dashboard, R3). No optimistic state to undo (R1) | ✅ |
| II. Official practices | `ContactViewModel` keeps its one `StateFlow<ContactUiState>` with a new event function. `Header` stays stateless with an `onToggleFavourite` lambda. The repository stays the single source and writes the copy. Strings in resources, no `!!` | ✅ |
| III. Unit tested | `ContactRepositoryTest`: request body, answer parsed, copy replaced on success only, and 404/422/offline. `ContactViewModelTest`: on→off, off→on, saving guard, each failure kind, NotFound, session end. `ApiClientTest`: `PUT` method, renewal once. `PeopleViewModelTest` and `VaultViewModelTest`: reload on a change of their vault only | ✅ |
| IV. Thin UI, no UI tests | The screen draws `isFavourite` and `savingFavourite` and forwards the tap. Every decision is in the view model. Previews: not favourite, favourite, saving, photo, dark, French, 200 % font. Checked by hand with [quickstart.md](quickstart.md) | ✅ |
| V. Native only | Compose and Material 3 | ✅ |
| VI. Multilingual | The web's four sentences with their `fr_FR.json` translations (R5). The contact's name is a format argument | ✅ |
| VII. Accessible | `IconToggleButton` gives a 48 dp target, the toggle role and its on/off state. The name is the fixed "Favourite", the state says on or off, and while saving it is disabled and says "Saving…" (changed after the accessibility review, research R5). The state is shown by shape (outlined or filled) as well as colour. Contrast comes from the theme roles plus the amber pair already used for the badge (R6). Confirmations go to the snackbar, which TalkBack announces. The heading drops ", Favourite". `accessibility-reviewer` and Accessibility Scanner run before the PR | ✅ |
| VIII. Readable offline | The star shows the copy's state when offline and stays tappable. A tap offline fails with the existing "can't reach" words and leaves the copy alone. After success, the copy is replaced with the instance's answer | ✅ |

No violation, so Complexity Tracking stays empty.

**Post-design re-check**: unchanged. The shared changes are:

- `ApiClient.send` takes the HTTP method instead of guessing `POST` from the body;
- `PeopleViewModel` and `VaultViewModel` take one more constructor argument, with a default so
  existing tests keep compiling.

## Project Structure

### Documentation (this feature)

```text
specs/012-contact-favourite/
├── plan.md               # This file
├── research.md           # Phase 0: R1–R7
├── data-model.md         # Phase 1: state, events, messages
├── quickstart.md         # Phase 1: automated and by-hand checks
├── contracts/
│   └── favourite.md      # Request, answers, repository, view model and UI contract
└── tasks.md              # Phase 2 (/speckit-tasks)
```

### Source Code (repository root)

`A` = `app/src/main/java/com/monicahq/android`, `T` = `app/src/test/java/com/monicahq/android`,
`R` = `app/src/main/res`.

```text
A/network/ApiClient.kt          # put(path, jsonBody, parse); send() takes the method
A/contact/ContactChanges.kt     # new: SharedFlow of vault ids whose contacts changed
A/contact/ContactRepository.kt  # setFavourite(vaultId, contactId, favourite): ApiResult<ContactHeader>
A/contact/ContactViewModel.kt   # toggleFavourite(), savingFavourite, ContactMessage.Favourite*
A/contact/ContactScreen.kt      # Header: IconToggleButton star; snackbar texts; previews
A/contact/PeopleViewModel.kt    # collects ContactChanges → reload(pulled = false, withCounts = true)
A/vault/VaultViewModel.kt       # collects ContactChanges → load(pulled = false)
A/MonicaApplication.kt          # one ContactChanges, given to the repository and both view models
R/values/strings.xml, R/values-fr/strings.xml   # contact_favourite (name), _saving, _added, _removed

T/network/ApiClientTest.kt
T/contact/ContactRepositoryTest.kt
T/contact/ContactViewModelTest.kt
T/contact/PeopleViewModelTest.kt
T/vault/VaultViewModelTest.kt
T/FakeMonica.kt                 # PUT …/favourite: records the body, answers 200/404/422
```

**Structure Decision**: the single `app` module, in the existing `contact` package, next to the
header it changes. No new module.

## Complexity Tracking

No violation to justify.
