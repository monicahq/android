# Quickstart: validate section editing

## Prerequisites

- Monica (`../monica`) on a branch with Story 0 ([contracts/monica-api.md](contracts/monica-api.md)),
  served at `https://monica.test`, file upload on for the account.
- Emulator reaching it (`adb root`, `adb reverse tcp:443 tcp:443`, `adb reverse tcp:80 tcp:80`).
- A contact whose template holds, across sections: text, textarea, number (0–300), duration,
  boolean, select, radio, multiselect, email and phone with labels, url, address, date, recurring
  date with a reminder, relation to contacts, file (PDF only), image, avatar, a repeater (max 3 rows),
  a heading, a help and a divider, and one sensitive field.

## Automated

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

Covers: offer and input parsing; `SectionDraft` building, `changes()`, `checkDraft`, `errorsByField`,
`formParts`; `SectionEditViewModel` states (loading, ready, gone, saving, saved, refused, offline,
discard) and every event; `ContactRepository.saveSection` (JSON, multipart, 200, 404, 422, offline)
against `FakeMonica`; `SearchRepository.findForField`.

In Monica: `php artisan test --filter=ContactPages` and its own definition of done.

## By hand

1. Open the contact, a template tab: each section with a field taking a value has a pencil; a
   heading-only section has none.
2. Pencil on a text section → full-screen editor titled "Edit …", values filled. Change a text and a
   choice, Save → closes, section reads the new values; the web shows them.
3. Open again, Save without changes → closes, no request in the instance's log.
4. Empty a required field, Save → message under it, focus on it, nothing sent.
5. Number 400 → bounds message before sending. Change a value the instance refuses → its message under
   the field, typed values kept.
6. Phone label Mobile → Work; address postal code; recurring date with unknown year and a yearly
   reminder at 08:30 → page shows bell; Reminders block lists it.
7. Repeater: add a row, remove the first, Save → rows in order. At 3 rows, "Add a row" inactive.
8. Relation: Change → search "Mon" → pick → saved. File: Replace with a PDF; a PNG is refused before
   sending. Image: Replace from the photo picker (no permission asked). Avatar shows read only.
9. Type something, rotate, put in background, kill with `adb shell am kill` → typed values back.
10. Close with changes → "Discard changes?". Airplane mode → pencils inactive with "Editing needs a
    connection."; during a save → connection message, draft kept.
11. TalkBack and Accessibility Scanner on the editor, largest font, dark theme; French.
