# Research: Contact Page

Every decision below was taken after reading the web app (`app/ViewModels/Vaults/ContactViewModel.php`,
`ContactDeadlinesBlock.php`, `ContactRemindersViewModel.php`, `ImmediateFamilyBlock.php`,
`resources/views/app/vaults/contacts/*`) and the API docs (`resources/docs/api/06-contacts.php`,
`20-reminders.php`, `22-life-events.php`, `23-relationships.php`, `17-relationship-types.php`,
`27-groups.php`) in the Monica repository at `817dc7049` (contact pages endpoint, #8120).

## R1 — Where each part of the screen comes from

**Decision**: the screen is made of six **parts**, each read and kept on its own, as the vault
dashboard does (specs/006-vault-detail, R4):

| Part | Requests | Feeds |
|---|---|---|
| `Contact` | `GET /vaults/{v}/contacts/{c}` | top bar, header, facts card (Last in touch, Template), badges |
| `Pages` | `GET /vaults/{v}/contacts/{c}/pages` | template tabs, their counts, quick actions |
| `Reminders` | `GET .../contacts/{c}/reminder-occurrences?per_page=100` + `GET .../contacts/{c}/reminders?per_page=100` | Reminders block, Reminders fact |
| `Relationships` | `GET .../contacts/{c}/relationships?per_page=100` (every page) + `GET /relationship-types?per_page=100` | Immediate family block, Relationships tab and its count |
| `Groups` | `GET .../contacts/{c}/groups` | Groups block |
| `Timeline` | `GET /vaults/{v}/life-events?contact={c}&slice=past&per_page=5` | Timeline block |

All six start together when the screen opens. One failing leaves the others (FR-013).

**Rationale**: these are the endpoints the web's blocks are built on, and the only ones the API offers.
Loading the parts on their own keeps the dashboard's tested pattern: one state per part, one copy
row per part, one freshness date per part.

**Alternatives considered**: one request for everything (no such endpoint, and the constitution
forbids working around one). Loading a tab's data only when it is selected: Overview needs four parts
at once, and the tab labels and quick actions need `Pages` before any tab is chosen, so only
Relationships could wait, and the Immediate family block needs the same data anyway.

**Request budget**: an open costs 8 to 9 requests (the relationship types are account-wide). The
limit is 60 per minute per user, so about six contacts a minute. A 429 makes the parts it hits
`Failed`, each with Try again, and never ends the session. That is acceptable for reading; caching
the relationship types across contacts is left for later (Principle I).

## R2 — Reminders: which dates, and how often they repeat

**Decision**: one occurrences request without `category`, which lists every date newest first. Keep
the dates whose `category` is `overdue`, `today` or `upcoming` and that have no `answer` and no
`cancelled_reason`. The chips are the web's `All`, `Overdue`, `Today` and `Upcoming`, where All is the
three together (`ContactRemindersViewModel::filters`). The repeat line comes from the reminder the date
belongs to (`reminder` id → `cadence` + `interval` of `/contacts/{c}/reminders`), worded as the web
words it. The "Reminders" fact counts the overdue and today dates still waiting for an answer.

**Rationale**: the web shows the same four filters and counts. Each date only carries its reminder's
id, so the cadence has to come from the reminders list.

**Alternatives considered**: one request per category (3 requests instead of 1, with the 60/min
budget). An overdue date unanswered for so long that 100 newer dates came after it falls outside the
first page: accepted, because the full reminders screen ("All of Chandler's reminders") is out of
scope.

## R3 — Template pages: draw what the instance says, format nothing

**Decision**: keep the `pages` answer as the app's `ContactPages` type (pages → sections → fields →
rows), with each field's `type` kept as **the instance's raw string**, its `value` text, `is_hidden`,
`file.name`, and for `phone` and `email` fields `input.value` (the raw number or address). The screen
shows `value` exactly as received, with line breaks kept (addresses). A file field shows the file's
name. A repeating field shows its rows in order, each with its sub-fields. A field with no value, no
file and no rows says "Not recorded". A hidden field says it is hidden. `input` is not kept for other
types (editing is out of scope).

A tab's count is its number of filled fields (a value, a file or at least one row). That is the web's
`pages()` count, which it shows only when above zero.

