# Feature Specification: Edit and Delete a Contact

**Feature Branch**: `2026-12-07-contact-edit`

**Created**: 2026-12-07

**Status**: Draft

**Input**: User description: "Je veux pouvoir éditer un contact comme le permet la version web. Quand on
est sur la fiche d'un contact, on a le bouton "edit" en haut et je veux qu'il soit fonctionnel.
Normalement, dans cet écran, on a aussi la possibilité, comme dans le web, d'effacer le contact en
question."

**Builds on**: `specs/009-contact-page`, whose top bar shows an Edit button, inactive until now (its
FR-011), and `specs/012-contact-favourite`, the first write from the contact's screen.

**Web app reference**: `resources/views/app/vaults/contacts/edit.blade.php`,
`app/ViewModels/Vaults/ContactEditViewModel.php`, `ContactNameEditorBlock.php`,
`app/Http/Controllers/App/Vaults/ContactController.php` (`edit`, `destroy`) and
`app/Policies/ContactPolicy.php` in the Monica repo. On the web, Edit opens a page titled "Edit contact"
("What the template does not decide about :name."), made of panels in this order: **Photo** (upload or
remove), **Change the name** (the parts of the name, then Nickname and Name before marriage, with
Cancel and "Save the name"), **Template** (move the contact to another template or version, with a
preview of the consequences), **Keep :name as a partial contact**, and **Delete contact**. The delete
panel says "They wait 30 days in the trash of this vault, where they can be restored."; its button
"Delete the contact" asks "Delete :name?" ("Their relationships, reminders and life events go with
them to the trash of this vault, where they wait 30 days and can be restored."), then the web opens
People and says ":name is deleted." / "Nothing they took part in went with them.". The contact that
represents the person cannot be deleted; the button stays inactive with the reason "This is the
contact that represents you, and it stays. Everything on the record is written from its point of
view.".

## Clarifications

### Session 2026-12-07

- Q: Which of the web's edit panels (Photo, Change the name, Template, Make a partial contact, Delete
  contact) are in this feature? → A: All of them: the whole web edit page.
- Q: A name written several ways (another script, a pronunciation): what does the app edit? → A: Only
  the way the contact is shown under. The other ways stay untouched, as the API does; editing them is a
  later feature.

**API** (`resources/docs/api/06-contacts.php` and `11-templates.php`, all existing): "Change a name",
`PUT /api/v1/vaults/{vault}/contacts/{contact}/name` (prefix and suffix up to 50 characters, first,
middle and last name, nickname and maiden name up to 255, each may be cleared; only the parts sent
change; answers the contact as it now reads); "Delete a contact",
`DELETE /api/v1/vaults/{vault}/contacts/{contact}` (204; 422 for the contact representing you; 404 when
already gone); "Put a picture on a contact", `POST …/contacts/{contact}/avatar` (JPEG, PNG or WebP up to
5 MB, cropped square; 422 past the storage quota; 404 when uploads are off for the account) and
"Remove a picture", `DELETE …/contacts/{contact}/avatar`; "Make a contact partial or full",
`PUT …/contacts/{contact}/partial` (422 for the contact representing you and for an archived contact);
"List templates" and "List template versions" (`GET /templates`, `GET /templates/{template}/versions`),
"Preview a change of template", `GET …/contacts/{contact}/template-preview`, and "Change the template",
`PUT …/contacts/{contact}/template`. The contact object already gives every name part, the picture,
`is_me`, `is_partial`, `is_archived`, `structure_version_id` and `template_name`. No new endpoint is
needed.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Correct a contact's name (Priority: P1)

On Chandler Bing's screen, the person taps Edit. An "Edit contact" screen opens with Chandler's name
already filled in, part by part, then his nickname and his name before marriage. They fix a typo in
the last name and tap "Save the name". The edit screen closes, Chandler's screen shows the new name in
its top bar and heading, and a short message says it was saved.

