# Feature Specification: Photos of related people in the relationships of a contact

**Feature Branch**: `2026-12-14-relationship-photos`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "si un contact (Lorraine) a une photo de profil et un partner (Regis), quand je regarde Regis, je ne vois pas l'avatar de Lorraine dans l'onglet Relationship - uniquement les initiales. on devrait voir la photo de Lorraine. Fais un specify pour tout ce qu'on doit faire dans tous les repos pour permettre ça."

## Scope across repositories

The server is the source of truth and the app only uses its JSON API, so this change spans three
repositories, in this order:

1. **Monica (web app and API, `../monica`)**: the relationships answer of the API must say, for each
   person linked to a contact, whether they have a photo and which colour their initials are drawn
   on. Nothing else in the app can work before this.
2. **Monica Android (this repository)**: shows the photo of each related person.
3. **Monica iOS (`../ios`)**: same change, delivered as separate work in its own repository once the
   server part is available. This spec only records what it must do; it is not built here.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - See the photo of a related person (Priority: P1)

Lorraine has a profile photo. Regis has Lorraine as partner. A person opens Regis's page and goes to
the Relationships tab: the line of Lorraine shows her photo, in the round avatar, instead of her
initials. The same photo appears wherever the page lists related people, such as the relationships
block of the Overview tab.

**Why this priority**: It is the whole request. Recognising someone by face is faster than by two
letters, and the contact's own page and the lists already show photos, so initials here look like a
bug.

**Independent Test**: With the server part in place, give Lorraine a photo, link her to Regis as
partner, open Regis: the Relationships tab shows Lorraine's photo.

**Acceptance Scenarios**:

1. **Given** Regis has Lorraine as partner and Lorraine has a photo, **When** the person opens the
   Relationships tab of Regis, **Then** Lorraine's line shows her photo in its round avatar.
2. **Given** the same contacts, **When** the person looks at the relationships block of the Overview
   tab, **Then** Lorraine's photo is shown there too.
3. **Given** Lorraine has no photo, **When** the Relationships tab is opened, **Then** her line shows
   her initials on her own avatar colour, as today.
4. **Given** a person known only through the relationship (a partial contact, with no page of their
   own), **When** the Relationships tab is opened, **Then** the line shows initials, as today.
5. **Given** several related people, some with a photo and some without, **When** the tab opens,
   **Then** each line shows its own photo or initials; photos that are slow to arrive do not delay or
   move the rest of the list.
6. **Given** a photo cannot be fetched (network or server error), **When** the tab is shown, **Then**
   the line keeps the initials and nothing else breaks.

---

### User Story 2 - The server tells apps who has a photo (Priority: P1)

An application asking the API for the relationships of a contact learns, for each linked person,
whether they have a photo and the colour of their initials, the same way it already learns it for a
contact itself. This is what makes User Story 1 possible, and it also benefits the iOS app and any
other API client.

**Why this priority**: Without it the apps cannot know and must show initials.

**Independent Test**: Ask the API for the relationships of Regis: each linked person carries their
avatar colour and their photo (address) or an empty photo.

**Acceptance Scenarios**:

1. **Given** a linked person with a photo, **When** the relationships of a contact are read, **Then**
   that person carries their avatar colour and the photo with its address.
2. **Given** a linked person without a photo, **When** the relationships are read, **Then** their
   photo is empty and their avatar colour is still given.
3. **Given** a relationship was just created or updated through the API, **When** the answer comes
   back, **Then** it carries the same information as when read.
4. **Given** the API documentation, **When** it is read, **Then** it describes both new pieces of
   information and an example shows them.
5. **Given** an application written before this change, **When** it reads the relationships,
   **Then** it keeps working: nothing it already reads is removed or renamed.

---

### User Story 3 - Photos stay private on the phone (Priority: P2)

Photos of related people follow the same rules as every other photo in the app: they are not part of
the copy kept for offline reading, and they are only kept in memory while the screen is open.

**Why this priority**: The offline copy must stay free of photos (project rule); this is a
constraint on User Story 1 rather than a new capability.

**Independent Test**: Read Regis's relationships, go offline, reopen the page: the list shows from
the copy with initials only, and says it is not up to date.

**Acceptance Scenarios**:

1. **Given** the relationships were read online, **When** the page is reopened offline, **Then** the
   list shows initials, never a photo, and says it is not up to date.
2. **Given** the session ends, **When** the copy is erased, **Then** no address or picture of a
   related person remains on the phone.