**Rationale**: the instance already writes every value in the person's formats and language
(`FieldValueFormatter`). Keeping `type` as a string means a type added later still shows its label
and text (spec, Story 3, scenario 4). Dividers, headings and help are left out by the API itself.

**Alternatives considered**: a Kotlin enum of field types with a renderer per type. It duplicates the
server's formatter, breaks on a new type, and the API already hands over the text.

## R4 — Immediate family from relationships

**Decision**: a pure function `immediateFamily(contactId, relationships, types)` mirrors the web's
three scopes (`Contact::scopeParentsOf`, `scopeChildrenOf`, `scopeCurrentPartnersOf`):

- **Parents**: a relationship whose type has `system_behavior = genealogy_parentage` and where the
  contact is `contact_b`. The parent is `contact_a`.
- **Children**: the same type, with the contact as `contact_a`.
- **Current partners**: a type with `system_behavior = romantic` and `status = current`. The partner
  is the other side.

Each group keeps the instance's order and is left out when empty. When all three are empty, the
block says the web's empty line. A person with `is_partial = false` is a contact of the vault and opens
their own screen. A partial person (named only through the relationship) is shown and opens nothing.
Both cases are kept, unlike the web, which lists only records. The design shows family known by name
too, and the API says which is which.

The Relationships tab lists every relationship of the contact grouped by `relationship_type.name`,
each showing the other person's face, name and role (`role` of the other side). Its count is the total.

**Rationale**: the relationship object names its type but not the type's behaviour. The behaviour
comes from `/relationship-types` (`system_behavior`), the same account list the web reads.

**Alternatives considered**: matching type names ("Parent", "Child"). Names are translated and can be
renamed; `system_behavior` cannot. The API documents it for exactly this.

**Missing from the API**: the age of each person linked. Family rows show no age until the
relationships answer gives it (spec, Assumptions).

## R5 — Quick actions

