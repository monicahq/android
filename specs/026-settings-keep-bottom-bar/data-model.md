# Data Model: Keep the bottom menu in the settings screens

No stored data and no API change.

- **Settings route** (`ProfileDestination`, `PreferencesDestination`, `LogsDestination`,
  `EmailsSentDestination`): gains `vaultId: String?` (null: opened with no vault; no bar).
- **`vaultIdOf(route)`**: the vault a route belongs to: the `id` of a vault route, the `vaultId` of
  the people, search, contact, contact edit, contact timeline, knowledge, note and settings routes;
  null for the vault list, new vault, and anything else.
- **`VaultTab?`**: `null` means no place is the current one.
