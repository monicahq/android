# Feature Specification: Knowledge folders and notes

**Feature Branch**: `2026-12-10-knowledge-folders-notes`

**Created**: 2026-12-10

**Status**: Draft

**Input**: User description: "fais la meme chose que https://github.com/monicahq/ios/pull/34 mais pour
android"

**Builds on**: `specs/006-vault-detail` and `specs/007-people-list` (the vault's navigation bar, where
**Knowledge** is shown disabled until it exists in the app), `specs/009-contact-page` (a read screen
opened from a list, and the same navigation bar) and `specs/004-offline-reading` (offline copies).

**Same feature on iOS**: monicahq/ios#34, `specs/020-knowledge-folders-notes` in the iOS repo (merged).
This spec brings the same behaviour, the same wording and the same limits to Android.

**Web app reference** (Monica repo):
- `resources/views/app/vaults/knowledge/index.blade.php` (the Knowledge screen: **Contents**, or what
  Knowledge is for while it holds nothing), `_folders.blade.php` (the column of folders),
  `note.blade.php` (one note, its Markdown drawn).
- `app/ViewModels/Vaults/KnowledgeViewModel.php`, `KnowledgeNoteViewModel.php`,
  `KnowledgeFolderTreeBlock.php`.

**What the web screens hold**:
1. Page **Knowledge**. With something in it, the heading **Contents** — "Every folder, note and list
   in Knowledge. Notes also show their headings, so you can go straight to one." — and a summary such
   as "2 folders, 3 notes, 1 list". Then each folder in its order: its name, ":count note or list" /
   ":count notes and lists", and its notes and lists, each with its title, its kind ("Note", or
   "List of :count items") and "Edited :when". An empty folder says "Nothing in this folder yet."
2. With nothing in it: "Nothing in Knowledge yet" / "Knowledge is for everything you want to remember
   that is not a person or a possession: the paint colours in the kitchen, the books you have read,
   the plan for a trip.", then what Folders, Notes and Lists are, and buttons to start.
3. A note: its title, "Note", its folder, "Edited :when", and its text, written in Markdown and shown
   formatted (headings, emphasis, lists, tasks, quotes, code, links to the web). An empty note says
   "This note is empty. Use Edit to write in it."
4. Folders are flat (never nested) and ordered by position. Adding, renaming, moving and deleting
   folders, writing and deleting notes, lists, search and the Markdown menu (copy, view as MD,
   download) are on the web too, and out of scope here.

**API** (`resources/docs/api/33-knowledge-folders.php`, `34-knowledge-notes.php`, `routes/api.php`):
`GET /vaults/{vault}/knowledge/folders` (every folder in order, each with `name`, `position`,
`note_count`, `list_count`, and the `id` and `title` of its notes and lists);
`GET /vaults/{vault}/knowledge/notes` (every note by title, without its text: `title`, `folder`,
`created_at`, `updated_at`); `GET /vaults/{vault}/knowledge/notes/{note}` (one note with `body`, its
Markdown exactly as written, and `headings`). No Monica change is needed for this feature.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Browse the folders and notes of a vault (Priority: P1)

In a vault, the person taps **Knowledge** in the navigation bar (no longer disabled). The screen shows
the vault's Knowledge as on the web's **Contents**: every folder in its order, each with its name, how
many notes and lists it holds, and the notes it holds, each with its title and when it was last
edited.

**Why this priority**: The table of contents is the way into Knowledge: without it no note can be
reached.

**Independent Test**: Open a vault holding Knowledge on the web, tap Knowledge, compare the folders,
their order, the notes in each and their counts with the web's Contents.

**Acceptance Scenarios**:

1. **Given** a vault, **When** the person taps Knowledge in the navigation bar, **Then** it is selected
   and the Knowledge screen opens, titled "Knowledge", with the vault's navigation bar still shown.
