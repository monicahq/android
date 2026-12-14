# Feature Specification: Client certificate (mTLS) for an instance

**Feature Branch**: `2026-12-14-mtls-client-certificate`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "implement https://github.com/monicahq/monica/issues/8203 and tell me
what the steps are for this." (Issue "mTLS support in the mobile apps": a Monica instance sits
behind a reverse proxy that requires a client certificate; the person wants to pick a certificate
when setting up the server and have the app use it from then on. Android keeps such certificates in
the system's "VPN & app user certificates" store.)

**Builds on**: `specs/001-welcome-screen` (the instance sheet), `specs/002-multi-instance-auth`
(checking an instance, signing in, one session per instance, isolation between instances) and
`specs/021-default-instance-url` (the default instance and "Reset to default").

**Web app**: nothing to read there: a client certificate is presented by the browser itself, so the
web app has no screen for it. This is a mobile-specific feature. No new API endpoint is needed: the
certificate only changes how the app reaches the instance, never what it asks.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Use an instance that requires a client certificate (Priority: P1)

A person runs Monica behind a reverse proxy that only lets in devices presenting a certificate. They
already installed their certificate on the phone (in the system's user certificates). In the
instance sheet they type their server's address, choose "Client certificate", pick their
certificate from the list Android shows, and save. The app checks the instance with that
certificate, then signs in and loads everything with it, as it does for any other instance.

**Why this priority**: Without it these instances are unreachable: every request is refused by the
proxy before it reaches Monica. It is the whole request of the issue.

**Independent Test**: Against a test server that refuses any connection without a trusted client
certificate, choose the certificate in the instance sheet, save, sign in and open the vaults. Repeat
without choosing it and check the app says the instance wants a certificate.

**Acceptance Scenarios**:

1. **Given** the instance sheet is open with a self-hosted address, **When** the person looks at it,
   **Then** it offers an optional "Client certificate" choice, which says "None" until one is
   chosen.
1a. **Given** the sheet shows the default instance (`my.monicahq.com`), or the person types its
   address, **When** they look at it, **Then** the "Client certificate" choice is not shown, and it
   appears as soon as the address becomes a self-hosted one.
2. **Given** the person taps "Client certificate", **When** Android shows its certificate chooser
   and they pick one, **Then** the sheet shows the name Android gives that certificate and an action
   to remove it.
3. **Given** an address that requires a certificate and a certificate was chosen, **When** the
   person saves, **Then** the check succeeds, the address and the certificate choice are saved
   together, and the sheet closes.
4. **Given** an instance saved with a certificate, **When** the person signs in, uses the app and
   renews their session, **Then** every call to the instance presents the certificate (check, token
   exchange and renewal, API calls, photos and files) and nothing needs to be chosen again.
5. **Given** an instance saved with a certificate, **When** the app is closed, the phone restarted
   and the app reopened, **Then** the certificate is still used without choosing it again.
6. **Given** the person has no certificate installed on the phone, **When** they tap "Client
   certificate", **Then** Android's chooser lets them install one, and the app says nothing was
   chosen if they leave without picking.

---

### User Story 2 - Clear messages when the certificate is the problem (Priority: P1)

When the proxy refuses the connection, the person is told that the certificate is the cause and
what to do, instead of the generic "can't reach your instance".

**Why this priority**: With a proxy, a missing, expired or untrusted certificate looks like a dead
server. Without a precise message people cannot tell whether to fix the server, the certificate or
the app.

**Independent Test**: Against test servers that refuse the connection for each reason, check the
message the sheet and the signed-in screens show.

**Acceptance Scenarios**:

1. **Given** the instance requires a certificate and none is chosen, **When** the person saves or
   uses the app, **Then** the message says the instance requires a client certificate and offers
   to choose one.
2. **Given** a certificate was chosen but the instance does not accept it (expired, not trusted by
   the proxy, wrong one), **When** the connection is refused, **Then** the message says the
   certificate was not accepted and offers to choose another.
3. **Given** the certificate chosen was removed from the phone or its access was withdrawn from the
   app, **When** the app needs it, **Then** the message says the certificate is no longer available
   and offers to choose another. The person is not signed out and nothing they have on the phone is
   erased because of it.
4. **Given** the check fails because of the certificate, **When** the sheet shows the message,
   **Then** the previous instance, its session and its certificate stay untouched.

---

### User Story 3 - Change or remove the certificate (Priority: P2)

A person whose certificate was renewed picks the new one; a person whose proxy no longer asks for
one removes it. They do it from the same instance sheet.

**Why this priority**: Certificates expire, usually every year; people must be able to keep using the
app without installing it again. It comes after the first use because that already works without it.

**Independent Test**: With a saved certificate, choose another, then remove it, and check which one
each request presents.

**Acceptance Scenarios**:

1. **Given** an instance saved with a certificate, **When** the person opens the sheet and chooses
   another certificate without changing the address, **Then** the instance is checked with the new
   certificate, and only once it succeeds is it saved. The session on this instance stays signed in.
2. **Given** an instance saved with a certificate, **When** the person removes it and saves,
   **Then** the app stops presenting it. If the instance requires one, the message of User Story 2
   appears.
3. **Given** the new certificate fails the check, **When** the person tries to save, **Then** the
   previous certificate and the session stay untouched.

---

### User Story 4 - A certificate belongs to one instance only (Priority: P2)

A certificate is meant for one server. When the person switches to another instance or goes back to
the default one, the certificate of the previous instance is forgotten and never presented to the
new one.

**Why this priority**: Presenting an organisation's certificate to a server run by someone else
would identify the person to it. This is the isolation rule of `specs/002-multi-instance-auth`
applied to the certificate.

**Independent Test**: Save instance A with a certificate, switch to instance B (and to the default
instance) using a recording test server, and check B never received the certificate and that the
sheet shows "None".

**Acceptance Scenarios**:

1. **Given** instance A is saved with a certificate, **When** the person saves a different address,
   **Then** after the sign-out warning of `specs/002-multi-instance-auth` the certificate choice of
   A is forgotten, and the sheet shows "None" for B until they choose one.
2. **Given** a certificate is saved, **When** the person chooses "Reset to default" or "Use the
   official instance", **Then** the certificate choice is forgotten.
3. **Given** a request for A is still in flight when the person switches to B, **When** it
   finishes, **Then** its result is discarded and the certificate was never presented to B.
4. **Given** the person signs out but keeps the same instance, **When** they open the sheet,
   **Then** the certificate is still chosen, since the instance has not changed.

---

### Edge Cases

- The certificate needs a pin or a screen unlock: Android handles it in its own dialogs; the app
  never sees or stores a password for the certificate.
- The proxy asks for a certificate on the sign-in page too. Sign-in happens in the system browser
  (`specs/002-multi-instance-auth`), which presents the certificates it is configured with, not the
  one chosen in the app. The sheet tells the person the browser must also be able to use that
  certificate, and the sign-in step reports a refusal as a certificate problem, not a dead server.
- The proxy requires a certificate only on some paths, or the instance itself answers with a
  certificate error page: any refusal is reported as in User Story 2.
- Several certificates installed on the phone: only the chosen one is ever presented.
- The phone has no certificate chooser available (some managed or restricted devices): the choice
  is absent and the message says so.
- The certificate expires while the person is signed in: requests fail with the "not accepted"
  message; the person stays signed in and choosing a new certificate resumes everything.
- Going offline: reading what was already loaded works as before; the certificate plays no part.
- A debug build with `http://` addresses: no certificate applies, since there is no TLS; the choice
  is unavailable for such an address.
- The person rotates the phone or the app is stopped while choosing: the sheet keeps what they typed.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The instance sheet MUST offer an optional "Client certificate" choice for a
  self-hosted address being edited, showing "None" or the name of the chosen certificate. It MUST
  NOT be shown for the default instance (the hosted service, `my.monicahq.com`), including when its
  address is typed by hand, and the app MUST NOT present a certificate to it.
- **FR-002**: The person MUST be able to choose a certificate from those installed on the phone,
  through the system's own chooser, and to remove the choice.
- **FR-003**: The app MUST NOT copy, export or store the certificate or its private key. It keeps
  only the system's name (alias) of the chosen certificate and asks the system to use it.
- **FR-004**: When a certificate is chosen for an instance, the app MUST present it on every
  connection to that instance: the check, sign-in token exchange, renewal, sign-out, API calls,
  photos and files.
- **FR-005**: The app MUST present the certificate only to the instance it was chosen for (same
  scheme, host and port), never to another host, including a host the instance redirects or links
  to.
- **FR-006**: Saving MUST check the instance with the chosen certificate first and save the address
  and the choice together only when the check succeeds. A failed check changes nothing.
- **FR-007**: The app MUST tell apart and word differently: the instance requires a certificate and
  none is chosen; the instance does not accept the chosen certificate; the chosen certificate is no
  longer available on the phone. Each message offers to choose a certificate.
- **FR-008**: A certificate problem MUST NOT sign the person out, end their session, or erase the
  copy kept for offline reading. It is a connection problem, not a session problem.
- **FR-009**: The certificate choice MUST be forgotten when the instance changes (another address, or
  the default instance restored), together with the sign-out `specs/002-multi-instance-auth`
  already requires. It is kept when the person only signs out.
- **FR-010**: The sheet MUST explain that the browser used to sign in must also be able to use the
  certificate, and that the app's certificate choice does not configure the browser.
- **FR-011**: The choice MUST survive restarts of the app and of the phone, MUST be excluded from
  cloud backups and device transfers, and MUST NOT appear in logs or crash reports.
- **FR-012**: The choice MUST NOT be offered for an address without HTTPS.
- **FR-012a**: The choice is hidden, and any choice made is dropped, when the address being edited
  becomes the default instance, so a certificate chosen for a self-hosted address is never saved
  with the hosted service.
- **FR-013**: Every text MUST exist in English and French, and the new controls MUST meet
  `docs/accessibility.md`: a name, a role and a state for the choice and its remove action, a
  48 by 48 dp target, errors announced, no information by colour alone, readable at the largest
  font size.

*Offline reading (Principle VIII)*: nothing new is read from the instance, so no screen needs a new
copy. The certificate choice is a local setting that holds no instance data. The searches, billing
and administration exceptions are not used.

### Key Entities *(include if feature involves data)*

- **Instance certificate choice**: the system's name (alias) of the certificate the person chose for
  the saved instance, or nothing. It belongs to exactly one instance address and disappears with it.
  The certificate and its private key stay in the system's store.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A person who already has the certificate installed gets from the instance sheet to a
  signed-in vault list on a certificate-protected instance in under 3 minutes, without leaving the
  app other than for Android's chooser and the sign-in browser.
- **SC-002**: 100% of the app's connections to a certificate-protected instance present the chosen
  certificate, and 0 connections to any other host present it.
- **SC-003**: In every refusal case of User Story 2, the person is told the certificate is the cause
  and can choose another one in at most 2 taps, without signing in again.
- **SC-004**: After a certificate is removed, expires or becomes unavailable, 0 sessions are ended
  and 0 offline copies are erased because of it.
- **SC-005**: Every state of the new controls is usable with TalkBack and at the largest font size.

## Assumptions

- The certificate is picked from the Android system store of user certificates, the preferred option
  of the issue. Importing a certificate file from a file picker is out of scope: the system chooser
  already lets people install one.
- The hosted service is public and does not ask for a client certificate, so the choice is not
  offered there. Certificate-protected instances are private, self-hosted ones.
- The proxy checks the certificate; Monica itself only sees the requests the proxy lets through, so
  the Monica server and its API need no change.
- Only one certificate is chosen per saved instance, and only one instance is saved at a time
  (`specs/002-multi-instance-auth`).
- The browser used for sign-in is configured by the person (or their organisation) to present the
  certificate; the app cannot do it for the browser.
- Trusting a private certificate authority for the *server's* certificate is a different need and is
  out of scope.
- The iOS app handles the same request in its own project.