**Why this priority**: Names are the first thing people get wrong when they add somebody in a hurry,
and today the phone can show a contact but not fix them. It is also the core of the web's edit page.

**Independent Test**: Open Chandler Bing, tap Edit, change the last name to "Bingg", save: the contact
screen says "Chandler Bingg"; the web shows the same name; People lists him under the new name after
a refresh.

**Acceptance Scenarios**:

1. **Given** a contact's screen, **When** Edit is tapped, **Then** the "Edit contact" screen opens with
   the contact's prefix, first name, middle name, last name, suffix, nickname and name before marriage
   filled in as the instance has them, empty when not set.
2. **Given** the edit screen with a changed last name, **When** "Save the name" is tapped, **Then** the
   app shows that it is saving, the instance receives only the parts that changed, the edit screen
   closes and the contact's screen shows the name as the instance now answers it.
3. **Given** the edit screen with nothing changed, **When** "Save the name" is tapped, **Then** the edit
   screen closes without asking the instance anything.
4. **Given** a part longer than the instance allows (a prefix over 50 characters), **When** saved,
   **Then** the instance's message shows under that field, the field is announced as in error, and
   nothing typed is lost.
5. **Given** every part of the name emptied, **When** saved, **Then** the instance accepts it as the web
   does and the contact is shown under whatever the instance falls back to (initials, nickname).
6. **Given** changes typed, **When** Cancel or back is tapped, **Then** the app asks whether to discard
   them; with nothing changed, it closes at once.
7. **Given** no connection, **When** "Save the name" is tapped, **Then** the screen keeps what was
   typed and says the instance cannot be reached, so the person can try again later.

---

### User Story 2 - Delete a contact (Priority: P1)

At the bottom of the edit screen, a "Delete contact" section says the contact waits 30 days in the
vault's trash, where they can be restored. The person taps "Delete the contact", confirms in a dialog
naming the contact, and lands on the vault's People list, which no longer shows them, with the message
"Chandler Bing is deleted."

**Why this priority**: Duplicates and people added by mistake have to go, and the user asked for it
explicitly. It is on the same screen as the web.

**Independent Test**: Create "Test Person" on the web, open them in the app, Edit, "Delete the
contact", confirm: People opens without them and says they are deleted; the web lists them in the
vault's trash.

**Acceptance Scenarios**:

1. **Given** the edit screen of any contact but the one representing the person, **Then** the "Delete
   contact" section shows the web's explanation and an active "Delete the contact" button.
2. **Given** that button tapped, **Then** a dialog asks "Delete Chandler Bing?" with the web's
   explanation, a "Delete the contact" confirm action and Cancel; Cancel closes it and changes nothing.
3. **Given** the deletion confirmed, **When** the instance answers, **Then** the vault's People list
   opens, the contact is not in it, a message says ":name is deleted." and "Nothing they took part in
   went with them.", and back from People leads to the vault's dashboard, never to the deleted
   contact's screen.
4. **Given** the contact that represents the person (shown "You"), **Then** the button is inactive and
   the web's reason is shown next to it and read with it.
5. **Given** no connection, **When** the deletion is confirmed, **Then** nothing is deleted and the
   screen says the instance cannot be reached.
6. **Given** a contact deleted, **Then** the copy of their screen kept on the phone is erased, and no
   list read offline afterwards still opens them.

---

### User Story 3 - Give a contact a photo, or take it off (Priority: P2)

At the top of the edit screen, the Photo section shows the contact's face as it is today and says a
square photo reads best (JPEG, PNG or WebP, up to 5 MB). The person chooses a photo from the phone or
takes one with the camera; it is sent, and the contact's face shows it everywhere the app draws them.
When the contact has a photo, "Remove the photo" asks "Remove the photo of :name?" and brings the
initials back.

**Why this priority**: A face is how people find somebody in a list, and the phone is where the photos
are. It comes after the name and deletion, which fix what is wrong rather than add to it.