2. **Given** the screen opens, **Then** it shows the summary (":count folders, :count notes, :count
   lists") and every folder in the vault's order, each as a section headed by its name and its count
   (":count notes and lists"), in the web's wording, in English and French.
3. **Given** a folder holding notes, **Then** its notes are listed with its lists, together by title as
   on the web, each note with "Note" and "Edited :when" (relative, the exact moment available to
   TalkBack).
4. **Given** a folder holding lists, **Then** each list shows its title and "List", as not available in
   the app yet (dimmed, not openable, said so to TalkBack), so the folder's count and contents match
   the web.
5. **Given** a folder holding nothing, **Then** "Nothing in this folder yet." is shown under its name.
6. **Given** a vault whose Knowledge holds no folder, **Then** "Nothing in Knowledge yet" and the web's
   explanation of what Knowledge is for are shown, without the web's buttons to start.
7. **Given** the person pulls to refresh, **Then** the folders and notes are read again from the
   instance.
8. **Given** a contact's page, **When** the person taps Knowledge in its navigation bar, **Then** the
   vault opens on Knowledge, as Dashboard and People do.
9. **Given** the Knowledge screen, **When** the person taps Dashboard or People, **Then** that place
   opens, as between the existing places.

---

### User Story 2 - Read a note (Priority: P2)

Tapping a note opens it: its title, its folder, when it was last edited, and its text formatted as on
the web — headings, bold and italic, bulleted and numbered lists, tasks with their state, quotes, code
and links to the web.

**Why this priority**: Reading what was written is why a person opens Knowledge; second only because
the list must exist first.

**Independent Test**: Write a note on the web using every kind of formatting, open it in the app,
compare with the web; tap one of its links.

**Acceptance Scenarios**:

1. **Given** the Knowledge screen, **When** a note is tapped, **Then** the note screen opens with its
   title as heading, "Note", its folder's name and "Edited :when", and a way back to the list (the
   top bar's back button and the system back).
2. **Given** a note with text, **Then** the text is shown formatted from its Markdown: headings at their
   level, emphasis, lists (nested too), task items with their done or not-done state shown and read
   (not changeable), quotes, inline and block code, horizontal rules, tables and links.
3. **Given** raw HTML written in a note, **Then** it is shown as text, never run or drawn, as on the
   web.
4. **Given** a link to the web in the note, **When** the person taps it, **Then** it opens in the
   browser; nothing else is ever loaded from the note (no remote image, no script).
5. **Given** an empty note, **Then** "This note is empty." is shown (without the web's reference to
   Edit, which the app does not have yet).
6. **Given** a note deleted on the web meanwhile, **When** it is opened, **Then** the app says it no
   longer exists, removes it from the list and from the copy, and offers to go back.
7. **Given** a long note, **Then** it scrolls smoothly and its text can be selected to copy.

---

### User Story 3 - Read Knowledge offline (Priority: P3)

Without a connection, the Knowledge screen shows the last copy of the folders and notes and says it is
not up to date and since when; a note opened before is readable from its copy.

**Why this priority**: Required by the constitution (Principle VIII) for every screen showing instance
data.

**Independent Test**: Open Knowledge and two notes once online, go offline, reopen Knowledge and both
notes; then tap a note never opened.

**Acceptance Scenarios**:

1. **Given** a copy and no connection, **When** the Knowledge screen opens, **Then** it shows the copy
   at once and the "Not up to date. Last updated…" notice used by the other screens.
2. **Given** no connection, **When** a note whose text was read before is opened, **Then** it is shown
   from the copy with the notice; **When** one never opened is tapped, **Then** the connection error is
   shown with a way to try again.
3. **Given** no copy and no connection, **Then** the connection error is shown as on other screens,
   with a way to try again.
4. **Given** a note changed on the web, **When** it is opened online, **Then** the newer text replaces
   the copy.

---

### Edge Cases

- A folder or note title, or a word in a note, longer than the screen: it wraps, nothing is cut, with
  text scaled to 200%.
- A note with no title: shown with the title the instance gives (the web's default), never blank.
- A very long note (the instance allows long texts): it opens without freezing the screen.
- Markdown the app does not format (footnotes, images): shown as readable text, never an error and
  never a loaded image; an image shows only its description.
- A link that is not to the web (`javascript:`, a file, an app scheme, an intent): not opened.
- Headings in the text: read by TalkBack as headings, so its headings navigation moves between them.
- A folder deleted or a note moved on the web: the next refresh shows the new state; a note copy whose
  note no longer exists goes with it.
- The instance refuses the request (rate limit, server error): its message is shown and announced and
  what is shown stays.
- The person switches vault, instance or logs out: only the current vault's Knowledge is shown, and
  the offline copy is erased with the others at every session end.
- The session expires or is revoked while on Knowledge: the app behaves as on every other screen.
- The screen is rotated or the app goes to the background on a note: the same note and scroll position
  come back without reading it again.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: **Knowledge** MUST be enabled in the vault's navigation bar, on the vault dashboard, the
  People list and a contact's page, and open the Knowledge screen; Knowledge is selected while it is
  shown, and Dashboard and People lead back to their places.
- **FR-002**: The Knowledge screen MUST show the summary and every folder of the vault in its order,
  each with its name, its count of notes and lists and its notes (title, "Note", "Edited :when"), in
  the web's wording in English and French, reusing the web's translations and plural forms.
- **FR-003**: Notes and lists MUST appear together in their folder, ordered by title as on the web; a
  list shows its title and "List", as not available in the app yet: dimmed, not openable, and said so
  to TalkBack.
- **FR-004**: An empty folder MUST show "Nothing in this folder yet."; a vault with no folder MUST show
  "Nothing in Knowledge yet" and the web's explanation.
- **FR-005**: Tapping a note MUST open the note screen showing its title, "Note", its folder, "Edited
  :when" and its text formatted from Markdown (headings, emphasis, lists, tasks, quotes, code, rules,
  tables, links), natively: no web view, no script, no remote content; raw HTML stays text; an image
  shows only its description.
- **FR-006**: A link in a note MUST open in the browser only when it is a web address (`http`,
  `https`); task items MUST show their state but not be changeable.
- **FR-007**: Nothing on these screens can be created, changed, moved or deleted in this feature.
- **FR-008**: Pull to refresh MUST read the folders and notes again; opening a note online MUST read its
  text again.
- **FR-009**: Every failed request MUST show and announce the instance's message (or the app's
  connection error) and keep what is already shown; a note that no longer exists MUST be said so and
  removed from the list and the copy.
