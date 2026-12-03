# Quickstart: Add a Reminder from a Contact

## Automated

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

The new and changed tests are:

- `AddReminderViewModelTest`:
  - defaults on `open`;
  - `canAdd` with a blank name or no date;
  - the name is cut at 255;
  - each `Repeat` maps to its cadence;
  - `add()` sends the right `NewReminder`;
  - success sets `added`;
  - `Invalid` with `name`, `starts_on`, `time`, an other field, and no field;
  - `Failed`, `NotFound` and `SessionEnded`;
  - no second send while saving;
  - `close` is ignored while saving, and resets otherwise;
  - errors clear when their field changes.
- `ContactRepositoryTest`:
  - the request's path and body (with and without a time zone, each cadence, a trimmed name);
  - 201, 422, 404 and an unreachable server mapped to `ApiResult`;
  - nothing written to the offline copy.
- `ContactViewModelTest`: `reminderAdded()` reloads Reminders without passing through `Loading`, sets
  the message, and keeps the stale-copy rule when the reload fails.
- The session tests: `SignedInUser.timezone` parsed from `/me`, and a stored session without it still
  decodes.

## By hand (emulator, local Monica)

1. Sign in again (so the time zone is known), then open a contact → Overview → Reminders → **Add**.
2. Check the sheet shows "Add a reminder", "About <name>", Repeat on Once, and "09:00 · <your zone>".
   Add reminder is inactive.
3. Type a name, then pick a date: in the date picker, days before today are greyed out. Choose
   Every month, and check the helper line changes. Tap Change and pick 18:30.
4. Tap Add reminder. The sheet closes, "The reminder is added." shows, the card lists it, and the
   counts and the facts line change. Open the contact in the web app: the reminder is there with the
   same date, repeat and time.
5. Today, Once, at a time already past: the instance's refusal shows under the time and the form is
   kept.
6. Airplane mode, then Add reminder: the sheet stays, the text is kept and "Can't reach this
   instance…" shows. Turn the network back on and tap again: exactly one reminder is added.
7. Rotate with the sheet open and text typed: everything stays.
8. Dark theme, French, 200% font: the layout holds, the buttons are reachable, and the strings are
   translated.
9. TalkBack: the heading is read, each field reads its label, "required" and its error, the
   pickers work, and focus returns to Add after closing. Run the Accessibility Scanner on the sheet.
10. Run the `accessibility-reviewer` agent on the change.
