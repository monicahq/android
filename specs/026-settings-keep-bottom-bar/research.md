# Research: Keep the bottom menu in the settings screens

## R1. How a settings screen learns its vault

**Decision**: an optional `vaultId: String? = null` on `ProfileDestination`, `PreferencesDestination`,
`LogsDestination` and `EmailsSentDestination` (objects become data classes). It is read from the
top back stack entry when a settings menu entry is picked, and passed on from Logs to Emails sent.

**Rationale**: the vault is already in the route of every vault screen (`VaultDestination.id`,
`PeopleDestination`, `ContactDestination`, `KnowledgeDestination`, `NoteDestination`,
`SearchDestination`, `ContactEdit`, `ContactTimeline`), and the settings screens sit on the same
back stack, so "the vault the person came from" is simply the vault of the entry underneath.
Nothing to store, nothing stale after sign-out.

**Alternatives**: a "current vault" kept in `AccountViewModel` (state to keep in sync with the stack,
more code); the last vault opened, persisted (survives sessions, wrong after sign-out, offline rules).

## R2. What a tab tap does from a settings screen

**Decision**: reuse `showVault(vaultId)` and `showPlace(vaultId, place)`: they go back to the vault's
dashboard (popping the settings screen) and, for People or Knowledge, open it above it.

**Rationale**: identical result to the same tap from any vault screen; Back from People leads to the
dashboard as everywhere; no settings screen left behind the vault.

**Alternatives**: push the place above the settings screen (Back would return to Preferences from
People, unlike every other bar).

## R3. No current tab

**Decision**: `VaultNavigationBar(current: VaultTab?)`; `null` selects nothing. The settings screens
are not a place of the bar.

**Rationale**: spec FR-004. Callers in vault screens keep passing a tab.

## R4. Where the bar goes

**Decision**: a `bottomBar: @Composable () -> Unit = {}` parameter on each stateless settings screen,
passed to its `Scaffold`. The nav host provides it (`SettingsBottomBar(vaultId, navController)`), empty
when `vaultId` is null.

**Rationale**: the Scaffold inset handling keeps the content above the bar at any text size (FR-006) and
leaves no gap when empty (FR-005). Screens stay stateless and previewable.

## R5. Opened with no vault

**Decision**: the settings menu is reachable from the vault list, which has no vault: `vaultId` is
null and the bar is absent (spec edge case).
