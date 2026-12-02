# Data Model: Vault Dashboard

## Domain (`vault/`)

```text
SectionKind            Timeline | Attention | Favourites | Recent   (the order on screen)

SectionContent         sealed, @Serializable; every kind holds
  total: Int             the instance's count (Recent: rows kept, ≤ 5)
  rows: List<…>          at most what the screen needs (3), in the instance's order

TimelineSection : SectionContent    rows: List<TimelineEntry>
TimelineEntry
  id: String             life event UUID
  name: String           its title, or its type's name (the API's `name`)
  participants: List<String>   names, in the instance's order
  happenedOn: LocalDate  (`happened_on`)
  precision: DatePrecision     Day | Month | Year | Decade | Unknown (`date_precision`; unknown value → Unknown)

AttentionSection : SectionContent   rows: List<AttentionDate>
AttentionDate
  id: String?            occurrence UUID; null for a date not generated yet
  name: String           what the reminder says
  subject: Subject?      null once the record is gone → "A deleted contact"
  date: LocalDate
  category: Overdue | Today | Upcoming   (the instance's; unknown value → Upcoming)
Subject
  type: Contact | Group | Entity (unknown value → Entity)
  id: String
  name: String

FavouritesSection : SectionContent  rows: List<PersonRow>
RecentSection : SectionContent      rows: List<PersonRow>   (viewedAt always set)
PersonRow
  id: String             contact UUID
  name: String
  avatarUrl: String?     /api/v1/vaults/{v}/contacts/{id}/avatar when `avatar` is not null;
                         always null in the offline copy
  viewedAt: Long?        `last_consulted_at`, in milliseconds (Recent only)
```

Validation rules:
- A section never holds more than 3 rows. `total` is never below the number of rows. A total below
  the rows answered is raised to that number.
- Recent keeps only contacts with `last_consulted_at`, up to 5. `total` is that number and its rows
  are the first 3.
- A row the API answers without a required field (id, name, date) is left out rather than failing the
  section. A section answer that cannot be parsed counts as a server error.

## UI state (`vault/VaultViewModel.kt`)

```text
VaultUiState
  vault: VaultState           Loading | Loaded(Vault) | NotFound | Failed(AuthError)   (as today)
  sections: Map<SectionKind, SectionState>
  staleSince: Long?           oldest copy on screen (vault or section) when the instance could not be reached
  folded: Set<SectionKind>    empty at first
  switcherOpen: Boolean
  vaults: List<Vault>         for the switcher; empty until opened
  refreshing: Boolean
  refreshError: AuthError?    a failed pull to refresh, said once
  avatars: Map<String, Avatar>

SectionState
  Loading
  Loaded(content: SectionContent, fromCopy: Boolean)
  Failed(error: AuthError)    no copy to show; Try again in the card
  Unavailable                 Recent on an instance without `sort=last-viewed`: the card is left out
```

State transitions per section: `Loading → Loaded(copy, fromCopy=true)` when a copy exists, then
`→ Loaded(answer, false)` on success, `→ Loaded(copy, true)` (keeps the copy and sets `staleSince`) on
failure with a copy, `→ Failed` on failure without one, and `→ Unavailable` on a 422 for Recent.
Refresh and Try again go back through the same steps, and the content on screen stays while they run.

## Offline copy (Room version 3)

New table `vault_sections`, created by `AutoMigration(from = 2, to = 3)`. The schema is exported to
`app/schemas/…/3.json`.

| Column | Type | Note |
|---|---|---|
| `local_id` | TEXT PK | `"{vaultId}:{kind}"` |
| `server_id` | TEXT, unique index | same as `local_id` (the section has no instance id) |
| `sync_state` | TEXT, default `synced` | always synced (read only) |
| `server_updated_at` | INTEGER NULL | null (the endpoints give no version) |
| `synced_at` | INTEGER | when the instance answered this section |
| `vault_id` | TEXT, index | to delete a vault's sections |
| `kind` | TEXT | `timeline`, `attention`, `favourites`, `recent` |
| `content` | TEXT | `SectionContent` as JSON, every `avatarUrl` null |

`OfflineCopy.sections: SectionCopy`

```text
one(vaultId, kind): Cached<SectionContent>?            null when never received or unreadable
replace(owner, vaultId, content, now)                 planOne; dropped if owner is no longer current
```

Rules:
- `VaultCopy.remove(owner, id)` also deletes the vault's sections.
- `VaultCopy.replaceAll` also deletes the sections of vaults that are no longer in the answer.
- Erasure (session end, 30 days, clock set back) needs no new code: the database and its key go.
- Content that cannot be read back (an older format) is treated as no copy.
