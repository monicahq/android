# Data Model: Contact Page

Types live in `contact/ContactPage.kt` (data), `contact/ContactPageRules.kt` (pure functions),
`contact/ContactViewModel.kt` (UI state). Everything stored in the copy is `@Serializable` and holds
no photo address.

## Parts

```kotlin
enum class ContactPart(val stored: String) { Contact("contact"), Pages("pages"), Reminders("reminders"),
    Relationships("relationships"), Groups("groups"), Timeline("timeline") }

@Serializable sealed interface ContactPartContent { val part: ContactPart; fun withoutPhotos(): ContactPartContent }
```

Each class below is one `ContactPartContent`. The copy keeps it whole, as one JSON row (research R6).

### ContactHeader (`Contact`)

| Field | From | Notes |
|---|---|---|
| `id`, `vaultId` | `data.id`, path | |
| `name` | `name` | top bar and heading |
| `initials`, `colour` | `initials`, `faceColour(avatar_colour)` | face without a photo |
| `avatarUrl` | `avatar` ≠ null → `{instance}/api/v1/vaults/{v}/contacts/{c}/avatar` | null in the copy |
| `isFavourite`, `isArchived`, `isPartial`, `isMe` | same names | star and badges |
| `age` | `age` | null when unknown or sensitive |
| `templateName` | `template_name` | header line, Template fact |
| `lastInTouchAt` | `last_interaction_at` × 1000 | null → "never" |

### ContactPages (`Pages`)

```
ContactPages(pages: List<TemplatePage>)
TemplatePage(id: String, key: String, label: String, sections: List<PageSection>)
PageSection(id: String, title: String, fields: List<FieldShown>)
FieldShown(
    id: String, label: String,
    type: String,            // the instance's raw type: text, phone, email, address, repeater, … or one unknown
    value: String?,          // the instance's text, shown as is; null when empty or hidden
    reach: String?,          // input.value for phone and email only (quick actions); null otherwise
    isHidden: Boolean,       // sensitive and the key may not read it
    fileName: String?,       // file, image, avatar
    rows: List<FieldRow>?,   // repeating fields only
)
FieldRow(id: String, fields: List<FieldShown>)
```

The order is the instance's everywhere. A page, section or field the JSON lacks an id or a label for is
left out rather than failing the part (as on the dashboard).

### ContactReminders (`Reminders`)

```
ContactReminders(dates: List<ReminderDate>)
ReminderDate(id: String, name: String, date: String /* yyyy-MM-dd */, category: AttentionCategory,
             cadence: Cadence?, canAnswer: Boolean)
Cadence(kind: CadenceKind /* Once, Weekly, Monthly, Yearly */, interval: Int)
```

Only unanswered, uncancelled dates in overdue, today or upcoming are kept (research R2).
`AttentionCategory` is reused from `vault`.

### ContactRelationships (`Relationships`)

```
ContactRelationships(contactId: String, links: List<Link>, total: Int)
Link(id: String, typeName: String, behaviour: Behaviour /* Parentage, Romantic, Other */,
     isCurrent: Boolean, contactIsA: Boolean, other: LinkedPerson)
LinkedPerson(id: String, name: String, role: String?, isPartial: Boolean)
```

`behaviour` is resolved from `/relationship-types` when the part is read, so the copy needs no second
row.

### ContactGroups (`Groups`)

```
ContactGroups(memberships: List<Membership>)
Membership(id: String, groupName: String, role: String?, joinedOn: String?, leftOn: String?, isCurrent: Boolean)
```

### ContactTimeline (`Timeline`)

```
ContactTimeline(events: List<LifeEventShown>, total: Int)
LifeEventShown(id: String, name: String, happenedOn: String, precision: DatePrecision,
               location: String?, narrative: String?, participants: List<String>)
```

`participants` leaves out the contact themself, as the design writes "With Jack, Erica, Monica".
`DatePrecision` is reused from `vault`.

## Pure functions (`ContactPageRules.kt`, unit tested)

