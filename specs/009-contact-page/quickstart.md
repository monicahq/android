# Quickstart: Contact Page

How to check the feature works. There are no UI tests (constitution, IV): unit tests plus a check by hand.

## Prerequisites

- A Monica instance at `817dc7049` or later (contact pages endpoint, #8120), signed in on an emulator
  or a device.
- A vault holding:
  - **Chandler**: favourite, a birthday, on a template with at least two pages. Give him a phone and
    an email (in a repeating field), an address, a date field, and one sensitive field.
  - Reminders for Chandler: one overdue, one today, two upcoming, with different cadences.
  - Relationships: two parents, two children (contacts) and a current partner known only by name.
  - Groups switched on, with Chandler a current member of one group and a former member of another.
  - Six past life events over three years, with other people taking part.
  - **Joey**: on another template (or another version) with different pages.

## Automated checks

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
./gradlew connectedDebugAndroidTest   # OfflineDatabaseTest: migration 4 → 5 and contact_parts
```

Expected: all green, coverage ≥ 80 %. `ContactPageRulesTest`, `ContactRepositoryTest` and
`ContactViewModelTest` cover every state in [data-model.md](data-model.md) and every answer in
[contracts/contact-page.md](contracts/contact-page.md).

## By hand

1. **Open** (Story 1): People → Chandler. The top bar says "Chandler", the header shows the star,
   the age and the template name, and the facts card shows Last in touch, Reminders and Template.
   Back returns to People where it was. Search "chandler" → tap → the same screen opens.
2. **Overview** (Story 2): Reminders show All 4, Overdue 1, Today 1, Upcoming 2, each with its date and
   cadence and "Overdue" written out. Tap Overdue, and only that date shows. Immediate family shows
   Parents 2, Children 2 and Current partner 1. Tap a child to open their screen, then go back. Tap the
   partner and nothing happens. Groups shows "Since …" and a "Left" badge. Timeline shows years,
   newest first, with "With …". The Add buttons, "I remembered" and "See the whole timeline" are
   greyed and TalkBack says "disabled".
3. **Template tabs** (Story 3): the tabs read Overview, then Chandler's pages with counts, then
   Relationships with a count. Each page shows its sections. Dates read as on the web. The address keeps
   its lines. The phone rows all show. The sensitive field says it is hidden (with a key lacking the
   sensitive scope). Open Joey: his own tabs. Scroll a long page, and the tab row stays pinned.
4. **Quick actions** (Story 4): Call opens the dialer with Chandler's first number, nothing dialled.
   Message and Email open their apps. A contact with no email shows no Email button.
5. **Offline** (Story 5): open Chandler and two of his tabs, turn on airplane mode, kill and relaunch
   the app, then open Chandler again. Everything shows, with "not up to date since …". A tab never
   opened online shows the error alone. A contact never opened shows the connection error with Try
   again. Sign out, sign in, go offline: Chandler is no longer readable.
6. **Not found**: delete a contact on the web while People still lists it, then tap it. The screen
   says the contact can't be found and offers Go back.
7. **Accessibility**: with TalkBack, the name and the block titles are headings, tabs say "Tab, 2 of 5,
   selected", chips say "selected", the star says "Favourite", and the badges are read out. At the
   largest font and display size nothing is cut. Accessibility Scanner reports no issues, in light and
   dark mode.
8. **French**: switch the app's language. Every label, and the values the instance writes, are in
   French.
