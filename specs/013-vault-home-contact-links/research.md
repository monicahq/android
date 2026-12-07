# Research: Open a Contact from the Vault Dashboard

## R1. Where the tap goes, and how back works

- **Decision**: `VaultRoute` gets an `onContact: (String) -> Unit`; `SignedInApp` wires it to
  `navController.navigate(ContactDestination(vaultId, contactId))` inside `entry.ifOnTop { }`, exactly
  as People's `onContact`. Back pops to the dashboard entry.
- **Rationale**: same destination and same guard as People and Search, so every state of the contact
  screen (loading, error, not found, offline copy, no copy) comes for free (FR-006). The dashboard's
  `VaultViewModel` stays in its back stack entry, so folded cards survive (FR-005); the `LazyColumn`'s
  default list state is saveable, so the scroll position does too.
- **Alternatives considered**: routing the tap through `VaultViewModel` (an event plus a navigation
  state). Rejected: nothing to decide, and People does not do it either (Principle I).

## R2. Double taps

- **Decision**: rely on `ifOnTop`, which acts only while the dashboard entry is `RESUMED`.
- **Rationale**: the first tap navigates and the entry leaves `RESUMED` before a second tap can act;
  this is the guard every other navigation of the app uses (FR-007).

## R3. Row semantics and wording

- **Decision**: the private `Row` composable of `VaultScreen.kt` gains `onClick: (() -> Unit)? = null`.
  When given, the row adds `clickable(role = Role.Button, onClick = …)` before its padding (ripple over
  the whole row) and keeps `semantics(mergeDescendants = true)`. The leading face stays cleared. Only
  `PersonRowView` passes it; Timeline and Needs your attention rows keep none (FR-008).
- **Rationale**: the merged label is the row's visible text: the name, then for Recently viewed when it
  was viewed ("Chandler Bing, Yesterday") (FR-004), with no new string. People's rows are read the same
  way, without an extra hint. `clickable` makes the row focusable for keyboard and Switch Access. The
  row is full width and at least 56 dp high, above the 48 dp minimum (FR-003).
- **Alternatives considered**: an `onClickLabel` such as "Open Phoebe Buffay’s page". Rejected: People
  does not use one and TalkBack already says "double tap to activate"; it would add strings for no
  gain. `clearAndSetSemantics` with a built label, as People: not needed, the merged texts are already
  what should be read.

## R4. Tests

- **Decision**: no new unit test. The work adds no logic: the contact id comes from `PersonRow.id`,
  already produced from the API and from the copy and asserted in `VaultDashboardRepositoryTest`; the
  tap only forwards that id. Verification is previews, `accessibility-reviewer`, Accessibility Scanner
  and TalkBack by hand (quickstart).
- **Rationale**: Principle III asks tests for ViewModels, repositories and non-UI logic; none changes.
  Principle IV forbids UI tests. Kover coverage is not affected.

## R5. Recently viewed after opening a contact from the app

- **Finding**: the API's contact read (`Api\ContactController@show`) dispatches `RecordContactVisit` on
  the `low` queue, as the web does. The dashboard is not refreshed on return (spec assumption): the
  visit shows at the next refresh, once the instance's queue has run.