| Function | Returns | Rule |
|---|---|---|
| `tabs(pages: ContactPages?, relationshipsTotal: Int?)` | `List<ContactTab>` | Overview, then each page with `filledCount`, then Relationships with its total (null count when 0) |
| `filledCount(page)` | `Int` | fields with a value, a file or at least one row, rows' fields not counted twice |
| `selectedTab(saved: String?, tabs)` | `ContactTab` | the saved tab when present, else Overview (R8) |
| `fieldDisplay(field)` | `FieldDisplay` (`Text(value)`, `File(name)`, `Rows`, `Hidden`, `NotRecorded`) | what a field row draws |
| `reachableBy(pages)` | `Reach(phone: String?, email: String?)` | first `reach` of a visible field of type phone / email, depth first (R5) |
| `quickActions(reach)` | `List<QuickAction>` | Call and Message when there is a phone, Email when there is an email, in that order |
| `actionUri(action, reach)` | `String` | `tel:…`, `smsto:…`, `mailto:…`, the value URI-encoded |
| `remindersShown(dates, filter)` | `List<ReminderDate>` | All = all three categories; others by category; order overdue → today → upcoming, earliest first |
| `reminderCounts(dates)` | `Map<ReminderFilter, Int>` | counts of the four chips |
| `awaitingAnswer(dates)` | `Int` | overdue + today (the Reminders fact) |
| `immediateFamily(rels)` | `ImmediateFamily(parents, children, partners)` | R4 |
| `relationshipGroups(rels)` | `List<Pair<String, List<Link>>>` | grouped by type name, first appearance order |
| `timelineYears(events)` | `List<TimelineYear(year: Int, events)>` | newest year first, events in instance order |
| `membershipSpan(m)` | `MembershipSpan` (`Since(date)`, `Between(from, to)`, `Until(date)`, `None`) | the web's wording choice |

## UI state (`ContactViewModel.kt`)

```kotlin
data class ContactUiState(
    val header: HeaderState = HeaderState.Loading,          // Loading | Loaded(header, staleSince) | NotFound | Failed(error)
    val parts: Map<ContactPart, PartState> = …Loading,      // Loading | Loaded(content, staleSince) | Failed(error) | Unavailable
    val selectedTab: String = OVERVIEW,
    val reminderFilter: ReminderFilter = ReminderFilter.All,
    val avatar: Avatar? = null,
    val message: ContactMessage? = null,                     // NoAppFor(action): shown once, then cleared
) {
    val staleSince: Long?   // oldest staleSince among loaded header and parts, as on the dashboard
    val tabs: List<ContactTab>
    val quickActions: List<QuickAction>
}
```

Events: `selectTab(key)`, `selectReminderFilter(filter)`, `retry(part)`, `tryAgain()` (whole screen),
`noAppFor(action)`, `messageShown()`.

### Transitions per part

```
Loading ──copy found──▶ Loaded(copy, staleSince = null while waiting)
Loaded/Loading ──answer──▶ Loaded(answer)             (copy replaced)
Loaded(copy) ──failure──▶ Loaded(copy, staleSince = syncedAt)
Loading (no copy) ──failure──▶ Failed(error)  ── retry ──▶ Loading
Groups ──404──▶ Unavailable
Contact ──404──▶ header NotFound, kept parts removed
any ──SessionEnded/Discarded──▶ nothing (the app leaves the screen)
```

## Offline table (`OfflineDatabase` v5)

```
contact_parts(
  local_id TEXT PK            -- "{vaultId}:{contactId}:{part}"
  server_id TEXT UNIQUE NULL  -- always null: a part has no id on the instance
  sync_state TEXT 'synced'
  server_updated_at INTEGER NULL
  synced_at INTEGER
  vault_id TEXT  (indexed)
  contact_id TEXT (indexed)
  part TEXT                   -- ContactPart.stored
  content TEXT                -- the part as JSON, no photo address
)
```

DAO: `byLocalId`, `upsert`, `deleteForContact(vaultId, contactId)`, `deleteForVault(vaultId)`,
`deleteForVaultsOtherThan(ids)`. The last three delete only `sync_state = 'synced'` rows, like the other tables.
