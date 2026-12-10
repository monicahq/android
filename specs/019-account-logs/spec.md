# Feature Specification: Account Logs

**Feature Branch**: `2026-12-10-account-logs`

**Created**: 2026-12-10

**Status**: Draft

**Input**: User description: "je veux que dans les settings de l'app, on gere maintenant l'onglet
https://monica.test/settings/account/logs comme dans le web"

**Builds on**: `specs/017-settings-menu-profile` (the settings drawer, where **Logs** is listed in the
**You** group and is today disabled with "Coming soon"), `specs/018-account-preferences` (latest
settings screen, same patterns) and `specs/004-offline-reading` (offline copies).

**Web app reference** (Monica repo):
- `resources/views/app/settings/account/logs/index.blade.php` (the Logs page: sections Activity and
  Emails sent), `_log-row.blade.php` (one entry), `_email-sent-row.blade.php` (one email, opened in
  place), `emails.blade.php` (the "Emails sent" page reached by "Browse all emails").
- `app/ViewModels/Settings/Account/Logs/LogsViewModel.php` (activity a few entries at a time with
  "load more", the five latest emails and whether there are more), `EmailsSentViewModel.php`.
- API: `resources/docs/api/08-logs.php` (`GET /logs`, `GET /logs/{log}`) and
  `resources/docs/api/09-emails-sent.php` (`GET /emails-sent`, `GET /emails-sent/{emailSent}`, the
  latter the only one carrying the email's copy).

**What the web page holds**:
1. Section **Activity** — "Every action that touched this account, newest first, with where it came
   from." Each entry shows its author ("The system" for what the product did on its own), its action
   key (for instance `api_key_created`), its sentence ("Created the API key called Dundie awards
   bot"), when it happened (relative, the exact moment on hover), and the address it came from or "No
   address, so this was the application itself". An entry caused by an integration request links to
   it ("See the request"). More entries load at the end of the list. Empty: "Nothing has happened
   yet" / "Every change to your account is written down here, with the time it happened and the
   address it came from."
2. Section **Emails sent** — "If one you expected never arrived, look here first. An entry still on
   its way means the mail service has not confirmed it yet. No entry at all means it was never sent."
   The five latest emails, each with its subject, "To: address", a status badge (Delivered, On its
   way, Bounced, Marked as spam) and "Sent :time". Tapping one opens its copy with the note "We remove
   the links from this copy, since they have probably expired." "Browse all emails" leads to the page
   **Emails sent** ("Every email we sent to your account, most recent first. Open one to read what was
   sent."), which loads more at the end. Empty: "No email has been sent yet" / "The emails we send
   you, such as sign-in links and password changes, appear here once they are sent, with whether
   they arrived."

**What the API offers**: everything the page needs. Log entries come with the author, the action, the
readable sentence already in the person's language, the source, the address, the integration request
id and the moment; emails sent come with the subject, the address, the delivery status and its
moments, and the copy when one email is asked for. Both are read only and paged. No Monica change is
needed.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - See what happened on my account (Priority: P1)

From the settings drawer, the person taps **Logs** (no longer "Coming soon"). The Logs screen opens on
the Activity section: every action that touched the account, newest first, each with who did it, what
was done, when, and from which address. Scrolling to the end loads older entries.

**Why this priority**: The core of the page and the reason to open it: checking that nobody else did
something on the account, or finding when a change was made.

**Independent Test**: Open the drawer, tap Logs, compare the first entries with the web page of the
same account; scroll down and see older entries load until the first one ever recorded.

**Acceptance Scenarios**:

1. **Given** a signed-in person, **When** they open the drawer, **Then** Logs is enabled and tapping
   it closes the drawer and opens the Logs screen, Logs highlighted as current.
2. **Given** the screen opens, **Then** it shows the section Activity with the web's title and
   description, and the newest entries first, each with its author, action key, sentence, relative
   moment and address, worded as on the web, in English and French.
3. **Given** an entry the product made on its own, **Then** its author reads as the system and,
   having no address, it says "No address, so this was the application itself".
4. **Given** more entries than one page holds, **When** the person reaches the end of the list,
   **Then** the next ones load and are appended, with a visible and announced loading state, until
   none remain.
5. **Given** the account has no entry, **Then** "Nothing has happened yet" and its sentence are shown.
6. **Given** an entry, **Then** the exact date and time it happened can be read (shown or announced),
   not only the relative moment.

---

### User Story 2 - Check the emails Monica sent me (Priority: P1)

Above Activity, the section **Emails sent** shows the five latest emails sent on behalf of the account,
each with its subject, its recipient, whether it arrived and when it was sent. Tapping one shows the
copy that was sent. "Browse all emails" opens the full list.

**Why this priority**: It answers the most common support question ("my sign-in link never arrived")
directly from the phone.

**Independent Test**: Request a sign-in link on the web, open Logs on the phone, see the email at the
top with its status; open it and read its copy; tap "Browse all emails" and scroll the whole list.

**Acceptance Scenarios**:

1. **Given** the Logs screen, **Then** the section Emails sent shows the web's title and description
   and the latest five emails, most recently sent first, each with its subject, "To: address", a
   status (Delivered, On its way, Bounced, Marked as spam) and "Sent :time".
2. **Given** an email, **When** it is tapped, **Then** its copy is fetched and shown with the note "We
   remove the links from this copy, since they have probably expired."; tapping again hides it.
3. **Given** more than five emails, **Then** "Browse all emails" is shown and opens the Emails sent
   screen, which lists every email the same way, loads more at the end, and returns to Logs with Back.
4. **Given** no email was ever sent, **Then** "No email has been sent yet" and its sentence are shown.
5. **Given** a status, **Then** it is conveyed by its word and not only by its colour.
6. **Given** an email without a subject or without a copy (written before the instance kept them),
   **Then** the row still shows and the missing part is left out without error.

---

### User Story 3 - Read the logs offline (Priority: P2)

Without a connection, the Logs and Emails sent screens show the last copy of what was loaded, say it
is not up to date and since when.

**Why this priority**: Required by the constitution for every screen showing instance data.

**Independent Test**: Open Logs once online and open an email, go offline, reopen Logs, see the same
entries and emails with the offline notice; open the same email and read its copy.

**Acceptance Scenarios**:

1. **Given** a copy and no connection, **When** Logs or Emails sent opens, **Then** it shows the copy
   and the offline notice with its date.
2. **Given** no connection, **When** the person reaches the end of the list, **Then** no more entries
   load and the screen says a connection is needed for older entries.
3. **Given** no connection, **When** an email whose copy was read before is opened, **Then** the saved
   copy is shown; an email never opened says a connection is needed.
4. **Given** no copy and no connection, **Then** the connection error is shown as on other screens.

---

### Edge Cases

- An action key the app has never seen: shown as it comes, with the sentence the instance wrote; it
  is never an error.
- An entry made by a person who has since left the account: the author is the address they had, as
  the instance writes it.
- An entry caused by an integration request: the web's "See the request" link is not shown, since the
  app has no integration activity screen yet; the rest of the entry is shown.
- New entries appear while the person scrolls: refreshing shows them at the top; loading more never
  shows an entry twice.
- An email whose delivery is reported out of order: the status is the one the instance gives.
- The copy of an email contains formatting: it is shown as readable text, keeping paragraphs and
  lists, with no link that can be followed.
- The person switches instance (multi-instance): the screens show the current instance's account only.
- The session expires or is revoked while on Logs: the app behaves as on every other screen.
- Largest font, long sentences, long addresses and action keys, IPv6 addresses, right-to-left
  sentences: everything wraps, nothing is cut, TalkBack reads each entry whole.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The drawer's **Logs** entry MUST be enabled and open the Logs screen, highlighted as
  current; the screen's top bar MUST be titled "Logs", open the drawer, and be left with Back to where
  the person was.
- **FR-002**: The Logs screen MUST show the sections Emails sent then Activity, with the web's titles,
  descriptions, empty states and wording in English and French, reusing the web's translations. The
  order differs from the web on purpose: Activity loads more while scrolling, so the five emails and
  "Browse all emails" placed after it could not be reached by TalkBack, Switch Access or a keyboard
  on a long history (research R9).
- **FR-003**: Each activity entry MUST show its author, its action key, its sentence as the instance
  writes it, its relative moment with the exact moment available, and its address or "No address, so
  this was the application itself".
- **FR-004**: Activity MUST be newest first and load older entries when the end is reached, until
  none remain, without duplicates or gaps.
- **FR-005**: Emails sent MUST show the five latest emails with subject, recipient, status word and
  sent moment, and "Browse all emails" when there are more.
- **FR-006**: Opening an email MUST show its copy as sent, as readable text without followable links,
  with the web's note about removed links; closing it MUST hide it.
- **FR-007**: The Emails sent screen MUST list every email, most recently sent first, loading more at
  the end, each openable as in FR-006, and return to Logs with Back.
- **FR-008**: Both screens MUST be read only: nothing in them changes the account.
- **FR-009**: Both screens MUST follow the offline rules: show the last copy (entries, emails and the
  copies already opened) with the not-up-to-date notice and its date; loading more or opening an
  email not yet read says a connection is needed.
- **FR-010**: A failed load MUST show the error and a way to retry, and keep what is already shown.
- **FR-011**: Every part of both screens MUST meet the constitution's accessibility rules (48 dp
  targets, section headings, each entry read as one item, the email's expanded or collapsed state,
  status not by colour alone, announced loading and errors, contrast in light and dark, largest font,
  reduced motion).

### Key Entities

- **Log entry**: author, action key, sentence, source, address (optional), integration request
  (optional), moment. Belongs to the account on one instance; never changes.
- **Email sent**: subject (optional), recipient address, delivery status (delivered, on its way,
  bounced, marked as spam), sent moment (optional), copy (optional, only when one email is read).
  Belongs to the account on one instance.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: From the vault list, a person reaches the account's activity in 2 taps and an email's
  copy in 1 more.
- **SC-002**: For the same account, the entries and emails shown match the web page in order, author,
  sentence, address, status and moment, 100% of the time.
- **SC-003**: A person can scroll back to the very first entry of an account with thousands of entries
  without the list stalling or repeating an entry.
- **SC-004**: With TalkBack, every entry, email, status, opened copy, loading state and error is
  announced with its full content, and every action can be completed.
- **SC-005**: Offline, both screens show what was last loaded with the notice, and nothing is shown as
  current when it is not.

## Assumptions

- The API's logs and emails-sent endpoints are used as they are; no Monica change is needed. The
  emails listed are those of the account, as the API returns them.
- The integration activity link ("See the request") is left out until the app has an integration
  activity screen; it is a later feature.
- The source of an entry (web, api, mcp…) is not shown, as on the web; the address and the author
  already say where it came from.
- The relative moment is written by the app from the entry's moment, in the app's language; the
  sentence is written by the instance in the account's language, as the API returns it.
- The copy of an email is shown as text, not as a web page (the constitution forbids WebView UI).
- Pull to refresh reloads the newest entries and emails, as on other list screens of the app.
- Unit tests cover the Logs and Emails sent ViewModels (first load, load more, end of list, empty,
  errors, offline, opening an email online and offline) and the repository; screens stay stateless
  and are checked with previews and by hand (no UI tests).