**Independent Test**: For Chandler, with no photo, choose a picture from the phone: his face shows it
on the edit screen, on his page and in People after a refresh, and on the web. Remove it: his initials
come back.

**Acceptance Scenarios**:

1. **Given** the edit screen, **Then** the Photo section shows the contact's current face and the web's
   explanation, with a way to choose a photo from the phone and a way to take one with the camera.
2. **Given** a JPEG, PNG or WebP photo of up to 5 MB chosen, **When** it is sent, **Then** the section
   shows it is uploading, then the contact's new face; their screen shows it too.
3. **Given** a photo over 5 MB or of another type, **Then** the app says so with the web's wording
   ("The photo must be under 5 MB.") before sending anything.
4. **Given** the account's storage is full, **When** the photo is sent, **Then** the instance's message
   shows and the contact keeps the face they had.
5. **Given** uploads are off for the account, **When** a photo is sent, **Then** the section says
   "Uploads are unavailable on this account for now." and the contact keeps their face.
6. **Given** a contact with a photo, **When** "Remove the photo" is confirmed, **Then** the initials show
   again on the contact's usual colour; Cancel changes nothing.
7. **Given** a phone with no camera app, **When** "Take a photo" is tapped, **Then** the app says no
   app can take a photo, and choosing from the phone still works. The app asks for no permission: the
   phone's photo picker and camera app hand it only the photo chosen or taken.

---

### User Story 4 - Make a contact partial (Priority: P2)

