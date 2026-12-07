# Contract: Dashboard → Contact Navigation

## Instance API

Unchanged. Opening the contact screen reads
`GET /api/v1/vaults/{vault}/contacts/{contact}` as from People (`specs/009-contact-page/contracts`);
the instance records the visit that Recently viewed lists.

## Screen interface

```kotlin
@Composable
fun VaultRoute(
    vaultId: String,
    accountInitials: String?,
    onAccountClick: () -> Unit,
    onOpenVault: (String) -> Unit,
    onAllVaults: () -> Unit,
    onPeople: () -> Unit,
    onSearch: () -> Unit,
    onContact: (contactId: String) -> Unit,   // new
    onBack: () -> Unit,
    viewModel: VaultViewModel = …,
)

data class VaultActions(
    …,
    val onContact: (String) -> Unit = {},      // new: a Favourite people or Recently viewed row
)
```

## Navigation (`SignedInApp`)

| From | Event | To | Back |
|---|---|---|---|
| `VaultDestination(id)` | `onContact(contactId)` | `ContactDestination(id, contactId)`, only while the dashboard entry is on top (`ifOnTop`) | the same dashboard entry, state kept |

## Row semantics

| Row | Tappable | Role | Read as |
|---|---|---|---|
| Favourite people | yes | Button | "Phoebe Buffay" |
| Recently viewed | yes | Button | "Chandler Bing, Yesterday" |
| Timeline, Needs your attention | no | none | unchanged |
