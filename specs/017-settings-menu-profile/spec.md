# Feature Specification: Settings Menu and Profile

**Feature Branch**: `2026-12-08-contact-menu-profile`

**Created**: 2026-12-08

**Status**: Draft

**Input**: User description: "ajoute la possibilité d'avoir un menu dans l'app quand on clique sur le
contact, puis de faire le premier ecran gestion du profil, comme le montre le design:
https://claude.ai/code/artifact/ae5f801a-0796-4df0-bfe4-3099ed9f46f9 — Read the design's files from
that link. Match how it looks, using this codebase's own components and conventions."

**Builds on**: `specs/003-vaults-list` and `specs/006-vault-detail` (the account button with the
person's initials in the top bar of the vault list and of a vault, which today opens a bottom sheet
with the instance settings and Sign out) and `specs/004-offline-reading` (offline copies).

**Design reference** (canvas "Monica mobile — Réglages et profil", Android row):
- *Android — Settings menu*: a modal drawer from the start edge over a scrim. On top, the person's
  initials avatar (48), their name and their email address. Below, four groups with an uppercase
  caption: **You** (Profile, Security and access, Preferences, Notifications, Logs, Export and
  import), **Contacts and types** (Contacts and more, Keep in touch, Templates, Value lists,
  Relationship types, Life event types), **Possessions** (Locations, Possession types, Possession
  tags, Possession conditions), **Account** (Billing). Each entry has an icon and a label; the current
  one is highlighted.
- *Android — Profile*: a top bar with a menu button and the title "Profile". Four sections separated
  by a hairline: **Profile photo** (avatar 72, "Choose a photo", help text), **Details** (First name,
  Last name, "Save changes"), **Email address** (field with help "Change it and we will ask you to
  confirm the new one. We ask for a credential first.", "Save this address"), **Delete your account**
  (title in the danger colour, explanation, danger button "Delete your account").
- *Android — Delete your account*: a dialog "Delete your account?", its explanation, a "Your
  password" field ("Enter it to confirm it is you."), Cancel and a danger button "Delete my account".

**Web app reference** (Monica repo): `resources/views/app/settings/account/profile/index.blade.php`
(wording of every part), `app/Http/Controllers/App/Settings/Account/Profile/ProfileController.php`,
`PhotoController.php` (JPEG, PNG or WebP, up to 5 MB, 8192 px, behind the file-upload flag, remove),
`EmailController.php` (lowercase, unique, password or passkey confirmed first, the new address must be
confirmed from its inbox), `app/Http/Controllers/App/Settings/Account/AccountController.php`
(`DestroyAccount`, credential confirmed first, subscription stops). API today: `GET /me` and
`PUT /me` (first and last name only; "an `email` sent here is ignored").

**What the API lacks.** The JSON API cannot read or change the person's own photo, cannot change
their email address and cannot delete their account. As the constitution requires, this feature adds
them to Monica first (Story 0, FR-M-001 to FR-M-007).

## Clarifications

### Session 2026-12-08

- Q: What should this feature cover of the Profile design (photo, name, email, delete account), given
  the API only changes the name today? → A: The whole design. The missing endpoints are added to the
  Monica API in this feature.
- Q: The design's menu lists 17 entries and only Profile exists after this feature. What does the menu
  show? → A: Every entry of the design, in its groups. Entries whose screen is not built yet are shown
  disabled and say they are coming soon.
- "Clicking on the contact" is read as tapping the person's own account button (their initials in the
  top bar), which opens the menu instead of today's bottom sheet. Decided from the description and the
  design (the iOS board opens the same menu from the avatar).

## User Scenarios & Testing *(mandatory)*

### User Story 0 - The Monica API manages the person's own profile (Priority: P1, prerequisite)

A program holding a token for a person, or an assistant through MCP, can read, replace and remove the
person's profile photo, change the email address they sign in with, and delete their account, with
the same rules as the web app.

**Why this priority**: Without it the app can only change the name. The constitution forbids working
around a missing endpoint.

**Independent Test**: On an instance with these changes, with a token: upload a photo and read it
back, remove it; change the email address after giving the password and see it reported as not
confirmed; delete a test account after giving the password and see the token stop working.

**Acceptance Scenarios**:

1. **Given** a person without a photo, **When** a JPEG of 2 MB is sent, **Then** the profile says a
   photo exists and the photo can be read in the sizes the web offers.
2. **Given** a file of 6 MB, a GIF, or an account whose uploads are switched off, **When** it is
   sent, **Then** it is refused with the web's message and the stored photo is unchanged.
3. **Given** a new address and a wrong password, **When** the address is sent, **Then** it is refused
   and the address is unchanged; with the right password, it is saved, reported as not confirmed, and
   a confirmation is sent to it as on the web.
