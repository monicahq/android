# Quickstart: validate the settings menu and Profile

## Prerequisites

- Monica (`../monica`) on a branch with Story 0 ([contracts/monica-api.md](contracts/monica-api.md)),
  served at `https://monica.test`, file upload on for the test account. A second, throwaway account
  for the deletion. An account created through SSO or a passkey (no password), if available.
- Emulator reaching it (`adb root`, `adb reverse tcp:443 tcp:443`, `adb reverse tcp:80 tcp:80`).

## Automated

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

Covers `settingsMenu`, `AccountViewModel`, `ProfileViewModel`, `ProfileRepository` against
`FakeMonica` (200, 204, 404, 422, 429, offline, older instance), `SessionManager.updateUser` and
`accountDeleted`, `ApiClient` (429, DELETE with body), `WelcomeViewModel` (deletion notice), and the
old stored session decoding.

In Monica: `php artisan test --filter=Me` plus `BuildOpenApiDocumentTest` and `RouteProtectionTest`,
then its own definition of done.

## By hand

1. Vault list → tap the initials: the drawer slides in from the start. It shows your initials, name
   and email, then the groups You / Contacts and types / Possessions / Account in the design's order,
   a divider, Instance settings and Sign out.
2. TalkBack: captions are headings. "Security and access, Coming soon, disabled". Profile is a
   button. Scrim, Back and a swipe each close the drawer. An edge swipe does not open it.
3. Sign out from the drawer → the existing confirmation. Instance settings → the instance sheet.
4. Profile → the drawer closes and Profile opens with four sections. The menu button reopens the
   drawer with Profile highlighted. Back returns to the vault list.
5. Change the last name, then Save changes → snackbar. The drawer header shows the new name, and so
   does the web. Empty the first name → Save is disabled. 256 characters → the instance's message
   appears under the field and is announced.
6. Choose a photo (no permission asked) → progress, then the photo shows on Profile, in the drawer
   and on the account button. A 6 MB file → "The photo must be under 5 MB." with nothing sent.
   Remove the photo → "Remove it for good?" → the initials come back.
7. Change the email → the password dialog. A wrong password → the message in the dialog. The right
   one → saved, "Waiting for confirmation…", and the confirmation email arrives (Mailpit). Six wrong
   tries in a minute → "Too many attempts…".
8. On the throwaway account: Delete your account → dialog. "Delete my account" is disabled while the
   password is empty. A wrong password → refused. The right one → the welcome screen says "Your
   account is deleted. Everything in it is gone." No data is left: signing in again is refused.
9. Airplane mode, reopen Profile → the stored values, the stale notice with its date, writes
   disabled with "You need a connection…". The drawer shows the stale line too.
10. Older instance (Monica `main` without Story 0): Profile shows the name working. Photo, email and
    deletion say "Update your Monica instance…".
11. Largest font and display size, dark theme: nothing cut, the drawer and Profile scroll.
    Accessibility Scanner shows no issue.