**Decision**: a pure function `reachableBy(pages)` walks pages → sections → fields → rows in order and
returns the first `input.value` of a field of type `phone` and of type `email`. Call (`tel:`) and
Message (`smsto:`) need a phone. Email (`mailto:`) needs an email. An action with nothing to use is
left out. The route builds an `Intent(ACTION_DIAL | ACTION_SENDTO, uri)`. `ACTION_DIAL` only fills in
the dialer, so the app needs no permission. If `startActivity` throws `ActivityNotFoundException`, the
route calls `viewModel.noAppFor(action)`, which sets a one-time message ("No app on this phone can do
this.").

"Life event" from the design is a write and is shown inactive (FR-011). A hidden (sensitive) phone or
email is not used.

**Rationale**: `input.value` is the raw number without the formatter's label, which is what `tel:`
needs. Building the URI is a pure function, so it is unit tested, and only the `startActivity` call
stays in the composable.

**Alternatives considered**: the formatted `value` ("+1 570 555 0162 (Work)") breaks dialling. A
chooser when there are several numbers is a later improvement: the spec says the first one.

## R6 — Offline copy: one row per contact part

**Decision**: a new table `contact_parts`, which brings the database to **version 5** with
`AutoMigration(4, 5)`, and schema `app/schemas/.../5.json`. Its key is `local_id = "{vaultId}:{contactId}:{part}"`.
It has the five synchronisation columns plus `vault_id`, `contact_id`, `part` and `content` (the part
as JSON, without any photo address). A new `ContactCopy` on `OfflineCopy` offers `one(vaultId,
contactId, part)`, `replace(owner, vaultId, contactId, content, now)` and `remove(owner, vaultId,
contactId)`. When a vault is removed or no longer listed, its rows go too, with the same
`deleteForVault` / `deleteForVaultsOtherThan` used by `vault_sections` and `people_lists`. A 404 on
the `Contact` part removes the contact's rows. Session-end and 30-day erasure are unchanged: they
destroy the whole database.

**Rationale**: this is the pattern the architecture doc names for "a screen made of parts that load on
their own" (specs/006 R4). Each part has its own freshness, so `staleSince` is the oldest part shown
from the copy, as on the dashboard.

**Alternatives considered**: one JSON row for the whole contact, which loses per-part freshness and
writes the whole contact whenever one part answers. A normalised schema (pages, sections and fields
tables) is far more code for a copy that is only read whole.

**Growth**: one set of rows per contact ever opened, until the session ends or 30 days pass. A few KB
per contact. No cap until someone needs one (Principle I).

## R7 — Navigation

**Decision**: a new route `ContactDestination(vaultId, contactId)`, pushed:

- from a People row (`PeopleRoute(onContact = …)`);
- from a Search result, with **the result's own `vaultId`**, because a search over every vault finds
  people in other vaults;
- from an Immediate family or Relationships row that is a contact of the vault, which pushes another
  `ContactDestination`, so back walks back through the people opened.

Back pops the screen. The top bar's back button is labelled "Back". It does not say "Back to People",
because the screen below can be People, Search or another contact (FR-002 allows "where the person
came from").

The bottom bar is the vault's `VaultNavigationBar`, with People current. Dashboard pops back to that
vault's `VaultDestination`. People pops to the `PeopleDestination` of the vault when one is on the
stack, and otherwise navigates to it above the dashboard.

**Rationale**: the same type-safe routes and `ifOnTop` guard as the other screens, with no new
library.

## R8 — Selected tab and Overview filter survive the system stopping the app

**Decision**: the selected tab (`"overview"`, a page `id`, or `"relationships"`) and the reminders
filter are kept in the `SavedStateHandle` from the factory, as Search keeps its text. A selected page
that is not in a new `Pages` answer falls back to Overview.

## R9 — Inactive write controls

**Decision**: Edit, More options, the block buttons (Add, Add to a group, Life event), "I remembered"
/ "I forgot" on overdue dates, and "See the whole timeline" (that screen does not exist yet) are
Material components with `enabled = false`. TalkBack announces them as disabled, and they keep 48 dp
targets. They take no lambda, so they cannot do anything by accident.

**Rationale**: the user chose "shown but inactive", as Search was on the dashboard before spec 008
(Clarifications, 2026-12-03). Material's disabled state is announced as such without extra semantics.

## R10 — Look: the design with the app's components

**Decision**: follow the Android frame of `Contact.dc.html` with what the app already has:

- `FaceCircle` and `faceColour` (from `avatar_colour`, as on People), with a star badge for
  favourites;
- the dashboard's bordered card for the facts card and each block, with a round tinted icon per block
  (Reminders, family, Groups, Timeline) using the vault palette pairs already measured for contrast;
- M3 `PrimaryScrollableTabRow` (underlined selected tab), kept as a `stickyHeader` of the screen's
  `LazyColumn`;
- M3 `FilterChip` for the reminder filters;
- `StaleNotice` under the top bar;
- `relativeTime` / `agoText` for "16 years ago" and "yesterday".

Template sections use one neutral icon until the API gives theirs (spec, Assumptions).

**Rationale**: the design system's tokens are already mapped to the app's theme by the earlier
screens. A new component is only written where none exists: the facts row, the year header of the
timeline, and the field row.

## R11 — Wording

**Decision**: reuse the web's English strings and their `lang/fr_FR.json` translations. These include
Overview, Relationships, Reminders, Immediate family, Parents, Children, Current partner, Groups,
Timeline, All, Overdue, Today, Upcoming, Nothing overdue, Nothing today, Nothing coming up,
"No reminders about :name yet", Last in touch, never, none waiting, ":count awaiting an answer",
Template, Not recorded, "This page has no sections yet. What it asks about :name is decided on the
template.", Left, Since, Once, Weekly, Monthly and Yearly with their interval forms, ":count year
old", You, Partial contact and Archived. Strings the web lacks (quick actions, "Hidden", the no-app
message, "Back") are new, in both languages. Counts use plural resources. Dates come from the
instance (field values) or are formatted with the phone's locale (reminder dates, years, membership
dates).

## R12 — Contact not found

**Decision**: a 404 on the `Contact` part makes the whole screen `NotFound` ("This contact can't be
found. It may have been deleted.", with Go back). It also removes the contact's kept parts. 404s on
the other parts are ignored once the contact is not found. A 404 on `Groups` alone means groups are
switched off on the instance (`flag:groups`): the block is `Unavailable` and hidden.