4. **Given** an address already used by another person, **When** it is sent, **Then** it is refused
   with the web's message.
5. **Given** the right password, **When** the account is deleted, **Then** everything it holds is
   gone exactly as from the web, its subscription stops, and every token of the person stops working.

---

### User Story 1 - Open the settings menu from my account button (Priority: P1)

From the vault list or inside a vault, the person taps their initials in the top bar. A menu slides in
from the start edge, shows who they are (initials, name, email address) and every settings entry of
the web app in its groups. They pick Profile; the entries not built yet are visibly disabled and say
they are coming soon. The instance settings and Sign out, which the bottom sheet offered, are still in
the menu.

**Why this priority**: It is the way into every settings screen, now and later.

**Independent Test**: Tap the account button on the vault list, check the header and the four groups,
check that only Profile, Instance settings and Sign out react, close the menu with the scrim, Back
and a swipe.

**Acceptance Scenarios**:

1. **Given** a signed-in person on the vault list or in a vault, **When** they tap their account
   button, **Then** the menu opens with their initials, name and email address and the groups You,
   Contacts and types, Possessions and Account, in the design's order, plus the instance settings and
   Sign out.
2. **Given** the menu is open, **When** they look at an entry not built yet, **Then** it is shown
   disabled with "Coming soon", and tapping it does nothing; TalkBack reads it as disabled.
3. **Given** the menu is open, **When** they tap Profile, **Then** the menu closes and the Profile
   screen opens.
4. **Given** the menu is open, **When** they tap the scrim, press Back or swipe it closed, **Then**
   it closes and they are where they were.
5. **Given** the menu is open, **When** they tap Sign out, **Then** the existing sign-out confirmation
   is asked, as from the sheet before.

---

### User Story 2 - Change my name (Priority: P1)

On Profile, the person sees their first and last name in the Details section, changes them and taps
"Save changes". The new name shows in the menu header and wherever the app shows who is signed in.

**Why this priority**: The first change people make to a profile, and the API already allows it.

**Independent Test**: Change the last name, save, reopen the menu and see the new name; empty the
first name and see it refused.

**Acceptance Scenarios**:

1. **Given** the Profile screen, **When** it opens, **Then** First name and Last name hold the
   instance's values.
2. **Given** a changed name, **When** "Save changes" is tapped, **Then** the instance saves it, a
   confirmation is announced, and the menu header shows it.
3. **Given** an empty first name or a name over 255 characters, **When** it is saved, **Then** the
   instance's message is shown under the field, announced, and nothing else changes.

---

### User Story 3 - Choose or remove my profile photo (Priority: P2)

In the Profile photo section, the person sees their photo or, without one, their initials on a
coloured background. "Choose a photo" opens the system photo picker; the chosen photo is sent and
replaces the initials, in the menu header and the account button too. With a photo, "Remove the
photo" asks "Remove it for good?" first.

**Why this priority**: Shown first in the design, but the account works without it.

**Independent Test**: Choose a photo, see it on Profile, in the menu and on the account button;
remove it and see the initials back.

**Acceptance Scenarios**:

1. **Given** no photo, **When** a JPEG, PNG or WebP under 5 MB is chosen, **Then** it is sent, a
   progress is shown and announced while it is sent, and it replaces the initials everywhere.
2. **Given** a file over 5 MB or of another kind, **When** it is chosen, **Then** the app refuses it
   before sending, with the web's message ("The photo must be under 5 MB.").
3. **Given** an account whose uploads are switched off, **When** Profile opens, **Then** "Choose a
   photo" is disabled and the web's message says why.
4. **Given** a photo, **When** "Remove the photo" is confirmed, **Then** the photo is removed and the
   initials come back; **When** it is cancelled, nothing changes.

---

### User Story 4 - Change my email address (Priority: P2)

In the Email address section, the person types a new address and taps "Save this address". The app
asks for their password first, as the web asks for a credential. Once saved, the screen says the new
address must be confirmed from its inbox.

**Why this priority**: Rare, but it is where every sign-in link and security warning goes.

**Independent Test**: Change the address, give a wrong password then the right one, and see the
address saved and marked as waiting for confirmation.

**Acceptance Scenarios**:

1. **Given** a new valid address, **When** "Save this address" is tapped, **Then** a dialog asks for
   the password before anything is sent.
2. **Given** the right password, **When** it is confirmed, **Then** the address is saved and the
   screen says it must be confirmed from its inbox.
3. **Given** a wrong password, an invalid address or one already taken, **When** it is sent, **Then**
   the instance's message is shown at the right place (password in the dialog, address under its
   field) and the address is unchanged.
