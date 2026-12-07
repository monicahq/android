# Research: Edit and Delete a Contact

## R1. A screen, not a sheet

- **Decision**: a full-screen destination `ContactEditDestination(vaultId, contactId)` above the
  contact's screen, with a top bar (back, title "Edit contact"), the description, then the sections.
- **Rationale**: the web's edit page is a page; five sections with fields, a template list and a
  preview do not fit a sheet, and a destination gets back handling, rotation and process death for free.
- **Alternatives**: a bottom sheet like "Add a reminder" (too much content); one screen per section
  (more navigation than the web).

## R2. One view model, a state per section

- **Decision**: `ContactEditViewModel` exposes one `ContactEditUiState` holding `contact` (loading,
  loaded from instance or copy, not found, failed), `name` (fields, baseline, saving, errors), `photo`,
  `template`, `partial`, `deletion` sub-states and one `dialog` (none, discard, remove photo, make
  partial, delete). A write in a section only touches its own sub-state (spec edge case "a section's
  change while another is in progress").
- **Rationale**: Principle II (one `StateFlow`), Principle IV (every decision in the view model), and
  independent failures per section as the dashboard does.

## R3. What is sent for a name

- **Decision**: a pure `ContactName.changesFrom(baseline)` builds the JSON body with only the fields
  whose trimmed text differs; an emptied field is sent as `null`; nothing changed sends no request and
  closes. Field lengths are capped when typing (50 for prefix and suffix, 255 otherwise) with
  `maxLength`-like filtering only; every other refusal is the instance's 422, mapped by field key
  (`prefix`, `first_name`, …) to the field.
- **Rationale**: FR-003/FR-004; "Send only the parts that change" in the API, which also protects a
  part changed on the web meanwhile (spec edge case on the offline copy).
- **Name written several ways**: `name_representations` with more than one entry sets
  `ContactHeader.otherNameWays`; the section then adds one line saying the other ways are changed on the
  web (new string, EN and FR).

## R4. Photo: picker, camera, checks, upload

- **Decision**:
  - "Choose a photo": `ActivityResultContracts.PickVisualMedia(ImageOnly)` (the system Photo Picker; no
    permission).
  - "Take a photo": `ActivityResultContracts.TakePicture` into a `FileProvider` URI of
    `cache/opened-files/camera.jpg`, the folder already erased with the offline copy (spec 011). The app
    declares no camera permission, so none is asked; `ActivityNotFoundException` becomes the "no app can
    take a photo" message.
  - A `PhotoSource` (Android implementation over `ContentResolver`, a fake in tests) answers the type
    (`getType`) and reads at most 5 MB + 1 byte. Not JPEG/PNG/WebP → "The photo must be a JPEG, PNG or
    WebP image." (new string: the web only filters the file chooser); over 5 MB → "The photo must be under 5 MB." Both before sending.
  - `ApiClient.postFile(path, field = "avatar", bytes, mediaType)` sends `multipart/form-data`; retried
    once after a renewal like `post` (the bytes are in memory, so the body can be built twice).
  - The camera file is deleted after the upload ends or the screen is left.
  - After a put or a removal, `AvatarRepository.forget(url)` drops the cached face, so every screen
    fetches the new one (the address does not change).
- **Uploads off**: the instance answers 404 on the avatar route while the contact exists. The
  repository maps a 404 of `POST …/avatar` to `PhotoResult.UploadsOff` when the contact still reads
  (one `GET` of the contact), else to not found.
- **Alternatives**: `GetContent` (older picker, shows files); declaring `CAMERA` (needless permission);
  shrinking camera photos (not on the web; flagged in the spec checklist as a clarify candidate).

## R5. Deletion and where it lands

- **Decision**: `ContactRepository.delete(vaultId, contactId)` → `DELETE`; on 204 and on 404 the
  contact's parts are removed from the copy, `ContactChanges.changed(vaultId)` is said, and the edit
  screen asks to show People. `SignedInApp` then calls `showVault(vaultId)` and navigates to
  `PeopleDestination(vaultId, deletedName = name)`, so back from People reaches the dashboard and never
  the deleted contact. `PeopleViewModel` shows ":name is deleted." / "Nothing they took part in went
  with them." once (a flag in its `SavedStateHandle`).
- **Me contact**: `ContactHeader.isMe` disables the button with the web's sentence; a 422 from the
  instance shows its message (in case the app's copy is stale).

## R6. Template choices

- **Decision**: `TemplateRepository.contactTemplates()` reads every page of `GET /templates`, keeps
  `applies_to == contact`, `is_active`, `published_version_number != null`, in `position` order, then
  reads `GET /templates/{id}/versions` for each kept template and keeps `status == published`, newest
  first. The current choice is the version whose id equals the contact's `structure_version_id`. A pure
  `templateChoices(...)` builds the section: shown only when another version exists; labels "Version
  :number" when a template has several, "Latest" on the newest and the month (`MMMM yyyy`, locale) on
  the others; current template name from the contact's `template_name`, or "A template that was
  deleted" when null.
- **Rationale**: the contact object names the template but not its id; mapping the version id is the
  only exact way. Requests: one or two pages of templates plus one per active contact template, read
  only when the edit screen opens and not kept offline.
- **Preview**: `GET …/template-preview?template=…[&structure_version_id=…]`, grouped by a pure function
  into the web's four headings (empty groups hidden), `hidden_count` > 0 adds one line (new string)
  saying how many sensitive answers or reminders are not listed. A 422 shows its `template` message and
  keeps "Change template" inactive. `PUT …/template` with the same pair applies it; the section then
  reloads.

## R7. Partial

- **Decision**: section shown when `!isPartial`; inactive with the web's sentence when `isMe` or
  `isArchived`; the dialog adds the "has no relationship" sentence when the contact's relationships part
  (already read by the contact screen, from the copy or the instance) is empty. `PUT …/partial` with
  `partial: true`; success updates the header and hides the section.

## R8. Telling the contact screen

- **Decision**: after any successful change, the edit screen sets `contact_edited = true` on the
  previous entry's `SavedStateHandle`; `ContactRoute` collects it and calls `viewModel.edited()`, which
  reloads the header and pages, then clears the flag. Name, photo and partial changes also replace the
  header in the copy and say `ContactChanges.changed(vaultId)` so People and the dashboard read again.
- **Alternatives**: having `ContactViewModel` listen to `ContactChanges` (it would reload after its own
  favourite change too); a shared repository flow (no other consumer).

## R9. Unsaved changes and leaving

- **Decision**: back (top bar, system back, Cancel) with changed name fields opens "Discard your
  changes?" (Discard / Keep editing); without changes it closes. Photo, partial, template and deletion
  are instant actions with their own confirmation, so they never leave anything unsaved.

## R10. Offline

- **Decision**: the screen shows the contact from the copy with the usual "not up to date" notice;
  Photo, Template and partial sections show "The instance cannot be reached." with Try again; the name
  fields are editable when the copy has the name parts (older copies have none: the section then asks
  for a connection). Every write returns `Failed(Offline)` and the section keeps its input and says so.
