# Data Model: Vault Card Details

## Vault (extended, `vault/Vault.kt`)

| Field | Type | New | Source | Notes |
|---|---|---|---|---|
| `id`, `name`, `description`, `colour`, `isDefault`, `contactCount`, `serverUpdatedAt` | | no | unchanged | |
| `lastVisitedAt` | `Long?` | yes | `last_visited_at` × 1000 | Milliseconds; null when never opened or not said |
| `faces` | `List<Face>?` | yes | `faces` | 0 to 4, in the instance's order; **null = older instance**, which draws today's card |
| `upcomingReminderCount` | `Int?` | yes | `upcoming_reminder_count` | Null = not said: footer left out |

Derived on screen, never stored:

- `moreFaces = contactCount - 4` when positive ("and N more").
- The opened line, from `lastVisitedAt` and now.

## Face (new, `vault/Vault.kt`)

| Field | Type | Source | Notes |
|---|---|---|---|
| `id` | `String` | `faces[].id` | The contact's UUID |
| `name` | `String` | `faces[].name` | Displayed name; initials come from it (`personInitials`) |
| `avatarUrl` | `String?` | `faces[].avatar_url` | Absolute API address; **not kept in the offline copy** |

## Avatar (new, `contact/AvatarRepository.kt`)

The bytes of one photo, as the instance served them (WebP, 96 px). Held in memory only.

| Field | Type | Notes |
|---|---|---|
| `bytes` | `ByteArray` | Equality by content, so a refetched identical photo does not recompose |

Memory cache entry: address → (`Avatar`, fetched at). Valid one hour; at most 200 entries (oldest
dropped); cleared when the owner (instance, user) changes. A `NotFound` or a failure is not cached:
the face shows initials and the next list shown tries again.

## VaultsUiState (extended)

| Field | Type | Notes |
|---|---|---|
| `avatars` | `Map<String, Avatar>` | Keyed by `Face.avatarUrl`; filled as photos arrive; a face absent from it shows initials |

## Offline copy: `vaults` table, version 1 → 2

| Column | Type | Null | Notes |
|---|---|---|---|
| `last_visited_at` | INTEGER | yes | Milliseconds |
| `upcoming_reminder_count` | INTEGER | yes | |
| `faces` | TEXT | yes | JSON `[{"id": "…", "name": "…"}]`, no address |

- `AutoMigration(1 → 2)`, additive only; schema `app/schemas/.../2.json` exported and committed.
- Rows written before the upgrade read back with the three columns null: today's card until the next
  answer.
- Read back, faces have `avatarUrl = null`, so no photo is requested from the copy.
- Erasure: unchanged; the whole database goes (offline contract, guarantee 6).