4. **Given** the address field unchanged, **Then** "Save this address" does nothing to the instance.

---

### User Story 5 - Delete my account (Priority: P3)

At the bottom of Profile, the person reads what deleting their account means and taps "Delete your
account". A dialog asks "Delete your account?", repeats that nothing can be recovered, and asks for
their password. "Delete my account" deletes it; the app ends the session as a sign-out does and goes
back to the welcome screen with a message saying the account is deleted.

**Why this priority**: Required for parity and for people's control over their data; used once.

**Independent Test**: On a test account, delete it with a wrong password (refused) then the right one
(gone, back on the welcome screen, offline copy erased).

**Acceptance Scenarios**:

1. **Given** the Profile screen, **When** "Delete your account" is tapped, **Then** the confirmation
   dialog opens with Cancel and "Delete my account", and Cancel changes nothing.
2. **Given** an empty password, **Then** "Delete my account" stays disabled.
3. **Given** a wrong password, **When** it is confirmed, **Then** the instance's message is shown in
   the dialog and nothing is deleted.
4. **Given** the right password, **When** it is confirmed, **Then** the account is deleted, its
   session and offline copy on the phone are erased, and the welcome screen says "Your account is
   deleted. Everything in it is gone."
5. **Given** the account pays for a subscription, **Then** the dialog also shows the web's line about
   the subscription stopping without refund.

---

### User Story 6 - Read my profile offline (Priority: P3)

Without a connection, the menu and the Profile screen show the last copy of the person's name, email
address and photo and say it is not up to date and since when. Every save, upload and deletion stays
online.

**Why this priority**: Required by the constitution for every screen showing instance data.

**Independent Test**: Open Profile once online, go offline, reopen it, see the copy and the notice;
try to save and see that a connection is needed.

**Acceptance Scenarios**:

1. **Given** a copy and no connection, **When** Profile opens, **Then** it shows the copy and the
   offline notice with its date.
2. **Given** no connection, **When** any save, upload or deletion is tried, **Then** the action is
   disabled or refused with a message that a connection is needed, and what was typed is kept.
3. **Given** no copy and no connection, **Then** the connection error is shown as on other screens.

---

### Edge Cases

- The instance does not have the new endpoints yet (older Monica): Profile still shows and saves the
  name; the photo, email and delete sections say the instance must be updated, and their actions are
  disabled.
- The session expires or is revoked while on Profile: the app behaves as on every other screen.
- The person switches instance (multi-instance): the menu and Profile show the person of the current
  instance only.
- The email address is changed on the web meanwhile: Profile shows the instance's value on next open.
- A name of 255 characters, a long email address, the largest font size: everything wraps, nothing is
  cut; the menu header's email ellipsises only visually and TalkBack reads it whole.
- The photo upload is interrupted: the previous photo stays and the error says so.
- Deleting the account while other phones are signed in to it: their tokens stop working and they
  return to the welcome screen on their next request.
- Account with no password (for instance passkey only): the instance refuses the email change and the
  deletion with its message, which the app shows; the web remains the way to do it.

## Requirements *(mandatory)*

### Functional Requirements (Monica: API, MCP, documentation)

- **FR-M-001**: The profile answer MUST say whether the person has a photo and give where to read it.
- **FR-M-002**: The API MUST let a token read the person's photo in the sizes the web serves, replace
  it with a JPEG, PNG or WebP of at most 5 MB and 8192 px, and remove it, with the web's rules and
  messages, behind the same file-upload switch.
- **FR-M-003**: The API MUST let a token change the person's email address only with the person's
  current password, refusing a wrong password, an invalid, non-lowercase-normalisable or taken
  address with the web's messages, and starting the same confirmation of the new address as the web.
- **FR-M-004**: The API MUST let a token delete the person's account only with the current password,
  running exactly what the web's deletion runs (including stopping a subscription), and every token of
  the person MUST stop working afterwards.
- **FR-M-005**: These actions MUST be rate limited like the web's credential checks, and MUST be
  written to the account log as the web's are.
