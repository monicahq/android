# Quickstart: validating photos of related people

## Prerequisites
- Monica instance with the server change (`../monica`), reachable from the emulator (see the
  emulator / local instance notes: `adb reverse` for `monica.test`).
- Two contacts in a vault: Lorraine with a profile photo, Regis linked to her as partner.

## Server
```sh
cd ../monica && php artisan test --filter=ContactRelationshipControllerTest
```
Expected: pass, including photo / no photo cases. Read the relationships of Regis with a token:
`contact_a` / `contact_b` carry `avatar_colour` and `avatar`.

## Android
```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```
By hand on an emulator:
1. Open Regis, tab Relationships: Lorraine's photo is shown; a person without photo shows initials.
2. Overview tab: the family block shows the same photo.
3. Turn the network off, reopen Regis: initials, "not up to date" notice.
4. TalkBack: the row is read "Lorraine Martin, partner", no extra text; check with Accessibility Scanner.

## iOS
Not part of this delivery; see spec User Story 4.
