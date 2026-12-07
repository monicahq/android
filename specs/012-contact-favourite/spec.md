# Feature Specification: Mark a Contact as a Favourite

**Feature Branch**: `2026-12-07-contact-favorite`

**Created**: 2026-12-07

**Status**: Draft

**Input**: User description: "ajoute la possibilité de pouvoir marquer un contact en favori en
cliquant sur l'étoile située dans l'avatar, sur la page de détail du contact."

**Builds on**: `specs/009-contact-page`, whose header shows the contact's face with a star badge
only when the contact is a favourite, as decoration (its FR-003). This feature turns that star into a
control, shown for every contact, that marks or unmarks the contact as a favourite.

**Web app reference**: `resources/views/app/vaults/contacts/_favourite.blade.php`,
`app/Http/Controllers/App/Vaults/ContactFavouriteController.php` and
`app/ViewModels/Vaults/ContactViewModel.php` (`favouriteLabel`) in the Monica repo. On the web, the
star button sits at the bottom corner of the portrait on every contact's page: an outlined star on a
plain disc when the contact is not a favourite, a filled star on an amber disc, with an amber ring
around the portrait, when they are. Its label is "Add :name to favourites" / "Remove :name from
favourites", and after the change the page says "Marked as a favourite." or "No longer a
favourite.". API: `PUT /api/v1/vaults/{vault}/contacts/{contact}/favourite` with `favourite`
(true or false), answering the contact as it now reads (`resources/docs/api/06-contacts.php`, "Mark a
favourite"). Sending the state the contact is already in is allowed and changes nothing. No new
endpoint is needed.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Mark a contact as a favourite from their page (Priority: P1)

On a contact's screen, the person sees a star at the bottom corner of the contact's face, outlined
when the contact is not a favourite. They tap it. The star shows it is working, then turns filled and
amber, a short message says "Marked as a favourite.", and the contact now appears among the vault's
Favourites (People list and vault dashboard) the next time those screens show.

**Why this priority**: Favourites are how somebody keeps the handful of people they open every week
one step away. Today the app shows who is a favourite but gives no way to choose them, so the person
has to go to the web app for it. The contact's page is where the person already is when they think
"I want them closer".

**Independent Test**: For Chandler Bing, not a favourite, open his page: an outlined star sits on his
face. Tap it: the star becomes filled, "Marked as a favourite." shows, and going back to People with
the Favourites filter lists Chandler; the web app shows him as a favourite.

**Acceptance Scenarios**:

1. **Given** a contact who is not a favourite, **When** their page opens, **Then** an outlined star
   shows at the bottom corner of their face, named "Favourite" to accessibility services and
   announced as a toggle that is off.
2. **Given** that page, **When** the star is tapped, **Then** the star shows it is working and cannot
   be tapped again until the instance answers (disabled, "Saving…"); on success it becomes the filled
   favourite star, "Marked as a favourite." is shown and announced, and the toggle is announced as on.
3. **Given** the contact was marked, **When** the person goes back to the People list or the vault
   dashboard, **Then** those screens show the contact among the favourites once they refresh.

---

### User Story 2 - Remove a contact from the favourites (Priority: P1)

On the page of a contact who is a favourite, the person taps the filled star. It shows it is working,
then turns back to the outlined star, and "No longer a favourite." is shown.

**Why this priority**: A choice that cannot be undone from the same place is a trap; marking and
unmarking are the same control and ship together.

**Independent Test**: For Chandler Bing, favourite, open his page and tap the filled star: it becomes
outlined, "No longer a favourite." shows, and the Favourites filter of People no longer lists him.

**Acceptance Scenarios**:

1. **Given** a favourite contact's page, **When** the star is tapped, **Then** after the instance
   accepts, the star is outlined, "No longer a favourite." is shown and announced, and the contact no
   longer counts among the favourites elsewhere in the app once those screens refresh.

---

### User Story 3 - Keep the true state when the instance cannot be reached (Priority: P2)

When the phone is offline, the instance cannot be reached, or the instance refuses or answers
unexpectedly, the star stays as it was and a message says, in the app's existing words, that the
change could not be made. Tapping the star again retries.

**Why this priority**: Writes reach the instance first (constitution, Principle VIII). A star that
claims a favourite the instance does not know about would lie on every other screen and device.

**Independent Test**: With the phone in airplane mode, open a contact's page (its offline copy) and
tap the star: it stays as it was and a message says the instance can't be reached. Turn the network
back on and tap again: the change is made once.

**Acceptance Scenarios**:

1. **Given** no connection, a timeout or a server error, **When** the star is tapped, **Then** the
   star returns to the state it had, the matching message is shown and announced, and nothing is
   changed in the offline copy.
2. **Given** the screen shows its offline copy (marked as not up to date), **Then** the star still
   shows the last known state and remains tappable; tapping it tries the instance as above.
3. **Given** the session ends during the request (renewal refused), **Then** the app behaves as for
   every other request: back to sign-in, nothing kept.

---

### Edge Cases

- The contact was changed elsewhere meanwhile (already a favourite on the web, the app still showing
  the outlined star): tapping sends "mark as favourite", the instance accepts it without change, and
  the star shows the state the instance answers.
- The contact is the person themselves ("You"), partial or archived: the star works the same; the
  instance decides, and a refusal is shown in its own words.
- Two quick taps: the second is ignored while the first is in progress.
- The person leaves the screen before the answer: the change may or may not be made; the next opening
  of the page shows the truth from the instance.
- Rotation, dark theme, font size at 200%, a small screen: the star stays at the corner of the face,
  keeps a touch target of at least 48 dp, and its state survives rotation.
- The contact has a photo rather than initials: the star sits over the photo's corner the same way,
  with a disc behind it so it stays visible on any picture.
- The confirmation and error messages are announced by TalkBack without moving focus off the star.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The header of a contact's screen MUST show, at the bottom corner of the contact's face,
  a star control for every contact: an outlined star on a plain disc when the contact is not a
  favourite, a filled amber star when they are, following the web app's look.
- **FR-002**: The star MUST be a toggle with one fixed accessible name, "Favourite", and its on/off
  state MUST say whether the contact is a favourite (the standard Android toggle pattern; a name that
  changes with the state *and* a checked state would contradict each other). While the instance
  answers, it MUST be disabled and say "Saving…". The name heading MUST stop repeating "Favourite"
  once the star itself says it.
- **FR-003**: Tapping the star MUST ask the instance to set the contact's favourite mark to the
  opposite of what the screen shows, and MUST show progress and ignore further taps until the
  instance answers.
- **FR-004**: On success, the header MUST show the favourite state the instance answers, and "Marked
  as a favourite." or "No longer a favourite." MUST be shown and announced.
- **FR-005**: On success, the contact's offline copy MUST be updated with the new state, and the
  People list and the vault dashboard MUST show the new state when they are next shown or refreshed.
- **FR-006**: Without a connection, on a timeout, a refusal or a server error, the star MUST keep the
  state it had before the tap, and the matching message MUST be shown and announced, in the app's
  existing words for these failures (the instance's own message for a refusal). Nothing is written to
  the offline copy before the instance accepts the change (Principle VIII: writes stay online).
- **FR-007**: The star MUST stay tappable when the screen shows its offline copy; a tap then tries the
  instance as in FR-003 and FR-006.
- **FR-008**: Every text MUST be in string resources, in English and French, using the web app's
  words: "Favourite" / "Favori", "Saving…" / "Enregistrement…", "Marked as a favourite." / "Cette
  personne est dans vos favoris.", "No longer a favourite." / "Cette personne n’est plus dans vos
  favoris.". The web's "Add/Remove :name to/from favourites" labels are not used: see FR-002.
- **FR-009**: The star MUST meet WCAG 2.2 AA on mobile: a touch target of at least 48 dp (the visible
  disc may stay smaller), contrast of at least 3:1 for the star against its disc and of the disc
  against the face in light and dark themes, its state not given by colour alone (outlined versus
  filled), usable with TalkBack, a keyboard and switch access, and at 200% font size.

### Key Entities

- **Contact**: the person shown on the screen; this feature reads and changes one attribute, whether
  they are a favourite. The instance holds the truth; the app's offline copy mirrors it after each
  accepted change.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: From a contact's page, a person marks or unmarks them as a favourite in one tap, and
  sees the result in under 2 seconds on a normal connection.
- **SC-002**: In 100% of failed attempts (offline, timeout, refusal, server error), the star shows the
  same state as before the tap and a message explains why.
- **SC-003**: After a change in the app, the web app and the app's People list and dashboard show the
  same favourite state for that contact once refreshed, every time.
- **SC-004**: With TalkBack on, a person can find the star, hear its name and whether it is on or off,
  change it, and hear the confirmation, without sighted help.

## Assumptions

- The star changes only once the instance has accepted (no optimistic switch): the request is short,
  and this keeps the screen truthful and the code simple. A brief working state covers the wait.
- Every person who can open a contact can change their favourite mark, as on the web and in the API;
  no role check is added in the app.
- The favourite mark is per contact (shared by the vault), as the instance stores it.
- Marking favourites from the People list or the dashboard (for example by a long press) is out of
  scope; only the contact's page gets the control, as on the web.
- The amber ring the web app draws around a favourite's portrait is optional styling, left to the
  plan; the filled star alone must make the state clear.
- The endpoint `PUT /api/v1/vaults/{vault}/contacts/{contact}/favourite` exists on the supported
  Monica versions; no change to the Monica API is needed.
