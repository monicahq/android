# Data Model: Open a Contact from the Vault Dashboard

No new or changed type, field, stored data or state.

| Existing type | Used for | Change |
|---|---|---|
| `PersonRow` (`vault/VaultDashboardSection.kt`) | `id` is the contact to open, in the dashboard's vault | none |
| `ContactDestination(vaultId, contactId)` (navigation) | the contact screen | none |
| `VaultActions` (`vault/VaultScreen.kt`) | events the dashboard forwards | adds `onContact: (String) -> Unit = {}`, the contact id |

`VaultUiState` is unchanged: what a tap does depends on nothing the view model holds.