---

### User Story 4 - The iOS app does the same (Priority: P3, separate work in `../ios`)

Once the server part is available, the iOS app shows the photo of a related person in the
relationships of a contact, with the same rules: photo when there is one, initials otherwise and for
partial contacts, no photo in the offline copy.

**Why this priority**: The two apps should not differ, but iOS has its own repository, branch and
release; it must not block Android.

**Independent Test**: Same journey as User Story 1 on iOS.

**Acceptance Scenarios**:

1. **Given** the server part is available, **When** the person opens the relationships of Regis on
   iOS, **Then** Lorraine's photo is shown.

### Edge Cases

- Lorraine's photo is replaced or removed while Regis's page is open: the next reload shows the new
  photo or the initials; a stale photo is never kept past a reload.
- The same person appears twice (two relationships of different types): the photo is fetched once and
  shown on both lines.
- A related contact is in another vault or has been deleted: no photo is shown, nothing else changes.
- A very long list of related people: photos are fetched as needed and a failure on one does not stop
  the others.
- The instance is an older version without the new information: the lines show initials and no error
  appears.
- The person uses a screen reader: the photo is decorative, the line is still announced by name and
  role as today.
- Large font sizes and dark mode: the avatar keeps its size and the line its layout.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The API answer for the relationships of a contact MUST give, for each linked person, the
  avatar colour and the photo (its address) or an empty photo, in the same form as for a contact.
- **FR-002**: The same information MUST be present in every API answer that returns a relationship
  (list, show, create, update).
- **FR-003**: The API documentation and its examples MUST describe the new information, and the
  server's own tests MUST cover a person with and without a photo.
- **FR-004**: The change to the API MUST NOT remove or rename anything already returned, and MUST NOT
  expose a photo the reader could not already reach through the person's own contact.
- **FR-005**: The Android app MUST show the photo of a related person, when there is one, in the
  round avatar of their line in the Relationships tab.
- **FR-006**: The Android app MUST show the same photo in every other place where it lists the related
  people of a contact (the relationships block of the Overview tab).
- **FR-007**: A related person without a photo, a partial contact, a photo that failed to load, or an
  instance that does not send the information MUST show initials on the person's avatar colour, with
  no error message.
- **FR-008**: Photos MUST load without blocking or reordering the list, and the same photo MUST be
  fetched only once per screen.
- **FR-009**: Photos of related people MUST NOT be written to the offline copy nor to any storage;
  the offline copy shows initials and says it is not up to date, as for other photos.
- **FR-010**: The line of a related person MUST be announced and operated as today (name, role,
  "partial" mention, tap to open the page); the photo adds no spoken text.
- **FR-011**: Every state of the change (with photo, without photo, partial, failed fetch, offline copy)
  MUST be covered by unit tests of the repository and of the view model.
- **FR-012**: The iOS change MUST be recorded as separate work: a spec or task in `../ios` that
  depends on FR-001, and nothing in this repository's delivery waits for it.

### Key Entities

- **Related person**: somebody linked to a contact by a relationship; has a name, a role, a "partial"
  mark, and now an avatar colour and an optional photo.
- **Photo**: the profile picture of a contact, fetched on demand from the instance, kept in memory
  only while shown.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In 100% of the cases where a related person has a photo, the Relationships tab and the
  Overview relationships block show it once it has been received.
- **SC-002**: In 100% of the cases without a photo (none, partial, failed, offline copy) the line shows
  initials and no error is displayed.
- **SC-003**: Opening the Relationships tab is not slower to show its list than today: the names and
  roles appear before any photo.
- **SC-004**: No photo or photo address of a related person is found in the offline copy after reading
  a contact online.
- **SC-005**: The accessibility review finds no new issue: lines are announced exactly as before.

## Assumptions

- The Monica server part ships first (or together); until it does, the app shows initials, which is
  today's behaviour.
- The photo of a person is reachable by the same authenticated address already used for contact
  photos, so no new permission or endpoint is needed besides the two extra pieces of information.
- The Overview relationships block already uses the same line as the Relationships tab, so one change
  covers both.
- Adding relationships from the app remains out of scope (the button stays inactive as today).
- The feature is offline-aware by design: it adds no stored data (see Principle 8 of the constitution);
  server search, billing and admin exceptions do not apply.
- The iOS app is built separately; its spec and branch are created in `../ios` when this one is
  planned.
