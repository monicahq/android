# Quickstart: Add a Reminder From a Contact

## Automated checks

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

The tests that prove the feature (names indicative):

- `NewReminderTest`: `parseInterval`, `splitAround`, `timeZoneChoices`, `firstSelectableDay`, the
  request body (interval left out for once, `HH:mm`, ASCII digits under an Arabic locale).
- `NewReminderViewModelTest`: every state of [data-model.md](data-model.md) and every transition,
  including the late `/me` answer, double tap, close while saving, restore from `SavedStateHandle`.
- `ContactRepositoryTest`: the POST against `FakeMonica` (path, body), 201 / 422 per field / 404 /
  offline, `ownTimeZone()`.
- `ContactViewModelTest`: `reminderAdded()` reloads the Reminders part and sets the message;
  `contactGone()`.
- Journey: open the sheet, fill, add, the Reminders part reloads with the new date (FakeMonica).

## By hand (emulator, against a Monica instance)

1. Open a contact that is not archived. Overview → Reminders → **Add**: the sheet rises, "Add a
   reminder", "About {name}", the keyboard is up in the first field.
2. Add reminder is disabled. Type a text, pick a date (days before today are greyed): enabled.
3. Repeat → Monthly: "Every [1] month" shows; type 3 → "Every [3] months"; type 0 → disabled.
4. Change → pick 18:30 and "America/New York" → Done: "Notification time: 18:30 · America/New_York".
5. Add reminder: the sheet closes, "Reminder added" shows, the reminder is in the block. On the web,
   the contact shows the same text, date, "Every 3 months", 18:30 New York.
6. Airplane mode, fill the sheet, Add reminder: the sheet stays with the text and says the instance
   cannot be reached. Back online: Add reminder works.
7. Rotate with the sheet open and text typed: everything stays.
8. Open an archived contact: no Add button on Reminders.
9. French (per-app language): every text in French; "Tous les [3] mois".
10. TalkBack: the sheet is announced as "Add a reminder", fields with their labels and "required",
    the disabled button as disabled, Change as collapsed/expanded, errors when they appear. Largest
    font: the sheet scrolls, Date and Repeat stack. Accessibility Scanner: no issue.