For a full contact, a section "Keep :name as a partial contact" explains what that means ("For somebody
you only need to know through another person, like a colleague's partner or a friend's child.") with
the web's three lines. "Make a partial contact" asks for confirmation with the web's wording, then the
contact is partial: their page shows the "Partial contact" badge and People no longer lists them under
Everybody.

**Why this priority**: It keeps the list of people to the ones the person cares about, and is one call
with a confirmation.

**Independent Test**: For Judy Geller, Edit, "Make a partial contact", confirm: her page shows "Partial
contact", People lists her only under Partial contacts after a refresh, the web agrees.

**Acceptance Scenarios**:

1. **Given** a full contact, **Then** the section shows the web's title, lead and three lines, and an
   active "Make a partial contact" button.
2. **Given** the button tapped, **Then** a dialog asks "Make :name a partial contact?" with the web's
   explanation, adding that they will be found only under Partial contacts or in search when they have
   no relationship.
3. **Given** the confirmation, **When** the instance answers, **Then** the edit screen shows the contact
   as partial (the section is gone) and their page shows the "Partial contact" badge.
4. **Given** the contact representing the person, or an archived contact, **Then** the button is
   inactive and the web's reason is shown and read with it.
5. **Given** a partial contact, **Then** the section is not shown, as on the web.

---

### User Story 5 - Move a contact to another template (Priority: P3)

When the account offers more than the template the contact uses, a Template section says which
template (and version, when there are several) the contact uses and lists the account's active
contact templates, with their published versions. Choosing another one shows, before anything changes,
what the change would do: the answers going to Unused answers, those coming back, the reminders that
stop or run again, "No data will be lost.". "Change template" applies it; Cancel leaves the contact as
it was.

**Why this priority**: The least frequent change, and the most involved to read on a phone; it comes
last.

**Independent Test**: For a contact on "Default contact", choose "Colleague": the preview lists what
moves; confirm: the contact's page shows the tabs of "Colleague" and the web shows the same template.

**Acceptance Scenarios**:

1. **Given** the account has only the template version the contact already uses, **Then** the Template
   section is not shown, as on the web.
2. **Given** several templates, **Then** the section names the current one ("Template used for :name")
   and lists every active contact template in the account's order; a template with several published
   versions lists them, newest first, the newest marked "Latest", the others with their month; the
   current one is ticked.
3. **Given** another template or version chosen, **Then** the app shows the instance's preview with the
   web's headings ("Information moving to Unused answers", "Information coming back", "Reminders that
   stop", "Reminders that run again"), "No data will be lost.", and "Change template" and Cancel.
4. **Given** the preview, **When** "Change template" is tapped, **Then** the contact moves, the edit
   screen names the new template, and the contact's page shows the new template's tabs.
5. **Given** the instance refuses the template (turned off meanwhile, nothing published), **Then** its
   reason shows and "Change template" stays inactive.
6. **Given** the contact's template was deleted, **Then** the section says "A template that was deleted"
   as its current template.
7. **Given** "Read more", **Then** the web's five consequences of changing a template show, and "Show
   less" hides them again.

### Edge Cases

- **Contact deleted or moved on the web** while the edit screen is open: saving or deleting says the
  contact cannot be found and offers to go back to People.
- **Edit tapped while the contact screen shows its offline copy**: the edit screen opens filled from
  that copy and says it may not be up to date; since only changed parts are sent, a part changed on the
  web meanwhile is not overwritten unless the person changed it too.
- **A name written several ways** (another script, a pronunciation): the fields hold the way the
  contact is shown under; the other ways stay as they are, and the screen says they are edited on the
  web.
- **A partial or archived contact**: its name and photo can be edited and it can be deleted like any
  other; an archived one cannot be made partial (US4).
- **A photo taken with the camera larger than 5 MB**: the app does not shrink it itself; it says the
  photo is too big, as the web does.
- **A section's change while another is in progress** (a photo uploading while the name is saved): each
  section shows its own progress and result; one section's error never clears what is typed in another.
- **Many templates or versions**: the list scrolls; long names wrap.
- **Two quick taps** on any save or confirm action: one request only.
- **Rate limit** (sixty requests a minute): the instance's "try again in a moment" message, as
  elsewhere; nothing typed is lost.
- **Session ended** while editing: the app signs out as everywhere else; what was typed is lost with
  the session.
- **Largest font and display size**: fields, labels, help and errors wrap; the screen scrolls; the
  Save button stays reachable above the keyboard.
- **Light and dark**: the delete section and its button meet contrast and do not rely on red alone to
  say they delete.

## Requirements *(mandatory)*

### Functional Requirements

**Edit screen**

- **FR-001**: The Edit button of the contact's screen MUST be active and open an "Edit contact" screen
  for that contact, with the web's title and description, and the web's sections in its order: Photo,
  Change the name, Template, Keep as a partial contact, Delete contact.
- **FR-002**: The screen MUST show, as the web's "Change the name" panel, the fields Prefix, First name,
  Middle name, Last name, Suffix, Nickname and Name before marriage, filled with the contact's current
  values.
- **FR-003**: "Save the name" MUST send only the parts the person changed, clearing a part emptied,
  and MUST NOT send anything when nothing changed.
- **FR-004**: The app MUST NOT check the name itself beyond what the fields allow typing; the
  instance's refusals MUST show under the field concerned, with the instance's words.
- **FR-005**: After a successful save, the contact's screen MUST show the name as the instance answers
  it, and People, Search and the vault dashboard MUST show it when they next load or refresh.
- **FR-006**: Leaving the screen with unsaved changes MUST ask before discarding them.

**Photo**

- **FR-007**: The Photo section MUST show the contact's face and let the person choose a photo from the
  phone or take one with the camera, and, when the contact has a photo, remove it after a confirmation.
- **FR-008**: The app MUST refuse, before sending, a file that is not JPEG, PNG or WebP or is over 5 MB,
  with the web's wording; every other refusal is the instance's.
- **FR-009**: After a photo is put or removed, the contact's face MUST follow on their screen at once,
  and on People, Search and the dashboard when they next load.

**Partial contact**

- **FR-010**: For a full contact, the edit screen MUST show the web's "Keep :name as a partial contact"
  section; making the contact partial MUST ask for confirmation with the web's wording; the button MUST
  be inactive with the web's reason for the contact representing the person and for an archived
  contact. For a partial contact, the section MUST NOT show.

**Template**

- **FR-011**: The Template section MUST show only when the account offers a contact template version
  other than the one the contact uses, and MUST list the account's active contact templates that have
  a published version, in the account's order, with their published versions when there are several.
- **FR-012**: Choosing another template or version MUST show the instance's preview of the change
  before anything is changed, and MUST change it only on "Change template".
- **FR-013**: After a change of template, the contact's screen MUST show the pages of the new template.

**Deletion**

- **FR-014**: The edit screen MUST end with the web's "Delete contact" section: its explanation and a
  "Delete the contact" button, inactive with the instance's reason for the contact representing the
  person.
- **FR-015**: Deleting MUST ask for confirmation in a dialog naming the contact, with the web's wording,
  before anything is sent.
- **FR-016**: After a deletion, the app MUST open the vault's People list with the web's message, MUST
  remove the edit and contact screens from the way back, and MUST erase the contact's own copy kept on
  the phone.

**Writing rules**

- **FR-017**: Every change made from the edit screen (name, photo, partial, template, deletion) MUST
  reach the instance; offline, nothing is written, what was typed or chosen is kept and the screen
  says the instance cannot be reached (Principle VIII). No write is queued.
- **FR-018**: A change in progress MUST be shown in its own section, and further taps on the same
  action MUST NOT send a second request.
- **FR-019**: Every text MUST be in English and French, reusing the web's wording and translations.

**Accessibility**

- **FR-020**: Every field MUST have a visible label read by TalkBack, errors MUST be announced and tied
  to their field, every dialog MUST take focus and return it on close, every inactive button
  (delete, make partial, change template) MUST be read with its reason, and the template list MUST say
  which choice is current and the preview MUST be read in its visual order.

### Key Entities

- **Contact photo**: the picture the contact is drawn as, or none (initials on their colour).
- **Template choice**: an active contact template of the account and its published versions (number,
  when published, which is the latest), and the one the contact uses.
- **Template change preview**: what moving the contact would do: answers set aside or brought back,
  reminders stopped or restarted, how many sensitive ones are not named.
- **Contact name**: the parts of the way a contact is shown (prefix, first, middle, last, suffix) plus
  nickname and name before marriage; each may be empty.
- **Contact**: whether they represent the person (cannot be deleted), whether partial or archived;
  deletion sends them to the vault's trash for 30 days.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A person corrects a contact's name from the phone in under 30 seconds, without the web.
- **SC-002**: After a save or a deletion, the web shows the same result as the app, every time.
- **SC-003**: No save or deletion is ever sent twice from repeated taps, and none is lost silently
  offline: each either reaches the instance or says it did not.
- **SC-004**: With TalkBack on, a person can change a name, hear an error, put a photo, make a contact
  partial, change a template after hearing its preview, and delete a contact, without sighted help.
- **SC-005**: A photo of up to 5 MB taken on the phone shows as the contact's face in under 10 seconds
  on a usual mobile connection.

## Assumptions

- Name order (given name first or family name first) is left as the instance has it; changing it is
  out of scope.
- The contact's screen is refreshed from the instance after a save; the other screens refresh on their
  usual triggers.
- After a deletion, People shows its list from the instance; a contact deleted elsewhere and still in a
  copy read offline is the existing "cannot be found" case.
- Restoring a deleted contact from the trash stays on the web, and so does making a partial contact
  full again (on the web it is offered on the contact's page, not on the edit page).
- Uploads being off for the account is known only when the instance refuses one; the app does not hide
  the photo controls beforehand.
- The photo is sent as chosen; cropping it square is the instance's job, as on the web.
- The edit screen reads the template lists from the instance when it opens; online only, since it
  leads to writes (Principle VIII's exception for writes). Offline, the Photo, Template and partial
  sections say the instance cannot be reached; the name fields still open from the contact's copy.
- The More options menu of the contact's screen stays as it is.
