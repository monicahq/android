# Quickstart: validating Contact Template Pages

## 1. Monica (`../monica`)

Prerequisites: the Monica branch for this feature checked out, its test database set up.

```sh
php artisan test --compact --filter='ContactPagesControllerTest|ContactFileContentControllerTest|McpCatalogueTest'
```

Expected: green. Then follow Monica's `definition-of-done` skill (Pint, Larastan, full suite).

By hand, with an API key on a local instance, on a contact holding one field of each type
(see "Test contact" below):

- `GET /api/v1/vaults/{v}/contacts/{c}/pages`: each field carries the keys of
  [contracts/monica-api.md](contracts/monica-api.md) §1; heading, help and divider sit in place.
- `GET <file.content>` of the PDF: `200`, `application/pdf`; with a key of another account: `404`.
- The same read through the MCP tool `get-contact-pages` returns the same answer.
- `/docs/api` shows the new attributes and the content route.

## 2. Android

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

Expected: green, coverage ≥ 80 %. Tests that prove it: `ContactPageRulesTest` (every
`FieldDisplay`, URIs, extension, row title, pictures of a page, fallbacks without the new keys),
`ContactRepositoryTest` (parsing the new keys, hidden fields carry nothing, a 009 copy still
decodes), `ContactViewModelTest` (pictures fetched for the shown page, picture open/close and
restore, file opening: saved, offline, failed, no app), `ContactFilesTest` (write, replace, older
than a day removed, erase), `AvatarRepositoryTest` (limit parameter).

## 3. By hand on an emulator

Test contact on the local instance (template page "General" with sections "Identity", "Dates",
"About", a divider, "Ways to connect" with a heading and a help field, "People and records",
"Health" (repeater "Vaccines" with Date, Dose, Clinic, Next dose), "Files and photos"):

1. Open the contact, tap "General": each field reads as in the spec's table; empty ones say "Not
   recorded"; no purple type tag anywhere.
2. Tap the work phone: the dialer opens with the number, nothing dialled. Email, website, address:
   mail app, browser, maps.
3. Tap Monica Geller in "Partner": her page opens; back returns. The organisation row does nothing.
4. Tap the lease: a PDF reader opens it. Tap the photo: full screen, close and system back return.
5. Airplane mode, relaunch: values show with the stale notice; the photo shows its placeholder; the
   lease says it is not available offline.
6. Sign out: `run-as com.monicahq.android ls cache/opened-files` is empty.
7. TalkBack: each field read as one item with its label pill; "Reminder set" after the birthday;
   "Open photo: …"; headings announced. Largest font size: chips wrap, the repeater cards go to one
   column, nothing cut. Light and dark.
8. Against an instance **without** the Monica changes: every field shows as before (plain text).
