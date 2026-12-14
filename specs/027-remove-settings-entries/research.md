# Research: Remove settings menu entries

## R1. Remove the group `Account` or keep it empty

- **Decision**: remove the `Account` group with Billing.
- **Rationale**: `settingsMenu()` returns every group, even empty, and the drawer draws a heading
  for each; an empty "Account" heading would break FR-004 and be announced by TalkBack.
- **Alternatives**: filter out empty groups in `settingsMenu()`. Rejected: code for a case that
  never happens once the group is gone (Simple).

## R2. Unused resources

- **Decision**: delete `settings_notifications`, `settings_export_import`, `settings_billing`,
  `settings_group_account` in both languages, and `drawable/ic_coin.xml`.
- **Rationale**: grep shows no other use. `ic_reminder` and `ic_file` are used by other screens
  and stay. Lint's unused-resources check would otherwise flag them.
- **Alternatives**: keep for later. Rejected: they can be added back with the feature.

## R3. Anything stored or navigated by these entries

- **Decision**: nothing to migrate. The entries were `built = false`, with no route, screen or
  saved state.
