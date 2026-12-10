# Feature Specification: Default instance address my.monicahq.com

**Feature Branch**: `2026-12-10-default-instance-url`

**Created**: 2026-12-10

**Status**: Draft

**Input**: User description: "je veux que l'url par defaut de la connexion et registration soit
my.monicahq.com"

**Builds on**: `specs/001-welcome-screen` (the instance sheet, "Reset to default", an empty field
saving the default address) and `specs/002-multi-instance-auth` (sign-in and registration go to the
instance chosen on the welcome screen, FR-009: the official instance is the default).

**Changes**: Those specs named `https://app.monicahq.com` as the default instance, while the app
still shipped a local test address (`https://monica.test`) as its default. The official hosted
service is `https://my.monicahq.com`; this feature makes it the default everywhere the default
applies.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Log in to the hosted service without typing an address (Priority: P1)

A person who has an account on the hosted Monica service installs the app and taps "Log in". The
browser opens on the sign-in page of `my.monicahq.com`, without them ever opening the instance
sheet. The welcome screen says which instance they are about to use: `my.monicahq.com`.

**Why this priority**: Most people use the hosted service. Today the app points at an address that
does not exist outside a developer's machine, so nobody can sign in without first typing an address.

**Independent Test**: On a fresh install, open the app, read the instance shown on the welcome
screen, tap "Log in" and check the browser opens on `my.monicahq.com`.

**Acceptance Scenarios**:

1. **Given** a fresh install, **When** the welcome screen appears, **Then** it says the instance is
   `my.monicahq.com`.
2. **Given** a fresh install, **When** the person taps "Log in", **Then** the browser opens the
   sign-in page of `https://my.monicahq.com`.
3. **Given** the person signs in there, **When** they come back to the app, **Then** they are signed
   in to `my.monicahq.com`, as with any other instance.

---

### User Story 2 - Create an account on the hosted service (Priority: P1)

A person without an account taps "Create an account" on a fresh install. The browser opens the
registration page of `my.monicahq.com`, and once their account exists they come back to the app
signed in.

**Why this priority**: Registration is the other entry of the welcome screen, and new people should
land on the hosted service by default, exactly like sign-in.

**Independent Test**: On a fresh install, tap "Create an account" and check the browser opens the
registration page of `my.monicahq.com`.

**Acceptance Scenarios**:

1. **Given** a fresh install, **When** the person taps "Create an account", **Then** the browser
   opens the registration page of `https://my.monicahq.com`.
2. **Given** the hosted service does not accept new accounts at that moment, **When** the person
   taps "Create an account", **Then** the app shows the same "doesn't accept new accounts" message
   it shows for any instance.

---

### User Story 3 - Return to the hosted service from a self-hosted instance (Priority: P2)

A person who had chosen their own instance opens the instance sheet and taps "Reset to default", or
empties the field and saves. The address becomes `https://my.monicahq.com`.

**Why this priority**: The way back to the hosted service must lead to the right address, but it is
used far less often than the first sign-in.

**Independent Test**: Save a self-hosted address, open the instance sheet, tap "Reset to default",
save, and check the welcome screen says `my.monicahq.com`.

**Acceptance Scenarios**:

1. **Given** the instance sheet is open on another address, **When** the person taps "Reset to
   default", **Then** the field shows `https://my.monicahq.com`, not yet saved.
2. **Given** the person emptied the field, **When** they save, **Then** the saved address is
   `https://my.monicahq.com`, after the same check as any other address.
3. **Given** the person is signed in to a self-hosted instance, **When** they reset to the default
   and save, **Then** the app asks to switch and sign out, as for any change of instance.

---

### Edge Cases

- A person who already saved an address of their own (self-hosted, or `monica.test` on a test
  device) keeps it: only people who never chose an address get the new default.
- A person already signed in keeps their session and their instance; nothing signs them out.
- The hosted service cannot be reached (no network, outage): the app shows the same messages as for
  any unreachable instance; it does not fall back to another address.
- Typing `my.monicahq.com` by hand, with or without `https://` or a trailing slash, saves the same
  address as the default.
- Debug builds keep `https://monica.test` as their default, so developers test against their local
  instance without setup; their "Reset to default" and empty field lead to `https://monica.test`.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The default instance address MUST be `https://my.monicahq.com` in release builds and
  `https://monica.test` in debug builds.
- **FR-002**: When the person never chose an instance, the welcome screen MUST show
  `my.monicahq.com` as the instance, and "Log in" and "Create an account" MUST use it.
- **FR-003**: "Reset to default" in the instance sheet MUST put `https://my.monicahq.com` in the
  field, and saving an empty field MUST save `https://my.monicahq.com`.
- **FR-004**: An address the person saved before this change MUST stay as it is, and an existing
  session MUST stay signed in.
- **FR-005**: The hosted service MUST go through the same checks, messages and sign-in and
  registration flows as any other instance; it gets no special treatment beyond being the default.
- **FR-006**: Examples of the default address in the app's texts, previews and documentation MUST
  read `my.monicahq.com` rather than `app.monicahq.com`, in English and French.
- **FR-007**: In debug builds, FR-002 and FR-003 MUST use `https://monica.test` instead.

### Key Entities

- **Instance**: the Monica server the app talks to, identified by its address. Its default address
  changes to `https://my.monicahq.com`; nothing else about it changes.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: On a fresh install, a person with a hosted account reaches the `my.monicahq.com`
  sign-in page in 1 tap, without opening the instance sheet.
- **SC-002**: On a fresh install, a new person reaches the `my.monicahq.com` registration page in 1
  tap.
- **SC-003**: 100% of people who had saved their own address before the update still use it after.
- **SC-004**: No screen, text or document of the app names `app.monicahq.com` as the default
  instance, and no release build uses `monica.test`.

## Assumptions

- `https://my.monicahq.com` is a Monica instance that supports signing in and registering from the
  app (it answers the app's instance check with what the app needs).
- The address saved by a person is kept on the device apart from the default, so changing the
  default only affects people who never chose one (as specified in `specs/001-welcome-screen`).
- No new text is needed: the welcome screen and the instance sheet already show whatever the default
  address is. Only examples in comments, previews and docs change.
- Only release builds reach people; debug builds are for development, so their different default
  is not visible to anyone outside the team.
- The design shows `app.monicahq.com`; the real hosted address `my.monicahq.com` takes precedence.