- **FR-010**: The screens MUST follow the offline rules: show the last copy of the folders and notes,
  and of every note text already read, at once with the "Not up to date. Last updated…" notice;
  opening a note never read says offline that a connection is needed. The copy is encrypted, per
  instance and account, never backed up, erased with the others at every session end and after 30
  days without contact.
- **FR-011**: Every part of the screens MUST meet the constitution's accessibility rules (WCAG 2.2 AA):
  a heading for the screen, each folder and each heading of a note; each row read by TalkBack as one
  element with its full content; the unavailable lists and the task states not told by colour alone;
  loading and failures announced; 48 by 48 dp touch targets; contrast in light and dark themes
  (links included); text scaled to 200%; animations removed when the system asks.

### Key Entities

- **Knowledge folder**: a theme grouping notes and lists in one vault: name, position, count of notes,
  count of lists, the ids and titles of its notes and lists. Flat, ordered.
- **Knowledge note**: free text in one folder: title, folder, created and last edited moments, and, once
  opened, its Markdown text and headings.
- **Knowledge list**: shown by title only in this feature; its items and columns are a later feature.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: From a vault, a person opens any note in 2 taps.
- **SC-002**: 100% of the folders and notes the web's Contents shows for a vault are shown in the app,
  in the same order and with the same counts.
- **SC-003**: A note written on the web with every formatting the web offers reads the same in the app:
  same structure (headings, lists, tasks, quotes, code, tables) and working web links.
- **SC-004**: A note of 50,000 characters opens and scrolls without the screen freezing.
- **SC-005**: With TalkBack, every folder, note, list and heading of a note is announced with its full
  content, and headings navigation moves between a note's headings; Accessibility Scanner reports no
  blocking issue.
- **SC-006**: Offline, the Knowledge screen and every note read before show at once with the notice,
  and no screen stays blank.
- **SC-007**: For the same vault, the Android and iOS apps show the same folders, notes, wording and
  states (empty, unavailable list, offline, not found).

## Assumptions

- The Monica side is done: the folders and notes endpoints exist; no Monica change is needed.
- The vault's settings choosing what its web sidebar shows (people, things, Knowledge) are not applied
  by the app yet, as for People today; a later feature applies them to every place together.
- **Things** and **Add contact** in the navigation bar stay disabled; only Knowledge is enabled.
- The web shows "List of :count items" and when a list was edited; the folders endpoint gives a list's
  title only, so the app shows "List" until lists come to the app (as on iOS).
- The web shows each note's headings under its title in Contents; the listing endpoints do not give
  them without reading every note, so the app shows headings only in the note itself (as on iOS).
- Lists are shown dimmed rather than hidden so a folder's count matches what is shown; opening them is
  the next Knowledge feature.
- Search, adding and changing folders and notes, ticking tasks, and the web's Markdown menu (copy, view
  as Markdown, download) are out of scope and come in later features.
- Within a folder, notes and lists are ordered by title in the person's language, as the web does.
- Unit tests cover the Knowledge view model (load, refresh, empty states, failures, offline), the note
  view model (load, not found, offline), the repository and the conversion of Markdown to formatted
  text (each formatting, raw HTML, links allowed and refused); screens stay stateless and are checked
  with previews and by hand (no UI tests).