- **FR-M-006**: No MCP tool is added: the password-guarded actions MUST NOT be offered to an
  assistant (it would need the person's password), and MCP has no user tools today (plan research R7).
- **FR-M-007**: The public API documentation and the OpenAPI document MUST describe each new endpoint
  and attribute; Monica's feature tests MUST cover each; the change follows Monica's own definition of
  done and is made in its own branch and pull request.

### Functional Requirements (Android app)

- **FR-001**: The account button in the top bar of the vault list and of a vault MUST open a modal
  navigation drawer from the start edge, replacing the account bottom sheet.
- **FR-002**: The drawer's header MUST show the person's photo or initials, their name and their
  email address.
- **FR-003**: The drawer MUST list the groups You, Contacts and types, Possessions and Account with
  the design's entries, labels, icons and order, each group under a caption marked as a heading.
- **FR-004**: Only Profile MUST be enabled among the design's entries; every other entry MUST be
  disabled, labelled "Coming soon", and exposed to TalkBack as disabled.
- **FR-005**: The drawer MUST also offer the instance settings and Sign out (with its existing
  confirmation), so nothing the bottom sheet offered is lost.
- **FR-006**: The drawer MUST close with the scrim, Back and a swipe, and MUST be reachable and
  closable with Switch Access and a keyboard.
- **FR-007**: The Profile screen MUST have a top bar titled "Profile" with a button that opens the
  drawer (Profile highlighted as current) and MUST be left with Back to where the person was.
- **FR-008**: Profile MUST show the sections Profile photo, Details, Email address and Delete your
  account, in that order, with the web's wording in English and French.
- **FR-009**: Details MUST save first and last name together through the existing profile update and
  update the name shown in the drawer and wherever the signed-in person's name appears.
- **FR-010**: The photo MUST be chosen with the system photo picker (no storage or media permission),
  checked for kind and size before sending, sent with a visible and announced progress, and removable
  after a confirmation.
- **FR-011**: Changing the email address MUST ask for the password in a dialog before sending, and
  after success MUST say the new address waits for confirmation from its inbox.
- **FR-012**: Deleting the account MUST go through the design's confirmation dialog asking for the
  password; on success the app MUST end the session as a sign-out does (tokens, offline copy and
  photos of that instance erased) and show the welcome screen with the deletion message.
- **FR-013**: The password typed for the email change or the deletion MUST NOT be stored, logged or
  kept in saved state, and MUST be cleared when the dialog closes.
- **FR-014**: Each refusal from the instance MUST be shown next to the field it concerns (or at the
  top of its section), announced to TalkBack, keeping what was typed.
- **FR-015**: When the instance lacks the new endpoints, the photo, email and delete actions MUST be
  disabled with a message that the instance must be updated; the name keeps working.
- **FR-016**: The drawer header and Profile MUST follow the offline rules: show the last copy with the
  not-up-to-date notice and its date; writes stay online and say a connection is needed.
- **FR-017**: Every screen and dialog of this feature MUST meet the constitution's accessibility rules
  (48 dp targets, headings, names and states, contrast in light and dark, largest font, reduced
  motion) and every text MUST be in English and French resources, reusing the web's translations.

### Key Entities

- **Person (user)**: who is signed in: first name, last name, email address, whether it is confirmed,
  whether a photo exists. Belongs to one account on one instance.
- **Profile photo**: an image of the person, or none (initials on a coloured background instead).
- **Settings entry**: a label, an icon, a group, and whether its screen exists in the app yet.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: From the vault list, a person reaches the Profile screen in 2 taps.
- **SC-002**: A person changes their name and sees it in the menu in under 30 seconds.
- **SC-003**: 100% of the menu entries of the design are shown; 100% of those not built are visibly
  and audibly disabled.
- **SC-004**: Every action of the Profile design (photo, name, email, delete) can be done from the
  phone without opening the web app, on an instance with the new Monica version.
- **SC-005**: With TalkBack, every control of the menu, Profile and both dialogs is announced with a
  name, a role and a state, and every action can be completed.
- **SC-006**: After an account deletion, no data of that account remains on the phone.
- **SC-007**: The API documentation and OpenAPI describe every new action, and Monica's tests
  cover each.

## Assumptions

- The Monica changes (Story 0) are made in the Monica repository (`../monica`) on its own branch and
  pull request, before the app's stories needing them; FR-015 covers instances without them.
- The credential asked by the API for the email change and the deletion is the account password, as
  in the design ("Your password"). Passkeys cannot be checked from the API; an account without a
  password does these from the web, which the instance's refusal says.
- The deletion asks for the password only (as the design), not also for typing the email address as
  the web does; the password is the stronger proof. `/speckit-clarify` may revisit it.
- Who may delete the account (for instance one person among several in an account) is decided by the
  instance; a refusal is shown like any other.
- The menu on Android follows the Android board of the design (modal drawer, menu button on Profile);
  the account button keeps the person's initials (or photo once set).
- Entries other than Profile get their screens in later features, each enabling its own entry.
- Unit tests cover the drawer's entries and state, the Profile ViewModel (load, each save, each
  refusal, offline, missing endpoints, deletion ending the session) and the repository; screens stay
  stateless and are checked with previews and by hand (no UI tests).
