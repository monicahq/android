# Research: Mark a Contact as a Favourite

Each entry: Decision, Rationale, Alternatives considered. No open question is left from the
Technical Context.

## R1. When the star changes: after the instance accepts

- **Decision**: the star keeps its state while the request runs, shows a small progress ring inside
  its disc, and ignores further taps. It changes only to the state the instance answers.
- **Rationale**: the request is one short `PUT`. The spec's Assumptions chose this, and Principle
  VIII says writes reach the instance first. Nothing needs undoing on failure, so the view model has
  one less state to test, and the star never claims a favourite the instance does not know about.
- **Alternatives considered**: an optimistic switch, rolled back on failure. It feels faster, but it
  flickers on every failure offline, which is a common case on the contact page's offline copy, and
  it needs a "previous state" to restore. Rejected for now. `/speckit-clarify` can bring it back.

## R2. What the success answer feeds: the header, directly

- **Decision**: `ContactRepository.setFavourite` parses the answer, the contact object that `GET
  /contacts/{id}` also gives, with the existing `ContactDocument → toHeader` mapping. It replaces the
  `Contact` part in the offline copy and returns the `ContactHeader`. The view model puts it in
  `HeaderState.Loaded`, with `staleSince` cleared because it is a fresh answer.
- **Rationale**: no second request, and it uses one mapping for the read and the write. The answer
  also brings any other change made elsewhere, such as a new name, so the header is fully up to date.
- **Alternatives considered**: flipping `isFavourite` locally and calling `retry(Contact)`. That is
  an extra `GET`, and the screen would briefly show a state the instance has not confirmed. Rejected.

## R3. Bringing People and the dashboard up to date: a shared `ContactChanges` signal

- **Decision**: a new `ContactChanges` class holds a `MutableSharedFlow<String>` of vault ids (no
  replay, small buffer, `tryEmit`). `MonicaApplication` creates one. `ContactRepository` emits the
  vault id after an accepted favourite change. `PeopleViewModel` and `VaultViewModel` collect it in
  `init` and, for their own vault, run their existing quiet reload: `reload(pulled = false,
  withCounts = true)` and `load(pulled = false)`. The constructor parameter has a default (a new
  `ContactChanges()`), so existing tests and previews compile unchanged.
- **Rationale**: both screens stay alive on the back stack under the contact screen. Without a
  signal, going back shows the old Favourites group and dashboard card until a pull-to-refresh. The
  signal has two real consumers, so it is allowed by Principle I. It is also the hook later write
  features need (renaming, archiving) without new plumbing.
- **Alternatives considered**:
  - Reloading on every resume (`LifecycleResumeEffect`, as `VaultsScreen` does). It reloads after
    every visit to a contact, even when nothing changed, and resets the People list's pages each
    time. Rejected.
  - Patching the People rows locally. That would mean recomputing the Favourites and Everybody else
    groups and their counts in the app, a server rule the app must not copy. Rejected.
  - Observing the offline copy. The People list copy is not the contact header copy, so it would need
    a join. Rejected.

## R4. Failures and their words

| Answer | Header | Message (snackbar) |
|---|---|---|
| 200 | the instance's answer | "Marked as a favourite." or "No longer a favourite.", from the answer's state |
| `Failed(error)`: offline, timeout, unreachable, 5xx, 403 | unchanged | `stringResource(error.message)`, the existing words every screen uses |
| `Invalid(message)` (422) | unchanged | the instance's `message`, as it wrote it |
| `NotFound` (404) | `HeaderState.NotFound`, and the copy removed as `part()` does | none (the screen already says the contact is gone) |
| `SessionEnded` / `Discarded` | unchanged | none: the app leaves the signed-in screens |

- **Decision**: as in the table. The new messages are `ContactMessage.FavouriteAdded`,
  `FavouriteRemoved`, `FavouriteFailed(error: AuthError)` and `FavouriteRefused(message: String)`.
- **Rationale**: these are the same outcomes, and the same words, as the reminder sheet and the
  rest of the screen. The API documents no refusal for this endpoint today, but 422 is handled in
  case a later server version adds one (for example on an archived contact), as the spec's edge
  cases ask.

## R5. Wording

| Key | English (web `lang/en.json`) | French (web `lang/fr_FR.json`) |
|---|---|---|
| `contact_favourite` (kept) | Favourite | Favori |
| `contact_favourite_saving` | Saving… | Enregistrement… |
| `contact_favourite_added` | Marked as a favourite. | Cette personne est dans vos favoris. |
| `contact_favourite_removed` | No longer a favourite. | Cette personne n’est plus dans vos favoris. |

`contact_favourite` moves from the heading to the toggle's name. The web's "Add/Remove :name
to/from favourites" were planned first and dropped after the accessibility review: an action name
that flips with the state, on a toggle that also reports on/off, reads as "Remove Chandler from
favourites, on". `StringResourcesParityTest` checks both languages.

## R6. The control: `IconToggleButton` on the face's corner

- **Decision**: in `Header`, the face keeps `clearAndSetSemantics {}` (it is decorative), and the
  star moves out of it. A 118 dp `Box` centres the face and holds, aligned `BottomEnd` without an
  offset, an `IconToggleButton` (48 dp target by default), so the whole target sits inside its
  parent (an offset would leave part of it outside the accessibility bounds). The button draws a 30 dp disc, the badge's current
  size:
  - not a favourite: the disc on `background` with an `outlineVariant` border, and `ic_star_outline`
    tinted `onSurfaceVariant`;
  - a favourite: the disc on the amber `initial` colour with a `background` border, and `ic_star`
    tinted `background` (the web's `bg-warning text-canvas`);
  - while saving: a 16 dp `CircularProgressIndicator` in place of the star. The button is disabled
    and its `stateDescription` says "Saving…"; the view model ignores taps as well.

  `contentDescription` on the icon is the fixed name "Favourite". `IconToggleButton` gives the toggle
  role and its on/off state. The snackbar says the outcome.
- **Rationale**: it is a standard Material component with the right semantics, and gives 48 dp
  without growing the visible disc. The outlined and filled shapes carry the state without relying
  on colour. Both pairs use theme roles and the amber pair already checked for the badge. The
  previews check them in dark mode, and the reviewer checks contrast ≥ 3:1.
- **Alternatives considered**: `Modifier.toggleable` on a plain `Box`. It is the same semantics with
  more code. Rejected. A `FilledIconToggleButton` is too heavy on a face. Rejected. The amber ring
  around the portrait (web) is left out: the filled star is enough, and the ring would need its own
  contrast check.

## R7. `PUT` in `ApiClient`

- **Decision**: add `internal suspend fun <T> put(path, jsonBody, parse)`, the same as `post`.
  `request()` and `send()` take a `method: String`, and `send` uses `request.method(method, body)`.
  A `PUT` is retried once after a token renewal, like `POST`. The refused attempt never reached the
  instance's logic, and setting a favourite twice changes nothing anyway (the endpoint is
  idempotent).
- **Rationale**: it is the smallest change to the one place requests are built. `get`, `post`,
  `getImage` and `getBytes` keep their behaviour.
- **Alternatives considered**: a separate `sendPut`. That duplicates the renewal logic. Rejected.
