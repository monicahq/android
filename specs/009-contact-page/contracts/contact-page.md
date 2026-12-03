# Contract: Contact Page

What the app reads from the instance for one contact, what it keeps, and what the screen promises.
Every request goes through `ApiClient.get` with the session's client, taken at each call (architecture).

## Requests (all `GET`, JSON:API style `data` / `meta`)

| # | Path | Query | Used fields |
|---|---|---|---|
| 1 | `/api/v1/vaults/{vault}/contacts/{contact}` | — | `id`, `attributes.name`, `initials`, `avatar_colour`, `avatar`, `is_favourite`, `is_archived`, `is_partial`, `is_me`, `age`, `template_name`, `last_interaction_at` |
| 2 | `/api/v1/vaults/{vault}/contacts/{contact}/pages` | — | `attributes.pages[].{id,key,label,sections[].{id,title,fields[]}}`; field `{id,label,type,is_hidden,value,input.value,file.name,rows[].{id,fields[]}}` |
| 3 | `/api/v1/vaults/{vault}/contacts/{contact}/reminder-occurrences` | `per_page=100` | `data[].id`, `attributes.{reminder,name,date,category,answer,cancelled_reason}`, `links.answer` |
| 4 | `/api/v1/vaults/{vault}/contacts/{contact}/reminders` | `per_page=100` | `data[].id`, `attributes.{cadence,interval}` |
| 5 | `/api/v1/vaults/{vault}/contacts/{contact}/relationships` | `per_page=100&page=n` until `meta.total` reached | `data[].id`, `attributes.{relationship_type.{id,name},status,contact_a,contact_b}` with `{id,name,is_partial,role}` |
| 6 | `/api/v1/relationship-types` | `per_page=100&page=n` | `data[].id`, `attributes.system_behavior` |
| 7 | `/api/v1/vaults/{vault}/contacts/{contact}/groups` | — | `data[].id`, `attributes.{group.name,role,joined_on,left_on,is_current}` |
| 8 | `/api/v1/vaults/{vault}/life-events` | `contact={contact}&slice=past&per_page=5` | `data[].id`, `attributes.{name,happened_on,date_precision,location,narrative,participants[].{id,name}}`, `meta.total` |

Parts: 1 → Contact, 2 → Pages, 3+4 → Reminders, 5+6 → Relationships, 7 → Groups, 8 → Timeline.
A part made of two requests succeeds only if both do.

## Answers

| Answer | Contact part | Other parts |
|---|---|---|
| 200 | `Loaded`, copy replaced | `Loaded`, copy replaced |
| 404 | screen `NotFound`; the contact's kept parts removed | ignored once the contact is not found; Groups → `Unavailable` (groups switched off) |
| offline / 5xx / 429 / timeout | copy shown with `staleSince`, or `Failed` | the same, per part |
| session ended | the app goes back to the welcome screen (existing) | — |

Reading never writes the account log nor counts as a consultation (API docs), so opening a contact
changes nothing on the instance (FR-017).

## Offline copy

`OfflineCopy.contacts: ContactCopy`:

```kotlin
interface ContactCopy {
    suspend fun one(vaultId: String, contactId: String, part: ContactPart): Cached<ContactPartContent>?
    suspend fun replace(owner: Owner, vaultId: String, contactId: String, content: ContactPartContent, now: Long)
    suspend fun remove(owner: Owner, vaultId: String, contactId: String)
}
```

- A write names the owner captured before the call and is dropped if that owner is no longer current
  (as for every other table).
- An unreadable row reads as null (shown as never received).
- Rows leave with their vault (vault removed or no longer listed), with their contact (404), and with
  everything else at session end or after 30 days without contact.

## Navigation

```kotlin
@Serializable data class ContactDestination(val vaultId: String, val contactId: String)
```

Opened from: People rows, Search results (the result's `vaultId`), family and relationship rows of a
contact of the vault. Back pops. The bottom bar shows People as current.

## Device intents (quick actions)

| Action | Intent | Needs |
|---|---|---|
| Call | `ACTION_DIAL`, `tel:{phone}` | a phone; no permission (nothing is dialled) |
| Message | `ACTION_SENDTO`, `smsto:{phone}` | a phone |
| Email | `ACTION_SENDTO`, `mailto:{email}` | an email |

`ActivityNotFoundException` → `viewModel.noAppFor(action)` → a one-time message.
